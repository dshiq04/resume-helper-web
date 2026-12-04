-- 主键与关联外键统一改为 VARCHAR(50)，由应用使用 MyBatis-Plus 雪花算法生成。
-- 保留 V1 不变，避免已部署数据库的 Flyway checksum 校验失败；
-- BIGSERIAL 列先移除默认值，再转成字符串类型。

ALTER TABLE sys_tenant ALTER COLUMN id DROP DEFAULT;
ALTER TABLE sys_tenant ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;

ALTER TABLE sys_user ALTER COLUMN id DROP DEFAULT;
ALTER TABLE sys_user ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE sys_user ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;

ALTER TABLE sys_permission ALTER COLUMN id DROP DEFAULT;
ALTER TABLE sys_permission ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;

ALTER TABLE sys_user_permission ALTER COLUMN id DROP DEFAULT;
ALTER TABLE sys_user_permission ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE sys_user_permission ALTER COLUMN user_id TYPE VARCHAR(50) USING user_id::varchar;
ALTER TABLE sys_user_permission ALTER COLUMN permission_id TYPE VARCHAR(50) USING permission_id::varchar;

ALTER TABLE sys_user_ban ALTER COLUMN id DROP DEFAULT;
ALTER TABLE sys_user_ban ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE sys_user_ban ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE sys_user_ban ALTER COLUMN user_id TYPE VARCHAR(50) USING user_id::varchar;
ALTER TABLE sys_user_ban ALTER COLUMN operator_id TYPE VARCHAR(50) USING operator_id::varchar;

ALTER TABLE tenant_setting ALTER COLUMN id DROP DEFAULT;
ALTER TABLE tenant_setting ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE tenant_setting ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;

ALTER TABLE applications ALTER COLUMN id DROP DEFAULT;
ALTER TABLE applications ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE applications ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;

ALTER TABLE application_changes ALTER COLUMN id DROP DEFAULT;
ALTER TABLE application_changes ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE application_changes ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE application_changes ALTER COLUMN application_id TYPE VARCHAR(50) USING application_id::varchar;

ALTER TABLE pending_events ALTER COLUMN id DROP DEFAULT;
ALTER TABLE pending_events ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE pending_events ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE pending_events ALTER COLUMN application_id TYPE VARCHAR(50) USING application_id::varchar;

ALTER TABLE deleted_applications ALTER COLUMN id DROP DEFAULT;
ALTER TABLE deleted_applications ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE deleted_applications ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE deleted_applications ALTER COLUMN original_id TYPE VARCHAR(50) USING original_id::varchar;

ALTER TABLE resumes ALTER COLUMN id DROP DEFAULT;
ALTER TABLE resumes ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE resumes ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;

ALTER TABLE user_profile ALTER COLUMN id DROP DEFAULT;
ALTER TABLE user_profile ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE user_profile ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE user_profile ALTER COLUMN user_id TYPE VARCHAR(50) USING user_id::varchar;

ALTER TABLE user_agreement ALTER COLUMN id DROP DEFAULT;
ALTER TABLE user_agreement ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE user_agreement ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE user_agreement ALTER COLUMN user_id TYPE VARCHAR(50) USING user_id::varchar;

ALTER TABLE user_operation_log ALTER COLUMN id DROP DEFAULT;
ALTER TABLE user_operation_log ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE user_operation_log ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE user_operation_log ALTER COLUMN user_id TYPE VARCHAR(50) USING user_id::varchar;

ALTER TABLE access_token ALTER COLUMN id DROP DEFAULT;
ALTER TABLE access_token ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE access_token ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE access_token ALTER COLUMN user_id TYPE VARCHAR(50) USING user_id::varchar;

ALTER TABLE access_token_log ALTER COLUMN id DROP DEFAULT;
ALTER TABLE access_token_log ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE access_token_log ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE access_token_log ALTER COLUMN user_id TYPE VARCHAR(50) USING user_id::varchar;
ALTER TABLE access_token_log ALTER COLUMN token_id TYPE VARCHAR(50) USING token_id::varchar;

ALTER TABLE share_link ALTER COLUMN id DROP DEFAULT;
ALTER TABLE share_link ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE share_link ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE share_link ALTER COLUMN application_id TYPE VARCHAR(50) USING application_id::varchar;

ALTER TABLE share_comment ALTER COLUMN id DROP DEFAULT;
ALTER TABLE share_comment ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE share_comment ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE share_comment ALTER COLUMN share_link_id TYPE VARCHAR(50) USING share_link_id::varchar;
ALTER TABLE share_comment ALTER COLUMN parent_id TYPE VARCHAR(50) USING parent_id::varchar;
ALTER TABLE share_comment ALTER COLUMN user_id TYPE VARCHAR(50) USING user_id::varchar;

ALTER TABLE share_reaction ALTER COLUMN id DROP DEFAULT;
ALTER TABLE share_reaction ALTER COLUMN id TYPE VARCHAR(50) USING id::varchar;
ALTER TABLE share_reaction ALTER COLUMN tenant_id TYPE VARCHAR(50) USING tenant_id::varchar;
ALTER TABLE share_reaction ALTER COLUMN target_id TYPE VARCHAR(50) USING target_id::varchar;
ALTER TABLE share_reaction ALTER COLUMN actor_user_id TYPE VARCHAR(50) USING actor_user_id::varchar;
