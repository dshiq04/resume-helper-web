"""FastAPI 安全依赖（对应 Java JwtAuthenticationFilter + SecurityConfig 授权规则）。

使用 fastapi.security.HTTPBearer 从 Authorization: Bearer <jwt> 解析令牌，
校验 JWT 签名与有效期，并在 redis 中核对服务端会话。
"""

from __future__ import annotations

from collections.abc import Callable
from datetime import datetime

from fastapi import Depends, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy import or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.exceptions import BusinessException, ErrorCodes
from app.core.security import (
    AuthPrincipal,
    JwtService,
    LoginAttemptService,
    SessionService,
)
from app.db.session import get_session
from app.models.system import SysUserBan

bearer_scheme = HTTPBearer(
    auto_error=False,
    scheme_name="bearer-jwt",
    description="登录后获得的 JWT，格式：Bearer <token>",
)

_jwt_service = JwtService()
_session_service = SessionService()
login_attempt_service = LoginAttemptService()


def get_jwt_service() -> JwtService:
    return _jwt_service


def get_session_service() -> SessionService:
    return _session_service


async def _active_ban(db: AsyncSession, user_id: str) -> SysUserBan | None:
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


async def get_optional_principal(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
    db: AsyncSession = Depends(get_session),
) -> AuthPrincipal | None:
    """解析可选登录态：token 缺失或无效返回 None（不抛 401）。"""
    if credentials is None or credentials.scheme.lower() != "bearer":
        return None
    token = (credentials.credentials or "").strip()
    if not token or token.startswith("rt_"):
        return None
    try:
        principal = _jwt_service.parse(token)
    except Exception:
        return None
    if not principal.session_id:
        return None

    session_info = await _session_service.resolve(
        principal.session_id, _jwt_service.ttl_hours * 3600
    )
    if session_info is None:
        return None

    ban = await _active_ban(db, session_info.user_id)
    if ban is not None:
        raise BusinessException.forbidden(
            ErrorCodes.ACCOUNT_BANNED, _ban_message(ban)
        )

    permissions = list(session_info.permissions or [])
    role = session_info.role or principal.role or "USER"
    return AuthPrincipal(
        id=session_info.user_id,
        tenant_id=session_info.tenant_id,
        username=session_info.username,
        display_name=session_info.display_name,
        role=role,
        session_id=principal.session_id,
        permissions=permissions,
        expires_at=principal.expires_at,
    )


def _ban_message(ban: SysUserBan) -> str:
    if ban.ban_type == "TEMPORARY" and ban.ban_until is not None:
        text = f"该账号已被暂时封禁，解封时间：{ban.ban_until.strftime('%Y-%m-%d %H:%M')}"
    else:
        text = "该账号已被永久封禁"
    if ban.banned_at is not None:
        text += f"；封禁时间：{ban.banned_at.strftime('%Y-%m-%d %H:%M')}"
    if ban.reason and ban.reason.strip():
        text += f"；原因：{ban.reason.strip()}"
    return text


async def get_current_principal(
    request: Request,
    principal: AuthPrincipal | None = Depends(get_optional_principal),
) -> AuthPrincipal:
    """必须登录：未携带有效 JWT 或会话不存在返回 401（对应 RestAuthenticationEntryPoint）。"""
    if principal is None:
        raise BusinessException.unauthorized(
            None, "用户未登录", message_key="NOT_SIGNED_IN"
        )
    request.state.principal = principal
    return principal


def require_roles(*roles: str) -> Callable:
    """角色校验依赖工厂（对应 Spring Security hasAnyRole）。"""

    async def _checker(
        principal: AuthPrincipal = Depends(get_current_principal),
    ) -> AuthPrincipal:
        if not principal.has_any_role(roles):
            raise BusinessException.forbidden(
                None, "没有权限执行该操作", message_key="ACCESS_DENIED"
            )
        return principal

    return _checker


def require_permission(code: str) -> Callable:
    """权限编码校验依赖工厂（对应 Java sys_user_permission 授权）。"""

    async def _checker(
        principal: AuthPrincipal = Depends(get_current_principal),
    ) -> AuthPrincipal:
        if code.upper() not in {p.upper() for p in principal.permissions}:
            raise BusinessException.forbidden(
                None, "没有权限执行该操作", message_key="ACCESS_DENIED"
            )
        return principal

    return _checker
