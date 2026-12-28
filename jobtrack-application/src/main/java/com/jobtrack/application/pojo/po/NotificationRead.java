package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通知读取记录：普通用户打开通知并停留满 5 秒后上报，每个用户对同一通知只保留一条。
 */
@Data
@TableName("notification_read")
@Schema(description = "通知读取记录：对应 notification_read 表，记录用户阅读通知的时间，"
        + "(notification_id, user_id) 唯一保证重复上报幂等")
public class NotificationRead {

    @Schema(description = "读取记录 ID（雪花算法字符串）")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "通知 ID")
    private String notificationId;

    @Schema(description = "阅读用户 ID")
    private String userId;

    @Schema(description = "阅读时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime readAt;
}
