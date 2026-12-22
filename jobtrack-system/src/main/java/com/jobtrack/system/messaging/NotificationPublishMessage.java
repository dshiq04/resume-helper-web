package com.jobtrack.system.messaging;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 通知定时发布消息。
 *
 * <p>通知创建 / 修改为定时发送时投递到延迟队列，消息 TTL 等于距离定时发送时间的毫秒数；
 * 到期后经死信交换机进入消费队列，由消费者把通知状态改为已发布。
 * token 用于识别一次定时任务，修改时间或删除后旧消息会被消费者忽略。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPublishMessage {

    private String notificationId;

    private String token;

    private LocalDateTime scheduledAt;
}
