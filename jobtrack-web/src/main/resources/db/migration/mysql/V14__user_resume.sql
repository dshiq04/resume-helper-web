-- 结构化个人简历：与 sys_user 一对一，content_json 保存完整的简历表单结构（含多条目列表）。
-- visible 控制这份简历是否展示在公开个人主页上；与文件简历库 resumes 表相互独立。
CREATE TABLE IF NOT EXISTS user_resume (
    id VARCHAR(50) NOT NULL,
    tenant_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    visible TINYINT(1) NOT NULL DEFAULT 1,
    content_json LONGTEXT NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_resume_user (user_id),
    KEY idx_user_resume_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
