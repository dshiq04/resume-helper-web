-- 招聘会写操作幂等记录：request_id 命中说明同一请求已经成功执行，直接拒绝重复提交。
CREATE TABLE IF NOT EXISTS job_fair_request (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    action VARCHAR(32) NOT NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_job_fair_request_tenant (tenant_id, request_id),
    KEY idx_job_fair_request_created (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
