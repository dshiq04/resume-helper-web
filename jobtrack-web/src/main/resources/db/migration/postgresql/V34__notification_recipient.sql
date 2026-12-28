-- 通知指定接收人：为空表示发送给全部普通用户；有记录时只发送给选中的用户。
CREATE TABLE IF NOT EXISTS notification_recipient (
    id VARCHAR(50) NOT NULL PRIMARY KEY,
    notification_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    created_at TIMESTAMP,
    CONSTRAINT uk_notification_recipient UNIQUE (notification_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_notification_recipient_user ON notification_recipient (user_id, notification_id);
COMMENT ON TABLE notification_recipient IS '通知指定接收人：为空表示发送给全部普通用户；有记录时只发送给选中的用户';
