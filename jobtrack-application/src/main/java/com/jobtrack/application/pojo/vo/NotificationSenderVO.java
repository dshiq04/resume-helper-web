package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 管理员发布通知时可选择的发送方。 */
@Data
@Schema(description = "通知发送方候选项：用户 ID、用户名、显示名称与头像")
public class NotificationSenderVO {

    private String id;

    private String username;

    private String displayName;

    private String avatarUrl;
}
