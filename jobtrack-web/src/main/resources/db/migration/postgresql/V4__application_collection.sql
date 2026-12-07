-- 投递集：把多条投递聚合为一个可分享的只读集合。
-- 投递集本身的对外分享仍复用 share_link 表，通过 share_type / collection_id 区分。
CREATE TABLE IF NOT EXISTS application_collection (
    id VARCHAR(50) PRIMARY KEY,
    tenant_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    is_public BOOLEAN NOT NULL DEFAULT TRUE,
    access_password VARCHAR(16),
    allow_comment BOOLEAN NOT NULL DEFAULT TRUE,
    allow_anonymous_comment BOOLEAN NOT NULL DEFAULT FALSE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    start_at TIMESTAMP NOT NULL,
    end_at TIMESTAMP NOT NULL,
    total_likes BIGINT NOT NULL DEFAULT 0,
    total_dislikes BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT uk_application_collection_request UNIQUE (request_id)
);
CREATE INDEX IF NOT EXISTS idx_application_collection_tenant
    ON application_collection (tenant_id, created_at);

-- 投递集与投递的父子关系表：同一投递集内同一条投递只允许出现一次。
CREATE TABLE IF NOT EXISTS application_collection_item (
    id VARCHAR(50) PRIMARY KEY,
    tenant_id VARCHAR(50) NOT NULL,
    collection_id VARCHAR(50) NOT NULL,
    application_id VARCHAR(50) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP,
    CONSTRAINT uk_application_collection_item UNIQUE (collection_id, application_id)
);
CREATE INDEX IF NOT EXISTS idx_application_collection_item_collection
    ON application_collection_item (collection_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_application_collection_item_application
    ON application_collection_item (application_id);

-- 分享链接同时承载单条投递与投递集：
-- share_type = application / collection；application_id 可为空，collection_id 指向投递集。
ALTER TABLE share_link ALTER COLUMN application_id DROP NOT NULL;
ALTER TABLE share_link ADD COLUMN IF NOT EXISTS share_type VARCHAR(16) NOT NULL DEFAULT 'application';
ALTER TABLE share_link ADD COLUMN IF NOT EXISTS collection_id VARCHAR(50);
CREATE INDEX IF NOT EXISTS idx_share_link_collection ON share_link (tenant_id, collection_id);
