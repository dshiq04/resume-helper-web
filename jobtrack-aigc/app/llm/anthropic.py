"""LangChain Anthropic 模型工厂。

通过 LLM_PROVIDER=anthropic 启用；默认仍使用 langchain-openai。
模型在调用时校验 ANTHROPIC_API_KEY，未填写不会影响服务启动。
"""

from __future__ import annotations

from functools import lru_cache
from typing import Any

from langchain_anthropic import ChatAnthropic
from pydantic import SecretStr

from app.core.config import get_settings


def build_anthropic_chat_model(
    *,
    model: str | None = None,
    temperature: float | None = None,
) -> ChatAnthropic:
    settings = get_settings()
    api_key = settings.anthropic_api_key.strip()
    if not api_key:
        raise RuntimeError(
            "ANTHROPIC_API_KEY 未配置，请在 env/.env.<环境> 或进程环境变量中填写"
        )

    kwargs: dict[str, Any] = {
        "model": (model or settings.anthropic_model).strip(),
        "api_key": SecretStr(api_key),
        "temperature": (
            settings.anthropic_temperature if temperature is None else temperature
        ),
        "max_tokens": settings.anthropic_max_tokens,
        "timeout": settings.anthropic_timeout_seconds,
        "max_retries": settings.anthropic_max_retries,
    }
    base_url = settings.anthropic_base_url.strip()
    if base_url:
        kwargs["base_url"] = base_url

    return ChatAnthropic(**kwargs)


@lru_cache(maxsize=1)
def get_anthropic_chat_model() -> ChatAnthropic:
    return build_anthropic_chat_model()
