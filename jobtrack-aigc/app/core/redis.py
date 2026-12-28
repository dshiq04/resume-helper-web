"""redis.asyncio 异步客户端（会话、幂等、限流、登录失败计数等使用）。"""

from __future__ import annotations

import logging

from redis.asyncio import Redis
from redis.exceptions import RedisError

from app.core.config import get_settings
from app.core.exceptions import BusinessException, ErrorCodes

logger = logging.getLogger(__name__)

_client: Redis | None = None


def get_redis() -> Redis:
    global _client
    if _client is None:
        settings = get_settings()
        _client = Redis.from_url(
            settings.redis_connection_url,
            encoding="utf-8",
            decode_responses=True,
            socket_connect_timeout=2,
            socket_timeout=3,
        )
    return _client


def set_redis(client: Redis | None) -> None:
    """测试用：替换全局 Redis 客户端。"""
    global _client
    _client = client


async def close_redis() -> None:
    global _client
    if _client is not None:
        try:
            await _client.aclose()
        except RedisError:
            pass
    _client = None


def handle_redis_error(exc: Exception) -> BusinessException:
    logger.warning("Redis 访问失败: %s", exc)
    return BusinessException.unavailable(
        ErrorCodes.SERVICE_UNAVAILABLE, "服务暂时不可用，请稍后重试"
    )
