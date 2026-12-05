-- 招聘会评论支持回复与匿名联系方式，和投递分享评论区保持一致。
ALTER TABLE job_fair_comment
    ADD COLUMN IF NOT EXISTS parent_id VARCHAR(50),
    ADD COLUMN IF NOT EXISTS contact VARCHAR(128);

CREATE INDEX IF NOT EXISTS idx_job_fair_comment_parent
    ON job_fair_comment (parent_id, created_at);
