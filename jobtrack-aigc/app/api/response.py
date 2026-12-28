"""统一 Result 响应组件：所有接口与全局异常处理都通过这里输出。"""

from __future__ import annotations

from typing import Any

from fastapi.responses import JSONResponse

from app.core.time_utils import normalize_datetimes
from app.schemas.common import Result, prune_none


class ResultJSONResponse(JSONResponse):
    """统一 JSON 响应：裁剪空值字段，并统一时间格式为服务器本地时间。"""

    def render(self, content: Any) -> bytes:
        return super().render(normalize_datetimes(prune_none(content)))


def success_response(data: Any = None, status_code: int = 200) -> ResultJSONResponse:
    payload = Result[Any].success(data).to_dict()
    return ResultJSONResponse(status_code=status_code, content=payload)


def error_response(
    status_code: int,
    message: str,
    error_code: str | None = None,
) -> ResultJSONResponse:
    payload = Result[Any].error(status_code, message, error_code).to_dict()
    return ResultJSONResponse(status_code=status_code, content=payload)
