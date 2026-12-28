package com.jobtrack.system.oauth;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;

import java.io.IOException;

/**
 * 授权端点未登录入口：基于 Spring Security 标准 {@link LoginUrlAuthenticationEntryPoint}，
 * 直接把原始授权请求 URL 通过 return 参数带到 React 登录页，避免依赖 HttpSession
 * 保存的 RequestCache（跨端口 / 跨域或会话策略变化时会丢失原始授权请求）。
 */
public class OAuthLoginUrlAuthenticationEntryPoint extends LoginUrlAuthenticationEntryPoint {

    private final OAuthFrontendSupport frontendSupport;

    public OAuthLoginUrlAuthenticationEntryPoint(OAuthFrontendSupport frontendSupport) {
        super("/oauth2/login");
        this.frontendSupport = frontendSupport;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException, ServletException {
        String original = request.getRequestURL().toString();
        if (request.getQueryString() != null && !request.getQueryString().isBlank()) {
            original += "?" + request.getQueryString();
        }
        response.sendRedirect(frontendSupport.loginRedirectUrl(request, original));
    }
}
