-- 未公开分享链接的访问密码：明文保存，最多 6 位，区分大小写。
-- 用 information_schema 判断列是否已存在，保证手动补列过的库也能幂等执行。
SET @col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'share_link'
      AND COLUMN_NAME = 'access_password'
);
SET @ddl := IF(
    @col_exists = 0,
    'ALTER TABLE share_link ADD COLUMN access_password VARCHAR(16) NULL AFTER is_public',
    'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
