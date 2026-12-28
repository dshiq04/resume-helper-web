package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * OAuth 2.1 单点登录会话记录。
 *
 * <p>一条记录对应一次扩展单点登录（一次令牌签发）。退出单点登录时会同步删除
 * Redis 中的 OAuth 会话与登录会话，使该访问令牌立即失效。</p>
 */
@Data
@TableName("oauth2_sso_session")
public class OAuthSsoSession {

    @TableId(type = IdType.INPUT)
    private String id;

    private String tenantId;

    private String userId;

    /** Redis 登录会话 ID，与 JWT 的 sid 声明一致。 */
    private String sessionId;

    /** Spring Authorization Server 中的授权记录 ID，退出时可同步移除。 */
    private String authorizationId;

    private String clientId;

    private String clientName;

    /** 空格分隔的授权范围。 */
    private String scopes;

    /** 访问令牌的标准 JWT ID（jti），用于在 Redis 中核对令牌是否由本服务签发。 */
    private String tokenId;

    private String ip;

    private String userAgent;

    private LocalDateTime createdAt;

    private LocalDateTime lastUsedAt;

    private LocalDateTime expiresAt;

    private LocalDateTime revokedAt;

    /** 会话状态：NORMAL 正常 / LOGOUT 已退出。 */
    private String status;
}
