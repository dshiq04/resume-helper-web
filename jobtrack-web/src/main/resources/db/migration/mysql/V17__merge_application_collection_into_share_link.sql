-- 将投递集父表 application_collection 合并进 share_link：
-- share_link 自身通过 share_type = collection 表示投递集，name 保存投递集名称，
-- application_collection_item.collection_id 改为关联 share_link.id（投递集记录）。
ALTER TABLE share_link
    ADD COLUMN name VARCHAR(128) NULL AFTER share_type;

-- 已有分享记录的投递集：把名称与创建请求标识补到 share_link 上，
-- 访问规则、有效期、启用状态与赞踩计数以正在对外生效的 share_link 为准。
UPDATE share_link l
JOIN application_collection c ON l.collection_id = c.id
SET l.name = c.name,
    l.request_id = COALESCE(l.request_id, c.request_id);

-- 尚未生成分享记录的投递集：直接以原投递集 ID 作为 share_link 主键迁移。
INSERT INTO share_link (
    id, tenant_id, share_uuid, request_id, share_type, name, application_id, collection_id,
    is_public, access_password, allow_comment, allow_anonymous_comment, enabled,
    start_at, end_at, total_likes, total_dislikes, created_at, updated_at
)
SELECT
    c.id, c.tenant_id, UUID(), c.request_id, 'collection', c.name, NULL, c.id,
    c.is_public, c.access_password, c.allow_comment, c.allow_anonymous_comment, c.enabled,
    c.start_at, c.end_at, c.total_likes, c.total_dislikes, c.created_at, c.updated_at
FROM application_collection c
LEFT JOIN share_link l ON l.collection_id = c.id
LEFT JOIN share_link existing ON existing.id = c.id
WHERE l.id IS NULL AND existing.id IS NULL;

-- 子项改挂到对应的 share_link 投递集记录。
UPDATE application_collection_item i
JOIN application_collection c ON i.collection_id = c.id
JOIN share_link l ON l.collection_id = c.id
SET i.collection_id = l.id;

ALTER TABLE share_link
    DROP INDEX idx_share_link_collection,
    DROP COLUMN collection_id;

DROP TABLE IF EXISTS application_collection;

CREATE INDEX idx_share_link_type
    ON share_link (tenant_id, share_type);
