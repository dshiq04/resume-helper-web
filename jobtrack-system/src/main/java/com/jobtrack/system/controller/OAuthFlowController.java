package com.jobtrack.system.controller;

import com.jobtrack.system.oauth.OAuthFrontendSupport;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.IOException;

/**
 * 授权服务器自定义页面跳转：
 * <ul>
 *   <li>{@code /oauth2/login}：标准 LoginUrlAuthenticationEntryPoint 的登录入口，
 *       读取 Spring Security 保存的原始授权请求并跳转到前后端分离的 React 登录页；</li>
 *   <li>{@code /oauth2/consent}：Spring Authorization Server 的授权确认页入口，
 *       转发到 React 授权确认页 /oauth/consent。</li>
 * </ul>
 */
@Controller
@RequiredArgsConstructor
public class OAuthFlowController {

    private final OAuthFrontendSupport frontendSupport;
    private final RequestCache requestCache = new HttpSessionRequestCache();

    @GetMapping("/oauth2/login")
    public void login(HttpServletRequest request, HttpServletResponse response) throws IOException {
        SavedRequest savedRequest = requestCache.getRequest(request, response);
        String returnUrl = savedRequest == null ? "" : savedRequest.getRedirectUrl();
        if (returnUrl == null || returnUrl.isBlank()) {
            response.sendRedirect(frontendSupport.frontendBase(request)
                    + "/oauth/login");
            return;
        }
        response.sendRedirect(frontendSupport.loginRedirectUrl(request, returnUrl));
    }

    @GetMapping("/oauth2/consent")
    public void consent(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String target = frontendSupport.consentUrl(request);
        String query = request.getQueryString();
        if (query != null && !query.isBlank()) {
            target += "?" + query;
        }
        response.sendRedirect(target);
    }

    /**
     * 浏览器扩展主浏览器标签页授权完成后的回调：转发到 React 回调页，
     * 由回调页通过 chrome.runtime.sendMessage 把授权码/state 交给扩展后台换取令牌。
     */
    @GetMapping("/api/oauth/browser-callback")
    public void browserCallback(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String target = frontendSupport.frontendBase(request) + "/oauth/callback";
        String query = request.getQueryString();
        if (query != null && !query.isBlank()) {
            target += "?" + query;
        }
        response.sendRedirect(target);
    }
}
