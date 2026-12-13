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
 * 消费维护开始消息（延迟交换机到期后路由到开始队列）。
 *
 * <p>达到维护开始时间后执行：写入实际开始时间、强制删除 Redis 会话与授权码缓存，
 * 使普通账号的现有 token 立即失效。手动确认保证 Redis 异常时消息会重新入队。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MaintenanceStartListener {

    private final MaintenanceAdminService maintenanceAdminService;

    @RabbitListener(queues = MessagingQueues.MAINTENANCE_START,
            containerFactory = "manualAckListenerContainerFactory")
    public void handle(String payload, Channel channel,
                       @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        try {
            MaintenanceStartMessage message = JsonUtils.fromJson(payload,
                    MaintenanceStartMessage.class);
            if (message != null) {
                maintenanceAdminService.activateScheduled(message.getToken());
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception exception) {
            log.warn("处理维护开始消息失败，消息将重新入队重试: {}", exception.getMessage());
            channel.basicNack(deliveryTag, false, true);
        }
    }
}
