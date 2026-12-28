-- 招聘会类型：normal 普通招聘会，private 私人投递（从公开招聘会复制生成，仅本人登录后可见）。
ALTER TABLE job_fair
    ADD COLUMN IF NOT EXISTS type VARCHAR(16) NOT NULL DEFAULT 'normal';

-- 意向企业与意向岗位同步记录类型与是否投递，默认 0（未投递）。
ALTER TABLE job_fair_company
    ADD COLUMN IF NOT EXISTS type VARCHAR(16) NOT NULL DEFAULT 'normal',
    ADD COLUMN IF NOT EXISTS is_faired BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE job_fair_company_position
    ADD COLUMN IF NOT EXISTS type VARCHAR(16) NOT NULL DEFAULT 'normal',
    ADD COLUMN IF NOT EXISTS is_faired BOOLEAN NOT NULL DEFAULT FALSE;
