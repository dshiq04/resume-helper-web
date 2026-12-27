package com.jobtrack.system.config;

import com.jobtrack.system.security.JwtAuthenticationFilter;
import com.jobtrack.system.security.ResourceScopeAuthorizationManager;
import com.jobtrack.system.security.RestAccessDeniedHandler;
import com.jobtrack.system.security.RestAuthenticationEntryPoint;
import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final AppProperties appProperties;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 本项目使用 JWT 过滤器认证，不提供表单登录。
     * 显式声明一个空的 UserDetailsService，避免 Spring Boot 生成随机的内存账号。
     * 监控开启时由 MonitorActuatorSecurityConfig 提供 Basic 认证用户。
     */
    @Bean
    @ConditionalOnProperty(prefix = "monitor", name = "enabled", havingValue = "false",
            matchIfMissing = true)
    public UserDetailsService userDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("JWT authentication only");
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .headers(headers -> headers
                        .frameOptions(frame -> frame.sameOrigin())
                        // 统一禁止 MIME 嗅探，降低上传文件被当作 HTML/JS 执行的风险。
                        .contentTypeOptions(Customizer.withDefaults())
                        // 基础安全响应头：CSP / HSTS / Referrer / Permissions。
                        // CSP 保留 unsafe-inline（Ant Design 与打印预览依赖内联样式）。
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; "
                                        + "script-src 'self' 'unsafe-inline' 'unsafe-eval'; "
                                        + "style-src 'self' 'unsafe-inline'; "
                                        + "img-src 'self' data: blob: http: https:; "
                                        + "font-src 'self' data:; "
                                        + "connect-src 'self' http: https: ws: wss: blob: data:; "
                                        + "worker-src 'self' blob:; "
                                        + "frame-src 'self' blob: data:; "
                                        + "object-src 'none'; base-uri 'self'; "
                                        + "frame-ancestors 'self'"))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31_536_000))
                        .referrerPolicy(referrer -> referrer.policy(
                                org.springframework.security.web.header.writers
                                        .ReferrerPolicyHeaderWriter.ReferrerPolicy
                                        .STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicy(permissions -> permissions.policy(
                                "camera=(), microphone=(), geolocation=(), payment=()")))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(authorize -> authorize
                        // SSE 长连接结束时的内部 ASYNC/ERROR 派发不再携带认证上下文；
                        // 原请求已完成鉴权且响应可能已提交，这里放行内部派发避免重复鉴权报错。
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(
                                "/api/auth/login",
                                "/api/auth/login/totp",
                                "/api/auth/register",
                                "/api/auth/status",
                                "/api/auth/captcha",
                                "/api/auth/public-key",
                                "/api/auth/forgot-password/**",
                                "/api/tokens/validate",
                                "/api/oauth/validate",
                                "/api/oauth/client-info",
                                "/api/oauth/apps/**",
                                "/api/oauth/browser-callback",
                                "/api/avatar/**",
                                "/api/health",
                                "/api/config",
                                "/api/maintenance",
                                "/api/maintenance/records",
                                // 公开个人主页：访客无需登录即可查看公开简历与公开分享内容。
                                "/api/public-profiles/**",
                                // 通知正文图片：按随机 ID 输出解密后的图片，供 Markdown 预览直接加载。
                                "/api/notifications/images/**")
                        .permitAll()
                        // 监控看板：独立监控令牌由控制器校验；关闭 monitor.enabled 时路由不存在。
                        .requestMatchers("/api/monitor/login", "/api/monitor/logout").permitAll()
                        // 监控令牌由 MonitorController 自行校验，不占用业务 JWT 权限体系。
                        .requestMatchers("/api/monitor/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers("/actuator/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE")
                        // 分享页公开接口：访客无需登录即可查看与评论（服务层校验
                        // 链接有效性、公开开关与有效期；带 token 时过滤器仍会识别身份）。
                        .requestMatchers("/api/share/**").permitAll()
                        // 招聘会公开页独立于投递分享：只读查看招聘会并发表评论。
                        .requestMatchers("/api/job-fair-share/**").permitAll()
                        // 管理员接口按功能拆分权限：授权、在线用户、用户管理。
                        // 授权码不会获得 ROLE_*，因此扩展授权码无法访问这里。
                        .requestMatchers(
                                "/api/admin/permissions",
                                "/api/admin/permissions/**",
                                "/api/admin/users/*/permissions",
                                "/api/admin/users/*/permissions/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE", "ADMIN_PERMISSIONS")
                        .requestMatchers("/api/admin/maintenance", "/api/admin/maintenance/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE", "ADMIN_MAINTENANCE")
                        .requestMatchers("/api/admin/notifications", "/api/admin/notifications/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE", "ADMIN_NOTIFICATIONS")
                        .requestMatchers("/api/admin/online/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE", "ADMIN_ONLINE")
                        .requestMatchers("/api/admin/oauth-apps", "/api/admin/oauth-apps/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE", "ADMIN_OAUTH_APPS")
                        .requestMatchers("/api/admin/operations", "/api/admin/operations/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE", "ADMIN_OPERATIONS")
                        .requestMatchers("/api/admin/users/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE", "ADMIN_USERS")
                        .requestMatchers("/api/admin/**")
                        .hasAnyRole("ADMIN", "ADMIN_CONSOLE", "ADMIN_USERS",
                                "ADMIN_ONLINE", "ADMIN_OPERATIONS", "ADMIN_PERMISSIONS")
                        // 授权码管理属于账号级高敏感操作：只允许网页登录态（SESSION_WEB）访问。
                        // 扩展授权码没有 SESSION_WEB，即使勾选了全部数据范围也不能自行扩权，
                        // 更不能读取或删除用户的其他授权码。
                        // 二次验证密钥与开关同理，绝不允许扩展授权码读取或关闭。
                        .requestMatchers("/api/account/2fa", "/api/account/2fa/**")
                        .hasAuthority("SESSION_WEB")
                        .requestMatchers("/api/account/tokens", "/api/account/tokens/**")
                        .hasAuthority("SESSION_WEB")
                        // 单点登录管理与会话桥接同样只允许网页登录态访问。
                        .requestMatchers("/api/account/sso", "/api/account/sso/**")
                        .hasAuthority("SESSION_WEB")
                        .requestMatchers("/api/oauth/session")
                        .hasAuthority("SESSION_WEB")
                        // 授权码的数据范围（resources）在这里生效：
                        // 同时校验 SCOPE_*（读/写）与 RES_*（可访问的数据范围）。
                        // 网页端 JWT 登录用户拥有全部 SCOPE_* 与 RES_*，不受影响。
                        // 仪表盘（含待处理事项）
                        .requestMatchers("/api/applications/dashboard",
                                "/api/applications/dashboard/**",
                                "/api/applications/pending-events",
                                "/api/applications/pending-events/**")
                        .access(ResourceScopeAuthorizationManager.of("dashboard"))
                        // 投递分享（需在 /api/application/** 之前匹配）
                        .requestMatchers("/api/share-links", "/api/share-links/**",
                                "/api/application/*/share-links",
                                "/api/application/*/share-links/**")
                        .access(ResourceScopeAuthorizationManager.of("shares"))
                        // 招聘会
                        .requestMatchers("/api/job-fairs", "/api/job-fairs/**")
                        .access(ResourceScopeAuthorizationManager.of("job_fairs"))
                        // 回收站
                        .requestMatchers("/api/trash", "/api/trash/**")
                        .access(ResourceScopeAuthorizationManager.of("trash"))
                        // 投递台账（含投递集与快速录入默认值）
                        .requestMatchers("/api/applications", "/api/applications/**",
                                "/api/application/**", "/api/application-collections",
                                "/api/application-collections/**",
                                "/api/system/quick-entry", "/api/system/quick-entry/**")
                        .access(ResourceScopeAuthorizationManager.of("applications"))
                        // 简历库
                        .requestMatchers("/api/resumes", "/api/resumes/**", "/api/resume/**")
                        .access(ResourceScopeAuthorizationManager.of("resumes"))
                        // 统计分析
                        .requestMatchers("/api/stats", "/api/stats/**")
                        .access(ResourceScopeAuthorizationManager.of("statistics"))
                        .requestMatchers("/api/account/profile", "/api/account/contact",
                                "/api/account/avatar", "/api/account/resume")
                        .access(ResourceScopeAuthorizationManager.of("profile"))
                        // 其余授权码权限由 SCOPE_* 权限控制：读接口需要 read/readwrite，
                        // 写接口需要 write/readwrite；JWT 登录用户拥有全部 SCOPE。
                        .requestMatchers(HttpMethod.GET, "/api/**")
                        .hasAnyAuthority("SCOPE_read", "SCOPE_readwrite")
                        .requestMatchers("/api/**")
                        .hasAnyAuthority("SCOPE_write", "SCOPE_readwrite")
                        .anyRequest().permitAll())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = appProperties.getCors().getAllowedOrigins();
        // 使用 origin patterns 以支持通配符；浏览器扩展来源始终放行。
        List<String> patterns = new java.util.ArrayList<>(
                origins == null ? List.of() : origins);
        if (patterns.isEmpty()) {
            patterns = List.of("*");
        } else if (!patterns.contains("*")) {
            patterns.add("chrome-extension://*");
        }
        configuration.setAllowedOriginPatterns(patterns);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Content-Disposition"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
