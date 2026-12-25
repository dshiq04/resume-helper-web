package com.jobtrack.system.security;

import com.jobtrack.common.api.Result;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.i18n.ErrorMessage;
import com.jobtrack.system.i18n.MessageUtils;
import com.jobtrack.system.oauth.OAuthSsoService;
import com.jobtrack.system.oauth.OAuthSsoSessionStore;
import com.jobtrack.system.service.AccessTokenService;
import com.jobtrack.system.service.BanService;
import com.jobtrack.system.service.MaintenanceService;
import com.jobtrack.system.service.PermissionService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 解析 Authorization: Bearer &lt;token&gt;，并把身份交给 Spring Security 授权。
 *
 * <p>支持两种凭证：</p>
 * <ul>
 *   <li>登录后的 JWT（网页端），授予全部 SCOPE 权限；</li>
 *   <li>授权码 rt_xxx（浏览器扩展），只授予该授权码的 SCOPE 与数据范围（RES_*）权限，
 *       具体读/写与可访问数据由 SecurityConfig 的 authorizeHttpRequests 执行。</li>
 * </ul>
 *
 * <p>封禁集合中的用户在 JWT 与授权码两种凭证下都会立即被拒绝，
 * 并返回明确的封禁提示，而不是笼统的“未登录”。</p>
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String TOKEN_PREFIX = "rt_";

    private final JwtService jwtService;
    private final SessionService sessionService;
    private final AccessTokenService accessTokenService;
    private final BanService banService;
    private final MaintenanceService maintenanceService;
    private final PermissionService permissionService;
    private final OAuthSsoService oauthSsoService;
    private final JwtDecoder jwtDecoder;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            // 登录页维护公告与服务状态页必须始终可读，不能受维护状态或旧 token 影响。
            if (request.getRequestURI().startsWith("/api/maintenance")) {
                filterChain.doFilter(request, response);
                return;
            }
            String token = resolveToken(request);
            if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                if (token.startsWith(TOKEN_PREFIX)) {
                    if (!authenticateAccessToken(token, request, response)) {
                        return;
                    }
                } else if (!authenticateJwt(token, response)) {
                    return;
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            // 线程会被容器复用，请求结束必须清理，避免串租户。
            TenantContext.clear();
        }
    }

    /**
     * 解析访问令牌：网页登录令牌沿用原有 HS256 JwtService；
     * OAuth 2.1 单点登录令牌由 Spring Security Authorization Server 的 JwtGenerator 签发，
     * 使用 Spring 的 {@link JwtDecoder}（JWKSource）校验签名与有效期。
     */
    private AuthPrincipal parsePrincipal(String token) {
        try {
            return jwtService.parse(token);
        } catch (RuntimeException legacyParseFailure) {
            try {
                Jwt jwt = jwtDecoder.decode(token);
                String oauthSessionId = jwt.getClaimAsString("oauth_sid");
                if (oauthSessionId == null || oauthSessionId.isBlank()) {
                    throw new IllegalArgumentException("Not an OAuth access token");
                }
                String sessionId = jwt.getClaimAsString("sid");
                List<String> scopes = jwt.getClaimAsStringList("scope");
                String scopeText = scopes == null ? "" : String.join(" ", scopes);
                return new AuthPrincipal(jwt.getSubject(), "", "", "", "USER",
                        sessionId == null ? "" : sessionId, oauthSessionId,
                        jwt.getId(), jwt.getExpiresAt(), scopeText);
            } catch (RuntimeException oauthParseFailure) {
                throw new IllegalArgumentException("Invalid access token", oauthParseFailure);
            }
        }
    }

    private boolean authenticateJwt(String token, HttpServletResponse response) throws IOException {
        try {
            AuthPrincipal principal = parsePrincipal(token);
            boolean oauth = principal.oauth();
            Duration ttl = Duration.ofHours(jwtService.ttlHours());
            if (oauth) {
                // OAuth 2.1 单点登录令牌：JwtDecoder 已校验签名与有效期，
                // 还必须能在 Redis 中查到本服务签发的 OAuth 会话且 JWT ID（jti）一致；
                // 退出单点登录后键被删除，令牌立即失效。
                OAuthSsoSessionStore.Validation validation = oauthSsoService.validateForFilter(
                        principal.oauthSessionId(), principal.sessionId(), principal.tokenId());
                if (validation == OAuthSsoSessionStore.Validation.UNAVAILABLE) {
                    writeUnavailable(response);
                    return false;
                }
                if (validation != OAuthSsoSessionStore.Validation.VALID) {
                    SecurityContextHolder.clearContext();
                    TenantContext.clear();
                    return true;
                }
                if (principal.expiresAt() != null) {
                    ttl = Duration.between(Instant.now(), principal.expiresAt());
                    if (ttl.isZero() || ttl.isNegative()) {
                        SecurityContextHolder.clearContext();
                        TenantContext.clear();
                        return true;
                    }
                }
            }
            // 先查 Redis：令牌不存在（已退出/已注销/过期）时不再认证，
            // 由 RestAuthenticationEntryPoint 返回 401「用户未登录」。
            SessionInfo session = sessionService.resolve(principal.sessionId(), ttl);
            if (session != null) {
                List<String> sessionPermissions = session.getPermissions() == null
                        ? List.of() : session.getPermissions();
                // 权限可能由迁移/初始化补充或管理员实时变更；以数据库权限为准刷新会话，
                // 避免 /me 已显示新菜单但 JWT 过滤器仍使用旧 Redis 权限快照导致 403。
                List<String> livePermissions = permissionService.permissionsOf(session.getUserId());
                if (!livePermissions.isEmpty()
                        && !new java.util.HashSet<>(livePermissions)
                                .equals(new java.util.HashSet<>(sessionPermissions))) {
                    session = new SessionInfo(session.getUserId(), session.getTenantId(),
                            session.getUsername(), session.getDisplayName(),
                            PermissionService.roleOf(livePermissions), livePermissions);
                    sessionService.save(principal.sessionId(), session, ttl);
                }
                // 维护期间普通账号的 JWT 一律拒绝；管理员权限与 TESTER 正常放行。
                List<String> permissions = session.getPermissions() == null
                        ? List.of() : session.getPermissions();
                if (maintenanceService.isActive()
                        && !maintenanceService.isExempt(permissions)) {
                    writeMaintenance(response);
                    return false;
                }
                if (banService.isBanned(session.getUserId())) {
                    String message = banService.message(session.getUserId());
                    writeBanned(response, message == null ? "该账号已被封禁" : message);
                    return false;
                }
                // 将 Redis 中的权限与用户名整合进 Spring Security 上下文。
                List<GrantedAuthority> authorities = new ArrayList<>();
                if (oauth) {
                    // 扩展单点登录令牌只授予读写范围与授权确认的数据范围，
                    // 不授予 SESSION_WEB / ROLE_*，不能访问授权码、2FA、单点登录管理等账号级接口。
                    authorities.add(new SimpleGrantedAuthority("SCOPE_read"));
                    authorities.add(new SimpleGrantedAuthority("SCOPE_write"));
                    authorities.add(new SimpleGrantedAuthority("SCOPE_readwrite"));
                    if (principal.oauthScopes() != null && !principal.oauthScopes().isBlank()) {
                        Arrays.stream(principal.oauthScopes().trim().split("\\s+"))
                                .filter(OAuthSsoService.OAUTH_RESOURCES::contains)
                                .distinct()
                                .forEach(resource -> authorities.add(
                                        new SimpleGrantedAuthority("RES_" + resource)));
                    }
                } else {
                    // 网页端登录用户拥有全部读写权限与全部数据范围。
                    authorities.add(new SimpleGrantedAuthority("SCOPE_read"));
                    authorities.add(new SimpleGrantedAuthority("SCOPE_write"));
                    authorities.add(new SimpleGrantedAuthority("SCOPE_readwrite"));
                    // 网页登录态专属标记：账号级高敏感接口（授权码管理等）只允许网页登录，
                    // 扩展授权码即便拥有全部数据范围也不能自行创建/读取/删除授权码。
                    authorities.add(new SimpleGrantedAuthority("SESSION_WEB"));
                    java.util.Set<String> webResources = new java.util.LinkedHashSet<>();
                    webResources.addAll(AccessTokenService.ALL_RESOURCES);
                    webResources.addAll(OAuthSsoService.OAUTH_RESOURCES);
                    // 个人资料接口（/api/account/profile 等）仅网页登录态可用；
                    // 授权码 / OAuth 单点登录范围不包含 profile，但网页用户必须保留该范围。
                    webResources.add("profile");
                    for (String resource : webResources) {
                        authorities.add(new SimpleGrantedAuthority("RES_" + resource));
                    }
                    // Redis 权限映射为 ROLE_* 权限。
                    for (String permission : permissions) {
                        if (permission != null && !permission.isBlank()) {
                            authorities.add(new SimpleGrantedAuthority("ROLE_" + permission.trim()));
                        }
                    }
                    if (permissions.isEmpty()) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + principal.role()));
                    }
                }
                // 用户名与角色以 Redis 会话为准（与权限保持一致）。
                AuthPrincipal authenticated = new AuthPrincipal(
                        session.getUserId(), session.getTenantId(), session.getUsername(),
                        session.getDisplayName(),
                        permissions.isEmpty() ? principal.role()
                                : PermissionService.roleOf(permissions),
                        principal.sessionId(), principal.oauthSessionId(), principal.tokenId(),
                        principal.expiresAt(), principal.oauthScopes());
                bind(authenticated, token, authorities, !oauth);
            } else if (sessionService.degraded()) {
                // Redis 异常冷却期间无法确认会话是否仍然有效：
                // 返回 503 表示服务暂时不可用，而不是误导用户“未登录”。
                writeUnavailable(response);
                return false;
            }
            return true;
        } catch (JwtException | IllegalArgumentException exception) {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
            return true;
        }
    }

    private boolean authenticateAccessToken(String token, HttpServletRequest request,
                                            HttpServletResponse response) throws IOException {
        // 校验接口本身用请求体中的 code，不需要把授权码当作登录态。
        if (request.getRequestURI().startsWith("/api/tokens/validate")) {
            return true;
        }
        AccessTokenService.TokenAuth auth = accessTokenService.authenticate(token);
        if (auth == null) {
            return true;
        }
        // 维护期间普通账号的授权码请求一律拒绝；管理员权限与 TESTER 正常放行。
        if (maintenanceService.isActive() && !maintenanceService.isExempt(
                permissionService.permissionsOf(auth.user().getId()))) {
            writeMaintenance(response);
            return false;
        }
        if (banService.isBanned(auth.user())) {
            String message = banService.message(auth.user());
            writeBanned(response, message == null ? "该账号已被封禁" : message);
            return false;
        }
        AuthPrincipal principal = new AuthPrincipal(
                auth.user().getId(), auth.user().getTenantId(), auth.user().getUsername(),
                auth.user().getDisplayName(), auth.user().getRole(),
                "token:" + auth.token().getId());
        // 授权码不再区分只读 / 只写 / 读写，统一授予读写范围；由 RES_* 数据范围控制可访问模块。
        // 不授予 ROLE_*，避免扩展授权码访问管理员接口。旧授权码的兼容映射已在 resources() 中完成。
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("SCOPE_readwrite"));
        for (String resource : accessTokenService.resources(auth.token())) {
            authorities.add(new SimpleGrantedAuthority("RES_" + resource));
        }
        bind(principal, token, authorities, false);
        return true;
    }

    private void bind(AuthPrincipal principal, String credentials,
                      List<GrantedAuthority> scopes, boolean addRole) {
        List<GrantedAuthority> authorities = new ArrayList<>(scopes);
        if (addRole) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + principal.role()));
        }
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(principal, credentials, authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        TenantContext.set(principal.tenantId());
    }

    private void writeBanned(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        String safe = message == null ? "该账号已被封禁" : message;
        response.getWriter().write(JsonUtils.toJson(
                Result.error(HttpServletResponse.SC_FORBIDDEN,
                        // 动态封禁说明按错误码键匹配翻译；无对应翻译时回退原文。
                        MessageUtils.get(ErrorMessage.ACCOUNT_BANNED, safe))));
    }

    private void writeUnavailable(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(JsonUtils.toJson(Result.error(
                HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                MessageUtils.get(ErrorMessage.SERVICE_UNAVAILABLE, "服务暂时不可用，请稍后重试"))));
    }

    /** 维护模式下返回 503，并带上维护原因与预计恢复时间。 */
    private void writeMaintenance(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        String message = maintenanceService.message();
        response.getWriter().write(JsonUtils.toJson(Result.error(
                HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                message == null || message.isBlank()
                        ? "系统维护中，请稍后再试" : message)));
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null) {
            String value = header.trim();
            if (!value.regionMatches(true, 0, "Bearer ", 0, 7)) {
                return null;
            }
            String token = value.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        // 浏览器 EventSource 无法设置 Authorization 请求头，仅通知 SSE 流允许通过 token 查询参数认证。
        String uri = request.getRequestURI();
        if (uri != null && uri.endsWith("/api/notifications/stream")) {
            String token = request.getParameter("token");
            if (token != null && !token.isBlank()) {
                return token.trim();
            }
        }
        return null;
    }
}
