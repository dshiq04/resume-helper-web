package com.jobtrack.system.messaging;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 维护开始消息。
 *
 * <p>预约维护时向延迟交换机投递，x-delay 等于距离开始时间的毫秒数；
 * 到期后路由到开始队列，由消费者执行强制清理会话与授权码缓存的逻辑。
 * token 用于识别一次维护，避免旧消息误启动新的维护。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MaintenanceStartMessage {

    private String token;

    private LocalDateTime startAt;

    private LocalDateTime endAt;
}
