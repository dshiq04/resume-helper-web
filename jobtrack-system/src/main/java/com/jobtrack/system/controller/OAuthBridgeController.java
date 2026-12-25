package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;
import com.jobtrack.system.oauth.OAuthSsoService;
import com.jobtrack.system.pojo.dto.OAuthTokenValidateDTO;
import com.jobtrack.system.pojo.vo.TokenValidationVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.OAuthClientAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * OAuth 2.1 单点登录辅助接口。
 *
 * <p>React 登录页在完成密码 / 2FA 登录后，携带网页 JWT 调用 {@code POST /api/oauth/session}
 * 建立浏览器 HttpSession 登录态，随后跳转回 {@code /oauth2/authorize} 继续标准授权码流程。</p>
 */
@Tag(name = "OAuth 2.1 单点登录", description = """
        OAuth 2.1 扩展单点登录辅助接口：网页登录态桥接为授权服务器会话，以及扩展令牌校验。""")
@RestController
@RequestMapping("/api/oauth")
@RequiredArgsConstructor
public class OAuthBridgeController {

    private final OAuthSsoService oauthSsoService;
    private final OAuthClientAppService oauthClientAppService;
    private final ObjectProvider<RegisteredClientRepository> registeredClientRepositoryProvider;

    @Operation(summary = "读取授权应用图片", operationId = "getOAuthClientAppImage",
            description = "按业务 ID 输出解密后的应用 Logo 图片二进制流，公开接口，供授权页与后台预览使用。")
    @GetMapping("/apps/{businessId}/image")
    public void appImage(@PathVariable String businessId, HttpServletResponse response)
            throws java.io.IOException {
        OAuthClientAppService.ImageData image = oauthClientAppService.readImage(businessId);
        response.setContentType(image.contentType());
        response.setHeader("Cache-Control", "no-cache");
        response.setContentLength(image.data().length);
        response.getOutputStream().write(image.data());
    }

    @Operation(summary = "查询 OAuth 2.1 客户端信息", operationId = "getOAuthClientInfo",
            description = "供统一 OAuth 2.1 登录/授权确认页按 client_id 动态展示应用名称、多语言名称、图片与可授权范围，公开接口。")
    @GetMapping("/client-info")
    public Result<Map<String, Object>> clientInfo(
            @RequestParam("client_id") String clientId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        RegisteredClientRepository repository = registeredClientRepositoryProvider.getIfAvailable();
        RegisteredClient client = repository == null ? null : repository.findByClientId(clientId);
        if (client == null) {
            throw com.jobtrack.common.exception.BusinessException.notFound(
                    "oauth_client_not_found", "OAuth 客户端不存在");
        }
        com.jobtrack.system.pojo.po.OAuthClientApp app =
                oauthClientAppService.findByBusinessId(clientId);
        List<String> scopes = new ArrayList<>(client.getScopes());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("clientId", client.getClientId());
        if (app != null) {
            result.put("clientName", oauthClientAppService.localizedName(app, acceptLanguage));
            result.put("names", oauthClientAppService.parseNames(app));
            if (app.getImageKey() != null && !app.getImageKey().isBlank()) {
                result.put("imageUrl", "/api/oauth/apps/" + app.getBusinessId() + "/image?v="
                        + (app.getUpdatedAt() == null ? app.getId()
                        : String.valueOf(app.getUpdatedAt()
                        .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())));
            }
        } else {
            result.put("clientName", client.getClientName());
        }
        result.put("scopes", scopes);
        result.put("requireProofKey", client.getClientSettings().isRequireProofKey());
        result.put("requireAuthorizationConsent",
                client.getClientSettings().isRequireAuthorizationConsent());
        return Result.success(result);
    }

    @Operation(summary = "建立 OAuth 浏览器登录会话", operationId = "createOAuthBrowserSession",
            description = "仅允许网页登录态（SESSION_WEB）调用；把当前登录用户写入 HttpSession，"
                    + "供随后访问 /oauth2/authorize 使用。")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/session")
    public Result<Map<String, Object>> createSession(HttpServletRequest request) {
        AuthPrincipal principal = SecurityUtils.current();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal.id(), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        context.setAuthentication(authentication);
        HttpSession session = request.getSession(true);
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return Result.success(Map.of("ok", true));
    }

    @Operation(summary = "退出 OAuth 2.1 单点登录会话", operationId = "logoutOAuthSession",
            description = "供浏览器扩展使用当前 OAuth 2.1 访问令牌调用：删除 Redis 中的 OAuth 会话 ID "
                    + "与登录会话，并使该访问令牌立即失效。")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/logout")
    public Result<Map<String, Object>> logout() {
        AuthPrincipal principal = SecurityUtils.current();
        if (!principal.oauth()) {
            throw com.jobtrack.common.exception.BusinessException.badRequest(
                    "invalid_request", "当前登录态不是 OAuth 2.1 单点登录会话");
        }
        oauthSsoService.revoke(principal, principal.oauthSessionId());
        return Result.success(Map.of("loggedOut", true));
    }

    @Operation(summary = "校验 OAuth 2.1 访问令牌", operationId = "validateOAuthToken",
            description = "供浏览器扩展校验单点登录令牌：服务端会同时校验 Redis 中是否存在同 TTL 的 OAuth 会话、"
                    + "令牌摘要与登录会话，退出单点登录后立即失效。")
    @PostMapping("/validate")
    public Result<TokenValidationVO> validate(
            @Valid @RequestBody OAuthTokenValidateDTO request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        String ip = clientIp(httpRequest);
        TokenValidationVO result = oauthSsoService.validateForExtension(
                request.getToken(), ip, httpRequest.getHeader("User-Agent"));
        if (result.isValid()) {
            return Result.success(result);
        }
        int status = switch (String.valueOf(result.getReason())) {
            case "expired" -> 410;
            case "disabled", "banned" -> 403;
            case "maintenance" -> 503;
            default -> 401;
        };
        response.setStatus(status);
        return Result.error(status, failureMessage(result));
    }

    private String failureMessage(TokenValidationVO result) {
        if (result.getMessage() != null && !result.getMessage().isBlank()) {
            return result.getMessage();
        }
        return switch (String.valueOf(result.getReason())) {
            case "expired" -> "单点登录令牌已过期";
            case "disabled" -> "单点登录会话已失效或账号状态异常";
            case "banned" -> "该账号已被封禁";
            case "maintenance" -> "系统维护中，请稍后再试";
            default -> "单点登录令牌无效";
        };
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
