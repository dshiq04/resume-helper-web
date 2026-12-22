-- 招聘会类型：normal 普通招聘会，private 私人投递（从公开招聘会复制生成，仅本人登录后可见）。
ALTER TABLE job_fair
    ADD COLUMN type VARCHAR(16) NOT NULL DEFAULT 'normal' AFTER tenant_id;

-- 意向企业与意向岗位同步记录类型与是否投递，默认 0（未投递）。
ALTER TABLE job_fair_company
    ADD COLUMN type VARCHAR(16) NOT NULL DEFAULT 'normal' AFTER tenant_id,
    ADD COLUMN is_faired TINYINT(1) NOT NULL DEFAULT 0 AFTER remark;

ALTER TABLE job_fair_company_position
    ADD COLUMN type VARCHAR(16) NOT NULL DEFAULT 'normal' AFTER tenant_id,
    ADD COLUMN is_faired TINYINT(1) NOT NULL DEFAULT 0 AFTER requirement;
