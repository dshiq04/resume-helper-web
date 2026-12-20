package com.jobtrack.system.security;

import java.time.Instant;

/**
 * 写入 SecurityContext 的当前登录用户快照。
 * sessionId 对应 SessionService 中的在线会话。
 *
 * <p>通过 OAuth 2.1 单点登录签发的令牌还会携带 oauthSessionId 与标准 JWT ID（tokenId），
 * 服务端会同时在 Redis 校验该 OAuth 会话与令牌标识是否存在（用于单点登录管理与退出后立即失效）。
 * 普通网页登录令牌这些字段为空。</p>
 */
public record AuthPrincipal(
        String id,
        String tenantId,
        String username,
        String displayName,
        String role,
        String sessionId,
        String oauthSessionId,
        String tokenId,
        Instant expiresAt,
        String oauthScopes) {

    /** 兼容普通登录令牌 / 授权码认证的构造方式。 */
    public AuthPrincipal(String id, String tenantId, String username,
                         String displayName, String role, String sessionId) {
        this(id, tenantId, username, displayName, role, sessionId, null, null, null, null);
    }

    /** 是否为 OAuth 2.1 单点登录签发的令牌。 */
    public boolean oauth() {
        return oauthSessionId != null && !oauthSessionId.isBlank();
    }
}
