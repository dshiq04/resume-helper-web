-- 令牌绑定字段改为标准 JWT ID（jti），与 Spring Security JwtGenerator 生成的令牌标识一致。
ALTER TABLE oauth2_sso_session
    CHANGE COLUMN token_hash token_id VARCHAR(128) NULL;
