package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 维护记录展示对象。
 */
@Data
@Schema(description = "维护记录：管理端维护历史表中的一行")
public class MaintenanceRecordVO {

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

    private String operatorId;

    private String operatorName;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
