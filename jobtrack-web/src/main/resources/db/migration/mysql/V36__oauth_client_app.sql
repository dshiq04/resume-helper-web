-- OAuth 2.1 授权应用：管理员可管理接入单点登录的应用（业务 ID 即 OAuth client_id）。
-- 应用图片使用 AES-256-GCM 加密后保存到 S3 兼容对象存储，数据库仅保存对象 key 与元数据。
CREATE TABLE IF NOT EXISTS oauth_client_app (
    id VARCHAR(50) NOT NULL,
    business_id VARCHAR(100) NOT NULL COMMENT '业务 ID，同时作为 OAuth client_id',
    enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
    name_i18n LONGTEXT NOT NULL COMMENT '多语言名称 JSON 数组：[{"locale":"zh-CN","name":"..."}]',
    redirect_uris TEXT NULL COMMENT '允许的回调地址 JSON 数组',
    scopes VARCHAR(1000) NULL COMMENT '授权范围，空格分隔',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序值，越小越靠前',
    image_key VARCHAR(255) NULL COMMENT 'S3 加密图片对象 key',
    image_extension VARCHAR(16) NULL COMMENT '图片扩展名',
    image_content_type VARCHAR(64) NULL COMMENT '图片真实 MIME',
    image_size BIGINT NULL COMMENT '图片原始字节大小',
    image_original_name VARCHAR(255) NULL COMMENT '图片原始文件名',
    created_by VARCHAR(50) NULL COMMENT '创建人用户 ID',
    updated_by VARCHAR(50) NULL COMMENT '最后修改人用户 ID',
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_oauth_client_app_business (business_id),
    KEY idx_oauth_client_app_enabled (enabled, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
