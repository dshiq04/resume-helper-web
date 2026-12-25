"""认证与账号服务（参照 Java AuthServiceImpl / UserAgreementServiceImpl）。"""

from __future__ import annotations

import logging
import re
import uuid
from datetime import datetime

import bcrypt
from sqlalchemy import func, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import (
    get_jwt_service,
    get_session_service,
    login_attempt_service,
)
from app.core.config import get_settings
from app.core.exceptions import BusinessException, ErrorCodes
from app.core.i18n import DEFAULT_LANGUAGE
from app.core.security import AuthPrincipal, SessionInfo, require_maintenance_available
from app.core.snowflake import next_id
from app.models.system import (
    SysPermission,
    SysTenant,
    SysUser,
    SysUserBan,
    SysUserPermission,
    UserAgreement,
    UserProfile,
)
from app.schemas.auth import (
    AgreementAcceptRequest,
    AuthVO,
    LoginRequest,
    ProfileUpdateRequest,
    RegisterRequest,
    UserAgreementVO,
    UserVO,
)

logger = logging.getLogger(__name__)

USERNAME_PATTERN = re.compile(r"^[A-Za-z0-9_.-]{3,32}$")
EMAIL_PATTERN = re.compile(
    r"^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@"
    r"[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
    r"(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$"
)
PHONE_PATTERN = re.compile(r"^[0-9]{6,15}$")
WEAK_PASSWORDS = {
    "12345678", "123456789", "1234567890", "87654321",
    "password", "password1", "password123", "passw0rd",
    "qwerty123", "qwertyuiop", "abc12345", "abcd1234",
    "11111111", "00000000", "admin123", "admin1234",
    "iloveyou", "welcome1", "letmein1", "resumetrail",
}
LANGUAGES = {"zh-CN", "zh-TW", "en", "ja", "ko", "ru"}


def clean(value: str | None) -> str:
    return value.strip() if value else ""


def normalize_username(value: str | None) -> str:
    return clean(value)


def full_phone(country_code: str | None, phone: str) -> str:
    code = clean(country_code)
    if not code:
        return phone
    if not code.startswith("+"):
        code = "+" + code
    value = re.sub(r"[\s-]", "", phone)
    if len(code) > 1 and value.startswith(code):
        value = value[len(code):]
    return code + value


def phone_digits(value: str | None) -> str:
    if not value:
        return ""
    return re.sub(r"[^0-9+]", "", value).replace("+", "")


def normalize_language(language: str | None, locale: str | None = None) -> str:
    value = clean(language)
    if value in LANGUAGES:
        return value
    loc = clean(locale).replace("_", "-").lower()
    if loc.startswith(("zh-tw", "zh-hk", "zh-hant")):
        return "zh-TW"
    if loc.startswith("zh"):
        return "zh-CN"
    for prefix in ("ja", "ko", "ru", "en"):
        if loc.startswith(prefix):
            return prefix
    return DEFAULT_LANGUAGE


def hash_password(password: str) -> str:
    return bcrypt.hashpw(password.encode("utf-8"), bcrypt.gensalt()).decode("ascii")


def verify_password(password: str, password_hash: str) -> bool:
    try:
        return bcrypt.checkpw(
            password.encode("utf-8"), password_hash.encode("ascii")
        )
    except ValueError:
        return False


def validate_password_policy(password: str | None) -> None:
    message = (
        "密码长度需为 8-64 位，且至少包含字母、数字、特殊字符中的两类，不能使用常见弱密码"
    )
    if not password:
        raise BusinessException.bad_request(ErrorCodes.WEAK_PASSWORD, message)
    if len(password) < 8 or len(password) > 64:
        raise BusinessException.bad_request(ErrorCodes.WEAK_PASSWORD, message)
    if any(ch.isspace() for ch in password):
        raise BusinessException.bad_request(ErrorCodes.WEAK_PASSWORD, message)
    if password.lower() in WEAK_PASSWORDS:
        raise BusinessException.bad_request(ErrorCodes.WEAK_PASSWORD, message)
    categories = (
        int(any(ch.isalpha() for ch in password))
        + int(any(ch.isdigit() for ch in password))
        + int(any(not ch.isalnum() for ch in password))
    )
    if categories < 2:
        raise BusinessException.bad_request(ErrorCodes.WEAK_PASSWORD, message)


def role_of(permissions: list[str]) -> str:
    if any(code.upper() == "ADMIN" for code in permissions):
        return "ADMIN"
    return "USER"


def describe_ban(ban: SysUserBan | None) -> str:
    if ban is None:
        return "该账号已被封禁"
    text = ""
    if ban.ban_type.upper() == "TEMPORARY" and ban.ban_until is not None:
        text += f"该账号已被暂时封禁，解封时间：{ban.ban_until.strftime('%Y-%m-%d %H:%M')}"
    else:
        text += "该账号已被永久封禁"
    if ban.banned_at is not None:
        text += f"；封禁时间：{ban.banned_at.strftime('%Y-%m-%d %H:%M')}"
    if ban.reason and ban.reason.strip():
        text += f"；原因：{ban.reason.strip()}"
    return text


class AuthService:
    def __init__(self) -> None:
        self._settings = get_settings()
        self._jwt = get_jwt_service()
        self._sessions = get_session_service()
        self._attempts = login_attempt_service

    # ---------------- 查询辅助 ----------------
    async def _permissions_of(self, db: AsyncSession, user_id: str) -> list[str]:
        stmt = (
            select(SysPermission.code)
            .join(
                SysUserPermission,
                SysUserPermission.permission_id == SysPermission.id,
            )
            .where(SysUserPermission.user_id == user_id)
            .order_by(SysPermission.id)
        )
        return list((await db.execute(stmt)).scalars().all())

    async def _grant_permission(
        self, db: AsyncSession, user_id: str, code: str
    ) -> None:
        permission = (
            await db.execute(select(SysPermission).where(SysPermission.code == code))
        ).scalar_one_or_none()
        if permission is None:
            if code.upper() == "USER":
                permission = SysPermission(
                    id=next_id(),
                    code="USER",
                    name="普通用户",
                    description="普通用户",
                    created_at=datetime.now(),
                )
                db.add(permission)
                await db.flush()
            else:
                raise BusinessException.internal(
                    ErrorCodes.PERMISSION_MISSING, f"权限不存在: {code}"
                )
        exists = (
            await db.execute(
                select(SysUserPermission.id).where(
                    SysUserPermission.user_id == user_id,
                    SysUserPermission.permission_id == permission.id,
                )
            )
        ).scalar_one_or_none()
        if exists is None:
            db.add(
                SysUserPermission(
                    id=next_id(),
                    user_id=user_id,
                    permission_id=permission.id,
                    created_at=datetime.now(),
                )
            )

    async def _active_ban(
        self, db: AsyncSession, user_id: str
    ) -> SysUserBan | None:
        now = datetime.now()
        stmt = (
            select(SysUserBan)
            .where(
                SysUserBan.user_id == user_id,
                SysUserBan.unbanned_at.is_(None),
                or_(
                    SysUserBan.ban_type == "PERMANENT",
                    SysUserBan.ban_until > now,
                ),
            )
            .order_by(SysUserBan.banned_at.desc())
            .limit(1)
        )
        return (await db.execute(stmt)).scalar_one_or_none()

    async def _user_view(self, db: AsyncSession, user: SysUser) -> UserVO:
        tenant = (
            await db.execute(select(SysTenant).where(SysTenant.id == user.tenant_id))
        ).scalar_one_or_none()
        profile = (
            await db.execute(
                select(UserProfile).where(UserProfile.user_id == user.id)
            )
        ).scalar_one_or_none()
        permissions = await self._permissions_of(db, user.id)
        ban = await self._active_ban(db, user.id)
        avatar_url = None
        if profile and profile.avatar_url:
            avatar_url = (
                profile.avatar_url
                if profile.avatar_url.startswith(("http://", "https://"))
                else f"/api/avatar/{user.id}"
            )
        status = "BANNED" if ban else (user.status or "NORMAL")
        return UserVO(
            id=user.id,
            tenant_id=user.tenant_id,
            username=user.username,
            display_name=user.display_name or user.username,
            role=role_of(permissions),
            status=status,
            tenant_name=tenant.name if tenant else "",
            avatar_url=avatar_url,
            permissions=permissions,
            enabled=bool(user.enabled),
            ban_type=ban.ban_type if ban else None,
            ban_until=ban.ban_until if ban else None,
            banned_at=ban.banned_at if ban else None,
            ban_reason=ban.reason if ban else None,
            created_at=user.created_at,
        )

    # ---------------- 登录 ----------------
    async def login(self, db: AsyncSession, request: LoginRequest) -> AuthVO:
        username = normalize_username(request.username)
        await self._attempts.check_not_locked(username)
        stmt = (
            select(SysUser)
            .where(
                SysUser.username == username,
                or_(SysUser.status.is_(None), SysUser.status != "CANCELLED"),
            )
            .order_by(SysUser.id.asc())
            .limit(1)
        )
        user = (await db.execute(stmt)).scalar_one_or_none()
        if user is None or not verify_password(request.password, user.password_hash):
            await self._attempts.record_failure(username)
            raise BusinessException.unauthorized(
                ErrorCodes.INVALID_CREDENTIALS, "用户名或密码错误"
            )
        await self._attempts.reset(username)
        if not bool(user.enabled):
            raise BusinessException.forbidden(
                ErrorCodes.ACCOUNT_DISABLED, "该账号已被停用"
            )
        ban = await self._active_ban(db, user.id)
        if ban is not None:
            raise BusinessException.forbidden(
                ErrorCodes.ACCOUNT_BANNED, describe_ban(ban)
            )
        if user.status and user.status.upper() == "BANNED":
            user.status = "NORMAL"
            await db.commit()

        permissions = await self._permissions_of(db, user.id)
        if not permissions:
            fallback = "USER" if (user.role or "USER").upper() == "USER" else user.role
            await self._grant_permission(db, user.id, fallback)
            await db.commit()
            permissions = await self._permissions_of(db, user.id)

        await require_maintenance_available(permissions)
        role = role_of(permissions)
        ttl_seconds = self._jwt.ttl_hours * 3600
        info = SessionInfo(
            user_id=user.id,
            tenant_id=user.tenant_id,
            username=user.username,
            display_name=user.display_name or user.username,
            role=role,
            permissions=permissions,
        )
        session_id = await self._sessions.create(info, ttl_seconds)
        token, expires_at = self._jwt.issue(
            user_id=user.id,
            tenant_id=user.tenant_id,
            username=user.username,
            display_name=user.display_name or user.username,
            role=role,
            session_id=session_id,
        )
        view = await self._user_view(db, user)
        return AuthVO(token=token, expires_at=expires_at, user=view)

    # ---------------- 注册 ----------------
    async def register(self, db: AsyncSession, request: RegisterRequest) -> AuthVO:
        # 维护期间不开放注册：新账号必然是普通用户，无法登录。
        await require_maintenance_available([])
        contact_type = clean(request.contact_type).lower()
        phone = clean(request.phone)
        email = clean(request.email)
        if contact_type == "phone":
            email = ""
        elif contact_type == "email":
            phone = ""
        elif contact_type:
            raise BusinessException.bad_request(
                ErrorCodes.INVALID_CONTACT_TYPE, "不支持的联系方式类型"
            )
        if not phone and not email:
            raise BusinessException.bad_request(
                ErrorCodes.CONTACT_REQUIRED, "请选择手机号或邮箱其中一种"
            )
        if phone and not PHONE_PATTERN.fullmatch(
            phone_digits(full_phone(request.country_code, phone))
        ):
            raise BusinessException.bad_request(
                ErrorCodes.INVALID_PHONE, "请输入正确的手机号"
            )
        if email and not EMAIL_PATTERN.fullmatch(email):
            raise BusinessException.bad_request(
                ErrorCodes.INVALID_EMAIL, "请输入正确的邮箱地址"
            )
        if request.password != request.confirm_password:
            raise BusinessException.bad_request(
                ErrorCodes.PASSWORD_MISMATCH, "两次输入的密码不一致"
            )
        validate_password_policy(request.password)
        username = normalize_username(request.username)
        if not USERNAME_PATTERN.fullmatch(username):
            raise BusinessException.bad_request(
                ErrorCodes.INVALID_USERNAME,
                "用户名只能包含字母、数字、下划线、点和短横线，长度 3-32 位",
            )
        reserved = normalize_username(self._settings.admin_username)
        if reserved and reserved.lower() == username.lower():
            raise BusinessException.conflict(
                ErrorCodes.USERNAME_RESERVED,
                "该用户名为系统保留的管理员用户名，请更换其他用户名",
            )
        existing = (
            await db.execute(
                select(SysUser.id).where(
                    SysUser.username == username,
                    or_(SysUser.status.is_(None), SysUser.status != "CANCELLED"),
                )
            )
        ).first()
        if existing is not None:
            raise BusinessException.conflict(
                ErrorCodes.USERNAME_TAKEN,
                "该用户名已被占用，请更换其他用户名或者直接登录",
            )

        full_phone_value = full_phone(request.country_code, phone) if phone else ""
        contact_conditions = []
        if full_phone_value:
            contact_conditions.append(UserProfile.phone == full_phone_value)
        if email:
            contact_conditions.append(func.lower(UserProfile.email) == email.lower())
        if contact_conditions:
            saved_profiles = (
                await db.execute(
                    select(UserProfile)
                    .join(SysUser, SysUser.id == UserProfile.user_id)
                    .where(
                        or_(SysUser.status.is_(None), SysUser.status != "CANCELLED"),
                        or_(*contact_conditions),
                    )
                )
            ).scalars().all()
            for saved in saved_profiles:
                if full_phone_value and phone_digits(saved.phone) == phone_digits(full_phone_value):
                    raise BusinessException.conflict(
                        ErrorCodes.CONTACT_TAKEN,
                        "当前手机号/邮箱已存在，请更换其他的手机号/邮箱或者直接登录",
                    )
                if (
                    email
                    and saved.email
                    and email.lower() == saved.email.strip().lower()
                ):
                    raise BusinessException.conflict(
                        ErrorCodes.CONTACT_TAKEN,
                        "当前手机号/邮箱已存在，请更换其他的手机号/邮箱或者直接登录",
                    )

        tenant_name = clean(request.tenant_name) or f"{username} 的工作区"
        if len(tenant_name) > 64:
            raise BusinessException.bad_request(
                ErrorCodes.TENANT_NAME_TOO_LONG, "工作区名称过长"
            )
        now = datetime.now()
        tenant = SysTenant(
            id=next_id(),
            code="ws-" + uuid.uuid4().hex[:12],
            name=tenant_name,
            created_at=now,
        )
        db.add(tenant)
        display_name = clean(request.display_name) or username
        user = SysUser(
            id=next_id(),
            tenant_id=tenant.id,
            username=username,
            password_hash=hash_password(request.password),
            display_name=display_name,
            role="USER",
            status="NORMAL",
            enabled=True,
            created_at=now,
            updated_at=now,
        )
        db.add(user)
        await self._grant_permission(db, user.id, "USER")
        db.add(
            UserAgreement(
                id=next_id(),
                tenant_id=tenant.id,
                user_id=user.id,
                accepted_at=now,
                language=normalize_language(
                    request.agreement_language, request.agreement_timezone
                ),
                signer_name=display_name,
                location=None,
                timezone=clean(request.agreement_timezone) or None,
                signed_ip=None,
            )
        )
        db.add(
            UserProfile(
                id=next_id(),
                tenant_id=tenant.id,
                user_id=user.id,
                phone=full_phone_value or None,
                email=email or None,
                created_at=now,
                updated_at=now,
            )
        )
        try:
            await db.commit()
        except Exception:
            await db.rollback()
            raise

        session = await self._create_session_with_permissions(user, ["USER"])
        view = await self._user_view(db, user)
        session.user = view
        return session

    async def _create_session_with_permissions(
        self, user: SysUser, permissions: list[str]
    ) -> AuthVO:
        role = role_of(permissions)
        ttl_seconds = self._jwt.ttl_hours * 3600
        info = SessionInfo(
            user_id=user.id,
            tenant_id=user.tenant_id,
            username=user.username,
            display_name=user.display_name or user.username,
            role=role,
            permissions=permissions,
        )
        session_id = await self._sessions.create(info, ttl_seconds)
        token, expires_at = self._jwt.issue(
            user_id=user.id,
            tenant_id=user.tenant_id,
            username=user.username,
            display_name=user.display_name or user.username,
            role=role,
            session_id=session_id,
        )
        return AuthVO(token=token, expires_at=expires_at)

    # ---------------- 当前用户 ----------------
    async def me(self, db: AsyncSession, principal: AuthPrincipal) -> UserVO:
        user = (
            await db.execute(select(SysUser).where(SysUser.id == principal.id))
        ).scalar_one_or_none()
        if user is None:
            raise BusinessException.unauthorized(
                ErrorCodes.USER_NOT_FOUND, "账号不存在"
            )
        return await self._user_view(db, user)

    async def update_profile(
        self, db: AsyncSession, principal: AuthPrincipal, request: ProfileUpdateRequest
    ) -> UserVO:
        user = (
            await db.execute(select(SysUser).where(SysUser.id == principal.id))
        ).scalar_one_or_none()
        if user is None:
            raise BusinessException.unauthorized(
                ErrorCodes.USER_NOT_FOUND, "账号不存在"
            )
        user.display_name = request.display_name.strip()
        user.updated_at = datetime.now()
        await db.commit()
        return await self._user_view(db, user)

    async def logout(self, principal: AuthPrincipal) -> dict:
        await self._sessions.delete(principal.session_id)
        return {"loggedOut": True}

    async def online(self, principal: AuthPrincipal) -> dict:
        return {
            "mode": "redis",
            "onlineCount": await self._sessions.count_online(principal.tenant_id),
            "current": True,
        }

    # ---------------- 用户协议 ----------------
    async def find_agreement(
        self, db: AsyncSession, user_id: str
    ) -> UserAgreementVO:
        user = (
            await db.execute(select(SysUser).where(SysUser.id == user_id))
        ).scalar_one_or_none()
        agreement = (
            await db.execute(
                select(UserAgreement)
                .where(UserAgreement.user_id == user_id)
                .order_by(UserAgreement.id.desc())
                .limit(1)
            )
        ).scalar_one_or_none()
        view = UserAgreementVO(
            signed=bool(agreement and agreement.accepted_at),
            user_id=user_id,
            username=user.username if user else None,
            display_name=(user.display_name or user.username) if user else None,
        )
        if user is not None:
            tenant = (
                await db.execute(
                    select(SysTenant).where(SysTenant.id == user.tenant_id)
                )
            ).scalar_one_or_none()
            view.tenant_name = tenant.name if tenant else ""
        if agreement is None:
            return view
        view.accepted_at = agreement.accepted_at
        view.language = agreement.language or DEFAULT_LANGUAGE
        view.signer_name = (
            agreement.signer_name
            or (user.display_name if user else None)
            or (user.username if user else None)
        )
        view.location = agreement.location or agreement.timezone
        view.timezone = agreement.timezone
        view.signed_ip = agreement.signed_ip
        return view

    async def accept_agreement(
        self,
        db: AsyncSession,
        principal: AuthPrincipal,
        request: AgreementAcceptRequest,
        remote_ip: str | None,
    ) -> UserAgreementVO:
        user = (
            await db.execute(select(SysUser).where(SysUser.id == principal.id))
        ).scalar_one_or_none()
        if user is None:
            return await self.find_agreement(db, principal.id)
        profile = (
            await db.execute(
                select(UserProfile).where(UserProfile.user_id == principal.id)
            )
        ).scalar_one_or_none()
        language = normalize_language(request.language, request.locale)
        timezone = clean(request.timezone) or None
        location = clean(request.location) or (
            clean(profile.location) if profile else ""
        ) or timezone
        signer_name = (
            (clean(profile.real_name) if profile else "")
            or clean(user.display_name)
            or user.username
        )
        signed_ip = clean(remote_ip)[:64] or None
        existing = (
            await db.execute(
                select(UserAgreement)
                .where(UserAgreement.user_id == user.id)
                .order_by(UserAgreement.id.desc())
                .limit(1)
            )
        ).scalar_one_or_none()
        now = datetime.now()
        if existing is None:
            db.add(
                UserAgreement(
                    id=next_id(),
                    tenant_id=user.tenant_id,
                    user_id=user.id,
                    accepted_at=now,
                    language=language,
                    signer_name=signer_name,
                    location=location,
                    timezone=timezone,
                    signed_ip=signed_ip,
                )
            )
        else:
            existing.accepted_at = existing.accepted_at or now
            existing.language = existing.language or language
            existing.signer_name = existing.signer_name or signer_name
            existing.location = existing.location or location
            existing.timezone = existing.timezone or timezone
            existing.signed_ip = existing.signed_ip or signed_ip
        await db.commit()
        return await self.find_agreement(db, user.id)


auth_service = AuthService()
