-- OAuth 2.1 授权应用：管理员可管理接入单点登录的应用（业务 ID 即 OAuth client_id）。
-- 应用图片使用 AES-256-GCM 加密后保存到 S3 兼容对象存储，数据库仅保存对象 key 与元数据。
CREATE TABLE IF NOT EXISTS oauth_client_app (
    id VARCHAR(50) NOT NULL PRIMARY KEY,
    business_id VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    name_i18n TEXT NOT NULL,
    redirect_uris TEXT,
    scopes VARCHAR(1000),
    sort_order INT NOT NULL DEFAULT 0,
    image_key VARCHAR(255),
    image_extension VARCHAR(16),
    image_content_type VARCHAR(64),
    image_size BIGINT,
    image_original_name VARCHAR(255),
    created_by VARCHAR(50),
    updated_by VARCHAR(50),
    created_at TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT uk_oauth_client_app_business UNIQUE (business_id)
);
CREATE INDEX IF NOT EXISTS idx_oauth_client_app_enabled ON oauth_client_app (enabled, sort_order);
COMMENT ON TABLE oauth_client_app IS 'OAuth 2.1 授权应用：业务 ID 即 client_id，图片加密保存于 S3';
COMMENT ON COLUMN oauth_client_app.business_id IS '业务 ID，同时作为 OAuth client_id';
COMMENT ON COLUMN oauth_client_app.name_i18n IS '多语言名称 JSON 数组：[{"locale":"zh-CN","name":"..."}]';
COMMENT ON COLUMN oauth_client_app.image_key IS 'S3 加密图片对象 key';
