package com.jobtrack.system.messaging;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 维护结束消息。
 *
 * <p>开启维护时向延迟交换机投递该消息，x-delay 等于维护剩余时间；到期后
 * 路由到结束队列，由消费者清理 Redis 中的维护 Hash 并恢复授权码缓存。
 * token 用于识别一次维护，避免旧消息误结束新的维护。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MaintenanceEndMessage {

    private String token;

    private LocalDateTime endAt;
}
