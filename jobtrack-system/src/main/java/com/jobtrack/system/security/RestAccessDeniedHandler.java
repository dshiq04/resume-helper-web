package com.jobtrack.system.security;

import com.jobtrack.common.api.Result;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.i18n.ErrorMessage;
import com.jobtrack.system.i18n.MessageUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        if (response.isCommitted()) {
            log.warn("响应已提交，忽略拒绝访问响应 {} {}: {}",
                    request.getMethod(), request.getRequestURI(),
                    accessDeniedException.getMessage());
            return;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(JsonUtils.toJson(
                Result.error(HttpServletResponse.SC_FORBIDDEN,
                        MessageUtils.get(ErrorMessage.ACCESS_DENIED, "没有权限执行该操作"))));
    }
}
