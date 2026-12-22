package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 管理端通知列表 / 详情视图。 */
@Data
@Schema(description = "管理端通知项：包含名称、启用状态、发送模式、定时 / 发布时间、已读 / 未读人数与正文")
public class AdminNotificationVO {

    private String id;

    private String title;

    private String content;

    private Boolean enabled;

    /** IMMEDIATE / SCHEDULED */
    private String mode;

    /** SCHEDULED / PUBLISHED */
    private String status;

    private LocalDateTime scheduledAt;

    private LocalDateTime publishedAt;

    private String createdBy;

    private String createdByName;

    @Schema(description = "发送方用户 ID")
    private String senderId;

    @Schema(description = "发送方名称")
    private String senderName;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @Schema(description = "已读人数（按当前有效普通用户统计）")
    private long readCount;

    @Schema(description = "未读人数（当前有效普通用户中尚未产生读取记录的人数）")
    private long unreadCount;

    @Schema(description = "接收通知的普通用户总数")
    private long totalCount;

    @Schema(description = "发送范围：ALL 全部普通用户 / SPECIFIC 指定接收人")
    private String recipientType;

    @Schema(description = "指定接收人用户 ID 列表（recipientType=SPECIFIC 时有值）")
    private List<String> recipientIds;
}
