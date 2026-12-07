-- 招聘会公开链接：独立于 share_link，只服务招聘会模块。
CREATE TABLE IF NOT EXISTS job_fair_share (
    id VARCHAR(50) PRIMARY KEY,
    tenant_id VARCHAR(50) NOT NULL,
    job_fair_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    share_uuid VARCHAR(64) NOT NULL,
    is_public BOOLEAN NOT NULL DEFAULT TRUE,
    access_password VARCHAR(16),
    allow_comment BOOLEAN NOT NULL DEFAULT TRUE,
    allow_anonymous_comment BOOLEAN NOT NULL DEFAULT FALSE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    start_at TIMESTAMP NOT NULL,
    end_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT uk_job_fair_share_request UNIQUE (request_id),
    CONSTRAINT uk_job_fair_share_uuid UNIQUE (share_uuid),
    CONSTRAINT uk_job_fair_share_fair UNIQUE (job_fair_id)
);
CREATE INDEX IF NOT EXISTS idx_job_fair_share_tenant
    ON job_fair_share (tenant_id, job_fair_id);

-- 招聘会公开页评论：实名评论写 user_id，匿名评论记录自填昵称。
CREATE TABLE IF NOT EXISTS job_fair_comment (
    id VARCHAR(50) PRIMARY KEY,
    tenant_id VARCHAR(50) NOT NULL,
    job_fair_id VARCHAR(50) NOT NULL,
    user_id BIGINT,
    nickname VARCHAR(64) NOT NULL,
    content VARCHAR(1000) NOT NULL,
    anonymous BOOLEAN NOT NULL DEFAULT FALSE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_job_fair_comment_fair
    ON job_fair_comment (tenant_id, job_fair_id, created_at);
