-- 系统维护记录：每次维护计划 / 执行保留一行，支持查看维护历史。
CREATE TABLE IF NOT EXISTS maintenance_record (
    id VARCHAR(50) PRIMARY KEY,
    token VARCHAR(64) NOT NULL,
    reason VARCHAR(255),
    start_at TIMESTAMP NOT NULL,
    end_at TIMESTAMP NOT NULL,
    actual_start_at TIMESTAMP,
    actual_end_at TIMESTAMP,
    status VARCHAR(16) NOT NULL,
    end_mode VARCHAR(16),
    operator_id VARCHAR(50),
    operator_name VARCHAR(128),
    created_at TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT uk_maintenance_record_token UNIQUE (token)
);
CREATE INDEX IF NOT EXISTS idx_maintenance_record_status ON maintenance_record (status, start_at, end_at);
CREATE INDEX IF NOT EXISTS idx_maintenance_record_created ON maintenance_record (created_at);
