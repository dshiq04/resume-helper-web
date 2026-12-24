"""请求级上下文变量（对应 Java 的 ThreadLocal / MDC）。"""

from __future__ import annotations

from contextvars import ContextVar

request_id_var: ContextVar[str] = ContextVar("request_id", default="-")
language_var: ContextVar[str] = ContextVar("language", default="zh-CN")


def get_request_id() -> str:
    return request_id_var.get()


def get_language() -> str:
    return language_var.get()
