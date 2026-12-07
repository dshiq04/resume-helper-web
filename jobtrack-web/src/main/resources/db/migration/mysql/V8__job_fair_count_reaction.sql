-- 主表冗余企业数量：企业新增 / 删除时由服务端同步，列表与打印直接读取。
ALTER TABLE job_fair
    ADD COLUMN company_count INT NOT NULL DEFAULT 0 AFTER expected_company_count;

UPDATE job_fair f
LEFT JOIN (
    SELECT job_fair_id, COUNT(*) AS total
    FROM job_fair_company
    GROUP BY job_fair_id
) c ON c.job_fair_id = f.id
SET f.company_count = COALESCE(c.total, 0);

-- 公开页评论点赞 / 点踩：数据库保留权威计数，Redis 保存访客明细。
ALTER TABLE job_fair_comment
    ADD COLUMN likes BIGINT NOT NULL DEFAULT 0 AFTER anonymous,
    ADD COLUMN dislikes BIGINT NOT NULL DEFAULT 0 AFTER likes;
