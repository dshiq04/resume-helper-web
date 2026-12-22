package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/** 管理端查看通知已读 / 未读用户。 */
@Data
@Schema(description = "通知已读 / 未读用户详情：包含人数统计以及两份用户列表（用户 ID、头像、名称）")
public class NotificationReadersVO {

    private String notificationId;

    private String title;

    private long readCount;

    private long unreadCount;

    private long totalCount;

    private List<NotificationReaderVO> readUsers;

    private List<NotificationReaderVO> unreadUsers;
}
