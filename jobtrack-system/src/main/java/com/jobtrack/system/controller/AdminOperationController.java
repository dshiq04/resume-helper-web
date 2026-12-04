package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.pojo.vo.UserOperationPageVO;
import com.jobtrack.system.service.UserOperationLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 管理员 · 用户操作记录。支持按用户、类型与时间范围筛选。
 */
@Tag(name = "管理后台-操作记录", description = """
        全局审计日志查询。写操作（POST / PUT / PATCH / DELETE）由 AOP 切面捕获后投递到 RabbitMQ，
        消费者异步落库；Broker 不可用时降级为同步写库，因此记录可能存在短暂延迟。
        GET 类查询不记录，避免日志表被读请求刷满。需要 ADMIN / ADMIN_CONSOLE / ADMIN_OPERATIONS 角色。""")
@RestController
@RequestMapping("/api/admin/operations")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class AdminOperationController {

    private final UserOperationLogService operationLogService;

    @Operation(summary = "分页查询用户操作记录", operationId = "listUserOperations", description = """
            按用户、操作类型、时间范围与关键字（动作、描述、路径、IP 等）组合筛选，按操作时间倒序分页；
            pageSize 服务端收敛到 1-100。type 传 ALL 或留空表示不限类型。

            from / to 兼容 yyyy-MM-dd 与 ISO 日期时间两种写法：只传日期时，
            from 取当天 00:00:00，to 自动补到 23:59:59.999999999；无法解析的值按不限处理。""")
    @GetMapping
    public Result<UserOperationPageVO> list(
            @Parameter(description = "限定某个用户 ID，留空查全局")
            @RequestParam(required = false) String userId,
            @Parameter(description = "操作类型：LOGIN 登录 / REGISTER 注册 / LOGOUT 退出 / "
                    + "AGREEMENT 协议 / SECURITY 安全 / ACCOUNT 账号设置 / PROFILE 资料 / "
                    + "TOKEN 授权码 / ADMIN 管理员操作 / APPLICATION 投递 / RESUME 简历 / OTHER 其他",
                    example = "LOGIN")
            @RequestParam(required = false) String type,
            @Parameter(description = "起始时间：yyyy-MM-dd 或 yyyy-MM-ddTHH:mm:ss，只传日期取当天零点",
                    example = "2026-12-01")
            @RequestParam(required = false) String from,
            @Parameter(description = "结束时间：写法同上，只传日期自动补到当天 23:59:59",
                    example = "2026-12-04")
            @RequestParam(required = false) String to,
            @Parameter(description = "关键字：匹配动作、描述、请求路径或来源 IP")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，服务端最大按 100 处理", example = "20")
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(operationLogService.page(userId, type, parse(from, false), parse(to, true),
                keyword, page, pageSize));
    }

    /** 兼容日期与日期时间两种参数，日期结束值自动补到 23:59:59。 */
    private LocalDateTime parse(String value, boolean endOfDay) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            if (text.length() == 10) {
                LocalDate date = LocalDate.parse(text);
                return endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay();
            }
            return LocalDateTime.parse(text);
        } catch (Exception exception) {
            return null;
        }
    }
}
