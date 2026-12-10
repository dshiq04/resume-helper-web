package com.jobtrack.system.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 内嵌 Spring Boot Admin 看板的访问保护。
 *
 * <p>看板与主应用同进程启动，路径默认 {@code /sba}；所有请求使用
 * monitor 配置中的独立账号做 HTTP Basic 认证，业务 JWT 不能访问看板。</p>
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "monitor", name = "enabled", havingValue = "true")
public class EmbeddedSbaSecurityConfig {

    private final MonitorProperties monitorProperties;

    @Bean
    @Order(0)
    public SecurityFilterChain sbaSecurityFilterChain(HttpSecurity http) throws Exception {
        String base = normalizeBase(monitorProperties.getSbaPath());
        http
                .securityMatcher(base + "/**")
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(
                        SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .anyRequest().hasRole("MONITOR"))
                .httpBasic(Customizer.withDefaults());
        return http.build();
    }

    private String normalizeBase(String path) {
        if (path == null || path.isBlank()) {
            return "/sba";
        }
        String value = path.trim();
        if (!value.startsWith("/")) {
            value = "/" + value;
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
