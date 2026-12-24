"""健康检查响应模型。"""

from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field

from app.schemas.base import LocalDateTime


class HealthResponse(BaseModel):
    status: Literal["ok"] = "ok"
    service: str = Field(description="服务名称")
    version: str = Field(description="服务版本")
    env: str = Field(description="当前环境：dev / test / prod")
    timestamp: LocalDateTime = Field(
        description="服务器当前时间（服务器系统时区，格式 yyyy-MM-dd HH:mm:ss）"
    )
