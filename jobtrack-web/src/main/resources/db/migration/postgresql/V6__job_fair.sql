-- 招聘会：记录计划参加或关注的招聘活动。
CREATE TABLE IF NOT EXISTS job_fair (
    id VARCHAR(50) PRIMARY KEY,
    tenant_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    province VARCHAR(64) NOT NULL,
    city VARCHAR(64) NOT NULL,
    district VARCHAR(64) NOT NULL,
    address VARCHAR(255) NOT NULL,
    expected_company_count INT,
    start_at TIMESTAMP NOT NULL,
    end_at TIMESTAMP NOT NULL,
    remarks VARCHAR(1000),
    created_at TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT uk_job_fair_request UNIQUE (request_id)
);
CREATE INDEX IF NOT EXISTS idx_job_fair_tenant_start ON job_fair (tenant_id, start_at);
CREATE INDEX IF NOT EXISTS idx_job_fair_tenant_created ON job_fair (tenant_id, created_at);

-- 招聘会意向企业：企业名称与展位为必填，其余为补充信息。
CREATE TABLE IF NOT EXISTS job_fair_company (
    id VARCHAR(50) PRIMARY KEY,
    tenant_id VARCHAR(50) NOT NULL,
    job_fair_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    company_name VARCHAR(128) NOT NULL,
    booth VARCHAR(64) NOT NULL,
    industry VARCHAR(64),
    position VARCHAR(128),
    contact VARCHAR(64),
    contact_phone VARCHAR(64),
    remark VARCHAR(500),
    created_at TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT uk_job_fair_company_request UNIQUE (request_id)
);
CREATE INDEX IF NOT EXISTS idx_job_fair_company_fair
    ON job_fair_company (job_fair_id, created_at);
CREATE INDEX IF NOT EXISTS idx_job_fair_company_tenant
    ON job_fair_company (tenant_id, created_at);
