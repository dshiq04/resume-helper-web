package com.jobtrack.application.service.impl;

import com.jobtrack.application.service.ApplicationHistoryService;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.pojo.vo.ApplicationChangeVO;
import com.jobtrack.application.pojo.vo.HistoryVO;
import com.jobtrack.application.pojo.po.ApplicationChange;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.mapper.ApplicationChangeMapper;
import com.jobtrack.common.constant.DomainConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 状态时间线的读写与校正。应用程序表是最终事实来源：
 * 历史与当前状态不一致时，以 applications.status 为准。
 */
@Service
@RequiredArgsConstructor
public class ApplicationHistoryServiceImpl implements ApplicationHistoryService {

    private final ApplicationChangeMapper changeMapper;

    /** 来源常量：事项同步写入 / 用户手动操作。数据库存量记录为空时按 manual 保护。 */
    public static final String SOURCE_EVENT = "event";
    public static final String SOURCE_MANUAL = "manual";

    @Transactional
    public void recordStatusChange(String applicationId, String status, LocalDateTime changedAt) {
        recordStatusChange(applicationId, status, changedAt, SOURCE_MANUAL);
    }

    /** 笔试与面试支持多轮，同一状态允许保留多条时间线记录；其他状态只保留一条。 */
    public static boolean isRepeatableStatus(String status) {
        return DomainConstants.STATUS_WRITTEN.equals(status)
                || DomainConstants.STATUS_INTERVIEW.equals(status);
    }

    @Transactional
    public void recordStatusChange(String applicationId, String status, LocalDateTime changedAt,
                                   String source) {
        if (applicationId == null || status == null || status.isBlank()) {
            return;
        }
        if (!isRepeatableStatus(status)) {
            Long existing = changeMapper.selectCount(Wrappers.<ApplicationChange>lambdaQuery()
                    .eq(ApplicationChange::getApplicationId, applicationId)
                    .eq(ApplicationChange::getStatus, status));
            if (existing != null && existing > 0) {
                return;
            }
        }
        ApplicationChange change = new ApplicationChange();
        change.setApplicationId(applicationId);
        change.setStatus(status);
        change.setSource(source == null || source.isBlank() ? SOURCE_MANUAL : source);
        change.setChangedAt(changedAt == null ? LocalDateTime.now() : changedAt);
        try {
            changeMapper.insert(change);
        } catch (DuplicateKeyException ignored) {
            // 并发下的唯一索引冲突等同于“已经记录过”。
        }
    }

    @Transactional
    public void updateStatusChange(String applicationId, String previousStatus, String status,
                                   LocalDateTime changedAt) {
        updateStatusChange(applicationId, previousStatus, status, changedAt, SOURCE_MANUAL);
    }

    @Transactional
    public void updateStatusChange(String applicationId, String previousStatus, String status,
                                   LocalDateTime changedAt, String source) {
        if (applicationId == null || status == null || status.isBlank()) {
            return;
        }
        LocalDateTime when = changedAt == null ? LocalDateTime.now() : changedAt;
        List<ApplicationChange> existingList = changeMapper.selectList(
                Wrappers.<ApplicationChange>lambdaQuery()
                        .eq(ApplicationChange::getApplicationId, applicationId)
                        .eq(ApplicationChange::getStatus, status)
                        .orderByDesc(ApplicationChange::getChangedAt)
                        .orderByDesc(ApplicationChange::getId));
        ApplicationChange existing = existingList.isEmpty() ? null : existingList.get(0);
        if (existing == null) {
            recordStatusChange(applicationId, status, when, source);
            return;
        }
        if (timelineStatusRank(status) > timelineStatusRank(previousStatus)
                && when.isAfter(existing.getChangedAt())) {
            existing.setChangedAt(when);
            changeMapper.updateById(existing);
        }
    }

    public List<ApplicationChange> loadChanges(String applicationId) {
        return changeMapper.selectList(Wrappers.<ApplicationChange>lambdaQuery()
                .eq(ApplicationChange::getApplicationId, applicationId)
                .orderByAsc(ApplicationChange::getChangedAt)
                .orderByAsc(ApplicationChange::getId));
    }

    public Map<String, List<ApplicationChange>> loadChanges(List<String> applicationIds) {
        Map<String, List<ApplicationChange>> grouped = new HashMap<>();
        if (applicationIds == null || applicationIds.isEmpty()) {
            return grouped;
        }
        List<ApplicationChange> changes = changeMapper.selectList(Wrappers.<ApplicationChange>lambdaQuery()
                .in(ApplicationChange::getApplicationId, applicationIds)
                .orderByAsc(ApplicationChange::getChangedAt)
                .orderByAsc(ApplicationChange::getId));
        for (ApplicationChange change : changes) {
            grouped.computeIfAbsent(change.getApplicationId(), key -> new ArrayList<>()).add(change);
        }
        return grouped;
    }

    public HistoryVO history(ApplicationRecord record) {
        return history(record, loadChanges(record.getId()));
    }

    @Override
    public HistoryVO history(ApplicationRecord record, List<ApplicationChange> changes) {
        List<ApplicationChange> reconciled = reconcile(record, changes);
        sortForTimeline(reconciled);

        Set<String> present = new HashSet<>();
        for (ApplicationChange change : reconciled) {
            present.add(change.getStatus());
        }

        List<String> chain = DomainConstants.stageChainForStatus(record.getStatus());
        int currentRank = timelineStatusRank(record.getStatus());
        boolean hasEarlierStage = false;
        for (String status : chain) {
            if (status.equals(record.getStatus()) || timelineStatusRank(status) >= currentRank) {
                continue;
            }
            if (present.contains(status)) {
                hasEarlierStage = true;
                break;
            }
        }

        List<String> missing = new ArrayList<>();
        if (!hasEarlierStage) {
            for (String status : chain) {
                if (!present.contains(status)) {
                    missing.add(status);
                }
            }
        }

        List<ApplicationChangeVO> views = new ArrayList<>();
        LocalDateTime previous = null;
        LocalDateTime now = LocalDateTime.now();
        for (int index = 0; index < reconciled.size(); index++) {
            ApplicationChange change = reconciled.get(index);
            ApplicationChangeVO view = ApplicationChangeVO.of(change);
            if (previous != null) {
                view.setDaysSincePrevious(daysBetween(previous, change.getChangedAt()));
            }
            LocalDateTime next = index + 1 < reconciled.size()
                    ? reconciled.get(index + 1).getChangedAt() : now;
            view.setDaysInStatus(daysBetween(change.getChangedAt(), next));
            views.add(view);
            previous = change.getChangedAt();
        }
        assignRounds(reconciled, views);

        int screeningDays = 0;
        if (DomainConstants.STATUS_SCREENING.equals(record.getStatus())) {
            LocalDateTime since = record.getAppliedAt();
            for (ApplicationChange change : reconciled) {
                if (DomainConstants.STATUS_SCREENING.equals(change.getStatus())) {
                    since = change.getChangedAt();
                }
            }
            screeningDays = daysBetween(since, now);
        }

        return new HistoryVO(views, missing, screeningDays, record.getAppliedAt());
    }

    /**
     * 为列表补齐“当前状态停留天数”，一次查询批量完成。
     */
    public void attachStatusDays(List<ApplicationRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<String> ids = records.stream().map(ApplicationRecord::getId).toList();
        Map<String, List<ApplicationChange>> grouped = loadChanges(ids);
        LocalDateTime now = LocalDateTime.now();
        for (ApplicationRecord record : records) {
            List<ApplicationChange> changes = grouped.getOrDefault(record.getId(), List.of());
            LocalDateTime since = record.getAppliedAt();
            // 状态可能回退后再次进入（如面试→初筛），应取最后一次进入当前状态的时间。
            for (ApplicationChange change : changes) {
                if (change.getStatus().equals(record.getStatus())) {
                    since = change.getChangedAt();
                }
            }
            int days = daysBetween(since, now);
            record.setStatusDays(days);
            if (DomainConstants.STATUS_SCREENING.equals(record.getStatus())) {
                record.setScreeningDays(days);
            }
        }
    }

    public List<ApplicationChange> reconcile(ApplicationRecord record, List<ApplicationChange> changes) {
        // 不修改传入列表，避免影响调用方的快照。
        List<ApplicationChange> sorted = new ArrayList<>(changes);
        sortChanges(sorted);

        int currentRank = timelineStatusRank(record.getStatus());
        List<ApplicationChange> filtered = new ArrayList<>();
        for (ApplicationChange change : sorted) {
            if (isTerminal(change.getStatus()) && isTerminal(record.getStatus())
                    && !change.getStatus().equals(record.getStatus())) {
                continue;
            }
            if (timelineStatusRank(change.getStatus()) <= currentRank) {
                filtered.add(change);
            }
        }

        boolean foundCurrent = filtered.stream()
                .anyMatch(change -> change.getStatus().equals(record.getStatus()));
        if (!foundCurrent) {
            LocalDateTime changedAt = record.getUpdatedAt();
            if (changedAt == null) {
                changedAt = record.getAppliedAt();
            }
            if (changedAt == null || (!filtered.isEmpty()
                    && changedAt.isBefore(filtered.get(filtered.size() - 1).getChangedAt()))) {
                changedAt = LocalDateTime.now();
            }
            ApplicationChange change = new ApplicationChange();
            change.setApplicationId(record.getId());
            change.setStatus(record.getStatus());
            change.setChangedAt(changedAt);
            filtered.add(change);
        }
        sortForTimeline(filtered);
        return filtered;
    }

    public static int timelineStatusRank(String status) {
        String value = DomainConstants.STATUS_REJECTED.equals(status)
                ? DomainConstants.STATUS_OFFER : status;
        int index = DomainConstants.TIMELINE_ORDER.indexOf(value);
        return index < 0 ? DomainConstants.TIMELINE_ORDER.size() : index;
    }

    public static boolean isTerminal(String status) {
        return DomainConstants.STATUS_OFFER.equals(status)
                || DomainConstants.STATUS_REJECTED.equals(status);
    }

    /**
     * 为笔试 / 面试节点标记轮次：同一状态出现多条记录时按时间线顺序编号 1、2…；
     * 只有单轮时不标记，前端保持原有的「笔试」「面试」文案。
     */
    public static void assignRounds(List<ApplicationChange> changes, List<ApplicationChangeVO> views) {
        if (changes == null || views == null || changes.size() != views.size()) {
            return;
        }
        Map<String, Integer> totals = new HashMap<>();
        for (ApplicationChange change : changes) {
            if (isRepeatableStatus(change.getStatus())) {
                totals.merge(change.getStatus(), 1, Integer::sum);
            }
        }
        Map<String, Integer> seen = new HashMap<>();
        for (int index = 0; index < changes.size(); index++) {
            String status = changes.get(index).getStatus();
            if (!isRepeatableStatus(status)) {
                continue;
            }
            int round = seen.merge(status, 1, Integer::sum);
            if (totals.getOrDefault(status, 0) > 1) {
                views.get(index).setRound(round);
            }
        }
    }

    public static void sortForTimeline(List<ApplicationChange> changes) {
        changes.sort(Comparator
                .comparingInt((ApplicationChange change) -> timelineStatusRank(change.getStatus()))
                .thenComparing(ApplicationChange::getChangedAt,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ApplicationChange::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())));
    }

    private void sortChanges(List<ApplicationChange> changes) {
        changes.sort(Comparator
                .comparing(ApplicationChange::getChangedAt,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ApplicationChange::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())));
    }

    public static int daysBetween(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            return 0;
        }
        long days = Duration.between(start, end).toDays();
        return days < 0 ? 0 : (int) days;
    }
}
