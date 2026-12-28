-- 列表查询组合索引：所有业务查询都带 tenant_id 过滤，原单列索引无法命中。
CREATE INDEX IF NOT EXISTS idx_applications_tenant_pinned_applied
    ON applications (tenant_id, pinned, applied_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_applications_tenant_company
    ON applications (tenant_id, company_name);
CREATE INDEX IF NOT EXISTS idx_applications_tenant_applied
    ON applications (tenant_id, applied_at);
CREATE INDEX IF NOT EXISTS idx_resumes_tenant_name
    ON resumes (tenant_id, name);
CREATE INDEX IF NOT EXISTS idx_share_link_tenant_end
    ON share_link (tenant_id, end_at);
CREATE INDEX IF NOT EXISTS idx_share_link_tenant_created
    ON share_link (tenant_id, created_at DESC, id DESC);
