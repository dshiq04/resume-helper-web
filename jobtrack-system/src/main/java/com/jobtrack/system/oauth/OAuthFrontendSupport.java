package com.jobtrack.system.oauth;

import com.jobtrack.system.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 解析 React 前端地址，用于 OAuth 2.1 登录页、授权确认页、回调页的跳转。
 * 前后端分离部署时通过 app.oauth.frontend-url / app.frontend-url 指定前端地址；
 * 开发环境配置 app.oauth.frontend-port 时按请求主机名拼装前端地址（保持与扩展环境一致）；
 * 均未配置时回退为当前请求来源（适用于 Nginx 同域部署）。
 */
@Component
@RequiredArgsConstructor
public class OAuthFrontendSupport {

    private final AppProperties appProperties;

    public String frontendBase(HttpServletRequest request) {
        String configured = appProperties.getOauth().getFrontendUrl();
        if (!StringUtils.hasText(configured)) {
            configured = appProperties.getFrontendUrl();
        }
        if (StringUtils.hasText(configured)) {
            return stripTrailingSlash(configured.trim());
        }
        String scheme = firstHeader(request, "X-Forwarded-Proto");
        if (!StringUtils.hasText(scheme)) {
            scheme = request.getScheme();
        }
        String hostHeader = firstHeader(request, "X-Forwarded-Host");
        if (!StringUtils.hasText(hostHeader)) {
            hostHeader = request.getHeader("Host");
        }
        String host;
        Integer portFromRequest = null;
        if (StringUtils.hasText(hostHeader)) {
            String authority = hostHeader.trim();
            int colon = authority.lastIndexOf(':');
            if (colon > 0 && authority.indexOf(']') < colon) {
                host = authority.substring(0, colon);
                try {
                    portFromRequest = Integer.parseInt(authority.substring(colon + 1));
                } catch (NumberFormatException ignored) {
                    portFromRequest = null;
                }
            } else {
                host = authority;
            }
        } else {
            host = request.getServerName();
        }
        Integer frontendPort = appProperties.getOauth().getFrontendPort();
        if (frontendPort != null && frontendPort > 0) {
            return scheme + "://" + host + ":" + frontendPort;
        }
        if (portFromRequest == null) {
            String forwardedPort = firstHeader(request, "X-Forwarded-Port");
            if (StringUtils.hasText(forwardedPort)) {
                try {
                    portFromRequest = Integer.parseInt(forwardedPort);
                } catch (NumberFormatException ignored) {
                    portFromRequest = null;
                }
            }
        }
        int port = portFromRequest != null ? portFromRequest : request.getServerPort();
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        return scheme + "://" + host + (defaultPort ? "" : ":" + port);
    }

    public String loginRedirectUrl(HttpServletRequest request, String returnUrl) {
        String base = frontendBase(request)
                + normalizePath(appProperties.getOauth().getLoginPath());
        // 完整编码 return 参数，避免嵌套 URL 中的原始空格 / & / = 在浏览器跳转时破坏请求目标。
        return base + "?return=" + URLEncoder.encode(returnUrl, StandardCharsets.UTF_8);
    }

    public String consentUrl(HttpServletRequest request) {
        return frontendBase(request) + normalizePath(appProperties.getOauth().getConsentPath());
    }

    private String normalizePath(String path) {
        if (!StringUtils.hasText(path)) {
            return "/";
        }
        String value = path.trim();
        return value.startsWith("/") ? value : "/" + value;
    }

    private String stripTrailingSlash(String value) {
        return value.endsWith("/") && value.length() > 1
                ? value.substring(0, value.length() - 1) : value;
    }

    private String firstHeader(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        return value == null ? null : value.split(",")[0].trim();
    }
}
