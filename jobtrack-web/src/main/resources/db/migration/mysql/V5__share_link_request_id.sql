-- 单条投递分享链接的请求 ID：前端生成 UUID，用于识别重复生成请求。
-- 存量记录没有请求 ID，允许为 NULL；新记录由应用层强制写入非空 UUID。
ALTER TABLE share_link
    ADD COLUMN request_id VARCHAR(64) NULL AFTER share_uuid;

ALTER TABLE share_link
    ADD UNIQUE KEY uk_share_link_request (request_id);
