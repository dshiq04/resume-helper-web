"""langchain-redis 存储模块：会话内容（chat history）与 embedding 向量库。

- 会话内容：RedisChatMessageHistory（依赖 Redis Stack 的 RedisJSON / RediSearch）
- 向量检索：RedisVectorStore + OpenAI Embeddings
所有对象在调用时才创建，未配置 Redis 时不影响 FastAPI 启动。
"""

from __future__ import annotations

from collections.abc import Iterable

from langchain_core.documents import Document
from langchain_core.messages import BaseMessage
from langchain_redis import RedisChatMessageHistory, RedisConfig, RedisVectorStore
from redis import Redis

from app.core.config import get_settings
from app.llm.embeddings import get_embeddings


def build_redis_config(index_name: str | None = None) -> RedisConfig:
    settings = get_settings()
    kwargs: dict = {
        "index_name": index_name or settings.redis_vector_index_name,
        "redis_url": settings.redis_connection_url,
        "key_prefix": f"{settings.redis_key_prefix}embedding:",
    }
    if settings.embedding_dimensions:
        kwargs["embedding_dimensions"] = settings.embedding_dimensions
    return RedisConfig(**kwargs)


def get_chat_history(
    session_id: str,
    *,
    ttl: int | None = None,
    index_name: str | None = None,
) -> RedisChatMessageHistory:
    """按会话 ID 获取存储在 Redis 的聊天记录。ttl<=0 表示不过期。"""
    settings = get_settings()
    effective_ttl = settings.redis_chat_ttl_seconds if ttl is None else ttl
    return RedisChatMessageHistory(
        session_id=session_id,
        redis_url=settings.redis_connection_url,
        key_prefix=f"{settings.redis_key_prefix}chat:",
        ttl=effective_ttl if effective_ttl and effective_ttl > 0 else None,
        index_name=index_name or settings.redis_chat_index_name,
    )


def get_vector_store(index_name: str | None = None) -> RedisVectorStore:
    """RedisVectorStore 实例，索引维度与 Embedding 配置保持一致。"""
    return RedisVectorStore(
        embeddings=get_embeddings(),
        config=build_redis_config(index_name),
    )


def save_chat_messages(session_id: str, messages: Iterable[BaseMessage]) -> None:
    get_chat_history(session_id).add_messages(list(messages))


def load_chat_messages(session_id: str) -> list[BaseMessage]:
    return get_chat_history(session_id).messages


def add_texts_to_vector_store(
    texts: list[str],
    metadatas: list[dict] | None = None,
    *,
    index_name: str | None = None,
) -> list[str]:
    return get_vector_store(index_name).add_texts(texts, metadatas=metadatas)


def similarity_search(
    query: str,
    k: int = 4,
    *,
    index_name: str | None = None,
) -> list[Document]:
    return get_vector_store(index_name).similarity_search(query, k=k)


def ping_redis() -> bool:
    """Redis 连通性检查。"""
    settings = get_settings()
    client = Redis.from_url(settings.redis_connection_url)
    try:
        return bool(client.ping())
    finally:
        client.close()
