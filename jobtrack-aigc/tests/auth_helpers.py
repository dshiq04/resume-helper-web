from __future__ import annotations

import base64
import json
import time
from datetime import datetime, timezone
from pathlib import Path

import jwt
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import SessionInfo
from app.models.system import (
    SysPermission,
    SysTenant,
    SysUser,
    SysUserPermission,
    UserAgreement,
    UserProfile,
)


def b64url(value: int) -> str:
    raw = value.to_bytes((value.bit_length() + 7) // 8, "big")
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode("ascii")


def create_rsa_jwk(tmp_path: Path, kid: str = "test-kid"):
    private_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    public_numbers = private_key.public_key().public_numbers()
    jwk = {
        "kty": "RSA",
        "kid": kid,
        "use": "sig",
        "alg": "RS256",
        "n": b64url(public_numbers.n),
        "e": b64url(public_numbers.e),
    }
    jwk_file = tmp_path / "oauth2-jwk.json"
    jwk_file.write_text(json.dumps({"keys": [jwk]}), encoding="utf-8")
    private_pem = private_key.private_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PrivateFormat.PKCS8,
        encryption_algorithm=serialization.NoEncryption(),
    )
    return jwk_file, private_pem


def seed_user(user_id: str = "1", tenant_id: str = "10", username: str = "sso_user"):
    tenant = SysTenant(id=tenant_id, code=f"ws-{tenant_id}", name="测试工作区")
    user = SysUser(
        id=user_id,
        tenant_id=tenant_id,
        username=username,
        password_hash="unused",
        display_name="单点用户",
        role="USER",
        status="NORMAL",
        enabled=True,
    )
    permission = SysPermission(id="100", code="USER", name="普通用户")
    link = SysUserPermission(id="200", user_id=user_id, permission_id=permission.id)
    profile = UserProfile(
        id="300",
        tenant_id=tenant_id,
        user_id=user_id,
        email="sso@example.com",
    )
    agreement = UserAgreement(
        id="400",
        tenant_id=tenant_id,
        user_id=user_id,
        accepted_at=datetime.now(),
        language="zh-CN",
        signer_name="单点用户",
    )
    return [tenant, user, permission, link, profile, agreement]


async def seed_database(session_factory):
    async with session_factory() as session:
        for item in seed_user():
            session.add(item)
        await session.commit()


def session_info(
    user_id: str = "1",
    tenant_id: str = "10",
    username: str = "sso_user",
) -> SessionInfo:
    return SessionInfo(
        user_id=user_id,
        tenant_id=tenant_id,
        username=username,
        display_name="单点用户",
        role="USER",
        permissions=["USER"],
    )


async def create_oauth_state(
    fake_redis,
    *,
    user_id: str = "1",
    tenant_id: str = "10",
    username: str = "sso_user",
    sid: str = "sid-1",
    oauth_sid: str = "oauth-sid-1",
    jti: str = "jti-1",
    expires_in_ms: int = 3_600_000,
):
    info = session_info(user_id=user_id, tenant_id=tenant_id, username=username)
    await fake_redis.set(
        f"jobtrack:session:{sid}",
        info.model_dump_json(by_alias=True),
        px=max(60_000, expires_in_ms),
    )
    await fake_redis.set(
        f"jobtrack:oauth2:sso:{oauth_sid}",
        json.dumps(
            {
                "sid": sid,
                "tokenId": jti,
                "userId": user_id,
                "clientId": "resumetrail-extension",
                "expiresAt": int(time.time() * 1000) + expires_in_ms,
            }
        ),
    )


def make_oauth_token(
    private_pem: bytes,
    *,
    user_id: str = "1",
    tenant_id: str = "10",
    username: str = "sso_user",
    sid: str = "sid-1",
    oauth_sid: str = "oauth-sid-1",
    jti: str = "jti-1",
    kid: str = "test-kid",
    expires_in: int = 3600,
) -> str:
    now = int(time.time())
    return jwt.encode(
        {
            "sub": user_id,
            "aud": ["resumetrail-aigc"],
            "sid": sid,
            "oauth_sid": oauth_sid,
            "jti": jti,
            "iat": now,
            "exp": now + expires_in,
            "scope": ["dashboard", "applications"],
            "tenant_id": tenant_id,
            "username": username,
            "display_name": "单点用户",
        },
        private_pem,
        algorithm="RS256",
        headers={"kid": kid},
    )
