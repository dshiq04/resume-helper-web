-- 一个投递条目只能生成一条分享链接：
-- 先清理历史上同一投递下的重复分享链接（保留启用中优先、创建最早的一条），
-- 再通过 (tenant_id, application_id) 唯一索引兜底；投递集记录的 application_id 为 NULL，不受影响。
CREATE TEMPORARY TABLE tmp_share_link_dupes (
    id VARCHAR(50) NOT NULL PRIMARY KEY
);

INSERT INTO tmp_share_link_dupes (id)
SELECT id FROM (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY tenant_id, application_id
               ORDER BY CASE WHEN enabled = 1 THEN 0 ELSE 1 END, created_at ASC, id ASC
           ) AS rn
    FROM share_link
    WHERE share_type = 'application' AND application_id IS NOT NULL
) ranked
WHERE rn > 1;

CREATE TEMPORARY TABLE tmp_share_comment_dupes (
    id VARCHAR(50) NOT NULL PRIMARY KEY
);

INSERT INTO tmp_share_comment_dupes (id)
SELECT c.id
FROM comment_record c
JOIN tmp_share_link_dupes d
  ON c.target_type = 'share_link' AND c.target_id = d.id;

DELETE FROM share_reaction
WHERE (target_type = 'comment' AND target_id IN (SELECT id FROM tmp_share_comment_dupes))
   OR (target_type = 'link' AND target_id IN (SELECT id FROM tmp_share_link_dupes));

DELETE FROM comment_record
WHERE id IN (SELECT id FROM tmp_share_comment_dupes);

DELETE FROM share_link
WHERE id IN (SELECT id FROM tmp_share_link_dupes);

DROP TEMPORARY TABLE IF EXISTS tmp_share_comment_dupes;
DROP TEMPORARY TABLE IF EXISTS tmp_share_link_dupes;

ALTER TABLE share_link
    DROP INDEX idx_share_link_application,
    ADD UNIQUE KEY uk_share_link_tenant_application (tenant_id, application_id);
