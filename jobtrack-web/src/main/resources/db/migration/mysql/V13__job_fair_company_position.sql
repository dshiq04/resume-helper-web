-- 招聘会意向岗位：一个意向企业可维护多个岗位，每个岗位记录工作地点与薪资。
CREATE TABLE IF NOT EXISTS job_fair_company_position (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    job_fair_id VARCHAR(50) NOT NULL,
    company_id VARCHAR(50) NOT NULL,
    position VARCHAR(128) NOT NULL,
    location VARCHAR(128) NULL,
    salary VARCHAR(64) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_job_fair_position_company (company_id, sort_order),
    KEY idx_job_fair_position_fair (job_fair_id),
    KEY idx_job_fair_position_tenant (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 把旧的单岗位字段迁移到新的岗位表，保留已有数据。
INSERT INTO job_fair_company_position
    (id, tenant_id, job_fair_id, company_id, position, sort_order, created_at, updated_at)
SELECT CONCAT(c.id, '-P0'), c.tenant_id, c.job_fair_id, c.id, c.position, 0,
       c.created_at, c.updated_at
FROM job_fair_company c
WHERE c.position IS NOT NULL
  AND c.position <> '';
