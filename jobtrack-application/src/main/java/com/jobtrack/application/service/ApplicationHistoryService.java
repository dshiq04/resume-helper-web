package com.jobtrack.application.service;

import com.jobtrack.application.pojo.po.ApplicationChange;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.vo.HistoryVO;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 状态时间线的读写与校正。
 */
public interface ApplicationHistoryService {

    /** 记录一条状态变更，来源为用户手动操作（manual）。 */
    void recordStatusChange(String applicationId, String status, LocalDateTime changedAt);

    /**
     * 记录一条状态变更并标记来源：
     * event 表示由待处理事项同步写入（事项删除时可随之清理），
     * manual 表示用户手动操作产生（永不自动删除）。
     */
    void recordStatusChange(String applicationId, String status, LocalDateTime changedAt, String source);

    void updateStatusChange(String applicationId, String previousStatus, String status,
                            LocalDateTime changedAt);

    /** 同 {@link #updateStatusChange}，但允许为新建的状态记录指定来源。 */
    void updateStatusChange(String applicationId, String previousStatus, String status,
                            LocalDateTime changedAt, String source);

    List<ApplicationChange> loadChanges(String applicationId);

    Map<String, List<ApplicationChange>> loadChanges(List<String> applicationIds);

    HistoryVO history(ApplicationRecord record);

    /** 使用已加载的时间线记录计算视图，避免缓存命中时重复查库。 */
    HistoryVO history(ApplicationRecord record, List<ApplicationChange> changes);

    void attachStatusDays(List<ApplicationRecord> records);

    List<ApplicationChange> reconcile(ApplicationRecord record, List<ApplicationChange> changes);
}
