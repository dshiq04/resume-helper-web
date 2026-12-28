package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 通知已读 / 未读用户项。 */
@Data
@Schema(description = "通知阅读用户项：包含用户 ID、头像、名称，已读用户额外返回阅读时间")
public class NotificationReaderVO {

    private String userId;

    private String username;

    private String displayName;

    private String avatarUrl;

    private LocalDateTime readAt;
}
