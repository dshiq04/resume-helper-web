package com.jobtrack.system.i18n;

/**
 * 报错消息键常量：与 {@code resources/i18n/messages_*.properties} 的键一一对应，
 * 文件名语言标识按前端 Accept-Language 拼接（zh-CN / zh-TW / en / ja / ko / ru）。
 *
 * <p>通过常量找到对应键，再由 {@link MessageUtils} 取出当前语言的文字；
 * 未命中翻译或语言不受支持时，回退异常携带的中文原文。</p>
 */
public final class ErrorMessage {

    private ErrorMessage() {
    }

    /** 业务异常错误码（小写下划线）→ 大写常量键：not_found → NOT_FOUND。 */
    public static String of(String code) {
        if (code == null || code.isBlank()) {
            return INVALID_PARAMS;
        }
        return code.trim().toUpperCase(java.util.Locale.ROOT);
    }

    // region 账号与登录
    public static final String USER_NOT_FOUND = "USER_NOT_FOUND";
    public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    public static final String INVALID_PASSWORD = "INVALID_PASSWORD";
    public static final String WEAK_PASSWORD = "WEAK_PASSWORD";
    public static final String CONTACT_REQUIRED = "CONTACT_REQUIRED";
    public static final String INVALID_PHONE = "INVALID_PHONE";
    public static final String INVALID_EMAIL = "INVALID_EMAIL";
    public static final String CONTACT_MISMATCH = "CONTACT_MISMATCH";
    public static final String CONTACT_NOT_SET = "CONTACT_NOT_SET";
    public static final String INVALID_CONTACT_TYPE = "INVALID_CONTACT_TYPE";
    public static final String CONTACT_TAKEN = "CONTACT_TAKEN";
    public static final String USERNAME_TAKEN = "USERNAME_TAKEN";
    public static final String USERNAME_RESERVED = "USERNAME_RESERVED";
    public static final String INVALID_USERNAME = "INVALID_USERNAME";
    public static final String PASSWORD_MISMATCH = "PASSWORD_MISMATCH";
    public static final String SAME_PASSWORD = "SAME_PASSWORD";
    public static final String TENANT_NAME_TOO_LONG = "TENANT_NAME_TOO_LONG";
    public static final String AGREEMENT_REQUIRED = "AGREEMENT_REQUIRED";
    public static final String ACCOUNT_DISABLED = "ACCOUNT_DISABLED";
    public static final String ACCOUNT_BANNED = "ACCOUNT_BANNED";
    public static final String LOGIN_LOCKED = "LOGIN_LOCKED";
    public static final String AVATAR_MISSING = "AVATAR_MISSING";
    // endregion

    // region 验证码
    public static final String CAPTCHA_REQUIRED = "CAPTCHA_REQUIRED";
    public static final String CAPTCHA_EXPIRED = "CAPTCHA_EXPIRED";
    public static final String INVALID_CAPTCHA = "INVALID_CAPTCHA";
    public static final String CAPTCHA_DISABLED = "CAPTCHA_DISABLED";
    // endregion

    // region 投递与待处理事项
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String DUPLICATE_REQUEST = "DUPLICATE_REQUEST";
    public static final String REQUEST_ID_REQUIRED = "REQUEST_ID_REQUIRED";
    public static final String INSERT_FAILED = "INSERT_FAILED";
    public static final String UPDATE_FAILED = "UPDATE_FAILED";
    public static final String DELETE_FAILED = "DELETE_FAILED";
    public static final String APPLICATION_SYNC_FAILED = "APPLICATION_SYNC_FAILED";
    public static final String INVALID_EVENT_TYPE = "INVALID_EVENT_TYPE";
    public static final String PENDING_EVENT_DUPLICATE = "PENDING_EVENT_DUPLICATE";
    public static final String INVALID_ID = "INVALID_ID";
    public static final String TEXT_TOO_LONG = "TEXT_TOO_LONG";
    public static final String INVALID_TIME = "INVALID_TIME";
    public static final String INVALID_RANGE = "INVALID_RANGE";
    public static final String INVALID_DATE = "INVALID_DATE";
    public static final String INVALID_MONTH = "INVALID_MONTH";
    public static final String DATE_REQUIRED = "DATE_REQUIRED";
    public static final String YEAR_REQUIRED = "YEAR_REQUIRED";
    public static final String INVALID_YEAR = "INVALID_YEAR";
    public static final String COMPANY_REQUIRED = "COMPANY_REQUIRED";
    public static final String COMPANY_TOO_LONG = "COMPANY_TOO_LONG";
    public static final String LINK_REQUIRED = "LINK_REQUIRED";
    public static final String LINK_TOO_LONG = "LINK_TOO_LONG";
    public static final String CATEGORY_REQUIRED = "CATEGORY_REQUIRED";
    public static final String INVALID_CATEGORY = "INVALID_CATEGORY";
    public static final String CATEGORY_INVALID = "CATEGORY_INVALID";
    public static final String STATUS_REQUIRED = "STATUS_REQUIRED";
    public static final String INVALID_STATUS = "INVALID_STATUS";
    public static final String IDS_REQUIRED = "IDS_REQUIRED";
    public static final String TOO_MANY_IDS = "TOO_MANY_IDS";
    // endregion

    // region 文件与导入导出
    public static final String FILE_REQUIRED = "FILE_REQUIRED";
    public static final String FILE_TOO_LARGE = "FILE_TOO_LARGE";
    public static final String FILE_UNREADABLE = "FILE_UNREADABLE";
    public static final String FILE_EMPTY = "FILE_EMPTY";
    public static final String FILE_MISSING = "FILE_MISSING";
    public static final String UNSUPPORTED_FILE_TYPE = "UNSUPPORTED_FILE_TYPE";
    public static final String INVALID_FILE_TYPE = "INVALID_FILE_TYPE";
    public static final String INVALID_EXCEL = "INVALID_EXCEL";
    public static final String TOO_MANY_ROWS = "TOO_MANY_ROWS";
    public static final String TEMPLATE_FAILED = "TEMPLATE_FAILED";
    public static final String EXPORT_FAILED = "EXPORT_FAILED";
    public static final String NAME_REQUIRED = "NAME_REQUIRED";
    public static final String NAME_TOO_LONG = "NAME_TOO_LONG";
    public static final String INVALID_TAGS = "INVALID_TAGS";
    public static final String TAG_TOO_LONG = "TAG_TOO_LONG";
    public static final String TOO_MANY_TAGS = "TOO_MANY_TAGS";
    public static final String CORRUPTED_TRASH = "CORRUPTED_TRASH";
    // endregion

    // region 表单加密与授权码
    public static final String ENCRYPTED_FORM_REQUIRED = "ENCRYPTED_FORM_REQUIRED";
    public static final String FORM_CRYPTO_UNAVAILABLE = "FORM_CRYPTO_UNAVAILABLE";
    public static final String INVALID_ENCRYPTED_FORM = "INVALID_ENCRYPTED_FORM";
    public static final String INVALID_SCOPE = "INVALID_SCOPE";
    public static final String INVALID_EXPIRY = "INVALID_EXPIRY";
    public static final String TOKEN_NOT_FOUND = "TOKEN_NOT_FOUND";
    // endregion

    // region 分享链接
    public static final String SHARE_PASSWORD_REQUIRED = "SHARE_PASSWORD_REQUIRED";
    public static final String SHARE_PASSWORD_INCORRECT = "SHARE_PASSWORD_INCORRECT";
    public static final String SHARE_PASSWORD_TOO_LONG = "SHARE_PASSWORD_TOO_LONG";
    // endregion

    // region 管理员与权限
    public static final String UNAUTHORIZED = "UNAUTHORIZED";
    public static final String FORBIDDEN = "FORBIDDEN";
    public static final String CANNOT_CHANGE_SELF_STATUS = "CANNOT_CHANGE_SELF_STATUS";
    public static final String REASON_TOO_LONG = "REASON_TOO_LONG";
    public static final String BAN_UNTIL_REQUIRED = "BAN_UNTIL_REQUIRED";
    public static final String INVALID_BAN_TYPE = "INVALID_BAN_TYPE";
    public static final String CANNOT_DELETE_SELF = "CANNOT_DELETE_SELF";
    public static final String LAST_ADMIN = "LAST_ADMIN";
    public static final String CANNOT_KICK_SELF = "CANNOT_KICK_SELF";
    public static final String USER_REQUIRED = "USER_REQUIRED";
    public static final String STORAGE_UNAVAILABLE = "STORAGE_UNAVAILABLE";
    public static final String PERMISSION_MISSING = "PERMISSION_MISSING";
    public static final String INVALID_IDLE_MINUTES = "INVALID_IDLE_MINUTES";
    public static final String CANCEL_APPLICATIONS_NOT_CLEARED = "CANCEL_APPLICATIONS_NOT_CLEARED";
    public static final String CANCEL_RESUMES_NOT_DELETED = "CANCEL_RESUMES_NOT_DELETED";
    public static final String CANCEL_TOKENS_NOT_DELETED = "CANCEL_TOKENS_NOT_DELETED";
    public static final String CANCEL_PERMISSION_NOT_DROPPED = "CANCEL_PERMISSION_NOT_DROPPED";
    // endregion

    // region 通用与参数校验
    public static final String INVALID_PARAMS = "INVALID_PARAMS";
    public static final String VALIDATION_REQUIRED = "VALIDATION_REQUIRED";
    public static final String VALIDATION_LENGTH = "VALIDATION_LENGTH";
    public static final String VALIDATION_FORMAT = "VALIDATION_FORMAT";
    public static final String VALIDATION_VALUE = "VALIDATION_VALUE";
    public static final String REQUEST_BODY_INVALID = "REQUEST_BODY_INVALID";
    public static final String MISSING_PARAMETER = "MISSING_PARAMETER";
    public static final String INVALID_PARAMETER = "INVALID_PARAMETER";
    public static final String UPLOAD_TOO_LARGE = "UPLOAD_TOO_LARGE";
    public static final String INVALID_MULTIPART = "INVALID_MULTIPART";
    public static final String UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE";
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    public static final String RESOURCE_NOT_FOUND = "RESOURCE_NOT_FOUND";
    public static final String SERVER_ERROR = "SERVER_ERROR";
    public static final String NOT_SIGNED_IN = "NOT_SIGNED_IN";
    public static final String ACCESS_DENIED = "ACCESS_DENIED";
    public static final String SERVICE_UNAVAILABLE = "SERVICE_UNAVAILABLE";
    public static final String TOO_MANY_REQUESTS = "TOO_MANY_REQUESTS";
    // endregion
}
