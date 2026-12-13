package com.jobtrack.config;

import de.codecentric.boot.admin.server.config.EnableAdminServer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * 内嵌 Spring Boot Admin 看板。
 *
 * <p>只有 {@code monitor.enabled=true} 时才加载 SBA Server，看板与主应用同进程、
 * 同端口启动，路径由 {@code spring.boot.admin.context-path} 指定（默认 /sba）。
 * 关闭监控时不会注册任何 SBA 组件，也不会额外占用端口。</p>
 */
@Configuration
@EnableAdminServer
@ConditionalOnProperty(prefix = "monitor", name = "enabled", havingValue = "true")
public class EmbeddedSbaConfig {
}
