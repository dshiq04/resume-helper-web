package com.jobtrack.config;

import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.config.MonitorProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 启动完成后在控制台打印可直接点击的完整地址。
 *
 * <p>包括服务地址、Swagger UI、OpenAPI JSON、监控看板 / 监控接口与健康检查。
 * 端口从实际启动的 WebServer 读取（支持 {@code server.port=0} 随机端口），
 * 监控看板优先使用 CORS 中登记的前端地址。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StartupInfoLogger {

    private final ApplicationContext applicationContext;
    private final Environment environment;
    private final AppProperties appProperties;
    private final MonitorProperties monitorProperties;

    @EventListener(ApplicationReadyEvent.class)
    public void printStartupInfo() {
        String base = baseUrl();
        String profile = String.join(",", environment.getActiveProfiles());
        if (profile.isBlank()) {
            profile = "default";
        }

        log.info("============================================================");
        log.info("履途 ResumeTrail 启动完成 · profile={}", profile);
        log.info("服务地址: {}", base);
        printApiDocs(base);
        printMonitor(base);
        log.info("健康检查: {}/actuator/health", base);
        log.info("============================================================");
    }

    private void printApiDocs(String base) {
        boolean apiDocsEnabled = environment.getProperty(
                "springdoc.api-docs.enabled", Boolean.class, true);
        boolean swaggerEnabled = environment.getProperty(
                "springdoc.swagger-ui.enabled", Boolean.class, true);
        String docsPath = environment.getProperty("springdoc.api-docs.path", "/v3/api-docs");
        String swaggerPath = environment.getProperty("springdoc.swagger-ui.path", "/swagger-ui.html");

        if (!apiDocsEnabled && !swaggerEnabled) {
            log.info("API 文档: 当前环境已关闭（springdoc.api-docs / swagger-ui = false）");
            return;
        }
        if (swaggerEnabled) {
            log.info("API 文档: {}", base + normalizePath(swaggerPath));
        }
        if (apiDocsEnabled) {
            log.info("OpenAPI JSON: {}", base + normalizePath(docsPath));
        }
    }

    private void printMonitor(String base) {
        if (!monitorProperties.isEnabled()) {
            log.info("监控看板: 未启用（monitor.enabled=false）");
            return;
        }
        log.info("SBA 监控看板: {}（随应用启动）", monitorProperties.getAdminUrl());
        log.info("SBA 登录账号: {}（密码见 monitor.password）", monitorProperties.getUsername());
        String frontend = frontendBase();
        log.info("监控看板: {}/sba", frontend);
        
        log.info("监控接口: {}/api/monitor/login（登录后使用 X-Monitor-Token 访问 overview）", base);
    }

    /** 实际启动端口：优先 WebServer，其次 local.server.port / server.port。 */
    private String baseUrl() {
        String port = environment.getProperty("local.server.port");
        if (port == null && applicationContext instanceof WebServerApplicationContext web) {
            port = String.valueOf(web.getWebServer().getPort());
        }
        if (port == null || port.isBlank()) {
            port = environment.getProperty("server.port", "8080");
        }

        String address = environment.getProperty("server.address", "");
        String host = (address == null || address.isBlank()
                || "0.0.0.0".equals(address) || "::".equals(address))
                ? "localhost" : address;
        boolean ssl = environment.getProperty("server.ssl.enabled", Boolean.class, false);
        String contextPath = environment.getProperty("server.servlet.context-path", "");
        return (ssl ? "https://" : "http://") + host + ":" + port + normalizePath(contextPath, "");
    }

    /** 前端地址：优先 app.frontend-url，其次 CORS 中第一个非通配符来源。 */
    private String frontendBase() {
        String configured = appProperties.getFrontendUrl();
        if (configured != null && !configured.isBlank()) {
            return trimSlash(configured.trim());
        }
        List<String> origins = appProperties.getCors().getAllowedOrigins();
        if (origins == null || origins.isEmpty()) {
            return null;
        }
        return origins.stream()
                .filter(origin -> origin != null && !origin.isBlank() && !"*".equals(origin.trim()))
                .map(String::trim)
                .map(this::trimSlash)
                .findFirst()
                .orElse(null);
    }

    private String trimSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String normalizePath(String path) {
        return normalizePath(path, "/");
    }

    private String normalizePath(String path, String emptyValue) {
        if (path == null || path.isBlank()) {
            return emptyValue;
        }
        return path.startsWith("/") ? path : "/" + path;
    }
}
