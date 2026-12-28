import asyncio
import json
from pathlib import Path

import fakeredis.aioredis
import httpx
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


def test_aigc_validates_oauth_token_via_remote_jwks(tmp_path: Path, monkeypatch):
    asyncio.run(_scenario(tmp_path, monkeypatch))


async def _scenario(tmp_path: Path, monkeypatch):
    jwk_file, private_pem = create_rsa_jwk(tmp_path, kid="remote-kid")
    jwks_payload = json.loads(jwk_file.read_text(encoding="utf-8"))
    settings = get_settings()
    monkeypatch.setattr(settings, "oauth_jwk_file", str(tmp_path / "not-exists.json"))
    monkeypatch.setattr(settings, "oauth_jwks_uri", "http://sso.test/oauth2/jwks")

    class FakeResponse:
        status = 200

        def __enter__(self):
            return self

        def __exit__(self, *args):
            return False

        def read(self):
            return json.dumps(jwks_payload).encode("utf-8")

    monkeypatch.setattr(
        httpx,
        "get",
        lambda *args, **kwargs: (_ for _ in ()).throw(AssertionError("unused")),
    )
    import app.core.security as security_module

    monkeypatch.setattr(
        security_module,
        "urlopen",
        lambda request, timeout=3: FakeResponse(),
    )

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
        await create_oauth_state(fake_redis)
        token = make_oauth_token(private_pem, kid="remote-kid")
        transport = ASGITransport(app=app)
        async with AsyncClient(transport=transport, base_url="http://test") as client:
            resp = await client.get(
                "/api/aigc/auth/me",
                headers={"Authorization": f"Bearer {token}"},
            )
            assert resp.status_code == 200, resp.text
            assert resp.json()["data"]["id"] == "1"
    finally:
        app.dependency_overrides.clear()
        set_redis(None)
        await fake_redis.aclose()
        await engine.dispose()
