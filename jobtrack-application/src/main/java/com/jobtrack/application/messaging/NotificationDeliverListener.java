package com.jobtrack.application.messaging;

import com.jobtrack.application.service.NotificationSseService;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.messaging.MessagingQueues;
import com.jobtrack.system.messaging.NotificationDeliverMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 消费通知实时投递消息，通过 SSE 推送给在线接收人浏览器。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationDeliverListener {

    private final NotificationSseService sseService;

    @RabbitListener(queues = MessagingQueues.NOTIFICATION_DELIVER)
    public void handle(String payload) {
        try {
            NotificationDeliverMessage message = JsonUtils.fromJson(payload,
                    NotificationDeliverMessage.class);
            if (message != null) {
                sseService.deliver(message);
            }
        } catch (Exception exception) {
            log.warn("消费通知实时投递消息失败: {}", exception.getMessage());
        }
    }
}
