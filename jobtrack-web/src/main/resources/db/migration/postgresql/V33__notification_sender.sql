-- 通知发送方：管理员发布通知时可选择指定发送方，默认使用当前管理员。
ALTER TABLE notification
    ADD COLUMN sender_id VARCHAR(50),
    ADD COLUMN sender_name VARCHAR(128);
COMMENT ON COLUMN notification.sender_id IS '发送方用户 ID';
COMMENT ON COLUMN notification.sender_name IS '发送方名称快照';
