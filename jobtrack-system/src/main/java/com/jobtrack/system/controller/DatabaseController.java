package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.database.DatabaseManager;
import com.jobtrack.system.pojo.vo.DatabaseTestResultVO;
import com.jobtrack.system.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据库信息查询。数据库连接由 application-{profile}.yml 决定，
 * 这里只提供只读展示与连通性测试，避免运行期改写配置文件。
 */
@Tag(name = "系统信息-数据库", description = """
        设置页的「数据库连接」面板：展示当前生效的连接信息与连通性测试。
        全部接口只读，且需超级管理员（SecurityUtils.requireAdmin）。

        连接参数由 application-{profile}.yml 决定，运行期不可修改；
        更换数据库请编辑对应环境文件后重启服务，响应中的 editable 恒为 false。""")
@RestController
@RequestMapping("/api/system/database")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class DatabaseController {

    private final DatabaseManager databaseManager;
    private final AppProperties appProperties;
    private final Environment environment;

    @Operation(summary = "查询当前数据库配置", operationId = "getDatabaseSettings", description = """
            返回 settings（从 spring.datasource 解析出的 type / host / port / name / url / username /
            driver / maxPoolSize / params，密码只回传是否已配置的掩码）、supportedTypes、
            当前 profile 与配置文件名、数据目录 dataDir 以及 editable=false。
            密码不会返回给前端，避免配置文件凭据泄漏。""")
    @GetMapping
    public Result<Map<String, Object>> current() {
        SecurityUtils.requireAdmin();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("settings", databaseManager.currentSettings());
        result.put("supportedTypes", List.of("mysql", "postgresql"));
        result.put("profile", activeProfile());
        result.put("configFile", "application-" + activeProfile() + ".yml");
        result.put("dataDir", appProperties.dataPath().toString());
        result.put("editable", false);
        return Result.success(result);
    }

    @Operation(summary = "测试数据库连通性", operationId = "testDatabaseConnection", description = """
            使用当前连接池执行一次 SELECT 1：成功返回 connected=true 与「连接成功」；
            失败时 connected=false，message 为最内层异常信息，供设置页直接展示。""")
    @GetMapping("/test")
    public Result<DatabaseTestResultVO> test() {
        SecurityUtils.requireAdmin();
        return Result.success(databaseManager.testCurrent());
    }

    private String activeProfile() {
        String[] profiles = environment.getActiveProfiles();
        return profiles.length == 0 ? "default" : String.join(",", profiles);
    }
}
