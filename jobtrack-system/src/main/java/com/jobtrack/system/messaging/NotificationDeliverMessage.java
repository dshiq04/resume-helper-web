package com.jobtrack.system.messaging;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 通知实时投递消息：通知发布后写入 RabbitMQ，由消费者通过 SSE 推送给在线接收人浏览器。
 *
 * <p>recipientType 为 ALL 时广播给所有在线连接，为 SPECIFIC 时只推送给 recipientIds 中的用户。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDeliverMessage {

    private String notificationId;

    private String title;

    /** 去除 Markdown 标记后的纯文本摘要，用于浏览器通知与网页通知展示。 */
    private String preview;

    private String senderName;

    private LocalDateTime publishedAt;

    /** ALL / SPECIFIC */
    private String recipientType;

    private List<String> recipientIds;
}
