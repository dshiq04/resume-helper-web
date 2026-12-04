package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.mapper.PendingEventMapper;
import com.jobtrack.application.pojo.dto.PendingEventDTO;
import com.jobtrack.application.pojo.dto.PendingEventUpdateDTO;
import com.jobtrack.application.pojo.po.PendingEvent;
import com.jobtrack.application.pojo.vo.PendingEventVO;
import com.jobtrack.application.service.ApplicationService;
import com.jobtrack.application.service.PendingEventService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.FlexibleTimes;
import com.jobtrack.system.messaging.ApplicationRecordMessage;
import com.jobtrack.system.messaging.AsyncTaskPublisher;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 待处理事项实现。
 *
 * <p>新增流程：</p>
 * <ol>
 *   <li>校验必填项（除备注外全部必填），终止时间必须晚于起始时间；</li>
 *   <li>插入 pending_events，MyBatis-Plus 返回受影响条数必须为 1，否则抛错回滚；</li>
 *   <li>requestId 命中数据库唯一索引（或预先查到已存在）说明重复提交，拒绝并回滚；</li>
 *   <li>类型为「待定」时，通过 RabbitMQ 同步向投递表与投递记录表同时插入，
 *       消费结果不返回或条数不足时抛错回滚本次新增。</li>
 * </ol>
 *
 * <p>新增与修改都会清理仪表盘相关的 Spring Cache。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PendingEventServiceImpl implements PendingEventService {

    private final PendingEventMapper pendingEventMapper;
    private final ApplicationService applicationService;
    private final AsyncTaskPublisher asyncTaskPublisher;

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY},
            allEntries = true)
    public PendingEventVO create(PendingEventDTO request) {
        String requestId = request.getRequestId() == null ? "" : request.getRequestId().trim();
        if (requestId.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.REQUEST_ID_REQUIRED, "缺少唯一请求标识");
        }
        String eventType = normalizeType(request.getEventType());
        LocalDateTime startAt = requireTime(request.getStartAt(), ErrorCodes.START_REQUIRED, "请选择起始时间");
        LocalDateTime endAt = requireTime(request.getEndAt(), ErrorCodes.END_REQUIRED, "请选择终止时间");
        if (!endAt.isAfter(startAt)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "终止时间必须晚于起始时间");
        }
        String companyName = requireText(request.getCompanyName(), ErrorCodes.COMPANY_REQUIRED, "请输入公司名称");
        String link = requireLink(request.getLink());

        // 唯一索引兜底：同一 requestId 已存在说明是重复提交（例如连续点击），拒绝新增。
        Long existing = pendingEventMapper.selectCount(
                new QueryWrapper<PendingEvent>().eq("request_id", requestId));
        if (existing != null && existing > 0) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST, "请勿重复提交，请关闭后重新打开");
        }

        PendingEvent event = new PendingEvent();
        event.setRequestId(requestId);
        event.setCompanyName(companyName);
        event.setEventType(eventType);
        event.setStartAt(startAt);
        event.setEndAt(endAt);
        event.setLink(link);
        event.setNotes(trimToNull(request.getNotes()));
        // 公司搜索选中的投递记录编号落入关联列，纯手工输入时为空。
        event.setApplicationId(request.getApplicationId());

        int affected;
        try {
            affected = pendingEventMapper.insert(event);
        } catch (DuplicateKeyException exception) {
            // 并发重复提交命中唯一索引：拒绝添加，事务回滚。
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST, "请勿重复提交，请关闭后重新打开");
        }
        if (affected != 1) {
            throw BusinessException.internal(ErrorCodes.INSERT_FAILED, "新增失败，请稍后重试");
        }

        if (DomainConstants.EVENT_PENDING.equals(eventType) && event.getApplicationId() == null) {
            // 「待定」事项仅在未关联投递时自动新建一条正式投递；
            // 用户通过联想选中了已有投递（applicationId 非空）时直接复用该投递，
            // 禁止再经 RabbitMQ 新建同名记录，避免产生重复投递。
            syncToApplication(requestId, event);
        }
        PendingEventVO vo = PendingEventVO.of(event, LocalDateTime.now());
        vo.setApplicationSynced(syncEventStatus(request.getApplicationId(), eventType));
        return vo;
    }

    /**
     * 新增事项时的状态同步：仅笔试/面试且携带投递编号时触发，
     * 事项状态优先级高于投递当前状态才提升（见 ApplicationService.syncEventStatus）。
     */
    private boolean syncEventStatus(String applicationId, String eventType) {
        if (applicationId == null || DomainConstants.EVENT_PENDING.equals(eventType)) {
            return false;
        }
        return applicationService.syncEventStatus(applicationId, eventType);
    }

    /**
     * 类型为「待定」且新增成功（受影响条数为 1）时，
     * 通过 RabbitMQ 让消费者同时向投递表（applications）与投递记录表
     * （application_changes）插入；结果不返回或条数不足即抛错，事务回滚。
     */
    private void syncToApplication(String requestId, PendingEvent event) {
        ApplicationRecordMessage message = new ApplicationRecordMessage();
        message.setRequestId(requestId);
        // 插入由租户拦截器改写 SQL 完成，实体上不会回填 tenant_id，这里显式携带。
        message.setTenantId(TenantContext.require());
        message.setCategory(DomainConstants.defaultCategoryForTime(event.getStartAt()));
        message.setCompanyName(event.getCompanyName());
        message.setLink(event.getLink());
        message.setStatus(DomainConstants.STATUS_PENDING);
        message.setYear(event.getStartAt().getYear());
        message.setAppliedAt(event.getStartAt().toString());
        message.setNextActionAt(event.getEndAt().toString());
        message.setNotes(event.getNotes());
        Integer reply = asyncTaskPublisher.publishApplicationRecord(message);
        // 投递表 + 投递记录表 同时插入成功应返回 2。
        if (reply == null || reply < 2) {
            log.warn("待定事项同步正式投递失败，事务回滚: requestId={}, reply={}", requestId, reply);
            throw BusinessException.internal(ErrorCodes.APPLICATION_SYNC_FAILED,
                    "同步正式投递记录失败，本次新增已回滚");
        }
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY},
            allEntries = true)
    public PendingEventVO update(String id, PendingEventUpdateDTO request) {
        PendingEvent event = pendingEventMapper.selectById(id);
        if (event == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "待处理事项不存在");
        }
        String eventType = normalizeType(request.getEventType());
        LocalDateTime startAt = requireTime(request.getStartAt(), ErrorCodes.START_REQUIRED, "请选择起始时间");
        LocalDateTime endAt = requireTime(request.getEndAt(), ErrorCodes.END_REQUIRED, "请选择终止时间");
        if (!endAt.isAfter(startAt)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "终止时间必须晚于起始时间");
        }
        String companyName = requireText(request.getCompanyName(), ErrorCodes.COMPANY_REQUIRED, "请输入公司名称");
        // 关联投递按请求处理：Optional.empty 表示前端显式清空（手工修改公司名时解除关联），
        // 字段缺失（null）时保持原关联不变，兼容旧客户端。
        String previousApplicationId = event.getApplicationId();
        String previousEventType = event.getEventType();
        if (request.getApplicationId() != null) {
            event.setApplicationId(request.getApplicationId().orElse(null));
        }
        event.setCompanyName(companyName);
        event.setEventType(eventType);
        event.setStartAt(startAt);
        event.setEndAt(endAt);
        event.setLink(requireLink(request.getLink()));
        event.setNotes(trimToNull(request.getNotes()));
        int affected = pendingEventMapper.updateById(event);
        if (affected != 1) {
            throw BusinessException.internal(ErrorCodes.UPDATE_FAILED, "修改失败，请稍后重试");
        }
        // 关联对象发生变化（换投递或清空）：先按修改前的类型回退原投递的状态，
        // 再同步新关联投递，避免名称与关联对象不一致。
        if (previousApplicationId != null
                && !previousApplicationId.equals(event.getApplicationId())) {
            applicationService.detachEventStatus(previousApplicationId, previousEventType);
        }
        PendingEventVO vo = PendingEventVO.of(event, LocalDateTime.now());
        vo.setApplicationSynced(syncEventStatusOnUpdate(event.getApplicationId(), eventType));
        return vo;
    }

    /**
     * 修改事项时的状态同步：事项状态优先级高于投递当前状态时提升并记录；
     * 低于时仅当该投递只被这一个事项关联才回退到事项对应的状态，
     * 否则不操作，防止误回退其他事项支撑的状态（见
     * ApplicationService.syncEventStatusOnUpdate）。
     */
    private boolean syncEventStatusOnUpdate(String applicationId, String eventType) {
        if (applicationId == null) {
            return false;
        }
        return applicationService.syncEventStatusOnUpdate(applicationId, eventType);
    }

    @Override
    public PageResult<PendingEventVO> list(String search, String eventType, int page, int pageSize) {
        int currentPage = Math.max(page, 1);
        int currentSize = Math.min(Math.max(pageSize, 1), 100);
        QueryWrapper<PendingEvent> query = new QueryWrapper<>();
        if (search != null && !search.isBlank()) {
            String keyword = search.trim();
            query.and(wrapper -> wrapper
                    .like("company_name", keyword)
                    .or().like("link", keyword)
                    .or().like("notes", keyword));
        }
        if (eventType != null && !eventType.isBlank()) {
            String normalized = DomainConstants.normalize(eventType);
            if (!DomainConstants.isValidEventType(normalized)) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_EVENT_TYPE,
                        "事项类型不存在，请选择待定、笔试或面试");
            }
            query.eq("event_type", normalized);
        }
        query.orderByDesc("start_at").orderByDesc("id");
        Page<PendingEvent> result = pendingEventMapper.selectPage(
                new Page<>(currentPage, currentSize), query);
        LocalDateTime now = LocalDateTime.now();
        List<PendingEventVO> items = new ArrayList<>();
        for (PendingEvent event : result.getRecords()) {
            items.add(PendingEventVO.of(event, now));
        }
        return PageResult.of(items, result.getTotal(), currentPage, currentSize);
    }

    @Override
    public PendingEventVO get(String id) {
        return PendingEventVO.of(load(id), LocalDateTime.now());
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY},
            allEntries = true)
    public void delete(String id) {
        PendingEvent event = load(id);
        int affected = pendingEventMapper.deleteById(event.getId());
        if (affected != 1) {
            throw BusinessException.internal(ErrorCodes.DELETE_FAILED, "删除失败，请稍后重试");
        }
        detachApplicationLink(event);
    }

    /**
     * 删除事项后的关联回退：无论是否还有其他事项关联同一条投递，都交由
     * ApplicationService.detachEventStatus 重算——它按「剩余关联事项的最高
     * 状态优先级」与手动时间线记录回退状态，并清理不再被支撑的事项来源记录。
     */
    private void detachApplicationLink(PendingEvent event) {
        if (event.getApplicationId() == null) {
            return;
        }
        applicationService.detachEventStatus(event.getApplicationId(), event.getEventType());
    }

    @Override
    public PendingEvent load(String id) {
        if (id == null || id.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_ID, "事项编号不正确");
        }
        PendingEvent event = pendingEventMapper.selectById(id);
        if (event == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "待处理事项不存在");
        }
        return event;
    }

    private String normalizeType(String value) {
        String normalized = DomainConstants.normalize(value);
        if (!DomainConstants.isValidEventType(normalized)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_EVENT_TYPE,
                    "事项类型不存在，请选择待定、笔试或面试");
        }
        return normalized;
    }

    private LocalDateTime requireTime(String value, String code, String message) {
        if (value == null || value.isBlank()) {
            throw BusinessException.badRequest(code, message);
        }
        try {
            return FlexibleTimes.parse(value);
        } catch (IllegalArgumentException exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TIME,
                    "时间格式不正确，支持 ISO-8601 或 yyyy-MM-dd HH:mm:ss");
        }
    }

    private String requireText(String value, String code, String message) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw BusinessException.badRequest(code, message);
        }
        if (text.length() > 255) {
            throw BusinessException.badRequest(ErrorCodes.TEXT_TOO_LONG, "内容不能超过 255 个字符");
        }
        return text;
    }

    private String requireLink(String value) {
        String link = value == null ? "" : value.trim();
        if (link.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.LINK_REQUIRED, "请输入投递链接");
        }
        if (link.length() > 2048) {
            throw BusinessException.badRequest(ErrorCodes.LINK_TOO_LONG, "投递链接不能超过 2048 个字符");
        }
        return link;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
