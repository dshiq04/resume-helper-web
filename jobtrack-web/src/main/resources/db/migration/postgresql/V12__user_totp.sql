-- 二次验证（TOTP，RFC 6238）：密钥加密后落库，确认一次有效验证码后才把 totp_enabled 置为 TRUE。
ALTER TABLE sys_user
    ADD COLUMN totp_secret VARCHAR(255);

ALTER TABLE sys_user
    ADD COLUMN totp_enabled BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE sys_user
    ADD COLUMN totp_enabled_at TIMESTAMP;
