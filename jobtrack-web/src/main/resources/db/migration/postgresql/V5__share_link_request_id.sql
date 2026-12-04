-- 单条投递分享链接的请求 ID：前端生成 UUID，用于识别重复生成请求。
-- 存量记录没有请求 ID，允许为 NULL；新记录由应用层强制写入非空 UUID。
ALTER TABLE share_link ADD COLUMN IF NOT EXISTS request_id VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS uk_share_link_request ON share_link (request_id);
