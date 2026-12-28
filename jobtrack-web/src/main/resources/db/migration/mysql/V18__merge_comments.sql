-- 合并分享页评论与招聘会公开页评论为统一评论表：
-- target_type 区分评论归属类型（share_link / job_fair），target_id 保存关联业务记录 ID。
CREATE TABLE IF NOT EXISTS comment_record (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id VARCHAR(50) NOT NULL,
    parent_id VARCHAR(50) NULL,
    user_id VARCHAR(50) NULL,
    nickname VARCHAR(128) NULL,
    contact VARCHAR(128) NULL,
    content VARCHAR(1000) NOT NULL,
    anonymous TINYINT(1) NOT NULL DEFAULT 0,
    likes BIGINT NOT NULL DEFAULT 0,
    dislikes BIGINT NOT NULL DEFAULT 0,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_comment_record_target (tenant_id, target_type, target_id, created_at),
    KEY idx_comment_record_parent (parent_id, created_at),
    KEY idx_comment_record_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 迁移分享页评论：目标类型 share_link，目标 ID 为 share_link.id。
INSERT INTO comment_record (
    id, tenant_id, target_type, target_id, parent_id, user_id, nickname, contact,
    content, anonymous, likes, dislikes, enabled, created_at
)
SELECT
    id, tenant_id, 'share_link', share_link_id, parent_id, user_id, nickname, contact,
    content, CASE WHEN user_id IS NULL THEN 1 ELSE 0 END,
    likes, dislikes, enabled, created_at
FROM share_comment;

-- 迁移招聘会公开页评论：目标类型 job_fair，目标 ID 为 job_fair.id。
INSERT INTO comment_record (
    id, tenant_id, target_type, target_id, parent_id, user_id, nickname, contact,
    content, anonymous, likes, dislikes, enabled, created_at
)
SELECT
    id, tenant_id, 'job_fair', job_fair_id, parent_id, user_id, nickname, contact,
    content, CASE WHEN anonymous = 1 THEN 1 ELSE 0 END,
    likes, dislikes, enabled, created_at
FROM job_fair_comment;

DROP TABLE IF EXISTS share_comment;
DROP TABLE IF EXISTS job_fair_comment;
