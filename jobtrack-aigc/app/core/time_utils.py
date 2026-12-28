"""时间格式化工具：所有响应统一为服务器本地时区 `yyyy-MM-dd HH:mm:ss`。"""

from __future__ import annotations

from datetime import datetime
from typing import Any

LOCAL_DATETIME_FORMAT = "%Y-%m-%d %H:%M:%S"


def format_local_datetime(value: datetime) -> str:
    """统一输出如 2026-12-23 02:45:48（服务器系统时区，无毫秒/无时区偏移）。"""
    if value.tzinfo is not None:
        value = value.astimezone().replace(tzinfo=None)
    return value.replace(microsecond=0).strftime(LOCAL_DATETIME_FORMAT)


def normalize_datetimes(value: Any) -> Any:
    """递归把响应中的 datetime 转为服务器本地时间字符串。"""
    if isinstance(value, datetime):
        return format_local_datetime(value)
    if isinstance(value, dict):
        return {key: normalize_datetimes(item) for key, item in value.items()}
    if isinstance(value, (list, tuple)):
        return [normalize_datetimes(item) for item in value]
    return value
