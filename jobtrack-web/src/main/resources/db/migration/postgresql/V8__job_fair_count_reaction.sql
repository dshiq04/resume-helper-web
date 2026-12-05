-- 主表冗余企业数量：企业新增 / 删除时由服务端同步，列表与打印直接读取。
ALTER TABLE job_fair ADD COLUMN IF NOT EXISTS company_count INT NOT NULL DEFAULT 0;

UPDATE job_fair f
SET company_count = COALESCE((
    SELECT COUNT(*) FROM job_fair_company c WHERE c.job_fair_id = f.id
), 0);

-- 公开页评论点赞 / 点踩：数据库保留权威计数，Redis 保存访客明细。
ALTER TABLE job_fair_comment ADD COLUMN IF NOT EXISTS likes BIGINT NOT NULL DEFAULT 0;
ALTER TABLE job_fair_comment ADD COLUMN IF NOT EXISTS dislikes BIGINT NOT NULL DEFAULT 0;
