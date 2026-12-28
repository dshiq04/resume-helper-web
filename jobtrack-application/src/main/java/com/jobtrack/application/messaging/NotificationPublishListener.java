package com.jobtrack.application.messaging;

import com.jobtrack.application.service.NotificationService;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.messaging.MessagingQueues;
import com.jobtrack.system.messaging.NotificationPublishMessage;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 消费通知定时发布消息（延迟队列到期后由死信交换机转入）。
 *
 * <p>手动确认：只有数据库更新成功后才 ack，异常时 nack 重新入队。
 * 消息中的 token 用于识别一次定时任务，修改时间或删除后旧消息会被忽略。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationPublishListener {

    private final NotificationService notificationService;

    @RabbitListener(queues = MessagingQueues.NOTIFICATION_PUBLISH,
            containerFactory = "manualAckListenerContainerFactory")
    public void handle(String payload, Channel channel,
                       @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        try {
            NotificationPublishMessage message = JsonUtils.fromJson(payload,
                    NotificationPublishMessage.class);
            if (message != null) {
                notificationService.activateScheduled(message.getNotificationId(), message.getToken());
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception exception) {
            log.warn("处理通知定时发布消息失败，消息将重新入队重试: {}", exception.getMessage());
            channel.basicNack(deliveryTag, false, true);
        }
    }
}
