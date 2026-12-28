-- 将投递集父表 application_collection 合并进 share_link：
-- share_link 自身通过 share_type = collection 表示投递集，name 保存投递集名称，
-- application_collection_item.collection_id 改为关联 share_link.id（投递集记录）。
ALTER TABLE share_link ADD COLUMN IF NOT EXISTS name VARCHAR(128);

UPDATE share_link l
SET name = c.name,
    request_id = COALESCE(l.request_id, c.request_id)
FROM application_collection c
WHERE l.collection_id = c.id;

-- 尚未生成分享记录的投递集：直接以原投递集 ID 作为 share_link 主键迁移。
INSERT INTO share_link (
    id, tenant_id, share_uuid, request_id, share_type, name, application_id, collection_id,
    is_public, access_password, allow_comment, allow_anonymous_comment, enabled,
    start_at, end_at, total_likes, total_dislikes, created_at, updated_at
)
SELECT
    c.id, c.tenant_id,
    md5(random()::text || clock_timestamp()::text || c.id),
    c.request_id, 'collection', c.name, NULL, c.id,
    c.is_public, c.access_password, c.allow_comment, c.allow_anonymous_comment, c.enabled,
    c.start_at, c.end_at, c.total_likes, c.total_dislikes, c.created_at, c.updated_at
FROM application_collection c
WHERE NOT EXISTS (SELECT 1 FROM share_link l WHERE l.collection_id = c.id)
  AND NOT EXISTS (SELECT 1 FROM share_link existing WHERE existing.id = c.id);

-- 子项改挂到对应的 share_link 投递集记录。
UPDATE application_collection_item i
SET collection_id = l.id
FROM application_collection c
JOIN share_link l ON l.collection_id = c.id
WHERE i.collection_id = c.id;

DROP INDEX IF EXISTS idx_share_link_collection;
ALTER TABLE share_link DROP COLUMN IF EXISTS collection_id;
DROP TABLE IF EXISTS application_collection;
CREATE INDEX IF NOT EXISTS idx_share_link_type ON share_link (tenant_id, share_type);
