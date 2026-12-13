package com.jobtrack.system.messaging;

import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.service.MaintenanceAdminService;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 消费维护结束消息（延迟交换机到期后路由到结束队列）。
 *
 * <p>手动确认：只有维护状态清理成功后才 ack，Redis 异常时 nack 重新入队，
 * 确保维护结束后授权码缓存能够恢复。消息中的 token 用于识别一次维护，
 * 旧消息不会误结束新的维护。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MaintenanceEndListener {

    private final MaintenanceAdminService maintenanceAdminService;

    @RabbitListener(queues = MessagingQueues.MAINTENANCE_END,
            containerFactory = "manualAckListenerContainerFactory")
    public void handle(String payload, Channel channel,
                       @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        try {
            MaintenanceEndMessage message = JsonUtils.fromJson(payload,
                    MaintenanceEndMessage.class);
            if (message != null) {
                maintenanceAdminService.finishScheduled(message.getToken());
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception exception) {
            log.warn("处理维护结束消息失败，消息将重新入队重试: {}", exception.getMessage());
            channel.basicNack(deliveryTag, false, true);
        }
    }
}
