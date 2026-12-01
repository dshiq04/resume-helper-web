-- 投递手账 · MySQL 8.0 初始化脚本
-- application-{profile}.yml 的 spring.sql.init.schema-locations 指向本脚本，服务启动时自动执行。
-- 请提前创建数据库（默认 jobtrack），字符集使用 utf8mb4。

CREATE TABLE IF NOT EXISTS sys_tenant (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_tenant_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(128) NULL,
    role VARCHAR(32) NOT NULL DEFAULT 'USER',
    status VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    -- 用户名唯一性改为逻辑判断（已注销账号的用户名可被重新注册）
    KEY idx_sys_user_username (username),
    KEY idx_sys_user_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_permission (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(64) NOT NULL,
    description VARCHAR(255) NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_permission_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_user_permission (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    permission_id BIGINT UNSIGNED NOT NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_permission (user_id, permission_id),
    KEY idx_sys_user_permission_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_user_ban (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    ban_type VARCHAR(16) NOT NULL,
    reason VARCHAR(255) NULL,
    banned_at DATETIME NOT NULL,
    ban_until DATETIME NULL,
    unbanned_at DATETIME NULL,
    operator_id BIGINT UNSIGNED NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_sys_user_ban_user (user_id, unbanned_at, ban_until),
    KEY idx_sys_user_ban_tenant (tenant_id, banned_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS tenant_setting (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    setting_key VARCHAR(128) NOT NULL,
    setting_value TEXT NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_setting (tenant_id, setting_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS applications (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    category VARCHAR(32) NOT NULL,
    company_name VARCHAR(255) NOT NULL,
    link VARCHAR(2048) NOT NULL,
    apply_year INT NOT NULL,
    job_title VARCHAR(255) NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'screening',
    channel VARCHAR(64) NULL,
    city VARCHAR(128) NULL,
    salary VARCHAR(128) NULL,
    contact_name VARCHAR(128) NULL,
    contact_info VARCHAR(255) NULL,
    work_mode VARCHAR(32) NULL,
    priority VARCHAR(16) NULL,
    interview_round INT DEFAULT 0,
    next_action_at DATETIME NULL,
    notes VARCHAR(2000) NULL,
    pinned TINYINT(1) NOT NULL DEFAULT 0,
    applied_at DATETIME NOT NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_applications_tenant (tenant_id),
    KEY idx_applications_tenant_year (tenant_id, apply_year),
    KEY idx_applications_tenant_category (tenant_id, category),
    KEY idx_applications_tenant_status (tenant_id, status),
    KEY idx_applications_company (company_name),
    KEY idx_applications_applied (applied_at),
    KEY idx_applications_pinned (pinned)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS application_changes (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    application_id BIGINT UNSIGNED NOT NULL,
    status VARCHAR(32) NOT NULL,
    -- 记录来源：event 由待处理事项同步写入，manual 为用户手动操作；默认 manual。
    source VARCHAR(32) NOT NULL DEFAULT 'manual',
    changed_at DATETIME NOT NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_application_change (tenant_id, application_id, status),
    KEY idx_application_changes_application (tenant_id, application_id),
    KEY idx_application_changes_changed (changed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 仪表盘待处理事项（待定 / 笔试 / 面试日程）。
-- request_id 为前端生成的 UUID，数据库唯一索引：重复提交命中索引即拒绝并回滚。
CREATE TABLE IF NOT EXISTS pending_events (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    company_name VARCHAR(255) NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    link VARCHAR(2048) NOT NULL,
    notes VARCHAR(2000) NULL,
    -- 关联的投递记录编号：公司搜索选中投递时写入，纯手工输入为空。
    application_id BIGINT UNSIGNED NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pending_events_request (request_id),
    KEY idx_pending_events_tenant_start (tenant_id, start_at),
    KEY idx_pending_events_tenant_type (tenant_id, event_type),
    KEY idx_pending_events_application (application_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS deleted_applications (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    original_id BIGINT UNSIGNED NOT NULL,
    company_name VARCHAR(255) NULL,
    category VARCHAR(32) NULL,
    status VARCHAR(32) NULL,
    link VARCHAR(2048) NULL,
    payload_json LONGTEXT NULL,
    deleted_at DATETIME NOT NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_deleted_applications_tenant (tenant_id, deleted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS resumes (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    name VARCHAR(255) NOT NULL,
    tags TEXT NULL,
    file_name VARCHAR(255) NOT NULL,
    stored_name VARCHAR(255) NOT NULL,
    file_type VARCHAR(16) NOT NULL,
    file_size BIGINT NOT NULL DEFAULT 0,
    encrypted TINYINT(1) NOT NULL DEFAULT 1,
    pinned TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_resume_stored (tenant_id, stored_name),
    KEY idx_resumes_tenant (tenant_id, pinned),
    KEY idx_resumes_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_profile (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    real_name VARCHAR(64) NULL,
    gender VARCHAR(16) NULL,
    birthday DATE NULL,
    phone VARCHAR(32) NULL,
    email VARCHAR(128) NULL,
    location VARCHAR(64) NULL,
    hometown VARCHAR(64) NULL,
    website VARCHAR(255) NULL,
    github VARCHAR(128) NULL,
    linkedin VARCHAR(128) NULL,
    wechat VARCHAR(64) NULL,
    target_position VARCHAR(128) NULL,
    expected_salary VARCHAR(64) NULL,
    work_mode VARCHAR(16) NULL,
    job_status VARCHAR(16) NULL,
    available_date DATE NULL,
    school VARCHAR(128) NULL,
    major VARCHAR(128) NULL,
    degree VARCHAR(32) NULL,
    graduation_year INT NULL,
    experience_years INT NULL,
    current_company VARCHAR(128) NULL,
    current_title VARCHAR(128) NULL,
    skills VARCHAR(1000) NULL,
    languages VARCHAR(255) NULL,
    bio VARCHAR(2000) NULL,
    avatar_url VARCHAR(255) NULL,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_profile_user (user_id),
    KEY idx_user_profile_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_agreement (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    accepted_at DATETIME NOT NULL,
    language VARCHAR(16) NOT NULL DEFAULT 'zh-CN',
    signer_name VARCHAR(128) NULL,
    location VARCHAR(255) NULL,
    timezone VARCHAR(64) NULL,
    signed_ip VARCHAR(64) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_agreement_user (user_id),
    KEY idx_user_agreement_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_operation_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    username VARCHAR(64) NULL,
    display_name VARCHAR(64) NULL,
    operation_type VARCHAR(32) NOT NULL,
    action VARCHAR(32) NULL,
    description VARCHAR(255) NULL,
    method VARCHAR(16) NULL,
    path VARCHAR(255) NULL,
    ip VARCHAR(64) NULL,
    user_agent VARCHAR(255) NULL,
    created_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    KEY idx_user_operation_user_time (user_id, created_at),
    KEY idx_user_operation_type_time (operation_type, created_at),
    KEY idx_user_operation_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS access_token (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    name VARCHAR(64) NOT NULL,
    code VARCHAR(80) NOT NULL,
    scope VARCHAR(16) NOT NULL,
    resources VARCHAR(200) NOT NULL DEFAULT 'applications,resumes,statistics,profile',
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    deleted TINYINT(1) NOT NULL DEFAULT 0,
    expires_on DATE NULL,
    last_used_at DATETIME NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_access_token_code (code),
    KEY idx_access_token_user (tenant_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS access_token_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NULL,
    user_id BIGINT UNSIGNED NULL,
    token_id BIGINT UNSIGNED NULL,
    token_name VARCHAR(64) NULL,
    code_prefix VARCHAR(16) NULL,
    scope VARCHAR(16) NULL,
    resources VARCHAR(200) NULL,
    result VARCHAR(16) NOT NULL,
    ip VARCHAR(64) NULL,
    user_agent VARCHAR(255) NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_access_token_log_user (user_id, created_at),
    KEY idx_access_token_log_token (token_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 投递只读分享链接：share_uuid 为对外唯一标识（非主键），前端路由 /resume-detail/{uuid}。
-- 赞/踩总数日常记在 Redis，每月定时任务合并进 total_likes / total_dislikes。
CREATE TABLE IF NOT EXISTS share_link (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    share_uuid VARCHAR(64) NOT NULL,
    application_id BIGINT UNSIGNED NOT NULL,
    is_public TINYINT(1) NOT NULL DEFAULT 1,
    allow_comment TINYINT(1) NOT NULL DEFAULT 1,
    allow_anonymous_comment TINYINT(1) NOT NULL DEFAULT 0,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    start_at DATETIME NULL,
    end_at DATETIME NULL,
    total_likes BIGINT NOT NULL DEFAULT 0,
    total_dislikes BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME NULL,
    updated_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_share_link_uuid (share_uuid),
    KEY idx_share_link_application (tenant_id, application_id),
    KEY idx_share_link_end (end_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 分享页评论（支持回复：parent_id）；匿名评论 user_id 为空、昵称由访问者填写。
CREATE TABLE IF NOT EXISTS share_comment (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    share_link_id BIGINT UNSIGNED NOT NULL,
    parent_id BIGINT UNSIGNED NULL,
    user_id BIGINT UNSIGNED NULL,
    nickname VARCHAR(128) NULL,
    contact VARCHAR(128) NULL,
    content VARCHAR(1000) NOT NULL,
    likes BIGINT NOT NULL DEFAULT 0,
    dislikes BIGINT NOT NULL DEFAULT 0,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_share_comment_link (share_link_id, parent_id),
    KEY idx_share_comment_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 分享链接与评论的赞/踩明细：日常记在 Redis 集合，月度任务合并进本表。
-- actor_key 为操作者唯一键（user:{id} / visitor:{visitorId}），同一操作者同一目标仅一行。
CREATE TABLE IF NOT EXISTS share_reaction (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    target_type VARCHAR(16) NOT NULL,
    target_id BIGINT UNSIGNED NOT NULL,
    actor_key VARCHAR(80) NOT NULL,
    actor_user_id BIGINT UNSIGNED NULL,
    reaction VARCHAR(16) NOT NULL,
    month VARCHAR(7) NOT NULL,
    created_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_share_reaction (target_type, target_id, actor_key),
    KEY idx_share_reaction_user (actor_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
