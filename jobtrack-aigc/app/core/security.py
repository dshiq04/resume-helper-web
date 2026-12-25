"""JWT 签发/校验与 Redis 会话服务（参照 Java JwtService / SessionService）。"""

from __future__ import annotations

import json
import logging
import threading
import time
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any
from urllib.request import Request, urlopen

import jwt
from pydantic import Field as PydanticField
from redis.exceptions import RedisError

from app.core.config import PROJECT_ROOT, get_settings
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

    @property
    def oauth(self) -> bool:
        """是否为 OAuth 2.1 单点登录签发的访问令牌（对应 Java AuthPrincipal.oauth()）。"""
        return bool(self.oauth_session_id and self.oauth_session_id.strip())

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


class OAuth2JwtService:
    """OAuth 2.1 RS256 访问令牌校验（对应 Java OAuth2AuthorizationServerConfig / JwtDecoder）。

    密钥来源与 Java 端一致：优先读取 ``OAUTH_JWK_FILE``，否则依次读取
    ``jobtrack-web/data/keys/oauth2-jwk.json`` 与仓库根目录下的历史密钥
    ``data/keys/oauth2-jwk.json``，支持同时用多把密钥验签。
    """

    def __init__(self) -> None:
        self._settings = get_settings()
        self._lock = threading.RLock()
        self._cache_signature: tuple[tuple[str, int, int], ...] | None = None
        self._cached_keys: list[tuple[str, Any]] = []
        self._remote_cache_at: float = 0.0
        self._remote_keys: list[tuple[str, Any]] = []

    def parse(self, token: str) -> AuthPrincipal:
        header = jwt.get_unverified_header(token)
        algorithm = str(header.get("alg") or "").upper()
        if algorithm != "RS256":
            raise ValueError(f"unsupported OAuth2 JWT algorithm: {algorithm or 'none'}")
        tokens_keys = self._load_keys()
        if not tokens_keys:
            raise ValueError("OAuth2 JWK key is not configured")
        kid = str(header.get("kid") or "").strip()
        candidates = (
            [key for key_id, key in tokens_keys if key_id == kid]
            if kid
            else [key for _, key in tokens_keys]
        )
        # 未知 kid 可能是授权服务器刚轮换了密钥，强制刷新一次远程 JWKS 缓存。
        if not candidates and kid and (self._settings.oauth_jwks_uri or "").strip():
            tokens_keys = self._load_keys(force_remote=True)
            candidates = [key for key_id, key in tokens_keys if key_id == kid]
        if not candidates:
            raise ValueError("no matching OAuth2 JWK key for kid")
        claims: dict[str, Any] | None = None
        last_error: Exception | None = None
        for key in candidates:
            try:
                claims = jwt.decode(
                    token,
                    key=key,
                    algorithms=["RS256"],
                    options={
                        "require": ["exp", "sub"],
                        # 对齐 Java JwtDecoder：只校验签名与有效期，不接受 MFA 票据。
                        "verify_iat": False,
                    },
                )
                break
            except Exception as exc:  # noqa: BLE001 - 逐个密钥尝试
                last_error = exc
        if claims is None:
            raise ValueError("invalid OAuth2 access token") from last_error
        oauth_session_id = claims.get("oauth_sid")
        if not isinstance(oauth_session_id, str) or not oauth_session_id.strip():
            raise ValueError("Not an OAuth access token")
        if claims.get("mfa") is True:
            raise ValueError("MFA ticket cannot be used as an access token")
        subject = claims.get("sub")
        if subject is None or not str(subject).strip():
            raise ValueError("missing subject")
        exp = claims.get("exp")
        expires_at = (
            datetime.fromtimestamp(exp).astimezone().replace(tzinfo=None)
            if isinstance(exp, (int, float))
            else None
        )
        raw_scopes = claims.get("scope")
        if isinstance(raw_scopes, list):
            scope_text = " ".join(str(item) for item in raw_scopes if item)
        elif isinstance(raw_scopes, str):
            scope_text = raw_scopes
        else:
            scope_text = ""
        token_id = claims.get("jti")
        return AuthPrincipal(
            id=str(subject),
            tenant_id=str(claims.get("tenant_id") or claims.get("tenantId") or ""),
            username=str(claims.get("username") or ""),
            display_name=str(claims.get("display_name") or claims.get("displayName") or ""),
            role="USER",
            session_id=str(claims.get("sid") or ""),
            expires_at=expires_at,
            oauth_session_id=oauth_session_id.strip(),
            token_id=str(token_id) if token_id is not None else "",
            oauth_scopes=scope_text,
        )

    def _candidate_files(self) -> list[Path]:
        configured = (self._settings.oauth_jwk_file or "").strip()
        if configured:
            return [Path(configured).expanduser().resolve()]
        repo_root = PROJECT_ROOT.parent
        return [
            repo_root / "jobtrack-web" / "data" / "keys" / "oauth2-jwk.json",
            repo_root / "data" / "keys" / "oauth2-jwk.json",
            PROJECT_ROOT / "data" / "keys" / "oauth2-jwk.json",
        ]

    def _load_keys(self, force_remote: bool = False) -> list[tuple[str, Any]]:
        merged: list[tuple[str, Any]] = []
        seen: set[str] = set()
        remote = self._load_remote_keys(force_remote=force_remote) if (
            self._settings.oauth_jwks_uri or ""
        ).strip() else []
        for kid, key in remote + self._load_local_keys():
            if kid in seen:
                continue
            seen.add(kid)
            merged.append((kid, key))
        return merged

    def _load_remote_keys(self, force_remote: bool = False) -> list[tuple[str, Any]]:
        uri = (self._settings.oauth_jwks_uri or "").strip()
        if not uri:
            return []
        cache_seconds = max(1, int(self._settings.oauth_jwks_cache_seconds))
        now = time.time()
        with self._lock:
            if (
                not force_remote
                and self._remote_cache_at > 0
                and now - self._remote_cache_at < cache_seconds
            ):
                return list(self._remote_keys)
        try:
            request = Request(
                uri,
                headers={
                    "Accept": "application/json",
                    "User-Agent": "jobtrack-aigc",
                },
            )
            with urlopen(request, timeout=3) as response:  # noqa: S310 - 可配置的受信 JWKS 地址
                status = getattr(response, "status", 200)
                if status < 200 or status >= 300:
                    raise ValueError(f"HTTP {status}")
                payload = json.loads(response.read().decode("utf-8"))
            items = payload.get("keys") if isinstance(payload, dict) else None
            if not isinstance(items, list):
                raise ValueError("missing keys array")
            parsed = self._parse_jwk_items(items, uri)
            with self._lock:
                self._remote_keys = parsed
                self._remote_cache_at = now
            logger.info("已从 JWKS 地址加载 %s 把 OAuth 2.1 验签密钥: %s", len(parsed), uri)
            return list(parsed)
        except Exception as exc:  # noqa: BLE001
            logger.warning("读取 OAuth 2.1 JWKS 地址失败 %s: %s", uri, exc)
            with self._lock:
                # 失败后短时间内不重复请求，期间保留旧缓存（如有）。
                self._remote_cache_at = now
                return list(self._remote_keys)

    def _load_local_keys(self) -> list[tuple[str, Any]]:
        paths = self._candidate_files()
        signature_parts: list[tuple[str, int, int]] = []
        existing: list[Path] = []
        for path in paths:
            try:
                stat = path.stat()
            except OSError:
                continue
            if not path.is_file():
                continue
            existing.append(path)
            signature_parts.append((str(path), stat.st_mtime_ns, stat.st_size))
        signature = tuple(signature_parts)
        with self._lock:
            if self._cache_signature == signature:
                return list(self._cached_keys)
            keys: list[tuple[str, Any]] = []
            for path in existing:
                try:
                    payload = json.loads(path.read_text(encoding="utf-8"))
                except Exception as exc:  # noqa: BLE001
                    logger.warning("读取 OAuth 2.1 JWK 文件失败 %s: %s", path, exc)
                    continue
                items = payload.get("keys") if isinstance(payload, dict) else None
                if isinstance(items, list):
                    keys.extend(self._parse_jwk_items(items, str(path)))
            # 同一 kid 多文件时按文件顺序保留第一个。
            dedup: list[tuple[str, Any]] = []
            seen: set[str] = set()
            for kid, key in keys:
                if kid not in seen:
                    seen.add(kid)
                    dedup.append((kid, key))
            self._cache_signature = signature
            self._cached_keys = dedup
            return list(dedup)

    @staticmethod
    def _parse_jwk_items(items: list[Any], source: str) -> list[tuple[str, Any]]:
        keys: list[tuple[str, Any]] = []
        for item in items:
            if not isinstance(item, dict):
                continue
            kid = str(item.get("kid") or "").strip()
            if (
                item.get("kty") != "RSA"
                or not item.get("n")
                or not item.get("e")
                or not kid
            ):
                continue
            try:
                key = jwt.algorithms.RSAAlgorithm.from_jwk(json.dumps(item))
            except Exception as exc:  # noqa: BLE001
                logger.warning("解析 OAuth 2.1 JWK 失败 %s: %s", source, exc)
                continue
            keys.append((kid, key))
        return keys


class OAuthSsoSessionStore:
    """OAuth 2.1 单点登录会话校验（对应 Java OAuthSsoSessionStore.validate）。"""

    def __init__(self) -> None:
        self._settings = get_settings()

    @property
    def _prefix(self) -> str:
        return self._settings.auth_redis_key_prefix

    def key(self, oauth_session_id: str) -> str:
        return f"{self._prefix}oauth2:sso:{oauth_session_id}"

    async def validate(self, principal: AuthPrincipal) -> bool:
        oauth_session_id = (principal.oauth_session_id or "").strip()
        session_id = principal.session_id or ""
        token_id = principal.token_id or ""
        if not oauth_session_id or not session_id or not token_id:
            return False
        redis = get_redis()
        key = self.key(oauth_session_id)
        try:
            raw = await redis.get(key)
        except RedisError as exc:
            raise handle_redis_error(exc) from exc
        if not raw:
            return False
        try:
            record = json.loads(raw)
        except Exception:  # noqa: BLE001
            try:
                await redis.delete(key)
            except RedisError:
                pass
            return False
        if not isinstance(record, dict):
            return False
        expires_at = record.get("expiresAt")
        try:
            if expires_at is None or float(expires_at) <= time.time() * 1000:
                return False
        except (TypeError, ValueError):
            return False
        return (
            record.get("sid") == session_id
            and record.get("tokenId") == token_id
        )


class SessionService:
    """在线会话：session:<sid>、user:<uid>:sessions、tenant:<tid>:online。

    键前缀与 Java SessionService 一致（``auth_redis_key_prefix``，默认 ``jobtrack:``），
    双方可共享同一份登录会话。
    """

    def __init__(self) -> None:
        self._settings = get_settings()

    @property
    def _prefix(self) -> str:
        return self._settings.auth_redis_key_prefix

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
        return f"{self._settings.auth_redis_key_prefix}login:fail:{username}"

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


def maintenance_exempt(permissions: list[str] | None) -> bool:
    """维护模式豁免：管理员权限（ADMIN / ADMIN_*）与 TESTER（对应 Java PermissionService）。"""
    if not permissions:
        return False
    return any(
        (code or "").strip().upper() == "ADMIN"
        or (code or "").strip().upper().startswith("ADMIN_")
        or (code or "").strip().upper() == "TESTER"
        for code in permissions
    )


async def active_maintenance_message(permissions: list[str] | None) -> str | None:
    """读取 Java 维护状态 Hash（{prefix}maintenance:state），处于维护中返回提示文案。"""
    if maintenance_exempt(permissions):
        return None
    settings = get_settings()
    key = f"{settings.auth_redis_key_prefix}maintenance:state"
    try:
        state = await get_redis().hgetall(key)
    except RedisError:
        return None
    if not state:
        return None
    now = datetime.now()
    try:
        end_at = (
            datetime.fromisoformat(str(state.get("endAt")))
            if state.get("endAt")
            else None
        )
        start_at = (
            datetime.fromisoformat(str(state.get("startAt")))
            if state.get("startAt")
            else None
        )
    except ValueError:
        return None
    if end_at is None or end_at <= now:
        return None
    if start_at is not None and start_at > now:
        return None
    reason = str(state.get("reason") or "").strip() or "未填写"
    return f"系统维护中，预计 {end_at.strftime('%Y-%m-%d %H:%M')} 恢复。原因：{reason}"


async def require_maintenance_available(permissions: list[str] | None) -> None:
    message = await active_maintenance_message(permissions)
    if message is not None:
        raise BusinessException.unavailable(None, message)
