package com.jobtrack.system.pojo.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * OAuth 2.1 单点登录会话视图，供账户设置「单点登录管理」展示。
 */
@Data
public class OAuthSsoSessionVO {

    private String id;

    private String clientId;

    private String clientName;

    private List<String> scopes;

    private String ip;

    private String userAgent;

    private LocalDateTime createdAt;

    private LocalDateTime lastUsedAt;

    private LocalDateTime expiresAt;

    private LocalDateTime revokedAt;

    /** 当前是否仍然有效：未退出、未过期且 Redis 中 OAuth 会话仍然存在。 */
    private boolean active;

    /** ACTIVE / REVOKED / EXPIRED。 */
    private String status;
}
