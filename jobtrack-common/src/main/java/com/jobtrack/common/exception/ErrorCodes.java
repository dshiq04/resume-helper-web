package com.jobtrack.common.exception;

/**
 * 业务异常错误码常量。
 *
 * <p>所有 {@link BusinessException} 的第一个参数都应引用本接口中的常量，
 * 避免在业务代码中散落硬编码字符串。错误码按业务领域分类存放，
 * 保持小写下划线格式，前端与多语言文案按“错误码转大写”查找翻译。</p>
 */
public interface ErrorCodes {

    // ==================== 通用 / 请求参数 ====================
    public static final String NOT_FOUND = "not_found";
    public static final String UNAUTHORIZED = "unauthorized";
    public static final String FORBIDDEN = "forbidden";
    public static final String INVALID_REQUEST = "invalid_request";
    public static final String INVALID_ID = "invalid_id";
    public static final String INVALID_PARAMS = "invalid_params";
    public static final String IDS_REQUIRED = "ids_required";
    public static final String TOO_MANY_IDS = "too_many_ids";
    public static final String DUPLICATE_REQUEST = "duplicate_request";
    public static final String REQUEST_ID_REQUIRED = "request_id_required";
    public static final String INSERT_FAILED = "insert_failed";
    public static final String UPDATE_FAILED = "update_failed";
    public static final String DELETE_FAILED = "delete_failed";
    public static final String INVALID_RANGE = "invalid_range";
    public static final String RANGE_REQUIRED = "range_required";
    public static final String INVALID_TIME = "invalid_time";
    public static final String INVALID_DATE = "invalid_date";
    public static final String INVALID_MONTH = "invalid_month";
    public static final String DATE_REQUIRED = "date_required";
    public static final String INVALID_YEAR = "invalid_year";
    public static final String YEAR_REQUIRED = "year_required";
    public static final String START_REQUIRED = "start_required";
    public static final String END_REQUIRED = "end_required";
    public static final String STATUS_REQUIRED = "status_required";
    public static final String INVALID_STATUS = "invalid_status";
    public static final String CATEGORY_REQUIRED = "category_required";
    public static final String CATEGORY_INVALID = "category_invalid";
    public static final String INVALID_CATEGORY = "invalid_category";
    public static final String NAME_REQUIRED = "name_required";
    public static final String NAME_TOO_LONG = "name_too_long";
    public static final String TEXT_TOO_LONG = "text_too_long";
    public static final String REASON_TOO_LONG = "reason_too_long";
    public static final String INVALID_TAGS = "invalid_tags";
    public static final String TAG_TOO_LONG = "tag_too_long";
    public static final String TOO_MANY_TAGS = "too_many_tags";
    public static final String USER_REQUIRED = "user_required";
    public static final String VISITOR_REQUIRED = "visitor_required";

    // ==================== 账号 / 登录 / 用户资料 ====================
    public static final String USER_NOT_FOUND = "user_not_found";
    public static final String INVALID_CREDENTIALS = "invalid_credentials";
    public static final String INVALID_USERNAME = "invalid_username";
    public static final String USERNAME_TAKEN = "username_taken";
    public static final String USERNAME_RESERVED = "username_reserved";
    public static final String INVALID_PASSWORD = "invalid_password";
    public static final String WEAK_PASSWORD = "weak_password";
    public static final String PASSWORD_MISMATCH = "password_mismatch";
    public static final String SAME_PASSWORD = "same_password";
    public static final String ACCOUNT_DISABLED = "account_disabled";
    public static final String ACCOUNT_BANNED = "account_banned";
    public static final String LOGIN_LOCKED = "login_locked";
    public static final String AGREEMENT_REQUIRED = "agreement_required";
    public static final String TENANT_NAME_TOO_LONG = "tenant_name_too_long";
    public static final String CONTACT_REQUIRED = "contact_required";
    public static final String CONTACT_NOT_SET = "contact_not_set";
    public static final String CONTACT_MISMATCH = "contact_mismatch";
    public static final String CONTACT_TAKEN = "contact_taken";
    public static final String INVALID_CONTACT_TYPE = "invalid_contact_type";
    public static final String INVALID_PHONE = "invalid_phone";
    public static final String INVALID_EMAIL = "invalid_email";
    public static final String AVATAR_MISSING = "avatar_missing";
    public static final String BAN_UNTIL_REQUIRED = "ban_until_required";
    public static final String INVALID_BAN_TYPE = "invalid_ban_type";
    public static final String LAST_ADMIN = "last_admin";
    public static final String CANNOT_DELETE_SELF = "cannot_delete_self";
    public static final String CANNOT_CHANGE_SELF_STATUS = "cannot_change_self_status";
    public static final String CANNOT_KICK_SELF = "cannot_kick_self";
    public static final String PERMISSION_MISSING = "permission_missing";
    /** 系统维护中：登录、授权码与令牌校验统一返回该错误码。 */
    public static final String MAINTENANCE = "maintenance";
    /** 已存在维护计划或维护进行中。 */
    public static final String MAINTENANCE_EXISTS = "maintenance_exists";
    /** 当前没有可修改的维护计划。 */
    public static final String MAINTENANCE_NOT_FOUND = "maintenance_not_found";

    // ==================== 验证码 ====================
    public static final String CAPTCHA_REQUIRED = "captcha_required";
    public static final String CAPTCHA_EXPIRED = "captcha_expired";
    public static final String CAPTCHA_DISABLED = "captcha_disabled";
    public static final String CAPTCHA_UNAVAILABLE = "captcha_unavailable";
    public static final String INVALID_CAPTCHA = "invalid_captcha";

    // ==================== 二次验证（TOTP / 2FA） ====================
    public static final String TOTP_SETUP_REQUIRED = "totp_setup_required";
    public static final String TOTP_ALREADY_ENABLED = "totp_already_enabled";
    public static final String TOTP_NOT_ENABLED = "totp_not_enabled";
    public static final String TOTP_SECRET_INVALID = "totp_secret_invalid";
    public static final String INVALID_TOTP_CODE = "invalid_totp_code";
    public static final String TOTP_CODE_USED = "totp_code_used";
    public static final String MFA_TICKET_INVALID = "mfa_ticket_invalid";
    public static final String MFA_TICKET_EXPIRED = "mfa_ticket_expired";
    public static final String MFA_TICKET_USED = "mfa_ticket_used";
    public static final String MFA_TOO_MANY_ATTEMPTS = "mfa_too_many_attempts";

    // ==================== 投递 / 待处理事项 ====================
    public static final String COMPANY_REQUIRED = "company_required";
    public static final String COMPANY_TOO_LONG = "company_too_long";
    public static final String LINK_REQUIRED = "link_required";
    public static final String LINK_TOO_LONG = "link_too_long";
    public static final String INVALID_EVENT_TYPE = "invalid_event_type";
    public static final String PENDING_EVENT_DUPLICATE = "pending_event_duplicate";
    public static final String INVALID_APPLIED_AT = "invalid_applied_at";
    public static final String INVALID_NEXT_ACTION = "invalid_next_action";
    public static final String INVALID_WEEKLY_GOAL = "invalid_weekly_goal";
    public static final String INVALID_IDLE_MINUTES = "invalid_idle_minutes";

    // ==================== 投递集 / 分享 / 评论 ====================
    public static final String APPLICATION_NOT_FOUND = "application_not_found";
    public static final String APPLICATION_IN_COLLECTION = "application_in_collection";
    public static final String APPLICATION_ALREADY_IN_COLLECTION = "application_already_in_collection";
    public static final String APPLICATION_HAS_SHARE_LINKS = "application_has_share_links";
    public static final String APPLICATION_HAS_PENDING_EVENTS = "application_has_pending_events";
    public static final String APPLICATION_SYNC_FAILED = "application_sync_failed";
    public static final String TOO_FEW_APPLICATIONS = "too_few_applications";
    public static final String COLLECTION_NOT_FOUND = "collection_not_found";
    public static final String COLLECTION_INSERT_FAILED = "collection_insert_failed";
    public static final String COLLECTION_UPDATE_FAILED = "collection_update_failed";
    public static final String COLLECTION_DELETE_FAILED = "collection_delete_failed";
    public static final String COLLECTION_ITEM_NOT_FOUND = "collection_item_not_found";
    public static final String COLLECTION_ITEM_MISMATCH = "collection_item_mismatch";
    public static final String COLLECTION_ITEM_INSERT_FAILED = "collection_item_insert_failed";
    public static final String COLLECTION_ITEM_DELETE_FAILED = "collection_item_delete_failed";
    public static final String SHARE_LINK_NOT_FOUND = "share_link_not_found";
    public static final String SHARE_LINK_ALREADY_EXISTS = "share_link_already_exists";
    public static final String SHARE_LINK_INSERT_FAILED = "share_link_insert_failed";
    public static final String SHARE_LINK_UPDATE_FAILED = "share_link_update_failed";
    public static final String LINK_DELETE_FAILED = "link_delete_failed";
    public static final String LINK_STATE_UNKNOWN = "link_state_unknown";
    public static final String LINK_DISABLED = "link_disabled";
    public static final String LINK_NOT_STARTED = "link_not_started";
    public static final String LINK_EXPIRED = "link_expired";
    public static final String LINK_NOT_CLOSED = "link_not_closed";
    public static final String SHARE_PASSWORD_REQUIRED = "share_password_required";
    public static final String SHARE_PASSWORD_INCORRECT = "share_password_incorrect";
    public static final String SHARE_PASSWORD_TOO_LONG = "share_password_too_long";
    public static final String COMMENT_DISABLED = "comment_disabled";
    public static final String ANONYMOUS_DISABLED = "anonymous_disabled";
    public static final String ANONYMOUS_REQUIRES_COMMENT = "anonymous_requires_comment";
    public static final String COMMENT_NOT_FOUND = "comment_not_found";
    public static final String COMMENT_DELETE_FAILED = "comment_delete_failed";
    public static final String PARENT_NOT_FOUND = "parent_not_found";
    public static final String NICKNAME_REQUIRED = "nickname_required";
    public static final String INVALID_TARGET = "invalid_target";
    public static final String INVALID_REACTION = "invalid_reaction";

    // ==================== 招聘会 / 意向企业 ====================
    public static final String JOB_FAIR_NOT_FOUND = "job_fair_not_found";
    public static final String JOB_FAIR_INSERT_FAILED = "job_fair_insert_failed";
    public static final String JOB_FAIR_UPDATE_FAILED = "job_fair_update_failed";
    public static final String JOB_FAIR_DELETE_FAILED = "job_fair_delete_failed";
    public static final String JOB_FAIR_COMPANY_NOT_FOUND = "job_fair_company_not_found";
    public static final String JOB_FAIR_COMPANY_MISMATCH = "job_fair_company_mismatch";
    public static final String JOB_FAIR_COMPANY_INSERT_FAILED = "job_fair_company_insert_failed";
    public static final String JOB_FAIR_COMPANY_UPDATE_FAILED = "job_fair_company_update_failed";
    public static final String JOB_FAIR_COMPANY_DELETE_FAILED = "job_fair_company_delete_failed";
    public static final String JOB_FAIR_CLOSED = "job_fair_closed";
    public static final String JOB_FAIR_UPDATE_FORBIDDEN = "job_fair_update_forbidden";
    public static final String JOB_FAIR_PUBLIC_LINK_ENABLED = "job_fair_public_link_enabled";
    public static final String JOB_FAIR_SHARE_NOT_FOUND = "job_fair_share_not_found";
    public static final String JOB_FAIR_SHARE_INSERT_FAILED = "job_fair_share_insert_failed";
    public static final String JOB_FAIR_SHARE_UPDATE_FAILED = "job_fair_share_update_failed";
    public static final String JOB_FAIR_COMMENT_INSERT_FAILED = "job_fair_comment_insert_failed";
    public static final String JOB_FAIR_PRIVATE_LOGIN_REQUIRED = "job_fair_private_login_required";
    public static final String JOB_FAIR_PRIVATE_FORBIDDEN = "job_fair_private_forbidden";
    public static final String JOB_FAIR_PRIVATE_NOT_SUPPORTED = "job_fair_private_not_supported";
    public static final String LOCATION_REQUIRED = "location_required";
    public static final String ADDRESS_REQUIRED = "address_required";
    public static final String BOOTH_REQUIRED = "booth_required";

    // ==================== 文件 / 导入导出 / 存储 ====================
    public static final String FILE_REQUIRED = "file_required";
    public static final String FILE_TOO_LARGE = "file_too_large";
    public static final String FILE_UNREADABLE = "file_unreadable";
    public static final String FILE_EMPTY = "file_empty";
    public static final String FILE_MISSING = "file_missing";
    public static final String INVALID_FILE_TYPE = "invalid_file_type";
    public static final String UNSUPPORTED_FILE_TYPE = "unsupported_file_type";
    public static final String INVALID_EXCEL = "invalid_excel";
    public static final String TOO_MANY_ROWS = "too_many_rows";
    public static final String TEMPLATE_FAILED = "template_failed";
    public static final String EXPORT_FAILED = "export_failed";
    public static final String STORAGE_UNAVAILABLE = "storage_unavailable";
    public static final String CORRUPTED_TRASH = "corrupted_trash";

    // ==================== 账号注销 ====================
    public static final String CANCEL_APPLICATIONS_NOT_CLEARED = "cancel_applications_not_cleared";
    public static final String CANCEL_RESUMES_NOT_DELETED = "cancel_resumes_not_deleted";
    public static final String CANCEL_TOKENS_NOT_DELETED = "cancel_tokens_not_deleted";
    public static final String CANCEL_PERMISSION_NOT_DROPPED = "cancel_permission_not_dropped";

    // ==================== 授权码 / 安全 / 表单加密 ====================
    public static final String INVALID_SCOPE = "invalid_scope";
    public static final String INVALID_EXPIRY = "invalid_expiry";
    public static final String TOKEN_NOT_FOUND = "token_not_found";
    public static final String ENCRYPTED_FORM_REQUIRED = "encrypted_form_required";
    public static final String INVALID_ENCRYPTED_FORM = "invalid_encrypted_form";
    public static final String FORM_CRYPTO_UNAVAILABLE = "form_crypto_unavailable";
}
