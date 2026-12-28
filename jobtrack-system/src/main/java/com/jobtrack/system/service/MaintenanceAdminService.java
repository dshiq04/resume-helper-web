package com.jobtrack.system.service;

import com.jobtrack.system.pojo.dto.MaintenanceStartDTO;
import com.jobtrack.system.pojo.vo.MaintenanceRecordPageVO;
import com.jobtrack.system.pojo.vo.MaintenanceStatusVO;
import com.jobtrack.system.security.AuthPrincipal;

/**
 * 维护模式管理：开启/取消维护、维护记录，并负责清理会话与授权码缓存。
 */
public interface MaintenanceAdminService {

    MaintenanceStatusVO status();

    MaintenanceStatusVO start(AuthPrincipal operator, MaintenanceStartDTO request);

    MaintenanceStatusVO update(AuthPrincipal operator, MaintenanceStartDTO request);

    MaintenanceStatusVO stop(AuthPrincipal operator);

    MaintenanceRecordPageVO records(int page, int pageSize);

    /** RabbitMQ 延迟队列 + 死信交换机到达维护开始时间后调用。 */
    void activateScheduled(String token);

    /** RabbitMQ 延迟队列 + 死信交换机到达维护结束时间后调用。 */
    void finishScheduled(String token);

    /** 应用启动后按数据库维护记录恢复内存 / Redis 状态，并重新投递延迟消息。 */
    void recover();
}
