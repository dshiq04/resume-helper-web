package com.jobtrack.system.service;

import com.jobtrack.system.pojo.vo.MaintenanceStatusVO;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 系统维护状态（Redis Hash）。
 *
 * <p>该服务只负责状态读写与判定，不直接操作会话或授权码缓存，
 * 避免与 {@link AccessTokenService} 形成循环依赖；维护的副作用
 * （清理会话、授权码缓存与延迟结束消息）由 MaintenanceAdminService 编排。</p>
 */
public interface MaintenanceService {

    /** 当前维护状态；未开启或已到结束时间时 active=false。 */
    MaintenanceStatusVO status();

    /** 当前维护的唯一标识；未开启或已结束时为 null。 */
    String currentToken();

    /** 当前是否处于维护中。 */
    boolean isActive();

    /** 维护期间的提示文案，包含原因与预计恢复时间。 */
    String message();

    /**
     * 写入维护状态：可预约未来开始，endAt 到点后 Redis Key 自动过期。
     *
     * @param token 本次维护的唯一标识，用于延迟消息校验
     */
    MaintenanceStatusVO start(String reason, LocalDateTime startAt, LocalDateTime endAt,
                              String operatorId, String operatorName, String token);

    /**
     * 按数据库维护记录恢复 Redis / 本机状态（应用重启、Redis 状态丢失时使用）。
     * 与 {@link #start} 不同，不会把已经过去的 startAt 重置为当前时间，
     * 而是保留原计划时间与实际开始时间。
     */
    MaintenanceStatusVO restore(String reason, LocalDateTime startAt, LocalDateTime endAt,
                                LocalDateTime actualStartAt, String operatorId,
                                String operatorName, String token);

    /** 修改当前维护计划的开始/结束时间与原因，保留 token 与操作人。 */
    MaintenanceStatusVO update(String reason, LocalDateTime startAt, LocalDateTime endAt);

    /** 立即结束维护并删除 Redis Hash。 */
    MaintenanceStatusVO stop();

    /**
     * 维护开始时间到达时调用：校验 token 与开始时间，写入实际开始时间。
     *
     * @return true 表示本次调用可以执行强制失效动作
     */
    boolean activateIfCurrent(String token);

    /**
     * 维护结束时间到达时调用：仅当 token 与当前维护一致（或维护已过期）时清理状态。
     *
     * @return true 表示可以执行维护结束后的恢复动作
     */
    boolean finishIfCurrent(String token);

    /** 管理员权限（ADMIN / ADMIN_*）与 TESTER 不受维护限制。 */
    boolean isExempt(List<String> permissions);

    /** 维护中时抛出 503 业务异常，供登录等入口调用。 */
    void requireAvailable();
}
