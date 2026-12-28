-- 单点登录会话状态列：NORMAL 正常 / LOGOUT 已退出。
ALTER TABLE oauth2_sso_session
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'NORMAL';
UPDATE oauth2_sso_session
SET status = 'LOGOUT'
WHERE revoked_at IS NOT NULL;
