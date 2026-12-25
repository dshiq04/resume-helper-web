import asyncio
import json
import time
from pathlib import Path

import fakeredis.aioredis
import jwt
from httpx import ASGITransport, AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker, create_async_engine
from sqlalchemy.pool import NullPool

from app.core.config import get_settings
from app.core.redis import set_redis
from app.db.base import Base
from app.db.session import get_session
from app.main import app
from tests.auth_helpers import (
    create_oauth_state,
    create_rsa_jwk,
    make_oauth_token,
    seed_database,
)


def test_oauth2_resource_server_flow(tmp_path: Path, monkeypatch):
    asyncio.run(_scenario(tmp_path, monkeypatch))


async def _scenario(tmp_path: Path, monkeypatch):
    jwk_file, private_pem = create_rsa_jwk(tmp_path)
    settings = get_settings()
    monkeypatch.setattr(settings, "oauth_jwk_file", str(jwk_file))
    monkeypatch.setattr(settings, "oauth_jwks_uri", None)

    engine = create_async_engine(
        f"sqlite+aiosqlite:///{tmp_path / 'test.db'}",
        poolclass=NullPool,
    )
    async with engine.begin() as conn:
        await conn.run_sync(Base.metadata.create_all)
    session_factory = async_sessionmaker(
        engine, class_=AsyncSession, expire_on_commit=False
    )
    await seed_database(session_factory)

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
            # 未登录 + 英文错误文案
            resp = await client.get(
                "/api/aigc/auth/me", headers={"Accept-Language": "en"}
            )
            assert resp.status_code == 401
            assert resp.json()["message"] == "Not signed in"

            # 旧登录 HS256 JWT 即使会话存在也必须被拒绝（仅支持 OAuth 2.1 令牌）
            await create_oauth_state(fake_redis)
            hs256 = jwt.encode(
                {
                    "sub": "1",
                    "tenantId": "10",
                    "username": "sso_user",
                    "displayName": "单点用户",
                    "role": "USER",
                    "sid": "sid-1",
                    "iat": int(time.time()),
                    "exp": int(time.time()) + 3600,
                },
                "jobtrack-local-dev-secret-change-me-0123456789abcdef",
                algorithm="HS256",
            )
            resp = await client.get(
                "/api/aigc/auth/me",
                headers={"Authorization": f"Bearer {hs256}"},
            )
            assert resp.status_code == 401

            oauth_token = make_oauth_token(private_pem)
            headers = {"Authorization": f"Bearer {oauth_token}"}

            resp = await client.get("/api/aigc/auth/me", headers=headers)
            assert resp.status_code == 200, resp.text
            assert resp.json()["data"]["id"] == "1"

            # 修改昵称
            resp = await client.put(
                "/api/aigc/auth/me",
                json={"displayName": "新昵称"},
                headers=headers,
            )
            assert resp.status_code == 200, resp.text
            assert resp.json()["data"]["displayName"] == "新昵称"

            # 协议查询与补签
            resp = await client.get("/api/aigc/auth/agreement", headers=headers)
            assert resp.status_code == 200
            assert resp.json()["data"]["signed"] is True
            resp = await client.post(
                "/api/aigc/auth/agreement",
                json={"language": "en", "timezone": "Asia/Shanghai"},
                headers={**headers, "X-Request-Id": "idem-agreement-1"},
            )
            assert resp.status_code == 200
            resp = await client.post(
                "/api/aigc/auth/agreement",
                json={"language": "en", "timezone": "Asia/Shanghai"},
                headers={**headers, "X-Request-Id": "idem-agreement-1"},
            )
            assert resp.status_code == 409

            # OAuth 会话 jti 不一致（退出/刷新后旧令牌）必须拒绝
            await fake_redis.set(
                "jobtrack:oauth2:sso:oauth-sid-1",
                json.dumps(
                    {
                        "sid": "sid-1",
                        "tokenId": "other-jti",
                        "userId": "1",
                        "clientId": "resumetrail-extension",
                        "expiresAt": int(time.time() * 1000) + 3_600_000,
                    }
                ),
            )
            resp = await client.get("/api/aigc/auth/me", headers=headers)
            assert resp.status_code == 401

            # 登录/注册接口不再作为 AIGC 资源服务器能力暴露
            resp = await client.post(
                "/api/aigc/auth/login",
                json={"username": "sso_user", "password": "ResumeTrail@2026"},
            )
            assert resp.status_code == 404
            resp = await client.post(
                "/api/aigc/auth/register",
                json={"username": "new_user"},
            )
            assert resp.status_code == 404

            # GET 频次拦截：同一 X-Request-Id 第 5 次返回 429
            for index in range(5):
                resp = await client.get(
                    "/api/aigc/health",
                    headers={"X-Request-Id": "freq-test-1"},
                )
                expected = 429 if index == 4 else 200
                assert resp.status_code == expected, resp.text
    finally:
        app.dependency_overrides.clear()
        set_redis(None)
        await fake_redis.aclose()
        await engine.dispose()
