-- 系统维护记录：每次维护计划 / 执行保留一行，支持查看维护历史。
CREATE TABLE IF NOT EXISTS maintenance_record (
    id VARCHAR(50) NOT NULL,
    token VARCHAR(64) NOT NULL,
    reason VARCHAR(255) NULL,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    actual_start_at DATETIME NULL,
    actual_end_at DATETIME NULL,
    status VARCHAR(16) NOT NULL,
    end_mode VARCHAR(16) NULL,
    operator_id VARCHAR(50) NULL,
    operator_name VARCHAR(128) NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_maintenance_record_token (token),
    KEY idx_maintenance_record_status (status, start_at, end_at),
    KEY idx_maintenance_record_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
