package com.jobtrack.system.bootstrap;

import com.jobtrack.system.service.MaintenanceAdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * 维护状态启动恢复。
 *
 * <p>启动时在 RabbitMQ 队列声明之后执行，按数据库中的未结束维护记录恢复 Redis 状态
 * 并重新投递延迟消息。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MaintenanceRecoveryJob implements ApplicationRunner, Ordered {

    private final MaintenanceAdminService maintenanceAdminService;

    @Override
    public int getOrder() {
        return 30;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            maintenanceAdminService.recover();
        } catch (Exception exception) {
            log.warn("启动恢复维护状态失败: {}", exception.getMessage());
        }
    }
}
