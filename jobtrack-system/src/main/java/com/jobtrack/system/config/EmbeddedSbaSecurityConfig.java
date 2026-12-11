package com.jobtrack.system.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 内嵌 Spring Boot Admin 看板的访问保护。
 *
 * <p>看板与主应用同进程启动，路径默认 {@code /sba}。登录不再使用浏览器弹出框式的
 * HTTP Basic 认证，而是使用 SBA 自带的表单登录页 {@code /sba/login}；登录成功后
 * 通过会话保持认证，退出走 {@code /sba/logout} 并回到登录页。业务 JWT 不能访问看板。</p>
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
        String loginPage = base + "/login";
        http
                .securityMatcher(base + "/**")
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        // 登录页与静态资源必须匿名可访问，否则会重定向死循环。
                        .requestMatchers(loginPage, base + "/assets/**", base + "/favicon.ico")
                        .permitAll()
                        .anyRequest().hasRole("MONITOR"))
                // 使用 SBA 自带登录页，避免浏览器原生的 Basic 认证弹窗。
                .formLogin(form -> form
                        .loginPage(loginPage)
                        .loginProcessingUrl(loginPage)
                        .defaultSuccessUrl(base + "/", true)
                        .failureUrl(loginPage + "?error")
                        .permitAll())
                // Spring Boot Admin Client 通过 Basic 认证注册实例；浏览器仍走上面的表单登录页。
                .httpBasic(Customizer.withDefaults())
                // SBA 顶栏的退出表单会 POST 到 /sba/logout；成功后回到登录页并提示已退出。
                .logout(logout -> logout
                        .logoutUrl(base + "/logout")
                        .logoutSuccessUrl(loginPage + "?logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .permitAll());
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
