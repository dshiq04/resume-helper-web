"""FastAPI 应用入口。"""

from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.api.response import ResultJSONResponse
from app.api.router import api_router
from app.core.config import get_settings
from app.core.exception_handlers import register_exception_handlers
from app.core.interceptors import (
    LanguageMiddleware,
    MethodInterceptorMiddleware,
    RequestTraceMiddleware,
)
from app.core.logging import setup_logging
from app.core.openapi import setup_openapi
from app.core.redis import close_redis
from app.db.session import dispose_engine

logger = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(app: FastAPI):
    settings = get_settings()
    logger.info(
        "jobtrack-aigc 启动：env=%s version=%s host=%s port=%s",
        settings.app_env,
        settings.app_version,
        settings.server_host,
        settings.server_port,
    )
    yield
    await close_redis()
    await dispose_engine()
    logger.info("jobtrack-aigc 已停止")


def create_app() -> FastAPI:
    setup_logging()
    settings = get_settings()

    app = FastAPI(
        title="履途 ResumeTrail · AI 应用服务",
        description="jobtrack-aigc：基于 FastAPI + LangChain + LangGraph 的 AI 应用模块",
        version=settings.app_version,
        debug=settings.debug,
        docs_url="/docs" if settings.docs_enabled else None,
        redoc_url=None,
        openapi_url="/openapi.json" if settings.docs_enabled else None,
        default_response_class=ResultJSONResponse,
        lifespan=lifespan,
    )

    register_exception_handlers(app)
    setup_openapi(app)

    # 后添加的中间件位于外层：CORS -> Trace -> Language -> Method 拦截
    app.add_middleware(MethodInterceptorMiddleware)
    app.add_middleware(LanguageMiddleware)
    app.add_middleware(RequestTraceMiddleware)

    origins = settings.cors_origin_list
    if origins:
        app.add_middleware(
            CORSMiddleware,
            allow_origins=origins,
            allow_credentials="*" not in origins,
            allow_methods=["*"],
            allow_headers=["*"],
        )

    app.include_router(api_router)
    return app


app = create_app()


if __name__ == "__main__":
    import uvicorn

    settings = get_settings()
    uvicorn.run(
        "app.main:app",
        host=settings.server_host,
        port=settings.server_port,
        reload=settings.debug,
    )
