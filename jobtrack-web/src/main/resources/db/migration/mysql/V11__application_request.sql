-- 投递主接口幂等：applications.request_id 记录最近一次写操作的前端请求标识，
-- 唯一索引用于兜底拦截同一请求的并发重复提交；删除等无法回写主表的操作
-- 由 application_request 表记录全部已处理请求。
ALTER TABLE applications
    ADD COLUMN request_id VARCHAR(64) NULL AFTER tenant_id;

CREATE UNIQUE INDEX uk_applications_request
    ON applications (request_id);

-- 投递写操作幂等记录：request_id 命中说明同一请求已经成功执行，直接拒绝重复提交。
CREATE TABLE IF NOT EXISTS application_request (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    action VARCHAR(32) NOT NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_application_request_tenant (tenant_id, request_id),
    KEY idx_application_request_created (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
