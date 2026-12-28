-- 通知标题搜索的 PostgreSQL 等价实现：使用 pg_trgm 三元组索引配合 LOWER(title) LIKE。
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS gin_notification_title_trgm
    ON notification USING gin (LOWER(title) gin_trgm_ops);
