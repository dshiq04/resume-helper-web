-- 招聘会：记录计划参加或关注的招聘活动。
CREATE TABLE IF NOT EXISTS job_fair (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    province VARCHAR(64) NOT NULL,
    city VARCHAR(64) NOT NULL,
    district VARCHAR(64) NOT NULL,
    address VARCHAR(255) NOT NULL,
    expected_company_count INT NULL,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    remarks VARCHAR(1000) NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_job_fair_request (request_id),
    KEY idx_job_fair_tenant_start (tenant_id, start_at),
    KEY idx_job_fair_tenant_created (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 招聘会意向企业：企业名称与展位为必填，其余为补充信息。
CREATE TABLE IF NOT EXISTS job_fair_company (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    job_fair_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    company_name VARCHAR(128) NOT NULL,
    booth VARCHAR(64) NOT NULL,
    industry VARCHAR(64) NULL,
    position VARCHAR(128) NULL,
    contact VARCHAR(64) NULL,
    contact_phone VARCHAR(64) NULL,
    remark VARCHAR(500) NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_job_fair_company_request (request_id),
    KEY idx_job_fair_company_fair (job_fair_id, created_at),
    KEY idx_job_fair_company_tenant (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
