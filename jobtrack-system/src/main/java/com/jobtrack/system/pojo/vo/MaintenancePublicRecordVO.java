package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 公共维护记录：服务状态页可读，不包含维护人等管理端信息。
 */
@Data
@Schema(description = "公共维护记录：服务状态页展示近期维护历史，不包含操作人信息")
public class MaintenancePublicRecordVO {

    private String id;

    private String reason;

    private LocalDateTime startAt;

    private LocalDateTime endAt;

    private LocalDateTime actualStartAt;

    private LocalDateTime actualEndAt;

    @Schema(description = "状态：SCHEDULED / ACTIVE / ENDED / CANCELLED")
    private String status;

    @Schema(description = "结束方式：AUTO / MANUAL / CANCEL")
    private String endMode;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public static MaintenancePublicRecordVO from(MaintenanceRecordVO record) {
        MaintenancePublicRecordVO view = new MaintenancePublicRecordVO();
        view.setId(record.getId());
        view.setReason(record.getReason());
        view.setStartAt(record.getStartAt());
        view.setEndAt(record.getEndAt());
        view.setActualStartAt(record.getActualStartAt());
        view.setActualEndAt(record.getActualEndAt());
        view.setStatus(record.getStatus());
        view.setEndMode(record.getEndMode());
        view.setCreatedAt(record.getCreatedAt());
        view.setUpdatedAt(record.getUpdatedAt());
        return view;
    }
}
