package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;
import com.jobtrack.system.pojo.dto.MaintenanceStartDTO;
import com.jobtrack.system.pojo.vo.MaintenanceRecordPageVO;
import com.jobtrack.system.pojo.vo.MaintenanceStatusVO;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.MaintenanceAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员 · 维护模式。
 *
 * <p>只有 ADMIN / ADMIN_CONSOLE / ADMIN_MAINTENANCE 可以访问。创建维护计划后可预约开始时间，
 * 到达开始时间时通过 RabbitMQ 延迟队列 + 死信交换机自动清除全部 Redis 会话与授权码缓存；
 * 普通账号随后无法登录，管理员与 TESTER 测试员仍可重新登录并使用系统。维护状态写入
 * Redis Hash 并在结束时间自动失效，管理端可查看历史维护记录。</p>
 */
@Tag(name = "管理后台-维护模式", description = """
        维护模式开关与维护记录：查看当前维护状态、创建维护计划、立即结束维护、查看历史记录。
        维护支持预约开始时间；到达开始时间后自动禁止普通账号登录、使用授权码与校验令牌，
        并通过 RabbitMQ 延迟队列 + 死信交换机强制清除全部 Redis 会话与授权码缓存。
        管理员权限（ADMIN / ADMIN_*）与 TESTER 测试员可以重新登录并正常使用。维护状态以
        Redis Hash 保存，到期自动失效；管理端可查看每次维护的计划与实际起止时间、原因、操作人与状态。""")
@RestController
@RequestMapping("/api/admin/maintenance")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class MaintenanceController {

    private final MaintenanceAdminService maintenanceAdminService;

    @Operation(summary = "查询维护状态", operationId = "getMaintenanceStatus", description = """
            返回维护是否开启、是否已排期、开始时间、结束时间、原因、操作人与剩余秒数。
            未开启或已到结束时间时 active=false；已排期但未到开始时间时 scheduled=true。""")
    @GetMapping
    public Result<MaintenanceStatusVO> status() {
        return Result.success(maintenanceAdminService.status());
    }

    @Operation(summary = "查询维护记录", operationId = "listMaintenanceRecords", description = """
            分页返回历史维护记录：计划开始/结束时间、实际开始/结束时间、原因、操作人与状态。
            状态为 SCHEDULED / ACTIVE / ENDED / CANCELLED。""")
    @GetMapping("/records")
    public Result<MaintenanceRecordPageVO> records(
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数", example = "20")
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(maintenanceAdminService.records(page, pageSize));
    }

    @Operation(summary = "创建维护计划", operationId = "startMaintenance", description = """
            创建维护计划并写入 Redis Hash（开始时间 / 结束时间 / 原因 / 操作人），
            Key TTL 等于结束时间，到点自动失效。开始时间在当前或之前时立即生效；
            开始时间在未来时先进入已排期状态，到达开始时间后由 RabbitMQ 延迟队列 +
            死信交换机自动触发，强制删除全部 Redis 会话与授权码缓存，使现有 token 立即失效。
            管理员与测试员可以重新登录并正常使用。结束消息同样通过延迟队列 + 死信交换机触发。""")
    @PostMapping("/start")
    public Result<MaintenanceStatusVO> start(@Valid @RequestBody MaintenanceStartDTO request) {
        return Result.success(maintenanceAdminService.start(SecurityUtils.current(), request));
    }

    @Operation(summary = "修改当前维护计划", operationId = "updateMaintenance", description = """
            修改当前维护计划的开始时间、结束时间与原因，同时更新数据库记录、Redis Hash，
            并重新投递开始/结束延迟消息。维护已经开始后不能把开始时间改到未来；
            预约中的计划如果开始时间改到当前或以前，会立即生效并执行强制失效。""")
    @PutMapping
    public Result<MaintenanceStatusVO> update(@Valid @RequestBody MaintenanceStartDTO request) {
        return Result.success(maintenanceAdminService.update(SecurityUtils.current(), request));
    }

    @Operation(summary = "立即结束或取消维护", operationId = "stopMaintenance", description = """
            提前结束维护或取消尚未开始的维护计划：删除 Redis 中的维护 Hash，
            已生效的维护会重新预热授权码缓存。普通账号可以立即恢复登录。""")
    @PostMapping("/stop")
    public Result<MaintenanceStatusVO> stop() {
        return Result.success(maintenanceAdminService.stop(SecurityUtils.current()));
    }
}
