-- 通知指定接收人：为空表示发送给全部普通用户；有记录时只发送给选中的用户。
CREATE TABLE IF NOT EXISTS notification_recipient (
    id VARCHAR(50) NOT NULL,
    notification_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notification_recipient (notification_id, user_id),
    KEY idx_notification_recipient_user (user_id, notification_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
