"""统一注册路由，前缀与主后端 /api/... 的风格保持一致。"""

from __future__ import annotations

from fastapi import APIRouter

from app.api.routes import auth, health

api_router = APIRouter(prefix="/api/aigc")
api_router.include_router(health.router)
api_router.include_router(auth.router)
