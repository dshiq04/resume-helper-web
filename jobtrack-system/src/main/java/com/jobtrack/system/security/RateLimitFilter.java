package com.jobtrack.system.security;

import com.jobtrack.common.api.Result;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.i18n.ErrorMessage;
import com.jobtrack.system.i18n.MessageUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 匿名与敏感接口的分布式限流。
 *
 * <p>覆盖登录、注册、忘记密码、图形验证码、授权码校验与监控登录。
 * 启用 Redis 时由 {@link RateLimitService} 走 Redisson 共享计数，
 * 多实例部署下同样有效；关闭 Redis 时退回本机滑动窗口。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private record Policy(String method, String path, int limit, Duration window) {
    }

    /** 带路径参数（如分享 uuid）的接口按正则匹配。 */
    private record PatternPolicy(String method, Pattern pattern, String name, int limit,
                                 Duration window) {
    }

    private static final List<Policy> POLICIES = List.of(
            new Policy("POST", "/api/auth/login", 10, Duration.ofMinutes(1)),
            new Policy("POST", "/api/auth/login/totp", 10, Duration.ofMinutes(1)),
            new Policy("POST", "/api/auth/register", 5, Duration.ofMinutes(1)),
            new Policy("GET", "/api/auth/captcha", 30, Duration.ofMinutes(1)),
            new Policy("POST", "/api/auth/forgot-password/verify", 5, Duration.ofMinutes(1)),
            new Policy("POST", "/api/auth/forgot-password/reset", 5, Duration.ofMinutes(1)),
            new Policy("POST", "/api/auth/change-password", 10, Duration.ofMinutes(1)),
            new Policy("POST", "/api/tokens/validate", 60, Duration.ofMinutes(1)),
            new Policy("POST", "/api/monitor/login", 5, Duration.ofMinutes(1))
    );

    /** 匿名公开评论 / 点赞点踩 / 密码校验按 IP 限流，防止脚本刷接口。 */
    private static final List<PatternPolicy> PATTERN_POLICIES = List.of(
            new PatternPolicy("POST", Pattern.compile("^/api/share/[^/]+/verify$"),
                    "share-verify", 10, Duration.ofMinutes(1)),
            new PatternPolicy("POST", Pattern.compile("^/api/share/[^/]+/comments$"),
                    "share-comment", 10, Duration.ofMinutes(1)),
            new PatternPolicy("POST", Pattern.compile("^/api/share/[^/]+/reactions$"),
                    "share-reaction", 60, Duration.ofMinutes(1)),
            new PatternPolicy("POST", Pattern.compile("^/api/job-fair-share/[^/]+/comments$"),
                    "job-fair-comment", 10, Duration.ofMinutes(1)),
            new PatternPolicy("POST",
                    Pattern.compile("^/api/job-fair-share/[^/]+/comments/[^/]+/reaction$"),
                    "job-fair-reaction", 60, Duration.ofMinutes(1))
    );

    private record ResolvedPolicy(String key, int limit, Duration window) {
    }

    private final RateLimitService rateLimitService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        ResolvedPolicy policy = resolve(request);
        if (policy == null) {
            filterChain.doFilter(request, response);
            return;
        }
        String key = policy.key() + ":" + clientIp(request);
        if (!rateLimitService.tryAcquire(key, policy.limit(), policy.window())) {
            long seconds = Math.max(1, policy.window().toSeconds());
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(seconds));
            response.setHeader("X-RateLimit-Limit", String.valueOf(policy.limit()));
            response.setHeader("X-RateLimit-Window", String.valueOf(seconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            String message = MessageUtils.get(ErrorMessage.TOO_MANY_REQUESTS,
                    "请求过于频繁，请稍后再试");
            response.getWriter().write(JsonUtils.toJson(
                    Result.error(429, "too_many_requests", message)));
            return;
        }
        filterChain.doFilter(request, response);
    }

    private ResolvedPolicy resolve(HttpServletRequest request) {
        String method = request.getMethod();
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        String path = context == null || context.isEmpty() ? uri : uri.substring(context.length());
        for (Policy policy : POLICIES) {
            if (policy.method().equalsIgnoreCase(method) && policy.path().equals(path)) {
                return new ResolvedPolicy(policy.method() + ":" + policy.path(),
                        policy.limit(), policy.window());
            }
        }
        for (PatternPolicy policy : PATTERN_POLICIES) {
            if (policy.method().equalsIgnoreCase(method)
                    && policy.pattern().matcher(path).matches()) {
                return new ResolvedPolicy(policy.name() + ":" + path,
                        policy.limit(), policy.window());
            }
        }
        return null;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
