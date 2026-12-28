"""大模型层：LangChain 模型工厂（OpenAI 默认 / Anthropic 可选）与 Embedding。"""

from app.llm.embeddings import build_embeddings, get_embeddings
from app.llm.factory import build_chat_model, get_chat_model

__all__ = [
    "build_chat_model",
    "build_embeddings",
    "get_chat_model",
    "get_embeddings",
]
