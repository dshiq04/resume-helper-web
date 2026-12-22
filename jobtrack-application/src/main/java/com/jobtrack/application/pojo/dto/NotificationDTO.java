package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 创建 / 修改通知请求。
 */
@Data
@Schema(description = "创建或修改通知：POST /api/admin/notifications 与 PUT /api/admin/notifications/{id} 的请求体")
public class NotificationDTO {

    @Schema(description = "通知名称，必填，最长 255 字符", example = "系统升级通知",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请输入通知名称")
    @Size(max = 255, message = "通知名称不能超过 255 个字符")
    private String title;

    @Schema(description = "Markdown 正文，必填；图片会自动加密上传到 S3 兼容存储",
            example = "## 升级说明\n\n今晚 22:00 进行系统升级。",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请输入通知内容")
    @Size(max = 200000, message = "通知内容过长")
    private String content;

    @Schema(description = "是否启用，默认 true；禁用后普通用户列表不可见", example = "true")
    private Boolean enabled;

    @Schema(description = "发送模式：IMMEDIATE 立即发送 / SCHEDULED 定时发送",
            allowableValues = {"IMMEDIATE", "SCHEDULED"}, example = "IMMEDIATE",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请选择发送模式")
    private String mode;

    @Schema(description = "定时发送时间，SCHEDULED 模式必填且必须晚于当前时间（已发布的定时通知可保持不变）",
            example = "2026-12-23T09:00:00")
    private LocalDateTime scheduledAt;

    @Schema(description = "指定发送方用户 ID，选填；留空时默认使用当前操作管理员",
            example = "1853216789901234501")
    private String senderId;

    @Schema(description = "发送范围：ALL 全部普通用户 / SPECIFIC 指定接收人；留空按 ALL 处理",
            allowableValues = {"ALL", "SPECIFIC"}, example = "ALL")
    private String recipientType;

    @Schema(description = "指定接收人用户 ID 列表，recipientType=SPECIFIC 时必填",
            example = "[\"1853216789901234501\", \"1853216789901234502\"]")
    private List<String> recipientIds;
}
