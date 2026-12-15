-- 合并写请求幂等记录：application_request 与 job_fair_request 合并为 request_record，
-- 通过 request_type 区分业务类型、target_id 关联业务记录 ID。
CREATE TABLE IF NOT EXISTS request_record (
    id VARCHAR(50) PRIMARY KEY,
    tenant_id VARCHAR(50) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    request_type VARCHAR(32) NOT NULL,
    target_id VARCHAR(500),
    action VARCHAR(64) NOT NULL,
    created_at TIMESTAMP,
    CONSTRAINT uk_request_record_tenant UNIQUE (tenant_id, request_id)
);
CREATE INDEX IF NOT EXISTS idx_request_record_created
    ON request_record (tenant_id, created_at);

INSERT INTO request_record (
    id, tenant_id, request_id, request_type, target_id, action, created_at
)
SELECT
    r.id, r.tenant_id, r.request_id,
    CASE WHEN r.action LIKE 'application%' THEN 'application' ELSE 'job_fair' END,
    NULL, r.action, r.created_at
FROM application_request r
ON CONFLICT (tenant_id, request_id) DO NOTHING;

INSERT INTO request_record (
    id, tenant_id, request_id, request_type, target_id, action, created_at
)
SELECT
    md5(r.tenant_id || ':job_fair:' || r.request_id),
    r.tenant_id, r.request_id, 'job_fair', NULL, r.action, r.created_at
FROM job_fair_request r
ON CONFLICT (tenant_id, request_id) DO NOTHING;

-- 迁移各业务表列上的成功请求标识。
INSERT INTO request_record (
    id, tenant_id, request_id, request_type, target_id, action, created_at
)
SELECT md5(a.tenant_id || ':application:' || a.request_id),
       a.tenant_id, a.request_id, 'application', a.id, 'application.save',
       COALESCE(a.updated_at, a.created_at)
FROM applications a
WHERE a.request_id IS NOT NULL AND a.request_id <> ''
ON CONFLICT (tenant_id, request_id) DO NOTHING;

INSERT INTO request_record (
    id, tenant_id, request_id, request_type, target_id, action, created_at
)
SELECT md5(j.tenant_id || ':job_fair:' || j.request_id),
       j.tenant_id, j.request_id, 'job_fair', j.id, 'job_fair.save',
       COALESCE(j.updated_at, j.created_at)
FROM job_fair j
WHERE j.request_id IS NOT NULL AND j.request_id <> ''
ON CONFLICT (tenant_id, request_id) DO NOTHING;

INSERT INTO request_record (
    id, tenant_id, request_id, request_type, target_id, action, created_at
)
SELECT md5(c.tenant_id || ':job_fair_company:' || c.request_id),
       c.tenant_id, c.request_id, 'job_fair_company', c.id, 'job_fair_company.save',
       COALESCE(c.updated_at, c.created_at)
FROM job_fair_company c
WHERE c.request_id IS NOT NULL AND c.request_id <> ''
ON CONFLICT (tenant_id, request_id) DO NOTHING;

INSERT INTO request_record (
    id, tenant_id, request_id, request_type, target_id, action, created_at
)
SELECT md5(s.tenant_id || ':job_fair_share:' || s.request_id),
       s.tenant_id, s.request_id, 'job_fair_share', s.id, 'job_fair_share.save',
       COALESCE(s.updated_at, s.created_at)
FROM job_fair_share s
WHERE s.request_id IS NOT NULL AND s.request_id <> ''
ON CONFLICT (tenant_id, request_id) DO NOTHING;

INSERT INTO request_record (
    id, tenant_id, request_id, request_type, target_id, action, created_at
)
SELECT md5(l.tenant_id || ':share_link:' || l.request_id),
       l.tenant_id, l.request_id,
       CASE WHEN l.share_type = 'collection' THEN 'collection' ELSE 'share_link' END,
       l.id,
       CASE WHEN l.share_type = 'collection' THEN 'collection.save' ELSE 'share_link.save' END,
       COALESCE(l.updated_at, l.created_at)
FROM share_link l
WHERE l.request_id IS NOT NULL AND l.request_id <> ''
ON CONFLICT (tenant_id, request_id) DO NOTHING;

INSERT INTO request_record (
    id, tenant_id, request_id, request_type, target_id, action, created_at
)
SELECT md5(e.tenant_id || ':pending_event:' || e.request_id),
       e.tenant_id, e.request_id, 'pending_event', e.id, 'pending_event.create',
       COALESCE(e.updated_at, e.created_at)
FROM pending_events e
WHERE e.request_id IS NOT NULL AND e.request_id <> ''
ON CONFLICT (tenant_id, request_id) DO NOTHING;

DROP TABLE IF EXISTS job_fair_request;
DROP TABLE IF EXISTS application_request;

-- 删除业务表上的请求 ID 列。
ALTER TABLE applications DROP COLUMN IF EXISTS request_id;
ALTER TABLE share_link DROP COLUMN IF EXISTS request_id;
ALTER TABLE pending_events DROP COLUMN IF EXISTS request_id;
ALTER TABLE job_fair DROP COLUMN IF EXISTS request_id;
ALTER TABLE job_fair_company DROP COLUMN IF EXISTS request_id;
ALTER TABLE job_fair_share DROP COLUMN IF EXISTS request_id;
