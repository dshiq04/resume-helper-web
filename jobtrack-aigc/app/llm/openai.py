"""LangChain OpenAI（兼容 OpenAI API 的服务）模型工厂。

使用方式：通过 app.llm.factory.get_chat_model() 获取当前提供商模型；
需要强制使用 OpenAI 时调用 build_openai_chat_model()。
模型在调用时校验 OPENAI_API_KEY，未填写不会影响服务启动。
"""

from __future__ import annotations

from functools import lru_cache
from typing import Any

from langchain_openai import ChatOpenAI
from pydantic import SecretStr

from app.core.config import get_settings


def build_openai_chat_model(
    *,
    model: str | None = None,
    temperature: float | None = None,
) -> ChatOpenAI:
    settings = get_settings()
    api_key = settings.openai_api_key.strip()
    if not api_key:
        raise RuntimeError(
            "OPENAI_API_KEY 未配置，请在 env/.env.<环境> 或进程环境变量中填写"
        )

    kwargs: dict[str, Any] = {
        "model": (model or settings.openai_model).strip(),
        "api_key": SecretStr(api_key),
        "temperature": settings.openai_temperature if temperature is None else temperature,
        "timeout": settings.openai_timeout_seconds,
        "max_retries": settings.openai_max_retries,
    }
    base_url = settings.openai_base_url.strip()
    if base_url:
        kwargs["base_url"] = base_url

    return ChatOpenAI(**kwargs)


@lru_cache(maxsize=1)
def get_openai_chat_model() -> ChatOpenAI:
    return build_openai_chat_model()
