package com.jobtrack.system.oauth;

import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.service.BanService;
import com.jobtrack.system.service.MaintenanceService;
import com.jobtrack.system.service.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;

/**
 * Spring Security OAuth 2.1 Authorization Server 标准令牌定制器。
 *
 * <p>基于官方文档的 {@code OAuth2TokenCustomizer<JwtEncodingContext>}：
 * 访问令牌仍由 Spring 的 {@code JwtGenerator} + {@code JWKSource} 签发，
 * 这里仅补充单点登录所需的 sid / oauth_sid 声明，并在 Redis 中建立同 TTL 的会话记录。</p>
 */
@Component
@RequiredArgsConstructor
public class OAuthSsoTokenCustomizer implements OAuth2TokenCustomizer<JwtEncodingContext> {

    private final OAuthSsoService oauthSsoService;
    private final SysUserMapper userMapper;
    private final BanService banService;
    private final MaintenanceService maintenanceService;
    private final PermissionService permissionService;

    @Override
    public void customize(JwtEncodingContext context) {
        if (!OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
            return;
        }
        Authentication principal = context.getPrincipal();
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new OAuth2AuthenticationException(new OAuth2Error(
                    OAuth2ErrorCodes.SERVER_ERROR, "Missing resource owner principal", null));
        }
        SysUser user = userMapper.selectById(principal.getName());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())
                || "CANCELLED".equalsIgnoreCase(user.getStatus())) {
            throw new OAuth2AuthenticationException(new OAuth2Error(
                    OAuth2ErrorCodes.INVALID_GRANT, "The resource owner account is unavailable", null));
        }
        if (banService.isBanned(user)) {
            throw new OAuth2AuthenticationException(new OAuth2Error(
                    OAuth2ErrorCodes.INVALID_GRANT, "The resource owner account is banned", null));
        }
        if (maintenanceService.isActive()
                && !maintenanceService.isExempt(permissionService.permissionsOf(user.getId()))) {
            throw new OAuth2AuthenticationException(new OAuth2Error(
                    OAuth2ErrorCodes.INVALID_GRANT, "The service is under maintenance", null));
        }

        JwtClaimsSet pending = context.getClaims().build();
        Instant issuedAt = pending.getIssuedAt();
        Instant expiresAt = pending.getExpiresAt();
        String tokenId = pending.getId();
        RegisteredClient client = context.getRegisteredClient();
        String authorizationId = context.getAuthorization() == null
                ? null : context.getAuthorization().getId();
        HttpServletRequest request = currentRequest();
        String ip = request == null ? null : clientIp(request);
        String userAgent = request == null ? null : request.getHeader("User-Agent");

        OAuthSsoService.OAuthSessionInfo session = oauthSsoService.createSessionForOAuth(
                user, client.getClientId(), client.getClientName(),
                context.getAuthorizedScopes(), authorizationId, tokenId,
                issuedAt, expiresAt, ip, userAgent);

        // 标准 JwtGenerator 已写入 sub/jti/exp/scope 等标准声明；这里补充会话绑定声明。
        context.getClaims()
                .claim("sid", session.sessionId())
                .claim("oauth_sid", session.oauthSessionId())
                .claim("tenant_id", user.getTenantId())
                .claim("username", user.getUsername())
                .claim("display_name", user.getDisplayName());
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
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
