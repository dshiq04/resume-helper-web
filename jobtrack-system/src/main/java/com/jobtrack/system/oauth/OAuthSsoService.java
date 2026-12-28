package com.jobtrack.system.oauth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.util.FlexibleTimes;
import com.jobtrack.system.mapper.OAuthSsoSessionMapper;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.mapper.UserProfileMapper;
import com.jobtrack.system.pojo.po.OAuthSsoSession;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.pojo.vo.OAuthSsoSessionVO;
import com.jobtrack.system.pojo.vo.TokenValidationVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SessionInfo;
import com.jobtrack.system.security.SessionService;
import com.jobtrack.system.service.AccessTokenService;
import com.jobtrack.system.service.AvatarService;
import com.jobtrack.system.service.BanService;
import com.jobtrack.system.service.MaintenanceService;
import com.jobtrack.system.service.PermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsent;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * OAuth 2.1 单点登录会话与令牌服务。
 *
 * <p>访问令牌的签名、校验全部由 Spring Security Authorization Server 的
 * {@code JwtGenerator} / {@code JwtDecoder} 完成；本服务只负责：</p>
 * <ul>
 *   <li>在签发令牌时建立 Redis 登录会话与 OAuth 会话（TTL 与访问令牌一致），
 *       并记录到 oauth2_sso_session；</li>
 *   <li>每次请求校验 JWT 后核对 Redis 中的 OAuth 会话与 JWT ID（jti），
 *       确认令牌由本服务下发且未被单点登录管理退出；</li>
 *   <li>供浏览器扩展校验令牌并获取账号信息；</li>
 *   <li>供账户设置「单点登录管理」列出会话与退出单点登录（删除 OAuth 会话与登录会话，令牌立即失效）。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthSsoService {

    /** OAuth 2.1 扩展单点登录权限范围：与授权码可授权的数据范围保持一致。 */
    public static final List<String> OAUTH_RESOURCES = AccessTokenService.ALL_RESOURCES;

    public static final String STATUS_NORMAL = "NORMAL";
    public static final String STATUS_LOGOUT = "LOGOUT";

    private final OAuthSsoSessionMapper sessionMapper;
    private final OAuthSsoSessionStore sessionStore;
    private final SysUserMapper userMapper;
    private final UserProfileMapper profileMapper;
    private final AvatarService avatarService;
    private final PermissionService permissionService;
    private final SessionService sessionService;
    private final BanService banService;
    private final MaintenanceService maintenanceService;
    private final ObjectProvider<JwtDecoder> jwtDecoderProvider;
    private final ObjectProvider<OAuth2AuthorizationService> authorizationServiceProvider;
    private final ObjectProvider<OAuth2AuthorizationConsentService> consentServiceProvider;
    private final ObjectProvider<RegisteredClientRepository> registeredClientRepositoryProvider;

    /**
     * 由 Spring Security JwtGenerator 的 OAuth2TokenCustomizer 调用：
     * 在访问令牌签名前建立 Redis 会话与 OAuth 会话记录（TTL 与令牌过期时间一致）。
     */
    public OAuthSessionInfo createSessionForOAuth(SysUser user, String clientId, String clientName,
                                                  Set<String> scopes, String authorizationId,
                                                  String tokenId, Instant issuedAt, Instant expiresAt,
                                                  String ip, String userAgent) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiration = expiresAt.truncatedTo(ChronoUnit.SECONDS);
        Duration ttl = Duration.between(now, expiration);
        if (ttl.isZero() || ttl.isNegative()) {
            throw new IllegalStateException("OAuth access token TTL must be positive");
        }

        List<String> permissions = permissionService.permissionsOf(user.getId());
        if (permissions.isEmpty()) {
            permissionService.grant(user.getId(),
                    "USER".equalsIgnoreCase(user.getRole()) ? "USER" : user.getRole());
            permissions = permissionService.permissionsOf(user.getId());
        }
        String role = PermissionService.roleOf(permissions);
        SessionInfo info = new SessionInfo(user.getId(), user.getTenantId(),
                user.getUsername(), user.getDisplayName(), role, permissions);
        String sessionId = sessionService.create(info, ttl);

        String oauthSessionId = UUID.randomUUID().toString().replace("-", "");
        String scopeText = scopeText(scopes);
        OAuthSsoSessionStore.OAuthRedisRecord redisRecord = new OAuthSsoSessionStore.OAuthRedisRecord(
                sessionId, tokenId, user.getId(), clientId, expiration.toEpochMilli());
        if (!sessionStore.store(oauthSessionId, redisRecord, ttl)) {
            sessionService.delete(sessionId);
            throw new IllegalStateException("OAuth session could not be written to Redis");
        }

        LocalDateTime issuedLocal = LocalDateTime.ofInstant(
                issuedAt == null ? now : issuedAt, ZoneId.systemDefault());
        // refresh_token 换取新访问令牌时 authorizationId 不变：作废该授权下的旧会话，
        // 确保旧 access_token 立即失效且单点登录管理里不会残留多个活动会话。
        if (StringUtils.hasText(authorizationId)) {
            revokePreviousAuthorizationSessions(authorizationId, issuedLocal);
        }
        OAuthSsoSession entity = new OAuthSsoSession();
        entity.setId(oauthSessionId);
        entity.setTenantId(user.getTenantId());
        entity.setUserId(user.getId());
        entity.setSessionId(sessionId);
        entity.setAuthorizationId(authorizationId);
        entity.setClientId(clientId);
        entity.setClientName(clientName);
        entity.setScopes(scopeText);
        entity.setTokenId(tokenId);
        entity.setIp(truncate(ip, 64));
        entity.setUserAgent(truncate(userAgent, 512));
        entity.setCreatedAt(issuedLocal);
        entity.setLastUsedAt(issuedLocal);
        entity.setExpiresAt(LocalDateTime.ofInstant(expiration, ZoneId.systemDefault()));
        entity.setStatus(STATUS_NORMAL);
        try {
            sessionMapper.insert(entity);
        } catch (RuntimeException exception) {
            sessionStore.delete(oauthSessionId);
            sessionService.delete(sessionId);
            throw exception;
        }
        return new OAuthSessionInfo(sessionId, oauthSessionId, scopeText);
    }

    /**
     * 供 JWT 过滤器使用：令牌必须仍然存在于 Redis 的 OAuth 会话中且 jti 一致，
     * 证明该令牌由本服务签发且尚未被单点登录管理退出。
     */
    public OAuthSsoSessionStore.Validation validateForFilter(String oauthSessionId,
                                                             String sessionId, String tokenId) {
        return sessionStore.validate(oauthSessionId, sessionId, tokenId,
                System.currentTimeMillis());
    }

    /**
     * 供浏览器扩展校验单点登录令牌；JWT 使用 Spring Security JwtDecoder 校验签名与有效期，
     * 再校验 Redis 中的 OAuth 会话与登录会话。
     */
    public TokenValidationVO validateForExtension(String rawToken, String ip, String userAgent) {
        String token = rawToken == null ? "" : rawToken.trim();
        if (token.isEmpty()) {
            return TokenValidationVO.invalid("invalid");
        }
        JwtDecoder jwtDecoder = jwtDecoderProvider.getIfAvailable();
        if (jwtDecoder == null) {
            return TokenValidationVO.invalid("invalid");
        }
        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(token);
        } catch (Exception exception) {
            return TokenValidationVO.invalid("invalid");
        }
        String oauthSessionId = jwt.getClaimAsString("oauth_sid");
        String sessionId = jwt.getClaimAsString("sid");
        String tokenId = jwt.getId();
        Instant expiresAt = jwt.getExpiresAt();
        if (oauthSessionId == null || oauthSessionId.isBlank()
                || sessionId == null || sessionId.isBlank()
                || tokenId == null || expiresAt == null) {
            return TokenValidationVO.invalid("invalid");
        }
        Instant now = Instant.now();
        if (!expiresAt.isAfter(now)) {
            return TokenValidationVO.invalid("expired");
        }
        OAuthSsoSessionStore.Validation validation = validateForFilter(
                oauthSessionId, sessionId, tokenId);
        if (validation == OAuthSsoSessionStore.Validation.UNAVAILABLE) {
            throw BusinessException.unavailable("service_unavailable", "服务暂时不可用，请稍后重试");
        }
        if (validation != OAuthSsoSessionStore.Validation.VALID) {
            OAuthSsoSession record = sessionMapper.selectById(oauthSessionId);
            if (record != null && record.getRevokedAt() != null) {
                return TokenValidationVO.invalid("disabled", "单点登录会话已退出");
            }
            return TokenValidationVO.invalid("invalid");
        }
        Duration remaining = Duration.between(now, expiresAt);
        SessionInfo session = sessionService.resolve(sessionId, remaining);
        if (session == null) {
            return TokenValidationVO.invalid("invalid");
        }
        SysUser user = userMapper.selectById(session.getUserId());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())
                || "CANCELLED".equalsIgnoreCase(user.getStatus())) {
            return TokenValidationVO.invalid("disabled", "该账号已停用");
        }
        if (banService.isBanned(user)) {
            return TokenValidationVO.invalid("banned", banService.message(user));
        }
        if (maintenanceService.isActive()
                && !maintenanceService.isExempt(permissionService.permissionsOf(user.getId()))) {
            return TokenValidationVO.invalid("maintenance");
        }

        // 记录最近使用时间，供账户设置「单点登录管理」展示。
        OAuthSsoSession touch = new OAuthSsoSession();
        touch.setId(oauthSessionId);
        touch.setLastUsedAt(LocalDateTime.ofInstant(now, ZoneId.systemDefault()));
        sessionMapper.updateById(touch);

        TokenValidationVO result = new TokenValidationVO();
        result.setValid(true);
        result.setScope("readwrite");
        result.setResources(scopeResources(jwt.getClaimAsStringList("scope")));
        result.setExpiresOn(LocalDate.ofInstant(expiresAt, ZoneId.systemDefault()));
        result.setUserId(user.getId());
        result.setTenantId(user.getTenantId());
        result.setUsername(user.getUsername());
        result.setDisplayName(user.getDisplayName());
        UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(user.getId());
        if (profile != null) {
            result.setAvatarUrl(avatarService.url(user.getId(), profile.getAvatarUrl()));
        }
        return result;
    }

    /** 普通用户视角：分页查询当前账号在线中的 OAuth 单点登录会话，其他状态不可见。 */
    public PageResult<OAuthSsoSessionVO> listActiveForUser(String userId, int page, int pageSize) {
        return listPaged(userId, page, pageSize, true, null, null, null, null);
    }

    /** 管理员视角：分页查询指定用户的全部 OAuth 单点登录会话（含已退出、已过期）。 */
    public PageResult<OAuthSsoSessionVO> listAllForUser(String userId, int page, int pageSize) {
        return listAllForUser(userId, page, pageSize, null, null, null, null);
    }

    /**
     * 管理员视角：按应用/客户端、授权范围与登录时间筛选指定用户的全部单点登录会话。
     */
    public PageResult<OAuthSsoSessionVO> listAllForUser(String userId, int page, int pageSize,
                                                        List<String> clientIds,
                                                        List<String> scopes,
                                                        String from, String to) {
        return listPaged(userId, page, pageSize, false, clientIds, scopes,
                parseTime(from, false), parseTime(to, true));
    }

    private PageResult<OAuthSsoSessionVO> listPaged(String userId, int page, int pageSize,
                                                    boolean onlyActive,
                                                    List<String> clientIds,
                                                    List<String> scopes,
                                                    LocalDateTime from,
                                                    LocalDateTime to) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        Set<String> clientFilter = normalizeFilter(clientIds);
        Set<String> scopeFilter = normalizeFilter(scopes);
        List<OAuthSsoSession> records = sessionMapper.selectList(
                Wrappers.<OAuthSsoSession>lambdaQuery()
                        .eq(OAuthSsoSession::getUserId, userId)
                        .orderByDesc(OAuthSsoSession::getCreatedAt));
        Instant now = Instant.now();
        List<OAuthSsoSessionVO> views = new ArrayList<>();
        for (OAuthSsoSession record : records) {
            if (!clientFilter.isEmpty() && !clientFilter.contains(record.getClientId())) {
                continue;
            }
            if (!scopeFilter.isEmpty()) {
                List<String> sessionScopes = splitScopes(record.getScopes());
                if (sessionScopes.stream().noneMatch(scopeFilter::contains)) {
                    continue;
                }
            }
            if (from != null && (record.getCreatedAt() == null
                    || record.getCreatedAt().isBefore(from))) {
                continue;
            }
            if (to != null && (record.getCreatedAt() == null
                    || record.getCreatedAt().isAfter(to))) {
                continue;
            }
            OAuthSsoSessionVO view = toView(record, now);
            if (onlyActive && !view.isActive()) {
                continue;
            }
            views.add(view);
        }
        int fromIndex = Math.min((safePage - 1) * safeSize, views.size());
        int toIndex = Math.min(fromIndex + safeSize, views.size());
        return PageResult.of(new ArrayList<>(views.subList(fromIndex, toIndex)), views.size(),
                safePage, safeSize);
    }

    private Set<String> normalizeFilter(List<String> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        java.util.LinkedHashSet<String> result = new java.util.LinkedHashSet<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            for (String part : value.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    result.add(trimmed);
                }
            }
        }
        return result;
    }

    private LocalDateTime parseTime(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        LocalDateTime parsed = FlexibleTimes.parse(value);
        if (endOfDay && value.length() == 10) {
            return parsed.toLocalDate().atTime(23, 59, 59);
        }
        return parsed;
    }

    private OAuthSsoSessionVO toView(OAuthSsoSession record, Instant now) {
        OAuthSsoSessionVO vo = new OAuthSsoSessionVO();
        vo.setId(record.getId());
        vo.setClientId(record.getClientId());
        vo.setClientName(record.getClientName());
        vo.setScopes(splitScopes(record.getScopes()));
        vo.setIp(record.getIp());
        vo.setUserAgent(record.getUserAgent());
        vo.setCreatedAt(record.getCreatedAt());
        vo.setLastUsedAt(record.getLastUsedAt());
        vo.setExpiresAt(record.getExpiresAt());
        vo.setRevokedAt(record.getRevokedAt());
        boolean loggedOut = record.getRevokedAt() != null
                || STATUS_LOGOUT.equalsIgnoreCase(record.getStatus());
        boolean expired = record.getExpiresAt() != null
                && record.getExpiresAt().atZone(ZoneId.systemDefault()).toInstant().isBefore(now);
        boolean active = !loggedOut && !expired && sessionStore.exists(record.getId());
        vo.setActive(active);
        vo.setStatus(active ? "ACTIVE" : loggedOut ? "REVOKED" : expired ? "EXPIRED" : "REVOKED");
        return vo;
    }

    /** 管理员删除单点登录会话记录：先清理在线会话/令牌/授权记录，再删除数据库记录。 */
    public void deleteForAdmin(String userId, String sessionId) {
        OAuthSsoSession record = sessionMapper.selectById(sessionId);
        if (record == null || !record.getUserId().equals(userId)) {
            throw BusinessException.notFound("oauth_session_not_found", "单点登录会话不存在");
        }
        removeRuntimeSession(record);
        sessionMapper.deleteById(sessionId);
    }

    /** 管理员退出指定用户的单点登录会话：效果与普通用户退出登录一致，保留已退出记录。 */
    public void logoutForAdmin(String userId, String sessionId) {
        OAuthSsoSession record = sessionMapper.selectById(sessionId);
        if (record == null || !record.getUserId().equals(userId)) {
            throw BusinessException.notFound("oauth_session_not_found", "单点登录会话不存在");
        }
        OAuthSsoSession update = new OAuthSsoSession();
        update.setId(sessionId);
        update.setRevokedAt(LocalDateTime.ofInstant(Instant.now(), ZoneId.systemDefault()));
        update.setStatus(STATUS_LOGOUT);
        sessionMapper.updateById(update);
        removeRuntimeSession(record);
    }

    /** 管理员批量退出指定用户的单点登录会话：仅处理仍未退出的会话，保留已退出记录。 */
    @Transactional
    public int logoutBatchForAdmin(String userId, List<String> sessionIds) {
        List<OAuthSsoSession> records = ownedSessions(userId, sessionIds);
        int count = 0;
        for (OAuthSsoSession record : records) {
            boolean loggedOut = record.getRevokedAt() != null
                    || STATUS_LOGOUT.equalsIgnoreCase(record.getStatus());
            if (loggedOut) {
                continue;
            }
            OAuthSsoSession update = new OAuthSsoSession();
            update.setId(record.getId());
            update.setRevokedAt(LocalDateTime.ofInstant(Instant.now(), ZoneId.systemDefault()));
            update.setStatus(STATUS_LOGOUT);
            sessionMapper.updateById(update);
            removeRuntimeSession(record);
            count++;
        }
        return count;
    }

    /** 管理员批量删除指定用户的单点登录会话记录：在线会话同时作废令牌。 */
    @Transactional
    public int deleteBatchForAdmin(String userId, List<String> sessionIds) {
        List<OAuthSsoSession> records = ownedSessions(userId, sessionIds);
        for (OAuthSsoSession record : records) {
            removeRuntimeSession(record);
            sessionMapper.deleteById(record.getId());
        }
        return records.size();
    }

    /** 查询属于指定用户且存在于数据库中的会话，忽略不属于该用户或不存在的 ID。 */
    private List<OAuthSsoSession> ownedSessions(String userId, List<String> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return List.of();
        }
        List<String> ids = sessionIds.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return sessionMapper.selectList(Wrappers.<OAuthSsoSession>lambdaQuery()
                .eq(OAuthSsoSession::getUserId, userId)
                .in(OAuthSsoSession::getId, ids));
    }

    /**
     * 网页端退出登录时，作废该用户全部未退出的 OAuth 2.1 单点登录会话。
     */
    public void revokeAllForUser(AuthPrincipal principal) {
        if (principal == null || principal.id() == null) {
            return;
        }
        List<OAuthSsoSession> records = sessionMapper.selectList(
                Wrappers.<OAuthSsoSession>lambdaQuery()
                        .eq(OAuthSsoSession::getUserId, principal.id())
                        .isNull(OAuthSsoSession::getRevokedAt));
        for (OAuthSsoSession record : records) {
            if (STATUS_LOGOUT.equalsIgnoreCase(record.getStatus())) {
                continue;
            }
            try {
                revoke(principal, record.getId());
            } catch (RuntimeException exception) {
                log.warn("清理 OAuth 单点登录会话失败 id={}: {}", record.getId(), exception.getMessage());
            }
        }
    }

    /**
     * 退出指定单点登录会话：删除 Redis 中的 OAuth 会话 ID 与登录会话，令牌立即失效；
     * 同时清理 Spring Authorization Server 的授权记录与授权确认，下一次登录会重新询问授权。
     */
    public void revoke(AuthPrincipal principal, String id) {
        OAuthSsoSession record = sessionMapper.selectById(id);
        if (record == null || principal == null
                || !principal.id().equals(record.getUserId())
                || !principal.tenantId().equals(record.getTenantId())) {
            throw BusinessException.notFound("oauth_session_not_found", "单点登录会话不存在");
        }
        OAuthSsoSession update = new OAuthSsoSession();
        update.setId(id);
        update.setRevokedAt(LocalDateTime.ofInstant(Instant.now(), ZoneId.systemDefault()));
        update.setStatus(STATUS_LOGOUT);
        sessionMapper.updateById(update);

        removeRuntimeSession(record);
    }

    /** 删除 Redis 中的 OAuth 会话与登录会话，并清理授权服务器授权记录与授权确认。 */
    private void removeRuntimeSession(OAuthSsoSession record) {
        List<OAuthSsoSession> related = StringUtils.hasText(record.getAuthorizationId())
                ? sessionMapper.selectList(Wrappers.<OAuthSsoSession>lambdaQuery()
                        .eq(OAuthSsoSession::getAuthorizationId, record.getAuthorizationId()))
                : List.of(record);
        if (related.isEmpty()) {
            related = List.of(record);
        }
        for (OAuthSsoSession item : related) {
            sessionStore.delete(item.getId());
            if (StringUtils.hasText(item.getSessionId())) {
                sessionService.delete(item.getSessionId());
            }
        }

        OAuth2AuthorizationService authorizationService = authorizationServiceProvider.getIfAvailable();
        if (authorizationService != null && record.getAuthorizationId() != null) {
            var authorization = authorizationService.findById(record.getAuthorizationId());
            if (authorization != null) {
                authorizationService.remove(authorization);
            }
        }
        OAuth2AuthorizationConsentService consentService = consentServiceProvider.getIfAvailable();
        RegisteredClientRepository clientRepository = registeredClientRepositoryProvider.getIfAvailable();
        if (consentService != null && clientRepository != null && record.getClientId() != null) {
            RegisteredClient client = clientRepository.findByClientId(record.getClientId());
            if (client != null) {
                OAuth2AuthorizationConsent consent = consentService.findById(
                        client.getId(), record.getUserId());
                if (consent != null) {
                    consentService.remove(consent);
                }
            }
        }
    }

    private void revokePreviousAuthorizationSessions(String authorizationId,
                                                     LocalDateTime revokedAt) {
        List<OAuthSsoSession> previous = sessionMapper.selectList(
                Wrappers.<OAuthSsoSession>lambdaQuery()
                        .eq(OAuthSsoSession::getAuthorizationId, authorizationId)
                        .isNull(OAuthSsoSession::getRevokedAt));
        for (OAuthSsoSession old : previous) {
            OAuthSsoSession update = new OAuthSsoSession();
            update.setId(old.getId());
            update.setRevokedAt(revokedAt);
            update.setStatus(STATUS_LOGOUT);
            sessionMapper.updateById(update);
            sessionStore.delete(old.getId());
            if (StringUtils.hasText(old.getSessionId())) {
                sessionService.delete(old.getSessionId());
            }
        }
        if (!previous.isEmpty()) {
            log.info("刷新令牌签发新访问令牌，已作废旧单点登录会话 {} 个", previous.size());
        }
    }

    public static String scopeText(Set<String> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            return "";
        }
        return String.join(" ", scopes.stream().sorted().toList());
    }

    private List<String> scopeResources(List<String> scopes) {
        List<String> scopeList = scopes == null ? List.of() : scopes;
        List<String> resources = new ArrayList<>();
        for (String resource : OAUTH_RESOURCES) {
            if (scopeList.contains(resource)) {
                resources.add(resource);
            }
        }
        return resources;
    }

    private List<String> splitScopes(String scopes) {
        if (scopes == null || scopes.isBlank()) {
            return List.of();
        }
        return Arrays.stream(scopes.trim().split("\\s+"))
                .filter(item -> !item.isBlank())
                .distinct()
                .toList();
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    public record OAuthSessionInfo(String sessionId, String oauthSessionId, String scopeText) {
    }
}
