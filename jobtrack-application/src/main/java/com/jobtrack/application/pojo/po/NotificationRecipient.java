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
 * 通知指定接收人：某个通知存在记录时，仅列表中的用户可以在通知中心看到该通知；
 * 没有任何记录表示发送给全部普通用户。
 */
@Data
@TableName("notification_recipient")
@Schema(description = "通知指定接收人：存在记录时只发送给选中用户，无记录表示发送给全部普通用户")
public class NotificationRecipient {

    @Schema(description = "记录 ID（雪花算法字符串）")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "通知 ID")
    private String notificationId;

    @Schema(description = "接收人用户 ID")
    private String userId;

    @Schema(description = "创建时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
