package com.jobtrack.application.service.impl;

import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.service.TrashService;
import com.jobtrack.application.service.ApplicationHistoryService;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.application.pojo.vo.TrashItemVO;
import com.jobtrack.application.pojo.po.TrashPayload;
import com.jobtrack.application.pojo.po.ApplicationChange;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.DeletedApplication;
import com.jobtrack.application.mapper.ApplicationChangeMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.DeletedApplicationMapper;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TrashServiceImpl implements TrashService {

    private final ApplicationRecordMapper applicationMapper;
    private final ApplicationChangeMapper changeMapper;
    private final DeletedApplicationMapper deletedMapper;
    private final ApplicationHistoryService historyService;

    /**
     * 把记录连同时间线整体写入回收站，再删除原记录。
     */
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.TRASH, CacheNames.APPLICATIONS,
            CacheNames.APPLICATION_YEARS, CacheNames.STATS, CacheNames.DAILY_STATS,
            CacheNames.FUNNEL, CacheNames.DASHBOARD, CacheNames.CALENDAR,
            CacheNames.DASHBOARD_DAY}, allEntries = true)
    public DeletedApplication moveToTrash(ApplicationRecord record) {
        List<ApplicationChange> changes = changeMapper.selectList(Wrappers.<ApplicationChange>lambdaQuery()
                .eq(ApplicationChange::getApplicationId, record.getId())
                .orderByAsc(ApplicationChange::getChangedAt));
        TrashPayload payload = new TrashPayload(record, changes);

        DeletedApplication trash = new DeletedApplication();
        trash.setOriginalId(record.getId());
        trash.setCompanyName(record.getCompanyName());
        trash.setCategory(record.getCategory());
        trash.setStatus(record.getStatus());
        trash.setLink(record.getLink());
        trash.setPayloadJson(JsonUtils.toJson(payload));
        trash.setDeletedAt(LocalDateTime.now());
        deletedMapper.insert(trash);

        changeMapper.delete(Wrappers.<ApplicationChange>lambdaQuery()
                .eq(ApplicationChange::getApplicationId, record.getId()));
        applicationMapper.deleteById(record.getId());
        return trash;
    }

    @Cacheable(cacheNames = CacheNames.TRASH)
    public PageResult<TrashItemVO> list(int page, int pageSize) {
        int currentPage = Math.max(1, page);
        int currentSize = Math.min(Math.max(1, pageSize), 100);
        Page<DeletedApplication> pageResult = deletedMapper.selectPage(
                new Page<>(currentPage, currentSize),
                Wrappers.<DeletedApplication>lambdaQuery()
                        .orderByDesc(DeletedApplication::getDeletedAt)
                        .orderByDesc(DeletedApplication::getId));
        List<TrashItemVO> items = new ArrayList<>();
        for (DeletedApplication row : pageResult.getRecords()) {
            TrashPayload payload = parsePayload(row);
            TrashItemVO item = new TrashItemVO();
            item.setId(row.getId());
            item.setOriginalId(row.getOriginalId());
            item.setDeletedAt(row.getDeletedAt());
            item.setCompanyName(row.getCompanyName());
            item.setCategory(row.getCategory());
            item.setStatus(row.getStatus());
            item.setLink(row.getLink());
            if (payload != null && payload.getApplication() != null) {
                ApplicationRecord application = payload.getApplication();
                item.setCompanyName(application.getCompanyName());
                item.setCategory(application.getCategory());
                item.setStatus(application.getStatus());
                item.setLink(application.getLink());
                item.setPinned(application.getPinned());
                item.setAppliedAt(application.getAppliedAt());
            }
            item.setHistory(payload == null || payload.getHistory() == null
                    ? List.of() : payload.getHistory());
            items.add(item);
        }
        return PageResult.of(items, pageResult.getTotal(), currentPage, currentSize);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.TRASH, CacheNames.APPLICATIONS,
            CacheNames.APPLICATION_YEARS, CacheNames.STATS, CacheNames.DAILY_STATS,
            CacheNames.FUNNEL, CacheNames.DASHBOARD, CacheNames.CALENDAR,
            CacheNames.DASHBOARD_DAY}, allEntries = true)
    public ApplicationRecord restore(String trashId) {
        DeletedApplication trash = deletedMapper.selectById(trashId);
        if (trash == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "回收站记录不存在");
        }
        TrashPayload payload = parsePayload(trash);
        if (payload == null || payload.getApplication() == null) {
            throw BusinessException.internal(ErrorCodes.CORRUPTED_TRASH, "回收站数据已损坏，无法恢复");
        }

        // 多租户下主键全局唯一，恢复时生成新主键，避免与其他账号冲突。
        ApplicationRecord application = payload.getApplication();
        application.setId(null);
        application.setTenantId(null);
        // 恢复视为一条新投递，清空查询派生字段。
        application.setStatusDays(null);
        application.setScreeningDays(null);
        if (application.getApplyYear() == null) {
            application.setApplyYear(application.getAppliedAt() == null
                    ? LocalDateTime.now().getYear() : application.getAppliedAt().getYear());
        }
        applicationMapper.insert(application);

        if (payload.getHistory() != null) {
            for (ApplicationChange change : payload.getHistory()) {
                change.setId(null);
                change.setTenantId(null);
                change.setApplicationId(application.getId());
                change.setCreatedAt(null);
                changeMapper.insert(change);
            }
        }

        deletedMapper.deleteById(trashId);
        historyService.attachStatusDays(List.of(application));
        return application;
    }

    @CacheEvict(cacheNames = CacheNames.TRASH, allEntries = true)
    public int delete(String trashId) {
        return deletedMapper.deleteById(trashId);
    }

    @CacheEvict(cacheNames = CacheNames.TRASH, allEntries = true)
    public int empty() {
        return deletedMapper.delete(Wrappers.emptyWrapper());
    }

    private TrashPayload parsePayload(DeletedApplication trash) {
        if (trash.getPayloadJson() == null || trash.getPayloadJson().isBlank()) {
            return null;
        }
        try {
            return JsonUtils.fromJson(trash.getPayloadJson(), TrashPayload.class);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
