-- 待处理事项关联的投递记录（application_changes 行）编号：
-- 新增事项时写入，修改事项时同步修改该记录，删除事项时删除该记录。
ALTER TABLE pending_events
    ADD COLUMN application_change_id VARCHAR(50) NULL AFTER application_id;

CREATE INDEX idx_pending_events_application_change
    ON pending_events (application_change_id);
