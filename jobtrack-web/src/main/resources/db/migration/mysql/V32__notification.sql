-- 站内通知：管理员发布，支持立即发送 / 定时发送（RabbitMQ 死信交换机 + 延迟队列）。
CREATE TABLE IF NOT EXISTS notification (
    id VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    content LONGTEXT NOT NULL,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    mode VARCHAR(16) NOT NULL DEFAULT 'IMMEDIATE',
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',
    scheduled_at DATETIME NULL,
    published_at DATETIME NULL,
    token VARCHAR(64) NULL,
    created_by VARCHAR(50) NULL,
    created_by_name VARCHAR(128) NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_notification_public (enabled, status, published_at),
    KEY idx_notification_schedule (status, scheduled_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 通知读取记录：同一用户对同一通知只保留一条，重复上报幂等。
CREATE TABLE IF NOT EXISTS notification_read (
    id VARCHAR(50) NOT NULL,
    notification_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    read_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notification_read (notification_id, user_id),
    KEY idx_notification_read_user (user_id, read_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 通用媒体文件：当前用于通知正文图片，文件经 AES-256-GCM 加密后写入 S3 兼容对象存储，接口按随机 ID 解密输出。
CREATE TABLE IF NOT EXISTS media_files (
    id VARCHAR(64) NOT NULL,
    media_type VARCHAR(32) NOT NULL COMMENT '媒体类型，例如 IMAGE',
    extension VARCHAR(16) NOT NULL COMMENT '文件扩展名，例如 png / jpg',
    stored_name VARCHAR(255) NOT NULL COMMENT '对象存储 key，形如 notifications/images/{id}.enc',
    original_name VARCHAR(255) NULL COMMENT '原始文件名',
    content_type VARCHAR(64) NOT NULL COMMENT '真实 MIME 类型',
    file_size BIGINT NULL COMMENT '原始文件字节大小',
    created_by VARCHAR(50) NULL COMMENT '上传人用户 ID',
    created_at DATETIME NULL COMMENT '上传时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_media_files_stored (stored_name),
    KEY idx_media_files_type (media_type, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
