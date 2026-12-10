package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.database.DatabaseBackupService;
import com.jobtrack.system.database.DatabaseManager;
import com.jobtrack.system.pojo.vo.DatabaseTestResultVO;
import com.jobtrack.system.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据库信息查询与逻辑备份。连接参数由 application-{profile}.yml 决定，
 * 运行期不可修改；备份 / 恢复只操作数据本身。
 */
@Tag(name = "系统信息-数据库", description = """
        设置页的「数据库连接」面板：展示当前生效的连接信息与连通性测试，
        并提供全库 SQL 逻辑备份下载与恢复（仅超级管理员，SecurityUtils.requireAdmin）。

        连接参数由 application-{profile}.yml 决定，运行期不可修改；
        更换数据库请编辑对应环境文件后重启服务，响应中的 editable 恒为 false。""")
@RestController
@RequestMapping("/api/system/database")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class DatabaseController {

    private final DatabaseManager databaseManager;
    private final DatabaseBackupService databaseBackupService;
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

    @Operation(summary = "下载数据库备份", operationId = "backupDatabase", description = """
            导出当前数据库全部业务表为标准 SQL 脚本（排除 Flyway 版本表）。
            不依赖 mysqldump / pg_dump，直接通过 JDBC 元数据生成 INSERT 语句。
            仅超级管理员可用。""")
    @GetMapping("/backup")
    public void backup(HttpServletResponse response) throws IOException {
        SecurityUtils.requireAdmin();
        byte[] content = databaseBackupService.exportSql();
        String fileName = "resume-trail-backup-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                + ".sql";
        response.setContentType("application/sql;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

    @Operation(summary = "恢复数据库备份", operationId = "restoreDatabase", description = """
            上传由「下载数据库备份」生成的 .sql 文件并执行恢复。恢复会先清空现有业务表数据，
            请务必确认后再操作。仅超级管理员可用。""")
    @PostMapping("/restore")
    public Result<Map<String, Object>> restore(
            @RequestParam("file") MultipartFile file) {
        SecurityUtils.requireAdmin();
        int statements = databaseBackupService.restore(file);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("restored", true);
        result.put("statements", statements);
        return Result.success(result);
    }

    private String activeProfile() {
        String[] profiles = environment.getActiveProfiles();
        return profiles.length == 0 ? "default" : String.join(",", profiles);
    }
}
