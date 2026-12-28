package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 普通用户通知详情：点击名称后加载 Markdown 正文。 */
@Data
@Schema(description = "普通用户通知详情：包含名称、Markdown 正文、发布时间与当前用户的阅读状态")
public class UserNotificationDetailVO {

    private String id;

    private String title;

    private String content;

    private boolean read;

    private LocalDateTime readAt;

    private LocalDateTime publishedAt;

    @Schema(description = "发送方名称")
    private String senderName;
}
