"""Embedding 模型工厂（OpenAI）。

Anthropic 不提供 embedding 接口，因此向量化统一使用 OpenAI（或兼容接口）。
RedisVectorStore 与 langchain-redis 配套使用。
"""

from __future__ import annotations

from functools import lru_cache
from typing import Any

from langchain_openai import OpenAIEmbeddings
from pydantic import SecretStr

from app.core.config import get_settings


def build_embeddings(*, model: str | None = None) -> OpenAIEmbeddings:
    settings = get_settings()
    api_key = settings.openai_api_key.strip()
    if not api_key:
        raise RuntimeError(
            "OPENAI_API_KEY 未配置，无法创建 Embedding 模型；"
            "请在 env/.env.<环境> 或进程环境变量中填写"
        )

    kwargs: dict[str, Any] = {
        "model": (model or settings.embedding_model).strip(),
        "api_key": SecretStr(api_key),
        "timeout": settings.openai_timeout_seconds,
        "max_retries": settings.openai_max_retries,
    }
    base_url = settings.openai_base_url.strip()
    if base_url:
        kwargs["base_url"] = base_url
    if settings.embedding_dimensions:
        kwargs["dimensions"] = settings.embedding_dimensions

    return OpenAIEmbeddings(**kwargs)


@lru_cache(maxsize=1)
def get_embeddings() -> OpenAIEmbeddings:
    return build_embeddings()
