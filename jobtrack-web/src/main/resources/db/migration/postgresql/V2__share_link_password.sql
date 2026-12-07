-- 未公开分享链接的访问密码：明文保存，最多 6 位，区分大小写。
ALTER TABLE share_link ADD COLUMN IF NOT EXISTS access_password VARCHAR(16);
COMMENT ON COLUMN share_link.access_password IS '访问密码（明文，最多 6 位，区分大小写）';
