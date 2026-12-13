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
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 监控开启时，为 Actuator 单独启用 HTTP Basic 认证。
 *
 * <p>Spring Boot Admin 通过 Actuator 拉取指标；这里使用 monitor 配置中的
 * 独立账号保护全部 Actuator 端点，同时保留 health / info 匿名可读。
 * 主应用业务接口仍由 JWT 过滤器链处理。</p>
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "monitor", name = "enabled", havingValue = "true")
public class MonitorActuatorSecurityConfig {

    private final MonitorProperties monitorProperties;
    private final PasswordEncoder passwordEncoder;

    @Bean
    public UserDetailsService monitorUserDetailsService() {
        return new InMemoryUserDetailsManager(
                User.withUsername(monitorProperties.getUsername())
                        .password(passwordEncoder.encode(monitorProperties.getPassword()))
                        .roles("MONITOR")
                        .build());
    }

    @Bean
    @Order(1)
    public SecurityFilterChain actuatorSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/actuator/**")
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(
                        SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/actuator/health/**",
                                "/actuator/info").permitAll()
                        .anyRequest().hasRole("MONITOR"))
                .httpBasic(Customizer.withDefaults());
        return http.build();
    }
}
