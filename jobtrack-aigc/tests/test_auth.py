import asyncio
import re
from pathlib import Path

import fakeredis.aioredis
from httpx import ASGITransport, AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker, create_async_engine
from sqlalchemy.pool import NullPool

from app.core.redis import set_redis
from app.db.base import Base
from app.db.session import get_session
from app.main import app


def test_auth_flow_with_sqlite_and_fake_redis(tmp_path: Path):
    async def scenario():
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
                    "username": "test_user",
                    "password": "ResumeTrail@2026",
                    "confirmPassword": "ResumeTrail@2026",
                    "displayName": "测试用户",
                    "tenantName": "测试工作区",
                    "contactType": "email",
                    "email": "test@example.com",
                    "agreementAccepted": True,
                    "agreementLanguage": "zh-CN",
                }
                resp = await client.post(
                    "/api/aigc/auth/register", json=register_body
                )
                assert resp.status_code == 200, resp.text
                data = resp.json()["data"]
                assert data["token"]
                assert data["user"]["username"] == "test_user"
                assert data["user"]["tenantName"] == "测试工作区"
                local_dt = re.compile(r"^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$")
                assert local_dt.fullmatch(data["expiresAt"])
                assert local_dt.fullmatch(data["user"]["createdAt"])
                # 空字段不返回（对应 Jackson non_null）
                assert "mfaRequired" not in data
                assert "avatarUrl" not in data["user"]
                assert "banType" not in data["user"]
                token = data["token"]

                # 未登录访问 + 英文错误文案
                resp = await client.get(
                    "/api/aigc/auth/me", headers={"Accept-Language": "en"}
                )
                assert resp.status_code == 401
                assert resp.json()["message"] == "Not signed in"
                assert "errorCode" not in resp.json()
                assert "data" not in resp.json()

                # GET 带 token 获取当前用户
                resp = await client.get(
                    "/api/aigc/auth/me",
                    headers={"Authorization": f"Bearer {token}"},
                )
                assert resp.status_code == 200, resp.text
                assert resp.json()["data"]["tenantId"]

                # 修改昵称
                resp = await client.put(
                    "/api/aigc/auth/me",
                    json={"displayName": "新昵称"},
                    headers={"Authorization": f"Bearer {token}"},
                )
                assert resp.status_code == 200, resp.text
                assert resp.json()["data"]["displayName"] == "新昵称"

                # 协议查询与补签
                resp = await client.get(
                    "/api/aigc/auth/agreement",
                    headers={"Authorization": f"Bearer {token}"},
                )
                assert resp.status_code == 200
                assert resp.json()["data"]["signed"] is True
                resp = await client.post(
                    "/api/aigc/auth/agreement",
                    json={"language": "en", "timezone": "Asia/Shanghai"},
                    headers={"Authorization": f"Bearer {token}"},
                )
                assert resp.status_code == 200

                # 退出登录后旧 token 立即失效
                resp = await client.post(
                    "/api/aigc/auth/logout",
                    headers={"Authorization": f"Bearer {token}"},
                )
                assert resp.status_code == 200
                assert resp.json()["data"]["loggedOut"] is True
                resp = await client.get(
                    "/api/aigc/auth/me",
                    headers={"Authorization": f"Bearer {token}"},
                )
                assert resp.status_code == 401

                # 错误密码（英文文案）
                resp = await client.post(
                    "/api/aigc/auth/login",
                    json={"username": "test_user", "password": "WrongPass@123"},
                    headers={"Accept-Language": "en"},
                )
                assert resp.status_code == 401
                assert resp.json()["message"] == "Incorrect username or password"
                assert resp.json()["errorCode"] == "invalid_credentials"

                # 正确登录
                resp = await client.post(
                    "/api/aigc/auth/login",
                    json={"username": "test_user", "password": "ResumeTrail@2026"},
                )
                assert resp.status_code == 200, resp.text
                token2 = resp.json()["data"]["token"]

                # 幂等拦截：同一 X-Request-Id 的写请求重复提交返回 409
                headers = {
                    "Authorization": f"Bearer {token2}",
                    "X-Request-Id": "idem-test-1",
                }
                resp = await client.post(
                    "/api/aigc/auth/logout", headers=headers
                )
                assert resp.status_code == 200
                resp = await client.post(
                    "/api/aigc/auth/logout", headers=headers
                )
                assert resp.status_code == 409
                assert resp.json()["code"] == 409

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

    asyncio.run(scenario())
