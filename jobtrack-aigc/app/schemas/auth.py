"""认证相关请求 / 响应实体（参照 Java LoginDTO / RegisterDTO / UserVO / AuthVO 等）。"""

from __future__ import annotations

from pydantic import Field, field_validator, model_validator

from app.schemas.base import CamelModel, LocalDateTime


class LoginRequest(CamelModel):
    username: str = Field(min_length=1, max_length=64, description="登录用户名")
    password: str = Field(min_length=1, max_length=128, description="登录密码")
    captcha_id: str | None = Field(default=None, max_length=64)
    captcha_code: str | None = Field(default=None, max_length=16)

    @field_validator("username")
    @classmethod
    def strip_username(cls, value: str) -> str:
        value = value.strip()
        if not value:
            raise ValueError("请输入用户名")
        return value


class RegisterRequest(CamelModel):
    username: str = Field(min_length=1, max_length=64)
    password: str = Field(min_length=1, max_length=128)
    confirm_password: str = Field(min_length=1, max_length=128)
    display_name: str = Field(min_length=1, max_length=64)
    tenant_name: str | None = Field(default=None, max_length=64)
    country_code: str | None = Field(default=None, max_length=8)
    contact_type: str | None = Field(default=None, pattern=r"^$|phone|email")
    phone: str | None = Field(default=None, pattern=r"^$|\d{5,15}$")
    email: str | None = Field(default=None, max_length=128)
    agreement_accepted: bool | None = None
    agreement_language: str | None = Field(
        default=None, pattern=r"^$|zh-CN|zh-TW|en|ja|ko|ru"
    )
    agreement_timezone: str | None = Field(default=None, max_length=64)
    captcha_id: str | None = Field(default=None, max_length=64)
    captcha_code: str | None = Field(default=None, max_length=16)

    @field_validator("username")
    @classmethod
    def validate_username(cls, value: str) -> str:
        value = value.strip()
        import re

        if not re.fullmatch(r"[A-Za-z0-9_.-]{3,32}", value):
            raise ValueError("用户名只能包含字母、数字、下划线、点和短横线，长度 3-32 位")
        return value

    @field_validator("email")
    @classmethod
    def validate_email(cls, value: str | None) -> str | None:
        if value is None or not value.strip():
            return value
        import re

        pattern = (
            r"^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@"
            r"[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
            r"(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$"
        )
        if not re.fullmatch(pattern, value.strip()):
            raise ValueError("请输入正确的邮箱地址")
        return value.strip()

    @model_validator(mode="after")
    def validate_confirm_and_agreement(self) -> "RegisterRequest":
        if self.password != self.confirm_password:
            raise ValueError("两次输入的密码不一致")
        if self.agreement_accepted is not True:
            raise ValueError("请先阅读并同意用户协议")
        return self


class ProfileUpdateRequest(CamelModel):
    display_name: str = Field(min_length=1, max_length=64)

    @field_validator("display_name")
    @classmethod
    def strip_display_name(cls, value: str) -> str:
        value = value.strip()
        if not value:
            raise ValueError("请输入昵称")
        return value


class AgreementAcceptRequest(CamelModel):
    language: str | None = Field(default=None, pattern=r"^$|zh-CN|zh-TW|en|ja|ko|ru")
    location: str | None = Field(default=None, max_length=255)
    timezone: str | None = Field(default=None, max_length=64)
    locale: str | None = Field(default=None, max_length=35)


class UserVO(CamelModel):
    id: str
    tenant_id: str
    username: str
    display_name: str
    role: str
    status: str
    tenant_name: str
    avatar_url: str | None = None
    permissions: list[str] = Field(default_factory=list)
    enabled: bool | None = None
    ban_type: str | None = None
    ban_until: LocalDateTime | None = None
    banned_at: LocalDateTime | None = None
    ban_reason: str | None = None
    created_at: LocalDateTime | None = None


class AuthVO(CamelModel):
    token: str | None = None
    expires_at: LocalDateTime | None = None
    user: UserVO | None = None
    mfa_required: bool | None = None
    mfa_ticket: str | None = None
    mfa_expires_at: LocalDateTime | None = None


class UserAgreementVO(CamelModel):
    signed: bool = False
    user_id: str | None = None
    username: str | None = None
    display_name: str | None = None
    tenant_name: str | None = None
    accepted_at: LocalDateTime | None = None
    language: str | None = None
    signer_name: str | None = None
    location: str | None = None
    timezone: str | None = None
    signed_ip: str | None = None
