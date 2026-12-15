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
import java.util.Set;

/**
 * 读 / 删请求的请求标识频次防护。
 *
 * <p>针对 GET 与 DELETE 请求：把请求头 {@code X-Request-Id} 写入 Redis，
 * 以自增序号统计同一标识在 10 分钟内的出现次数。达到 5 次及以上时
 * 直接返回 429「请求过于频繁」，不再进入业务逻辑。</p>
 *
 * <p>写请求的幂等仍由 {@link IdempotencyFilter} 负责（同一标识重复提交返回 409）；
 * 本过滤器排在它之前，因此同一 DELETE 标识的连续重放会先触发频次拦截。
 * 未携带请求标识的请求保持兼容，直接放行。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
@RequiredArgsConstructor
public class RequestIdFrequencyFilter extends OncePerRequestFilter {

    private static final String HEADER = "X-Request-Id";
    private static final int MAX_LENGTH = 64;
    private static final Set<String> METHODS = Set.of("GET", "DELETE");

    private final RequestIdFrequencyService frequencyService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!METHODS.contains(request.getMethod().toUpperCase()) || !isApiRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        String requestId = request.getHeader(HEADER);
        if (requestId == null || requestId.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }
        requestId = requestId.trim();
        if (requestId.length() > MAX_LENGTH) {
            filterChain.doFilter(request, response);
            return;
        }
        long count = frequencyService.increment(requestId);
        if (count >= RequestIdFrequencyService.MAX_REQUESTS) {
            writeTooManyRequests(response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        String path = context == null || context.isEmpty() ? uri : uri.substring(context.length());
        return path.startsWith("/api/");
    }

    private void writeTooManyRequests(HttpServletResponse response) throws IOException {
        long seconds = RequestIdFrequencyService.TTL.toSeconds();
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(seconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        String message = MessageUtils.get(ErrorMessage.TOO_MANY_REQUESTS,
                "请求过于频繁，请稍后再试");
        response.getWriter().write(JsonUtils.toJson(
                Result.error(429, "too_many_requests", message)));
    }
}
