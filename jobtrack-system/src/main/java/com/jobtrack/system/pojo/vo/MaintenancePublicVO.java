package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 登录页可读的维护公告：不包含操作人等管理端信息。
 */
@Data
@Schema(description = "公共维护公告：登录页据此展示维护弹窗，包含维护时间与原因")
public class MaintenancePublicVO {

    private boolean active;

    private boolean scheduled;

    private LocalDateTime startAt;

    private LocalDateTime endAt;

    private String reason;

    private long remainingSeconds;

    private long secondsUntilStart;

    public static MaintenancePublicVO from(MaintenanceStatusVO status) {
        MaintenancePublicVO view = new MaintenancePublicVO();
        view.setActive(status.isActive());
        view.setScheduled(status.isScheduled());
        view.setStartAt(status.getStartAt());
        view.setEndAt(status.getEndAt());
        view.setReason(status.getReason());
        view.setRemainingSeconds(status.getRemainingSeconds());
        view.setSecondsUntilStart(status.getSecondsUntilStart());
        return view;
    }
}
