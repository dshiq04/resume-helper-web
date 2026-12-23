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

    # ---- LangChain OpenAI ----
    openai_api_key: str = ""
    openai_base_url: str = "https://api.openai.com/v1"
    openai_model: str = "gpt-4o-mini"
    openai_temperature: float = 0.7
    openai_timeout_seconds: float = 60.0
    openai_max_retries: int = 2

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


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings()
