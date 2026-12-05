-- 招聘会公开链接：独立于 share_link，只服务招聘会模块。
CREATE TABLE IF NOT EXISTS job_fair_share (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    job_fair_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    share_uuid VARCHAR(64) NOT NULL,
    is_public TINYINT(1) NOT NULL DEFAULT 1,
    access_password VARCHAR(16) NULL,
    allow_comment TINYINT(1) NOT NULL DEFAULT 1,
    allow_anonymous_comment TINYINT(1) NOT NULL DEFAULT 0,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_job_fair_share_request (request_id),
    UNIQUE KEY uk_job_fair_share_uuid (share_uuid),
    UNIQUE KEY uk_job_fair_share_fair (job_fair_id),
    KEY idx_job_fair_share_tenant (tenant_id, job_fair_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 招聘会公开页评论：实名评论写 user_id，匿名评论记录自填昵称。
CREATE TABLE IF NOT EXISTS job_fair_comment (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    job_fair_id VARCHAR(50) NOT NULL,
    user_id BIGINT UNSIGNED NULL,
    nickname VARCHAR(64) NOT NULL,
    content VARCHAR(1000) NOT NULL,
    anonymous TINYINT(1) NOT NULL DEFAULT 0,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_job_fair_comment_fair (tenant_id, job_fair_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
