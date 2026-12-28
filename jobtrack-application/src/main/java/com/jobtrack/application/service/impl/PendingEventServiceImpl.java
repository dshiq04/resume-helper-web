package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.PendingEventMapper;
import com.jobtrack.application.pojo.dto.PendingEventDTO;
import com.jobtrack.application.pojo.dto.PendingEventUpdateDTO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.PendingEvent;
import com.jobtrack.application.pojo.vo.PendingEventVO;
import com.jobtrack.application.service.ApplicationEventSyncResult;
import com.jobtrack.application.service.ApplicationService;
import com.jobtrack.application.service.PendingEventService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.FlexibleTimes;
import com.jobtrack.system.messaging.ApplicationRecordMessage;
import com.jobtrack.system.messaging.ApplicationRecordSyncResult;
import com.jobtrack.system.messaging.AsyncTaskPublisher;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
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
    private final ApplicationRecordMapper applicationMapper;
    private final ApplicationService applicationService;
    private final AsyncTaskPublisher asyncTaskPublisher;
    private final RequestRecordGuard requestGuard;
    private final CacheManager cacheManager;

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.PENDING_EVENTS}, allEntries = true)
    public PendingEventVO create(PendingEventDTO request, String headerRequestId) {
        String requestId = requestGuard.normalizeRequired(headerRequestId);
        requestGuard.checkUnused(requestId);
        String eventType = normalizeType(request.getEventType());
        LocalDateTime startAt = requireTime(request.getStartAt(), ErrorCodes.START_REQUIRED, "请选择起始时间");
        LocalDateTime endAt = requireTime(request.getEndAt(), ErrorCodes.END_REQUIRED, "请选择终止时间");
        if (!endAt.isAfter(startAt)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "终止时间必须晚于起始时间");
        }
        String companyName = requireText(request.getCompanyName(), ErrorCodes.COMPANY_REQUIRED, "请输入公司名称");
        String link = requireLink(request.getLink());
        if (DomainConstants.EVENT_PENDING.equals(eventType)) {
            // 「待定」事项插入前校验：该企业已存在待定投递 / 待定事项时拒绝重复插入。
            rejectDuplicatePendingEvent(companyName, request.getApplicationId());
        }

        PendingEvent event = new PendingEvent();
        event.setCompanyName(companyName);
        event.setEventType(eventType);
        event.setStartAt(startAt);
        event.setEndAt(endAt);
        event.setLink(link);
        event.setNotes(trimToNull(request.getNotes()));
        // 公司搜索选中的投递记录编号落入关联列，纯手工输入时为空。
        event.setApplicationId(request.getApplicationId());

        int affected = pendingEventMapper.insert(event);
        if (affected != 1) {
            throw BusinessException.internal(ErrorCodes.INSERT_FAILED, "新增失败，请稍后重试");
        }

        boolean synced = false;
        if (DomainConstants.EVENT_PENDING.equals(eventType) && event.getApplicationId() == null) {
            // 「待定」事项仅在未关联投递时自动新建一条正式投递；
            // 用户通过联想选中了已有投递（applicationId 非空）时直接复用该投递，
            // 禁止再经 RabbitMQ 新建同名记录，避免产生重复投递。
            ApplicationRecordSyncResult created = syncToApplication(requestId, event);
            if (created != null && created.applicationId() != null) {
                // 回写新建投递编号与新建投递记录编号：之后修改 / 删除该事项时
                // 直接修改 / 删除对应的投递记录（application_changes 行）。
                event.setApplicationId(created.applicationId());
                event.setApplicationChangeId(created.applicationChangeId());
                if (pendingEventMapper.updateById(event) != 1) {
                    throw BusinessException.internal(ErrorCodes.UPDATE_FAILED, "关联投递记录失败，请稍后重试");
                }
            }
        } else if (event.getApplicationId() != null
                && !DomainConstants.EVENT_PENDING.equals(eventType)) {
            // 笔试 / 面试关联投递：同步提升投递状态并记录对应的投递记录编号。
            ApplicationEventSyncResult sync = applicationService
                    .syncEventStatusWithResult(event.getApplicationId(), eventType);
            synced = sync.synced();
            if (sync.changeId() != null && !sync.changeId().equals(event.getApplicationChangeId())) {
                event.setApplicationChangeId(sync.changeId());
                if (pendingEventMapper.updateById(event) != 1) {
                    throw BusinessException.internal(ErrorCodes.UPDATE_FAILED, "关联投递记录失败，请稍后重试");
                }
            }
        }
        PendingEventVO vo = PendingEventVO.of(event, LocalDateTime.now());
        vo.setApplicationSynced(synced);
        requestGuard.record(requestId, "pending_event", event.getId(), "pending_event.create");
        return vo;
    }

    /**
     * 新增「待定」事项时拒绝重复插入：
     * <ol>
     *   <li>关联的投递记录本身已处于待定状态；</li>
     *   <li>已投企业中已存在同名且状态为待定的投递；</li>
     *   <li>待处理事项中已存在同名的待定事项。</li>
     * </ol>
     */
    private void rejectDuplicatePendingEvent(String companyName, String applicationId) {
        if (applicationId != null && !applicationId.isBlank()) {
            ApplicationRecord linked = applicationMapper.selectById(applicationId);
            if (linked == null) {
                throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "关联的投递记录不存在");
            }
            if (DomainConstants.STATUS_PENDING.equals(linked.getStatus())) {
                throw duplicatePendingEvent();
            }
        }
        Long pendingApplications = applicationMapper.selectCount(new QueryWrapper<ApplicationRecord>()
                .apply("LOWER(company_name) = LOWER({0})", companyName)
                .eq("status", DomainConstants.STATUS_PENDING));
        if (pendingApplications != null && pendingApplications > 0) {
            throw duplicatePendingEvent();
        }
        Long pendingEvents = pendingEventMapper.selectCount(new QueryWrapper<PendingEvent>()
                .apply("LOWER(company_name) = LOWER({0})", companyName)
                .eq("event_type", DomainConstants.EVENT_PENDING));
        if (pendingEvents != null && pendingEvents > 0) {
            throw duplicatePendingEvent();
        }
    }

    private BusinessException duplicatePendingEvent() {
        return BusinessException.conflict(ErrorCodes.PENDING_EVENT_DUPLICATE,
                "该企业已存在待定记录，不能重复添加");
    }

    /**
     * 类型为「待定」且新增成功（受影响条数为 1）时，
     * 通过 RabbitMQ 让消费者同时向投递表（applications）与投递记录表
     * （application_changes）插入；结果不返回或条数不足即抛错，事务回滚。
     */
    private ApplicationRecordSyncResult syncToApplication(String requestId, PendingEvent event) {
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
        ApplicationRecordSyncResult reply = asyncTaskPublisher.publishApplicationRecordWithResult(message);
        // 投递表 + 投递记录表 同时插入成功应返回 2。
        if (reply == null || reply.affected() < 2) {
            log.warn("待定事项同步正式投递失败，事务回滚: requestId={}, reply={}", requestId,
                    reply == null ? null : reply.affected());
            throw BusinessException.internal(ErrorCodes.APPLICATION_SYNC_FAILED,
                    "同步正式投递记录失败，本次新增已回滚");
        }
        return reply;
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.PENDING_EVENTS}, allEntries = true)
    public PendingEventVO update(String id, PendingEventUpdateDTO request, String headerRequestId) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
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
        String previousChangeId = event.getApplicationChangeId();
        String nextApplicationId = request.getApplicationId() != null
                ? request.getApplicationId().orElse(null)
                : previousApplicationId;
        boolean applicationChanged =
                !java.util.Objects.equals(previousApplicationId, nextApplicationId);
        event.setApplicationId(nextApplicationId);
        // 换绑 / 解除关联时旧投递记录不再属于本事项，稍后精确删除；
        // 同投递修改保留原投递记录编号，由同步方法原地修改。
        if (applicationChanged) {
            event.setApplicationChangeId(null);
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
        // 关联对象发生变化（换投递或清空）：先按修改前的类型与投递记录编号
        // 回退原投递，再同步新关联投递，避免名称与关联对象不一致。
        if (applicationChanged && previousApplicationId != null) {
            applicationService.detachEventStatus(
                    previousApplicationId, previousEventType, previousChangeId);
        }
        ApplicationEventSyncResult sync = ApplicationEventSyncResult.none();
        if (nextApplicationId != null) {
            if (!applicationChanged) {
                sync = applicationService.syncEventStatusOnUpdateWithResult(
                        nextApplicationId, eventType, previousEventType, previousChangeId);
            } else {
                sync = applicationService.syncEventStatusOnUpdateWithResult(
                        nextApplicationId, eventType, null, null);
            }
            if (!java.util.Objects.equals(sync.changeId(), event.getApplicationChangeId())) {
                event.setApplicationChangeId(sync.changeId());
                if (pendingEventMapper.updateById(event) != 1) {
                    throw BusinessException.internal(ErrorCodes.UPDATE_FAILED,
                            "关联投递记录失败，请稍后重试");
                }
            }
        }
        PendingEventVO vo = PendingEventVO.of(event, LocalDateTime.now());
        vo.setApplicationSynced(sync.synced());
        requestGuard.record(requestId, "pending_event", event.getId(), "pending_event.update");
        return vo;
    }

    @Override
    public PageResult<PendingEventVO> list(String search, String eventType, int page, int pageSize) {
        int currentPage = Math.max(page, 1);
        int currentSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedType = null;
        if (eventType != null && !eventType.isBlank()) {
            normalizedType = DomainConstants.normalize(eventType);
            if (!DomainConstants.isValidEventType(normalizedType)) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_EVENT_TYPE,
                        "事项类型不存在，请选择待定、笔试或面试");
            }
        }
        String keyword = search == null ? "" : search.trim();
        String key = "list:v1:" + keyword.length() + ":" + keyword + "|"
                + (normalizedType == null ? "" : normalizedType) + "|" + currentPage + "|" + currentSize;
        Cache cache = cacheManager.getCache(CacheNames.PENDING_EVENTS);
        PageResult<PendingEvent> cached = null;
        if (cache != null) {
            try {
                @SuppressWarnings("unchecked")
                PageResult<PendingEvent> value = cache.get(key, PageResult.class);
                cached = value;
            } catch (RuntimeException ignored) {
                // 缓存损坏时回退数据库。
            }
        }
        if (cached == null) {
            QueryWrapper<PendingEvent> query = new QueryWrapper<>();
            if (!keyword.isEmpty()) {
                query.and(wrapper -> wrapper
                        .like("company_name", keyword)
                        .or().like("link", keyword)
                        .or().like("notes", keyword));
            }
            if (normalizedType != null) {
                query.eq("event_type", normalizedType);
            }
            query.orderByDesc("start_at").orderByDesc("id");
            Page<PendingEvent> result = pendingEventMapper.selectPage(
                    new Page<>(currentPage, currentSize), query);
            cached = PageResult.of(result.getRecords(), result.getTotal(),
                    currentPage, currentSize);
            if (cache != null) {
                try {
                    cache.put(key, cached);
                } catch (RuntimeException ignored) {
                    // 缓存写入失败不影响本次查询。
                }
            }
        }
        LocalDateTime now = LocalDateTime.now();
        List<PendingEventVO> items = new ArrayList<>();
        if (cached.getItems() != null) {
            for (PendingEvent event : cached.getItems()) {
                items.add(PendingEventVO.of(event, now));
            }
        }
        return PageResult.of(items, cached.getTotal(), cached.getPage(), cached.getPageSize());
    }

    @Override
    public PendingEventVO get(String id) {
        Cache cache = cacheManager.getCache(CacheNames.PENDING_EVENTS);
        String key = "detail:v1:" + id;
        PendingEvent event = null;
        if (cache != null) {
            try {
                event = cache.get(key, PendingEvent.class);
            } catch (RuntimeException ignored) {
                // 缓存损坏时回退数据库。
            }
        }
        if (event == null) {
            event = load(id);
            if (cache != null) {
                try {
                    cache.put(key, event);
                } catch (RuntimeException ignored) {
                    // 缓存写入失败不影响本次查询。
                }
            }
        }
        // 状态按当前时间实时推导，缓存只保存原始记录。
        return PendingEventVO.of(event, LocalDateTime.now());
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.PENDING_EVENTS}, allEntries = true)
    public void delete(String id, String headerRequestId) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
        PendingEvent event = load(id);
        int affected = pendingEventMapper.deleteById(event.getId());
        if (affected != 1) {
            throw BusinessException.internal(ErrorCodes.DELETE_FAILED, "删除失败，请稍后重试");
        }
        detachApplicationLink(event);
        requestGuard.record(requestId, "pending_event", event.getId(), "pending_event.delete");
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
        applicationService.detachEventStatus(
                event.getApplicationId(), event.getEventType(), event.getApplicationChangeId());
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
