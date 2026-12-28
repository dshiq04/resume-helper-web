"""健康检查接口：用于验证 FastAPI 服务是否正常启动。"""

from __future__ import annotations

from datetime import datetime

from fastapi import APIRouter

from app.api.response import success_response
from app.core.config import get_settings
from app.schemas.common import Result
from app.schemas.health import HealthResponse

router = APIRouter(tags=["health"])


@router.get(
    "/health",
    response_model=Result[HealthResponse],
    summary="FastAPI 健康检查",
    description="返回服务运行状态，不依赖数据库与 OpenAI，用于验证 FastAPI 是否正常。",
)
async def health_check():
    settings = get_settings()
    payload = HealthResponse(
        service=settings.app_name,
        version=settings.app_version,
        env=settings.app_env,
        timestamp=datetime.now(),
    )
    return success_response(payload)
