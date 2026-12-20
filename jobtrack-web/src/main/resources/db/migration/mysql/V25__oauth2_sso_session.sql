-- OAuth 2.1 单点登录会话：记录每次扩展单点登录会话，便于账户设置中查看与退出。
-- 令牌是否有效以 Redis 中的 OAuth 会话键与登录会话键为准，本表用于管理页展示与审计。
CREATE TABLE IF NOT EXISTS oauth2_sso_session (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    session_id VARCHAR(64) NOT NULL,
    authorization_id VARCHAR(128) NULL,
    client_id VARCHAR(128) NOT NULL,
    client_name VARCHAR(128) NULL,
    scopes VARCHAR(512) NULL,
    token_hash VARCHAR(128) NULL,
    ip VARCHAR(64) NULL,
    user_agent VARCHAR(512) NULL,
    created_at DATETIME NULL,
    last_used_at DATETIME NULL,
    expires_at DATETIME NOT NULL,
    revoked_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_oauth2_sso_user (user_id),
    KEY idx_oauth2_sso_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
