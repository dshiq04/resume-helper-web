-- 结构化个人简历：与 sys_user 一对一，content_json 保存完整的简历表单结构（含多条目列表）。
-- visible 控制这份简历是否展示在公开个人主页上；与文件简历库 resumes 表相互独立。
CREATE TABLE IF NOT EXISTS user_resume (
    id VARCHAR(50) PRIMARY KEY,
    tenant_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    visible BOOLEAN NOT NULL DEFAULT TRUE,
    content_json TEXT,
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_user_resume_user ON user_resume (user_id);
CREATE INDEX IF NOT EXISTS idx_user_resume_tenant ON user_resume (tenant_id);
