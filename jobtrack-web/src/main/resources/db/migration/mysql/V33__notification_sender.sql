-- 通知发送方：管理员发布通知时可选择指定发送方，默认使用当前管理员。
ALTER TABLE notification
    ADD COLUMN sender_id VARCHAR(50) NULL COMMENT '发送方用户 ID' AFTER created_by,
    ADD COLUMN sender_name VARCHAR(128) NULL COMMENT '发送方名称快照' AFTER sender_id;
