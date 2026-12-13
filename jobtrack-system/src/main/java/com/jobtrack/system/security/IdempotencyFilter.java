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
import java.util.Set;

/**
 * 全局写请求幂等过滤。
 *
 * <p>前端统一在写请求（POST / PUT / PATCH / DELETE）携带 X-Request-Id。
 * 同一标识在 10 分钟内重复出现时直接返回 409，提示用户不要重复提交。
 * 请求本身失败（4xx / 5xx）会释放标识，不影响用户修正后重试。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final String HEADER = "X-Request-Id";
    private static final int MAX_LENGTH = 64;
    private static final Duration TTL = Duration.ofMinutes(10);
    private static final Set<String> METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final IdempotencyService idempotencyService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!METHODS.contains(request.getMethod().toUpperCase())) {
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
            writeError(response, 400, MessageUtils.get(ErrorMessage.INVALID_PARAMS,
                    "请求标识长度不能超过 64 个字符"));
            return;
        }
        if (!idempotencyService.reserve(requestId, TTL)) {
            writeError(response, 409, MessageUtils.get(ErrorMessage.DUPLICATE_REQUEST,
                    "请勿重复提交，请关闭后重新打开"));
            return;
        }
        boolean success = false;
        try {
            filterChain.doFilter(request, response);
            success = response.getStatus() < 400;
        } finally {
            if (!success) {
                idempotencyService.release(requestId);
            }
        }
    }

    private void writeError(HttpServletResponse response, int status, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(JsonUtils.toJson(Result.error(status, message)));
    }
}
