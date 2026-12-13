package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 系统维护状态。
 *
 * <p>维护状态保存在 Redis Hash 中，Hash 的存在表示存在维护计划；是否处于维护中
 * 由开始/结束时间计算，Hash 的 TTL 等于结束时间，因此维护会在结束时间自动失效。
 * 管理端页面据此展示维护原因、起止时间与剩余时长。</p>
 */
@Data
@Schema(description = "系统维护状态：active=true 时普通账号无法登录，授权码与令牌校验会被拒绝；"
        + "管理员权限与 TESTER 测试员权限不受限制")
public class MaintenanceStatusVO {

    @Schema(description = "当前是否处于维护中", example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private boolean active;

    @Schema(description = "是否已排期但尚未到开始时间", example = "false")
    private boolean scheduled;

    @Schema(description = "维护开始时间（服务器时区）", example = "2026-12-13T20:00:00")
    private LocalDateTime startAt;

    @Schema(description = "维护结束时间（服务器时区）；到达该时间后 Redis Hash 自动过期", example = "2026-12-13T21:00:00")
    private LocalDateTime endAt;

    @Schema(description = "维护原因", example = "数据库升级")
    private String reason;

    @Schema(description = "开启维护的操作人用户 ID")
    private String operatorId;

    @Schema(description = "开启维护的操作人名称")
    private String operatorName;

    @Schema(description = "距离维护结束的剩余秒数，已结束或未开启时为 0", example = "1800")
    private long remainingSeconds;

    @Schema(description = "距离维护开始的剩余秒数，已开始或未排期时为 0", example = "300")
    private long secondsUntilStart;

    public static MaintenanceStatusVO inactive() {
        MaintenanceStatusVO view = new MaintenanceStatusVO();
        view.setActive(false);
        view.setScheduled(false);
        view.setRemainingSeconds(0L);
        view.setSecondsUntilStart(0L);
        return view;
    }
}
