package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知：管理员发布，普通用户在通知列表中查看。
 *
 * <p>mode 为 IMMEDIATE（创建后立即发布）或 SCHEDULED（定时发送，通过 RabbitMQ
 * 死信交换机 + 延迟队列在 scheduledAt 到期后把 status 改为 PUBLISHED）。
 * 通知为全局数据，不按租户隔离。</p>
 */
@Data
@TableName("notification")
@Schema(description = "站内通知：管理员发布，支持立即发送与定时发送（RabbitMQ 死信交换机 + 延迟队列），"
        + "普通用户查看后写入 notification_read 读取记录")
public class Notification {

    @Schema(description = "通知 ID（雪花算法字符串）")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "通知名称，最长 255 字符")
    private String title;

    @Schema(description = "Markdown 正文；图片自动加密上传到 S3 兼容存储后以 /api/notifications/images/{id} 引用")
    private String content;

    @Schema(description = "是否启用：禁用后普通用户列表不可见")
    private Boolean enabled;

    /** IMMEDIATE / SCHEDULED */
    @Schema(description = "发送模式：IMMEDIATE 立即发送 / SCHEDULED 定时发送",
            allowableValues = {"IMMEDIATE", "SCHEDULED"})
    private String mode;

    /** SCHEDULED / PUBLISHED */
    @Schema(description = "发布状态：SCHEDULED 待定时发布 / PUBLISHED 已发布",
            allowableValues = {"SCHEDULED", "PUBLISHED"})
    private String status;

    @Schema(description = "定时发送时间；立即发送时为空")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime scheduledAt;

    @Schema(description = "实际发布时间；定时通知在到期前为空")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime publishedAt;

    @Schema(description = "定时消息校验 token：修改或重新排期后旧延迟消息会被忽略",
            accessMode = Schema.AccessMode.READ_ONLY)
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String token;

    @Schema(description = "实际发布操作人用户 ID")
    private String createdBy;

    @Schema(description = "实际发布操作人名称")
    private String createdByName;

    @Schema(description = "发送方用户 ID：管理员发布时选择的指定发送方，默认当前管理员",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String senderId;

    @Schema(description = "发送方名称快照，选中的发送方改名或删除后仍可展示",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String senderName;

    @Schema(description = "创建时间", accessMode = Schema.AccessMode.READ_ONLY)
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后更新时间", accessMode = Schema.AccessMode.READ_ONLY)
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
