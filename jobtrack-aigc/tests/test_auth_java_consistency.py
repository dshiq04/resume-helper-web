import asyncio
import base64
import json
import time
from pathlib import Path

import fakeredis.aioredis
import jwt
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from httpx import ASGITransport, AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker, create_async_engine
from sqlalchemy.pool import NullPool

from app.core.config import get_settings
from app.core.redis import set_redis
from app.db.base import Base
from app.db.session import get_session
from app.main import app


def _b64url(value: int) -> str:
    raw = value.to_bytes((value.bit_length() + 7) // 8, "big")
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode("ascii")


def _rsa_keypair(tmp_path: Path, kid: str):
    private_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    public_numbers = private_key.public_key().public_numbers()
    jwk = {
        "kty": "RSA",
        "kid": kid,
        "use": "sig",
        "alg": "RS256",
        "n": _b64url(public_numbers.n),
        "e": _b64url(public_numbers.e),
    }
    jwk_file = tmp_path / "oauth2-jwk.json"
    jwk_file.write_text(json.dumps({"keys": [jwk]}), encoding="utf-8")
    private_pem = private_key.private_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PrivateFormat.PKCS8,
        encryption_algorithm=serialization.NoEncryption(),
    )
    return jwk_file, private_pem


def test_aigc_accepts_java_login_and_oauth2_tokens(tmp_path: Path, monkeypatch):
    asyncio.run(_scenario(tmp_path, monkeypatch))


async def _scenario(tmp_path: Path, monkeypatch):
    jwk_file, private_pem = _rsa_keypair(tmp_path, "test-kid")
    settings = get_settings()
    monkeypatch.setattr(settings, "oauth_jwk_file", str(jwk_file))

    engine = create_async_engine(
        f"sqlite+aiosqlite:///{tmp_path / 'test.db'}",
        poolclass=NullPool,
    )
    async with engine.begin() as conn:
        await conn.run_sync(Base.metadata.create_all)
    session_factory = async_sessionmaker(
        engine, class_=AsyncSession, expire_on_commit=False
    )

    async def override_get_session():
        async with session_factory() as session:
            try:
                yield session
            except Exception:
                await session.rollback()
                raise

    fake_redis = fakeredis.aioredis.FakeRedis(decode_responses=True)
    app.dependency_overrides[get_session] = override_get_session
    set_redis(fake_redis)
    try:
        transport = ASGITransport(app=app)
        async with AsyncClient(transport=transport, base_url="http://test") as client:
            register_body = {
                "username": "java_sso_user",
                "password": "ResumeTrail@2026",
                "confirmPassword": "ResumeTrail@2026",
                "displayName": "单点用户",
                "tenantName": "测试工作区",
                "contactType": "email",
                "email": "sso@example.com",
                "agreementAccepted": True,
                "agreementLanguage": "zh-CN",
            }
            resp = await client.post("/api/aigc/auth/register", json=register_body)
            assert resp.status_code == 200, resp.text
            data = resp.json()["data"]
            login_token = data["token"]
            user_id = data["user"]["id"]

            # 与 Java SessionService 共用 jobtrack: 前缀，且 JSON 字段为 Java camelCase 结构。
            claims = jwt.decode(login_token, options={"verify_signature": False})
            sid = claims["sid"]
            raw_session = await fake_redis.get(f"jobtrack:session:{sid}")
            assert raw_session is not None
            assert await fake_redis.get(f"jobtrack:aigc:session:{sid}") is None
            session_json = json.loads(raw_session)
            assert session_json["userId"] == user_id
            assert "tenantId" in session_json and "displayName" in session_json
            assert "createdAt" in session_json

            # Java 登录 JWT（同一 HS256 密钥、同一会话存储）AIGC 可直接识别。
            resp = await client.get(
                "/api/aigc/auth/me",
                headers={"Authorization": f"Bearer {login_token}"},
            )
            assert resp.status_code == 200, resp.text

            # Java OAuth 2.1 RS256 访问令牌：校验 JWK 签名 + Redis OAuth 会话 sid/jti。
            oauth_sid = "oauth-session-1"
            jti = "oauth-jti-1"
            now = int(time.time())
            oauth_token = jwt.encode(
                {
                    "sub": user_id,
                    "sid": sid,
                    "oauth_sid": oauth_sid,
                    "jti": jti,
                    "iat": now,
                    "exp": now + 3600,
                    "scope": ["dashboard", "applications"],
                    "tenant_id": session_json["tenantId"],
                    "username": session_json["username"],
                    "display_name": session_json["displayName"],
                },
                private_pem,
                algorithm="RS256",
                headers={"kid": "test-kid"},
            )
            oauth_key = f"jobtrack:oauth2:sso:{oauth_sid}"
            await fake_redis.set(
                oauth_key,
                json.dumps(
                    {
                        "sid": sid,
                        "tokenId": jti,
                        "userId": user_id,
                        "clientId": "resumetrail-extension",
                        "expiresAt": int(time.time() * 1000) + 3_600_000,
                    }
                ),
            )
            resp = await client.get(
                "/api/aigc/auth/me",
                headers={"Authorization": f"Bearer {oauth_token}"},
            )
            assert resp.status_code == 200, resp.text
            assert resp.json()["data"]["id"] == user_id

            # OAuth 会话 jti 不一致（退出/重新签发）时必须拒绝。
            await fake_redis.set(
                oauth_key,
                json.dumps(
                    {
                        "sid": sid,
                        "tokenId": "other-jti",
                        "userId": user_id,
                        "clientId": "resumetrail-extension",
                        "expiresAt": int(time.time() * 1000) + 3_600_000,
                    }
                ),
            )
            resp = await client.get(
                "/api/aigc/auth/me",
                headers={"Authorization": f"Bearer {oauth_token}"},
            )
            assert resp.status_code == 401
    finally:
        app.dependency_overrides.clear()
        set_redis(None)
        await fake_redis.aclose()
        await engine.dispose()
