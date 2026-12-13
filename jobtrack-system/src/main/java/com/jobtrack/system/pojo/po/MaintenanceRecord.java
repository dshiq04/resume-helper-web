package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 系统维护记录：每次维护计划 / 执行保留一行，用于管理端查看维护历史。
 *
 * <p>状态流转：SCHEDULED（已排期）→ ACTIVE（维护中）→ ENDED（已结束）；
 * 排期后未开始就被取消时为 CANCELLED。</p>
 */
@Data
@TableName("maintenance_record")
@Schema(description = "系统维护记录：对应 maintenance_record 表，记录维护计划、实际开始/结束时间、"
        + "原因、操作人与状态")
public class MaintenanceRecord {

    @Schema(description = "维护记录 ID（雪花算法字符串）")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "本次维护的唯一标识，用于 RabbitMQ 延迟消息校验")
    private String token;

    @Schema(description = "维护原因")
    private String reason;

    @Schema(description = "计划开始时间")
    private LocalDateTime startAt;

    @Schema(description = "计划结束时间")
    private LocalDateTime endAt;

    @Schema(description = "实际开始时间；排期未到时为空")
    private LocalDateTime actualStartAt;

    @Schema(description = "实际结束时间；未结束时为空")
    private LocalDateTime actualEndAt;

    /** SCHEDULED / ACTIVE / ENDED / CANCELLED */
    @Schema(description = "状态：SCHEDULED 已排期 / ACTIVE 维护中 / ENDED 已结束 / CANCELLED 已取消",
            allowableValues = {"SCHEDULED", "ACTIVE", "ENDED", "CANCELLED"}, example = "ACTIVE")
    private String status;

    /** AUTO / MANUAL */
    @Schema(description = "结束方式：AUTO 到期自动结束 / MANUAL 管理员手动结束 / CANCEL 取消排期",
            allowableValues = {"AUTO", "MANUAL", "CANCEL"}, example = "AUTO")
    private String endMode;

    @Schema(description = "开启维护的操作人用户 ID")
    private String operatorId;

    @Schema(description = "开启维护的操作人名称")
    private String operatorName;

    @Schema(description = "记录创建时间", accessMode = Schema.AccessMode.READ_ONLY)
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后更新时间", accessMode = Schema.AccessMode.READ_ONLY)
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
