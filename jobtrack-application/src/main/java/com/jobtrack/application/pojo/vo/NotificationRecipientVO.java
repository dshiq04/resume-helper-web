package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 管理员发布通知时可选择的接收人。 */
@Data
@Schema(description = "通知接收人候选项：普通用户 ID、用户名、显示名称与头像")
public class NotificationRecipientVO {

    private String id;

    private String username;

    private String displayName;

    private String avatarUrl;
}
