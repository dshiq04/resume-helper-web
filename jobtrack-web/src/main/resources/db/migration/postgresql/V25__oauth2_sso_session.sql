-- OAuth 2.1 单点登录会话：记录每次扩展单点登录会话，便于账户设置中查看与退出。
-- 令牌是否有效以 Redis 中的 OAuth 会话键与登录会话键为准，本表用于管理页展示与审计。
CREATE TABLE IF NOT EXISTS oauth2_sso_session (
    id VARCHAR(64) PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    session_id VARCHAR(64) NOT NULL,
    authorization_id VARCHAR(128),
    client_id VARCHAR(128) NOT NULL,
    client_name VARCHAR(128),
    scopes VARCHAR(512),
    token_hash VARCHAR(128),
    ip VARCHAR(64),
    user_agent VARCHAR(512),
    created_at TIMESTAMP,
    last_used_at TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    revoked_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_oauth2_sso_user ON oauth2_sso_session (user_id);
CREATE INDEX IF NOT EXISTS idx_oauth2_sso_session ON oauth2_sso_session (session_id);
