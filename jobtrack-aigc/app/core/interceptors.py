"""HTTP 方法拦截器 / 中间件（参照 Java 过滤器链）。

- RequestTraceMiddleware：X-Request-Id 链路标识（对应 RequestTraceFilter）
- LanguageMiddleware：Accept-Language 语言解析（对应 I18nConfig.languageFilter）
- MethodInterceptorMiddleware：
    GET/DELETE 按 X-Request-Id 统计频次，达到阈值返回 429（对应 RequestIdFrequencyFilter）
    POST/PUT/PATCH/DELETE 按 X-Request-Id 做幂等拦截，重复提交返回 409（对应 IdempotencyFilter）
"""

from __future__ import annotations

import logging
import time
import uuid

from fastapi import Request
from redis.exceptions import RedisError
from starlette.middleware.base import BaseHTTPMiddleware

from app.api.response import error_response
from app.core.config import get_settings
from app.core.context import language_var, request_id_var
from app.core.exceptions import ErrorCodes
from app.core.i18n import resolve_language, translate, translate_error
from app.core.redis import get_redis

logger = logging.getLogger(__name__)

READ_FREQUENCY_METHODS = {"GET", "DELETE"}
WRITE_METHODS = {"POST", "PUT", "PATCH", "DELETE"}


class RequestTraceMiddleware(BaseHTTPMiddleware):
    async def dispatch(self, request: Request, call_next):
        raw_request_id = (request.headers.get("X-Request-Id") or "").strip()
        if not raw_request_id or len(raw_request_id) > 64:
            request_id = str(uuid.uuid4())
        else:
            request_id = raw_request_id
        token = request_id_var.set(request_id)
        request.state.request_id = request_id
        started = time.perf_counter()
        try:
            response = await call_next(request)
            response.headers["X-Request-Id"] = request_id
            elapsed_ms = (time.perf_counter() - started) * 1000
            logger.info(
                "%s %s -> %s (%.1fms)",
                request.method,
                request.url.path,
                response.status_code,
                elapsed_ms,
            )
            return response
        except Exception:
            elapsed_ms = (time.perf_counter() - started) * 1000
            logger.exception(
                "请求处理异常 %s %s (%.1fms)",
                request.method,
                request.url.path,
                elapsed_ms,
            )
            raise
        finally:
            request_id_var.reset(token)


class LanguageMiddleware(BaseHTTPMiddleware):
    async def dispatch(self, request: Request, call_next):
        language = resolve_language(request.headers.get("Accept-Language"))
        token = language_var.set(language)
        request.state.language = language
        try:
            return await call_next(request)
        finally:
            language_var.reset(token)


class MethodInterceptorMiddleware(BaseHTTPMiddleware):
    """按 HTTP 方法拦截：GET/DELETE 频次防护，写请求幂等控制。"""

    async def dispatch(self, request: Request, call_next):
        method = request.method.upper()
        path = request.url.path
        if not path.startswith("/api/"):
            return await call_next(request)

        if method in READ_FREQUENCY_METHODS:
            limited = await self._check_read_frequency(request)
            if limited is not None:
                return limited

        idempotency_key: str | None = None
        if method in WRITE_METHODS:
            request_id = (request.headers.get("X-Request-Id") or "").strip()
            if request_id:
                if len(request_id) > 64:
                    message = translate(
                        ErrorCodes.INVALID_PARAMS.upper(),
                        "请求标识长度不能超过 64 个字符",
                    )
                    return error_response(400, message)
                settings = get_settings()
                idempotency_key = (
                    f"{settings.redis_key_prefix}idempotency:{request_id}"
                )
                try:
                    reserved = await get_redis().set(
                        idempotency_key,
                        "1",
                        nx=True,
                        ex=settings.idempotency_ttl_seconds,
                    )
                except RedisError as exc:
                    logger.warning("幂等拦截 Redis 不可用，本次放行: %s", exc)
                    reserved = True
                if not reserved:
                    message = translate_error(
                        ErrorCodes.DUPLICATE_REQUEST,
                        "请勿重复提交，请关闭后重新打开",
                    )
                    return error_response(409, message, ErrorCodes.DUPLICATE_REQUEST)

        try:
            response = await call_next(request)
        except Exception:
            if idempotency_key:
                await self._release(idempotency_key)
            raise

        if idempotency_key and response.status_code >= 400:
            await self._release(idempotency_key)
        return response

    async def _check_read_frequency(self, request: Request):
        request_id = (request.headers.get("X-Request-Id") or "").strip()
        if not request_id or len(request_id) > 64:
            return None
        settings = get_settings()
        key = f"{settings.redis_key_prefix}reqfreq:{request_id}"
        try:
            redis = get_redis()
            pipe = redis.pipeline(transaction=False)
            pipe.incr(key)
            pipe.expire(key, settings.request_id_freq_ttl_seconds)
            count = int((await pipe.execute())[0])
        except RedisError as exc:
            logger.warning("请求频次拦截 Redis 不可用，本次放行: %s", exc)
            return None
        if count >= settings.request_id_freq_max_requests:
            message = translate(
                ErrorCodes.TOO_MANY_REQUESTS.upper(), "请求过于频繁，请稍后再试"
            )
            response = error_response(429, message, "too_many_requests")
            response.headers["Retry-After"] = str(
                settings.request_id_freq_ttl_seconds
            )
            return response
        return None

    @staticmethod
    async def _release(key: str) -> None:
        try:
            await get_redis().delete(key)
        except RedisError as exc:
            logger.warning("释放幂等标识失败: %s", exc)
