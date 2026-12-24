"""认证与会话接口（参照 Java AuthController，路径前缀 /api/aigc/auth）。"""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Request
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_principal, get_optional_principal
from app.api.response import success_response
from app.core.security import AuthPrincipal
from app.db.session import get_session
from app.schemas.auth import (
    AgreementAcceptRequest,
    AuthVO,
    LoginRequest,
    ProfileUpdateRequest,
    RegisterRequest,
    UserAgreementVO,
    UserVO,
)
from app.schemas.common import Result
from app.services.auth_service import auth_service

router = APIRouter(prefix="/auth", tags=["auth"])


def _client_ip(request: Request) -> str:
    forwarded = request.headers.get("X-Forwarded-For")
    if forwarded and forwarded.strip():
        return forwarded.split(",")[0].strip()
    real_ip = request.headers.get("X-Real-IP")
    if real_ip and real_ip.strip():
        return real_ip.strip()
    return request.client.host if request.client else ""


@router.get(
    "/status",
    response_model=Result[dict[str, Any]],
    summary="探测账号体系状态",
)
async def auth_status(
    principal: AuthPrincipal | None = Depends(get_optional_principal),
):
    return success_response({"enabled": True, "authenticated": principal is not None})


@router.post(
    "/login",
    response_model=Result[AuthVO],
    summary="账号登录",
)
async def login(request: LoginRequest, db: AsyncSession = Depends(get_session)):
    return success_response(await auth_service.login(db, request))


@router.post(
    "/register",
    response_model=Result[AuthVO],
    summary="注册新账号",
)
async def register(request: RegisterRequest, db: AsyncSession = Depends(get_session)):
    return success_response(await auth_service.register(db, request))


@router.get(
    "/me",
    response_model=Result[UserVO],
    summary="查询当前登录用户",
)
async def me(
    principal: AuthPrincipal = Depends(get_current_principal),
    db: AsyncSession = Depends(get_session),
):
    return success_response(await auth_service.me(db, principal))


@router.put(
    "/me",
    response_model=Result[UserVO],
    summary="修改基本资料",
)
async def update_profile(
    request: ProfileUpdateRequest,
    principal: AuthPrincipal = Depends(get_current_principal),
    db: AsyncSession = Depends(get_session),
):
    return success_response(
        await auth_service.update_profile(db, principal, request)
    )


@router.post(
    "/logout",
    response_model=Result[dict[str, Any]],
    summary="退出登录",
)
async def logout(principal: AuthPrincipal = Depends(get_current_principal)):
    return success_response(await auth_service.logout(principal))


@router.get(
    "/online",
    response_model=Result[dict[str, Any]],
    summary="查询本人在线状态",
)
async def online(principal: AuthPrincipal = Depends(get_current_principal)):
    return success_response(await auth_service.online(principal))


@router.get(
    "/agreement",
    response_model=Result[UserAgreementVO],
    summary="查询协议签署状态",
)
async def get_agreement(
    principal: AuthPrincipal = Depends(get_current_principal),
    db: AsyncSession = Depends(get_session),
):
    return success_response(await auth_service.find_agreement(db, principal.id))


@router.post(
    "/agreement",
    response_model=Result[UserAgreementVO],
    summary="签署用户协议",
)
async def accept_agreement(
    request: AgreementAcceptRequest,
    http_request: Request,
    principal: AuthPrincipal = Depends(get_current_principal),
    db: AsyncSession = Depends(get_session),
):
    return success_response(
        await auth_service.accept_agreement(
            db, principal, request, _client_ip(http_request)
        )
    )
