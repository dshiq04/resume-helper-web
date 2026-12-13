-- 二次验证（TOTP，RFC 6238）：密钥加密后落库，确认一次有效验证码后才把 totp_enabled 置为 1。
ALTER TABLE sys_user
    ADD COLUMN totp_secret VARCHAR(255) NULL COMMENT 'TOTP 密钥（AES-GCM 加密后的 Base64）';

ALTER TABLE sys_user
    ADD COLUMN totp_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已开启二次验证';

ALTER TABLE sys_user
    ADD COLUMN totp_enabled_at DATETIME NULL COMMENT '二次验证开启时间';
