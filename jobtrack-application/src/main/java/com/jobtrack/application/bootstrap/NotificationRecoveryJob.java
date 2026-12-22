package com.jobtrack.application.bootstrap;

import com.jobtrack.application.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * 启动时恢复定时通知：已到期的直接发布，未到期的重新投递到 RabbitMQ 延迟队列。
 * 执行顺序在 RabbitMQ 队列声明（order=20）之后。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationRecoveryJob implements ApplicationRunner, Ordered {

    private final NotificationService notificationService;

    @Override
    public int getOrder() {
        return 35;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            notificationService.recoverScheduled();
        } catch (Exception exception) {
            log.warn("启动恢复定时通知失败: {}", exception.getMessage());
        }
    }
}
