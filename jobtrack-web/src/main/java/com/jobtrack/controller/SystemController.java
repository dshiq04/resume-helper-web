package com.jobtrack.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.security.SessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查与运行时信息。
 */
@Tag(name = "运行状态", description = """
        部署与运维用的最小接口集：存活探针与运行时信息。
        /api/health 为 permitAll，可直接挂到容器或负载均衡的健康检查上。""")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SystemController {

    private final AppProperties appProperties;
    private final SessionService sessionService;
    private final DataSource dataSource;
    private final Environment environment;

    @Operation(summary = "健康检查", operationId = "health", description = """
            存活探针：返回 status=ok 与服务器当前时间，无需登录。
            只表示进程在运行，不代表数据库与 Redis 一定可用（后者见数据库连通性测试）。""")
    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "ok");
        result.put("time", LocalDateTime.now());
        return Result.success(result);
    }

    @Operation(summary = "查询运行时信息", operationId = "getSystemInfo", description = """
            返回 Java 版本、激活的 profile、数据目录、在线会话存储模式（onlineMode），
            以及从连接元数据读取的数据库产品名与 JDBC 地址。需要超级管理员，
            连接信息获取失败时对应字段回落为 unknown / 空串而不报错。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/system/info")
    public Result<Map<String, Object>> info() {
        SecurityUtils.requireAdmin();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("javaVersion", System.getProperty("java.version"));
        result.put("profile", activeProfile());
        result.put("dataDir", appProperties.dataPath().toString());
        result.put("onlineMode", sessionService.mode());
        try (Connection connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            result.put("driver", connection.getMetaData().getDatabaseProductName());
            result.put("database", url);
            result.put("location", url);
        } catch (Exception exception) {
            result.put("driver", "unknown");
            result.put("database", "");
            result.put("location", "");
        }
        return Result.success(result);
    }

    private String activeProfile() {
        String[] profiles = environment.getActiveProfiles();
        return profiles.length == 0 ? "default" : String.join(",", profiles);
    }
}
