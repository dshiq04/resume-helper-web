from pathlib import Path

import pandas as pd

from app.core.config import get_settings
from app.llm.embeddings import build_embeddings
from app.llm.factory import build_chat_model
from app.memory.redis_store import build_redis_config
from app.rag.documents import load_documents
from app.rag.splitter import split_text


def test_chat_model_defaults_to_openai_and_can_switch_to_anthropic(monkeypatch):
    settings = get_settings()
    monkeypatch.setattr(settings, "llm_provider", "openai")
    monkeypatch.setattr(settings, "openai_api_key", "sk-test")
    assert type(build_chat_model()).__name__ == "ChatOpenAI"

    monkeypatch.setattr(settings, "llm_provider", "anthropic")
    monkeypatch.setattr(settings, "anthropic_api_key", "sk-ant-test")
    assert type(build_chat_model()).__name__ == "ChatAnthropic"


def test_build_embeddings(monkeypatch):
    settings = get_settings()
    monkeypatch.setattr(settings, "openai_api_key", "sk-test")
    monkeypatch.setattr(settings, "embedding_dimensions", 1536)
    model = build_embeddings()
    assert type(model).__name__ == "OpenAIEmbeddings"
    assert model.dimensions == 1536


def test_redis_connection_url(monkeypatch):
    settings = get_settings()
    monkeypatch.setattr(settings, "redis_url", None)
    monkeypatch.setattr(settings, "redis_host", "127.0.0.1")
    monkeypatch.setattr(settings, "redis_port", 6379)
    monkeypatch.setattr(settings, "redis_password", "p@ss")
    monkeypatch.setattr(settings, "redis_db", 2)
    monkeypatch.setattr(settings, "redis_ssl", False)
    assert (
        settings.redis_connection_url
        == "redis://:p%40ss@127.0.0.1:6379/2"
    )

    monkeypatch.setattr(settings, "redis_url", "redis://custom:6379/5")
    assert settings.redis_connection_url == "redis://custom:6379/5"


def test_build_redis_config(monkeypatch):
    settings = get_settings()
    monkeypatch.setattr(settings, "redis_url", "redis://127.0.0.1:6379/2")
    config = build_redis_config()
    assert config.redis_url == "redis://127.0.0.1:6379/2"
    assert config.index_name == settings.redis_vector_index_name


def test_split_text():
    text = "第一段内容。\n\n第二段内容，用来测试文本切分器。"
    chunks = split_text(text, chunk_size=10, chunk_overlap=0)
    assert chunks
    assert "第一段" in "".join(chunks)


def test_load_documents_excel_and_txt(tmp_path: Path):
    excel_path = tmp_path / "resume.xlsx"
    pd.DataFrame({"姓名": ["张三"], "技能": ["Python"]}).to_excel(
        excel_path, index=False, engine="openpyxl"
    )
    docs = load_documents(excel_path)
    assert len(docs) == 1
    assert "张三" in docs[0].page_content
    assert docs[0].metadata["sheet"] == "Sheet1"

    txt_path = tmp_path / "note.txt"
    txt_path.write_text("你好，jobtrack-aigc", encoding="utf-8")
    txt_docs = load_documents(txt_path)
    assert txt_docs[0].page_content.strip() == "你好，jobtrack-aigc"
