"""JWT 签发/校验与 Redis 会话服务（参照 Java JwtService / SessionService）。"""

from __future__ import annotations

import json
import logging
import time
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone

import jwt
from pydantic import Field as PydanticField
from redis.exceptions import RedisError

from app.core.config import get_settings
from app.core.exceptions import BusinessException, ErrorCodes
from app.core.redis import get_redis, handle_redis_error
from app.schemas.base import CamelModel

logger = logging.getLogger(__name__)


@dataclass
class AuthPrincipal:
    id: str
    tenant_id: str
    username: str
    display_name: str
    role: str
    session_id: str
    permissions: list[str] = field(default_factory=list)
    expires_at: datetime | None = None
    oauth_session_id: str | None = None
    token_id: str | None = None
    oauth_scopes: str = ""

    @property
    def authenticated(self) -> bool:
        return bool(self.id)

    def has_any_role(self, roles: tuple[str, ...]) -> bool:
        return self.role.upper() in {role.upper() for role in roles}


class SessionInfo(CamelModel):
    user_id: str
    tenant_id: str
    username: str
    display_name: str
    role: str
    permissions: list[str] = PydanticField(default_factory=list)
    created_at: datetime = PydanticField(
        default_factory=lambda: datetime.now(timezone.utc)
    )


class JwtService:
    """HS256 JWT，payload 与 Java JwtService 保持一致。"""

    def __init__(self) -> None:
        settings = get_settings()
        self._secret = settings.jwt_secret
        self._ttl_hours = settings.jwt_ttl_hours

    @property
    def ttl_hours(self) -> int:
        return self._ttl_hours

    def issue(
        self,
        *,
        user_id: str,
        tenant_id: str,
        username: str,
        display_name: str,
        role: str,
        session_id: str,
    ) -> tuple[str, datetime]:
        now_utc = datetime.now(timezone.utc)
        expires_local = (datetime.now() + timedelta(hours=self._ttl_hours))
        payload = {
            "sub": str(user_id),
            "tenantId": tenant_id,
            "username": username,
            "displayName": display_name,
            "role": role,
            "sid": session_id,
            "iat": now_utc,
            "exp": now_utc + timedelta(hours=self._ttl_hours),
        }
        token = jwt.encode(payload, self._secret, algorithm="HS256")
        return token, expires_local

    def parse(self, token: str) -> AuthPrincipal:
        claims = jwt.decode(
            token,
            self._secret,
            algorithms=["HS256"],
            options={"require": ["exp", "sub"]},
        )
        if claims.get("mfa") is True:
            raise ValueError("MFA ticket cannot be used as an access token")
        subject = claims.get("sub")
        if subject is None or str(subject).strip() == "":
            raise ValueError("missing subject")
        exp = claims.get("exp")
        expires_at = (
            datetime.fromtimestamp(exp).astimezone().replace(tzinfo=None)
            if isinstance(exp, (int, float))
            else None
        )
        return AuthPrincipal(
            id=str(subject),
            tenant_id=str(claims.get("tenantId", "")),
            username=str(claims.get("username", "")),
            display_name=str(claims.get("displayName") or ""),
            role=str(claims.get("role") or "USER"),
            session_id=str(claims.get("sid") or ""),
            expires_at=expires_at,
        )


class SessionService:
    """在线会话：session:<sid>、user:<uid>:sessions、tenant:<tid>:online。"""

    def __init__(self) -> None:
        self._settings = get_settings()

    @property
    def _prefix(self) -> str:
        return self._settings.redis_key_prefix

    def session_key(self, sid: str) -> str:
        return f"{self._prefix}session:{sid}"

    def user_key(self, user_id: str) -> str:
        return f"{self._prefix}user:{user_id}:sessions"

    def tenant_key(self, tenant_id: str) -> str:
        return f"{self._prefix}tenant:{tenant_id}:online"

    async def create(self, info: SessionInfo, ttl_seconds: int) -> str:
        sid = uuid.uuid4().hex
        await self.save(sid, info, ttl_seconds)
        return sid

    async def save(self, sid: str, info: SessionInfo, ttl_seconds: int) -> None:
        redis = get_redis()
        raw = info.model_dump_json(by_alias=True)
        expiry_ms = int(time.time() * 1000) + ttl_seconds * 1000
        try:
            pipe = redis.pipeline(transaction=False)
            pipe.set(self.session_key(sid), raw, ex=ttl_seconds)
            pipe.sadd(self.user_key(info.user_id), sid)
            pipe.expire(self.user_key(info.user_id), ttl_seconds)
            pipe.zadd(self.tenant_key(info.tenant_id), {str(info.user_id): expiry_ms})
            pipe.expire(self.tenant_key(info.tenant_id), ttl_seconds * 2)
            await pipe.execute()
        except RedisError as exc:
            raise handle_redis_error(exc) from exc

    async def resolve(self, sid: str, ttl_seconds: int) -> SessionInfo | None:
        if not sid:
            return None
        redis = get_redis()
        key = self.session_key(sid)
        try:
            raw = await redis.get(key)
            if not raw:
                return None
            try:
                info = SessionInfo.model_validate(json.loads(raw))
            except Exception:
                await redis.delete(key)
                return None
            expiry_ms = int(time.time() * 1000) + ttl_seconds * 1000
            pipe = redis.pipeline(transaction=False)
            pipe.expire(key, ttl_seconds)
            pipe.expire(self.user_key(info.user_id), ttl_seconds)
            pipe.zadd(self.tenant_key(info.tenant_id), {str(info.user_id): expiry_ms})
            pipe.expire(self.tenant_key(info.tenant_id), ttl_seconds * 2)
            await pipe.execute()
            return info
        except RedisError as exc:
            raise handle_redis_error(exc) from exc

    async def delete(self, sid: str) -> None:
        if not sid:
            return
        redis = get_redis()
        try:
            raw = await redis.get(self.session_key(sid))
            pipe = redis.pipeline(transaction=False)
            pipe.delete(self.session_key(sid))
            if raw:
                try:
                    info = SessionInfo.model_validate(json.loads(raw))
                except Exception:
                    info = None
                if info is not None:
                    pipe.srem(self.user_key(info.user_id), sid)
                    pipe.zrem(self.tenant_key(info.tenant_id), str(info.user_id))
            await pipe.execute()
        except RedisError as exc:
            raise handle_redis_error(exc) from exc

    async def delete_by_user(self, user_id: str, tenant_id: str | None = None) -> None:
        if not user_id:
            return
        redis = get_redis()
        try:
            sids = await redis.smembers(self.user_key(user_id))
            pipe = redis.pipeline(transaction=False)
            for sid in sids:
                pipe.delete(self.session_key(sid))
            pipe.delete(self.user_key(user_id))
            if tenant_id:
                pipe.zrem(self.tenant_key(tenant_id), str(user_id))
            await pipe.execute()
        except RedisError as exc:
            raise handle_redis_error(exc) from exc

    async def count_online(self, tenant_id: str) -> int:
        if not tenant_id:
            return 0
        redis = get_redis()
        key = self.tenant_key(tenant_id)
        try:
            await redis.zremrangebyscore(key, 0, int(time.time() * 1000))
            return int(await redis.zcard(key))
        except RedisError as exc:
            raise handle_redis_error(exc) from exc


class LoginAttemptService:
    """同一用户名 15 分钟内连续密码错误 5 次后临时锁定（423）。"""

    def __init__(self) -> None:
        self._settings = get_settings()

    def _key(self, username: str) -> str:
        return f"{self._settings.redis_key_prefix}login:fail:{username}"

    async def _failures(self, username: str) -> int:
        try:
            value = await get_redis().get(self._key(username))
            return int(value) if value else 0
        except RedisError as exc:
            raise handle_redis_error(exc) from exc

    async def check_not_locked(self, username: str) -> None:
        failures = await self._failures(username)
        if failures >= self._settings.login_max_failures:
            raise BusinessException.locked(
                ErrorCodes.LOGIN_LOCKED, "登录失败次数过多，请稍后再试"
            )

    async def record_failure(self, username: str) -> None:
        try:
            redis = get_redis()
            key = self._key(username)
            pipe = redis.pipeline(transaction=False)
            pipe.incr(key)
            pipe.expire(key, self._settings.login_lock_minutes * 60)
            await pipe.execute()
        except RedisError as exc:
            raise handle_redis_error(exc) from exc

    async def reset(self, username: str) -> None:
        try:
            await get_redis().delete(self._key(username))
        except RedisError as exc:
            logger.warning("清理登录失败计数失败: %s", exc)
