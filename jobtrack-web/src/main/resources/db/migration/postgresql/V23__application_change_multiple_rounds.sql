-- 笔试 / 面试支持多轮记录：取消同一投递同一状态只能有一行的唯一约束，
-- 同一投递可以保留多条笔试 / 面试时间线记录，其余状态仍由业务层去重。
ALTER TABLE application_changes DROP CONSTRAINT IF EXISTS uk_application_change;
CREATE INDEX IF NOT EXISTS idx_application_changes_application_status
    ON application_changes (tenant_id, application_id, status);

-- 为旧数据中缺少独立时间线记录的笔试 / 面试事项补一条记录，
-- 使多轮事项在详情时间线中都能按时间顺序展示。
INSERT INTO application_changes (id, tenant_id, application_id, status, source, changed_at, created_at)
SELECT MD5(CONCAT(e.tenant_id, ':pending_event_change:', e.id)),
       e.tenant_id, e.application_id, e.event_type, 'event',
       COALESCE(e.created_at, e.start_at), COALESCE(e.created_at, CURRENT_TIMESTAMP)
FROM pending_events e
WHERE e.application_id IS NOT NULL
  AND e.event_type IN ('written', 'interview')
  AND (e.application_change_id IS NULL OR e.application_change_id = ''
       OR NOT EXISTS (SELECT 1 FROM application_changes c WHERE c.id = e.application_change_id))
  AND NOT EXISTS (
      SELECT 1 FROM application_changes c
      WHERE c.id = MD5(CONCAT(e.tenant_id, ':pending_event_change:', e.id))
  );

UPDATE pending_events e
SET application_change_id = MD5(CONCAT(e.tenant_id, ':pending_event_change:', e.id))
WHERE e.application_id IS NOT NULL
  AND e.event_type IN ('written', 'interview')
  AND (e.application_change_id IS NULL OR e.application_change_id = ''
       OR NOT EXISTS (SELECT 1 FROM application_changes c WHERE c.id = e.application_change_id))
  AND EXISTS (
      SELECT 1 FROM application_changes c
      WHERE c.id = MD5(CONCAT(e.tenant_id, ':pending_event_change:', e.id))
  );
