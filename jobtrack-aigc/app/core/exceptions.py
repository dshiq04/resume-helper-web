"""业务异常与错误码常量（对应 Java BusinessException / ErrorCodes）。"""

from __future__ import annotations

from typing import ClassVar


class ErrorCodes:
    NOT_FOUND: ClassVar[str] = "not_found"
    UNAUTHORIZED: ClassVar[str] = "unauthorized"
    FORBIDDEN: ClassVar[str] = "forbidden"
    INVALID_REQUEST: ClassVar[str] = "invalid_request"
    INVALID_ID: ClassVar[str] = "invalid_id"
    INVALID_PARAMS: ClassVar[str] = "invalid_params"
    DUPLICATE_REQUEST: ClassVar[str] = "duplicate_request"
    REQUEST_ID_REQUIRED: ClassVar[str] = "request_id_required"
    INSERT_FAILED: ClassVar[str] = "insert_failed"
    UPDATE_FAILED: ClassVar[str] = "update_failed"
    DELETE_FAILED: ClassVar[str] = "delete_failed"

    USER_NOT_FOUND: ClassVar[str] = "user_not_found"
    INVALID_CREDENTIALS: ClassVar[str] = "invalid_credentials"
    INVALID_USERNAME: ClassVar[str] = "invalid_username"
    USERNAME_TAKEN: ClassVar[str] = "username_taken"
    USERNAME_RESERVED: ClassVar[str] = "username_reserved"
    INVALID_PASSWORD: ClassVar[str] = "invalid_password"
    WEAK_PASSWORD: ClassVar[str] = "weak_password"
    PASSWORD_MISMATCH: ClassVar[str] = "password_mismatch"
    SAME_PASSWORD: ClassVar[str] = "same_password"
    ACCOUNT_DISABLED: ClassVar[str] = "account_disabled"
    ACCOUNT_BANNED: ClassVar[str] = "account_banned"
    LOGIN_LOCKED: ClassVar[str] = "login_locked"
    AGREEMENT_REQUIRED: ClassVar[str] = "agreement_required"
    TENANT_NAME_TOO_LONG: ClassVar[str] = "tenant_name_too_long"
    CONTACT_REQUIRED: ClassVar[str] = "contact_required"
    CONTACT_TAKEN: ClassVar[str] = "contact_taken"
    INVALID_CONTACT_TYPE: ClassVar[str] = "invalid_contact_type"
    INVALID_PHONE: ClassVar[str] = "invalid_phone"
    INVALID_EMAIL: ClassVar[str] = "invalid_email"
    PERMISSION_MISSING: ClassVar[str] = "permission_missing"
    NOT_SIGNED_IN: ClassVar[str] = "not_signed_in"
    ACCESS_DENIED: ClassVar[str] = "access_denied"
    SERVICE_UNAVAILABLE: ClassVar[str] = "service_unavailable"
    TOO_MANY_REQUESTS: ClassVar[str] = "too_many_requests"
    METHOD_NOT_ALLOWED: ClassVar[str] = "method_not_allowed"
    RESOURCE_NOT_FOUND: ClassVar[str] = "resource_not_found"
    REQUEST_BODY_INVALID: ClassVar[str] = "request_body_invalid"
    MISSING_PARAMETER: ClassVar[str] = "missing_parameter"
    INVALID_PARAMETER: ClassVar[str] = "invalid_parameter"
    VALIDATION_REQUIRED: ClassVar[str] = "validation_required"
    VALIDATION_LENGTH: ClassVar[str] = "validation_length"
    VALIDATION_FORMAT: ClassVar[str] = "validation_format"
    VALIDATION_VALUE: ClassVar[str] = "validation_value"
    SERVER_ERROR: ClassVar[str] = "server_error"
    MAINTENANCE: ClassVar[str] = "maintenance"


class BusinessException(Exception):
    """可直接映射为 HTTP 响应的业务异常。"""

    def __init__(
        self,
        status: int,
        message: str,
        code: str | None = None,
        message_key: str | None = None,
    ) -> None:
        super().__init__(message)
        self.status = status
        self.message = message
        self.code = code
        self.message_key = message_key

    @classmethod
    def bad_request(
        cls, code: str | None, message: str, message_key: str | None = None
    ) -> "BusinessException":
        return cls(400, message, code, message_key)

    @classmethod
    def unauthorized(
        cls, code: str | None, message: str, message_key: str | None = None
    ) -> "BusinessException":
        return cls(401, message, code, message_key)

    @classmethod
    def forbidden(
        cls, code: str | None, message: str, message_key: str | None = None
    ) -> "BusinessException":
        return cls(403, message, code, message_key)

    @classmethod
    def not_found(
        cls, code: str | None, message: str, message_key: str | None = None
    ) -> "BusinessException":
        return cls(404, message, code, message_key)

    @classmethod
    def conflict(
        cls, code: str | None, message: str, message_key: str | None = None
    ) -> "BusinessException":
        return cls(409, message, code, message_key)

    @classmethod
    def locked(
        cls, code: str | None, message: str, message_key: str | None = None
    ) -> "BusinessException":
        return cls(423, message, code, message_key)

    @classmethod
    def unavailable(
        cls, code: str | None, message: str, message_key: str | None = None
    ) -> "BusinessException":
        return cls(503, message, code, message_key)

    @classmethod
    def internal(
        cls, code: str | None, message: str, message_key: str | None = None
    ) -> "BusinessException":
        return cls(500, message, code, message_key)
