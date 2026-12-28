"""FastAPI 全局异常处理器（参照 Java GlobalExceptionHandler）。

所有异常统一转换为 Result 结构，HTTP 状态码与 Result.code 保持一致；
返回消息按请求头 Accept-Language 本地化，异常记录写入 logs 目录。
"""

from __future__ import annotations

import logging
from typing import Any

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from sqlalchemy.exc import SQLAlchemyError
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.api.response import error_response
from app.core.exceptions import BusinessException, ErrorCodes
from app.core.i18n import translate, translate_error

logger = logging.getLogger(__name__)


def _client_request_info(request: Request) -> str:
    return f"{request.method} {request.url.path}"


def _validation_message(error: dict[str, Any]) -> str:
    error_type = str(error.get("type", ""))
    ctx = error.get("ctx") or {}
    default_message = str(error.get("msg", "请求参数不正确"))
    if error_type == "value_error":
        cause = ctx.get("error")
        fallback = str(cause) if cause is not None else default_message
        return translate(ErrorCodes.INVALID_PARAMS.upper(), fallback)
    if error_type in ("json_invalid", "model_attributes_type"):
        return translate(ErrorCodes.REQUEST_BODY_INVALID.upper(), "请求体格式不正确")
    if error_type == "missing":
        key = ErrorCodes.VALIDATION_REQUIRED.upper()
        fallback = "缺少必填参数"
    elif error_type in (
        "string_too_long", "string_too_short", "too_long", "too_short",
        "string_type", "list_type", "dict_type",
    ):
        key = ErrorCodes.VALIDATION_LENGTH.upper()
        fallback = "参数长度不符合要求"
    elif error_type in (
        "string_pattern_mismatch", "value_error.email", "email", "url_parsing",
    ):
        key = ErrorCodes.VALIDATION_FORMAT.upper()
        fallback = "参数格式不正确"
    elif error_type.startswith(("greater_than", "less_than", "int_", "float_", "decimal_")):
        key = ErrorCodes.VALIDATION_VALUE.upper()
        fallback = "参数值不正确"
    else:
        key = ErrorCodes.INVALID_PARAMS.upper()
        fallback = "请求参数不正确"
    return translate(key, fallback)


def register_exception_handlers(app: FastAPI) -> None:
    @app.exception_handler(BusinessException)
    async def business_exception_handler(
        request: Request, exc: BusinessException
    ) -> JSONResponse:
        key = exc.message_key or (exc.code.upper() if exc.code else None)
        message = translate(key, exc.message) if key else exc.message
        if exc.status >= 500 and not (
            exc.code and exc.code.lower() == ErrorCodes.MAINTENANCE
        ):
            logger.error(
                "业务异常 %s: status=%s, code=%s, message=%s",
                _client_request_info(request), exc.status, exc.code, exc.message,
                exc_info=exc,
            )
        else:
            logger.warning(
                "请求失败 %s: status=%s, code=%s, message=%s",
                _client_request_info(request), exc.status, exc.code, exc.message,
            )
        return error_response(exc.status, message, exc.code)

    @app.exception_handler(RequestValidationError)
    async def validation_exception_handler(
        request: Request, exc: RequestValidationError
    ) -> JSONResponse:
        errors = exc.errors()
        first = errors[0] if errors else {}
        message = _validation_message(first) if first else translate(
            ErrorCodes.INVALID_PARAMS.upper(), "请求参数不正确"
        )
        loc = ".".join(str(item) for item in first.get("loc", []) if item not in ("body", "query", "path"))
        logger.warning(
            "参数校验失败 %s: field=%s, message=%s",
            _client_request_info(request), loc or "-", message,
        )
        return error_response(400, message)

    @app.exception_handler(StarletteHTTPException)
    async def http_exception_handler(
        request: Request, exc: StarletteHTTPException
    ) -> JSONResponse:
        status = exc.status_code
        if status == 404:
            message = translate(ErrorCodes.RESOURCE_NOT_FOUND.upper(), "请求的资源不存在")
        elif status == 405:
            message = translate(ErrorCodes.METHOD_NOT_ALLOWED.upper(), "不支持的请求方法")
        else:
            message = translate_error(
                ErrorCodes.INVALID_REQUEST, str(exc.detail) if exc.detail else "请求失败"
            )
        logger.warning(
            "请求异常 %s: status=%s, message=%s",
            _client_request_info(request), status, message,
        )
        return error_response(status, message)

    @app.exception_handler(SQLAlchemyError)
    async def sqlalchemy_exception_handler(
        request: Request, exc: SQLAlchemyError
    ) -> JSONResponse:
        logger.exception("数据库异常 %s", _client_request_info(request), exc_info=exc)
        message = translate(ErrorCodes.SERVER_ERROR.upper(), "服务器开小差了，请稍后再试")
        return error_response(500, message)

    @app.exception_handler(Exception)
    async def unhandled_exception_handler(
        request: Request, exc: Exception
    ) -> JSONResponse:
        logger.exception("未处理的异常 %s", _client_request_info(request), exc_info=exc)
        message = translate(ErrorCodes.SERVER_ERROR.upper(), "服务器开小差了，请稍后再试")
        return error_response(500, message)
