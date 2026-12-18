package com.jobtrack.application.service;

/**
 * 待处理事项同步投递状态的结果：是否实际修改了投递状态，
 * 以及对应状态记录（application_changes）的编号（仅当该记录由事项拥有时返回）。
 */
public record ApplicationEventSyncResult(boolean synced, String changeId) {

    public static ApplicationEventSyncResult none() {
        return new ApplicationEventSyncResult(false, null);
    }
}
