-- 站内通知：管理员发布，支持立即发送 / 定时发送（RabbitMQ 死信交换机 + 延迟队列）。
CREATE TABLE IF NOT EXISTS notification (
    id VARCHAR(50) NOT NULL PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    mode VARCHAR(16) NOT NULL DEFAULT 'IMMEDIATE',
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',
    scheduled_at TIMESTAMP NULL,
    published_at TIMESTAMP NULL,
    token VARCHAR(64),
    created_by VARCHAR(50),
    created_by_name VARCHAR(128),
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_notification_public ON notification (enabled, status, published_at);
CREATE INDEX IF NOT EXISTS idx_notification_schedule ON notification (status, scheduled_at);

-- 通知读取记录：同一用户对同一通知只保留一条，重复上报幂等。
CREATE TABLE IF NOT EXISTS notification_read (
    id VARCHAR(50) NOT NULL PRIMARY KEY,
    notification_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    read_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_notification_read UNIQUE (notification_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_notification_read_user ON notification_read (user_id, read_at);

-- 通用媒体文件：当前用于通知正文图片，文件经 AES-256-GCM 加密后写入 S3 兼容对象存储，接口按随机 ID 解密输出。
CREATE TABLE IF NOT EXISTS media_files (
    id VARCHAR(64) NOT NULL PRIMARY KEY,
    media_type VARCHAR(32) NOT NULL,
    extension VARCHAR(16) NOT NULL,
    stored_name VARCHAR(255) NOT NULL,
    original_name VARCHAR(255),
    content_type VARCHAR(64) NOT NULL,
    file_size BIGINT,
    created_by VARCHAR(50),
    created_at TIMESTAMP,
    CONSTRAINT uk_media_files_stored UNIQUE (stored_name)
);
CREATE INDEX IF NOT EXISTS idx_media_files_type ON media_files (media_type, created_at);
COMMENT ON TABLE media_files IS '通用媒体文件：AES-256-GCM 加密存储于 S3 兼容对象存储，当前用于通知正文图片';
COMMENT ON COLUMN media_files.media_type IS '媒体类型，例如 IMAGE';
COMMENT ON COLUMN media_files.extension IS '文件扩展名，例如 png / jpg';
COMMENT ON COLUMN media_files.stored_name IS '对象存储 key，形如 notifications/images/{id}.enc';
COMMENT ON COLUMN media_files.original_name IS '原始文件名';
COMMENT ON COLUMN media_files.content_type IS '真实 MIME 类型';
COMMENT ON COLUMN media_files.file_size IS '原始文件字节大小';
COMMENT ON COLUMN media_files.created_by IS '上传人用户 ID';
COMMENT ON COLUMN media_files.created_at IS '上传时间';
