"""聊天模型统一工厂：默认 langchain-openai，可通过 LLM_PROVIDER 切换到 anthropic。"""

from __future__ import annotations

from functools import lru_cache

from langchain_core.language_models.chat_models import BaseChatModel

from app.core.config import get_settings
from app.llm.anthropic import build_anthropic_chat_model
from app.llm.openai import build_openai_chat_model


def build_chat_model(
    *,
    model: str | None = None,
    temperature: float | None = None,
) -> BaseChatModel:
    settings = get_settings()
    if settings.llm_provider == "anthropic":
        return build_anthropic_chat_model(model=model, temperature=temperature)
    return build_openai_chat_model(model=model, temperature=temperature)


@lru_cache(maxsize=1)
def get_chat_model() -> BaseChatModel:
    return build_chat_model()
