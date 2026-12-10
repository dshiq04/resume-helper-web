package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;
import com.jobtrack.system.service.MonitorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 监控看板接口。仅在 monitor.enabled=true 时注册。
 *
 * <p>登录使用配置文件中的独立账号（默认 admin / 123456），成功后返回一个短期令牌，
 * 后续请求通过 X-Monitor-Token 请求头携带。它与业务 JWT 完全隔离，避免把监控面
 * 暴露给普通用户。</p>
 */
@Tag(name = "系统监控", description = """
        可选监控看板：JVM、操作系统、数据库连接池、Redis 与在线会话。
        仅当配置 monitor.enabled=true 时启用；登录账号密码来自 application-*.yml 的 monitor 节点。""")
@RestController
@RequestMapping("/api/monitor")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "monitor", name = "enabled", havingValue = "true")
public class MonitorController {

    private final MonitorService monitorService;

    @Operation(summary = "监控登录", operationId = "monitorLogin")
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody MonitorLoginDTO request) {
        String token = monitorService.login(request.getUsername(), request.getPassword());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        return Result.success(data);
    }

    @Operation(summary = "监控登出", operationId = "monitorLogout")
    @PostMapping("/logout")
    public Result<Void> logout(
            @RequestHeader(value = "X-Monitor-Token", required = false) String token) {
        monitorService.logout(token);
        return Result.success(null);
    }

    @Operation(summary = "读取监控概览", operationId = "monitorOverview")
    @GetMapping("/overview")
    public Result<Map<String, Object>> overview(
            @RequestHeader(value = "X-Monitor-Token", required = false) String token) {
        monitorService.requireToken(token);
        return Result.success(monitorService.overview());
    }

    @Data
    public static class MonitorLoginDTO {
        private String username;
        private String password;
    }
}
