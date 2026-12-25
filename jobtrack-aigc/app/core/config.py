"""应用配置。

配置优先级：进程环境变量 > 本地 .env（不提交） > env/.env.{APP_ENV}。
APP_ENV 通过进程环境变量指定（默认 dev），用于选择 env/.env.{APP_ENV} 文件。
"""

from __future__ import annotations

import json
import os
from functools import lru_cache
from pathlib import Path
from typing import Literal
from urllib.parse import quote_plus

from pydantic_settings import BaseSettings, SettingsConfigDict

PROJECT_ROOT = Path(__file__).resolve().parents[2]
ENV_DIR = PROJECT_ROOT / "env"

EnvName = Literal["dev", "test", "prod"]
DbType = Literal["mysql", "postgresql"]
LlmProvider = Literal["openai", "anthropic"]


def _resolve_env_files() -> tuple[Path, ...]:
    app_env = os.getenv("APP_ENV", "dev").strip().lower() or "dev"
    files: list[Path] = [ENV_DIR / f".env.{app_env}"]
    local_override = PROJECT_ROOT / ".env"
    if local_override.exists():
        files.append(local_override)
    return tuple(files)


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=_resolve_env_files(),
        env_file_encoding="utf-8",
        case_sensitive=False,
        extra="ignore",
    )

    # ---- 应用信息 ----
    app_name: str = "jobtrack-aigc"
    app_version: str = "V1.3.1"
    app_env: EnvName = "dev"
    debug: bool = False
    docs_enabled: bool = True
    log_level: str = "INFO"

    # ---- HTTP 服务 ----
    server_host: str = "127.0.0.1"
    server_port: int = 18090
    cors_origins: str = "http://127.0.0.1:5173,http://localhost:5173"

    # ---- 数据库（MySQL / PostgreSQL 二选一） ----
    db_type: DbType = "mysql"
    db_host: str = "127.0.0.1"
    db_port: int | None = None
    db_name: str = "jobtrack"
    db_username: str = "root"
    db_password: str = ""
    # 可直接提供完整的 SQLAlchemy 异步连接串，优先级高于上面的分项配置。
    database_url: str | None = None
    db_pool_size: int = 10
    db_max_overflow: int = 10
    db_pool_recycle: int = 1800
    db_echo: bool = False

    # ---- 大模型提供商：默认 langchain-openai，可切换为 langchain-anthropic ----
    llm_provider: LlmProvider = "openai"

    # ---- JWT / 会话 / 安全 ----
    jwt_secret: str = "jobtrack-local-dev-secret-change-me-0123456789abcdef"
    jwt_ttl_hours: int = 72
    # 与 Java 端 redis.key-prefix 保持一致：登录会话、OAuth 会话、封禁/维护状态共用
    auth_redis_key_prefix: str = "jobtrack:"
    # 与 Java 端 app.oauth.jwk-file / OAUTH_JWK_FILE 一致；留空时自动查找 Java 模块的 JWK 文件
    oauth_jwk_file: str | None = None
    # 与 Spring Boot OAuth 2.1 授权服务器的 /oauth2/jwks 端点一致；配置后优先从服务端拉取公钥
    oauth_jwks_uri: str | None = None
    oauth_jwks_cache_seconds: int = 300
    login_max_failures: int = 5
    login_lock_minutes: int = 15
    admin_username: str = "admin"
    idempotency_ttl_seconds: int = 600
    request_id_freq_max_requests: int = 5
    request_id_freq_ttl_seconds: int = 600

    # ---- 日志（相对于 jobtrack-aigc 根目录） ----
    log_dir: str = "logs"
    log_max_bytes: int = 50 * 1024 * 1024
    log_backup_count: int = 30

    # ---- LangChain OpenAI ----
    openai_api_key: str = ""
    openai_base_url: str = "https://api.openai.com/v1"
    openai_model: str = "gpt-4o-mini"
    openai_temperature: float = 0.7
    openai_timeout_seconds: float = 60.0
    openai_max_retries: int = 2

    # ---- LangChain Anthropic（LLM_PROVIDER=anthropic 时生效） ----
    anthropic_api_key: str = ""
    anthropic_base_url: str = "https://api.anthropic.com"
    anthropic_model: str = "claude-sonnet-4-5"
    anthropic_temperature: float = 0.7
    anthropic_max_tokens: int = 4096
    anthropic_timeout_seconds: float = 60.0
    anthropic_max_retries: int = 2

    # ---- Embedding（OpenAI，Anthropic 不提供 embedding 接口） ----
    embedding_model: str = "text-embedding-3-small"
    embedding_dimensions: int | None = None

    # ---- Redis（langchain-redis：会话内容 RedisChatMessageHistory / 向量 RedisVectorStore） ----
    # 可直接提供 REDIS_URL，优先级高于下面的分项配置
    redis_url: str | None = None
    redis_host: str = "127.0.0.1"
    redis_port: int = 6379
    redis_password: str = ""
    redis_db: int = 2
    redis_ssl: bool = False
    redis_key_prefix: str = "jobtrack:aigc:"
    redis_chat_ttl_seconds: int = 86400
    redis_chat_index_name: str = "idx:jobtrack:aigc:chat_history"
    redis_vector_index_name: str = "idx:jobtrack:aigc:embeddings"

    @property
    def cors_origin_list(self) -> list[str]:
        """把逗号分隔（或 JSON 数组）的 CORS 配置解析为列表。"""
        raw = self.cors_origins.strip()
        if not raw:
            return []
        if raw.startswith("["):
            try:
                parsed = json.loads(raw)
                if isinstance(parsed, list):
                    return [str(item).strip() for item in parsed if str(item).strip()]
            except json.JSONDecodeError:
                pass
        return [origin.strip() for origin in raw.split(",") if origin.strip()]

    @property
    def db_default_port(self) -> int:
        return 3306 if self.db_type == "mysql" else 5432

    @property
    def sqlalchemy_database_url(self) -> str:
        """生成 SQLAlchemy 2.x 异步连接串。"""
        if self.database_url:
            return self.database_url

        port = self.db_port or self.db_default_port
        username = quote_plus(self.db_username)
        password = quote_plus(self.db_password)
        auth = f"{username}:{password}" if password else username

        if self.db_type == "mysql":
            return (
                f"mysql+aiomysql://{auth}@{self.db_host}:{port}/{self.db_name}"
                "?charset=utf8mb4"
            )
        return f"postgresql+asyncpg://{auth}@{self.db_host}:{port}/{self.db_name}"

    @property
    def redis_connection_url(self) -> str:
        """生成 Redis 连接串，未显式配置 REDIS_URL 时按分项字段拼接。"""
        if self.redis_url:
            return self.redis_url
        scheme = "rediss" if self.redis_ssl else "redis"
        auth = f":{quote_plus(self.redis_password)}@" if self.redis_password else ""
        return f"{scheme}://{auth}{self.redis_host}:{self.redis_port}/{self.redis_db}"


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings()
