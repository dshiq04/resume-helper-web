-- 投递集：把多条投递聚合为一个可分享的只读集合。
-- 投递集本身的对外分享仍复用 share_link 表，通过 share_type / collection_id 区分。
CREATE TABLE IF NOT EXISTS application_collection (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    is_public TINYINT(1) NOT NULL DEFAULT 1,
    access_password VARCHAR(16) NULL,
    allow_comment TINYINT(1) NOT NULL DEFAULT 1,
    allow_anonymous_comment TINYINT(1) NOT NULL DEFAULT 0,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    total_likes BIGINT NOT NULL DEFAULT 0,
    total_dislikes BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_application_collection_request (request_id),
    KEY idx_application_collection_tenant (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 投递集与投递的父子关系表：同一投递集内同一条投递只允许出现一次。
CREATE TABLE IF NOT EXISTS application_collection_item (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    collection_id VARCHAR(50) NOT NULL,
    application_id VARCHAR(50) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_application_collection_item (collection_id, application_id),
    KEY idx_application_collection_item_collection (collection_id, sort_order),
    KEY idx_application_collection_item_application (application_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 分享链接同时承载单条投递与投递集：
-- share_type = application / collection；application_id 可为空，collection_id 指向投递集。
ALTER TABLE share_link
    MODIFY COLUMN application_id VARCHAR(50) NULL;

ALTER TABLE share_link
    ADD COLUMN share_type VARCHAR(16) NOT NULL DEFAULT 'application' AFTER share_uuid;

ALTER TABLE share_link
    ADD COLUMN collection_id VARCHAR(50) NULL AFTER application_id;

ALTER TABLE share_link
    ADD KEY idx_share_link_collection (tenant_id, collection_id);
