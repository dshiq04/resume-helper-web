"""统一响应结构（对应 Java Result<T>）与空值裁剪组件。"""

from __future__ import annotations

from typing import Any, Generic, TypeVar

from app.schemas.base import CamelModel

T = TypeVar("T")


def prune_none(value: Any) -> Any:
    """对应 Jackson default-property-inclusion: non_null。

    递归移除对象中值为 null 的字段（以及列表中的 null 元素），
    使响应中不返回空对象 / 空字段。
    """
    if isinstance(value, dict):
        return {
            key: prune_none(item)
            for key, item in value.items()
            if item is not None
        }
    if isinstance(value, (list, tuple)):
        return [prune_none(item) for item in value if item is not None]
    return value


class Result(CamelModel, Generic[T]):
    code: int = 200
    message: str = "success"
    error_code: str | None = None
    data: T | None = None

    @classmethod
    def success(cls, data: T | None = None) -> "Result[T]":
        return cls(code=200, message="success", data=data)

    @classmethod
    def error(
        cls,
        code: int,
        message: str,
        error_code: str | None = None,
    ) -> "Result[Any]":
        return Result[Any](
            code=code,
            message=message,
            error_code=error_code,
            data=None,
        )

    def to_dict(self) -> dict[str, Any]:
        return prune_none(
            self.model_dump(by_alias=True, exclude_none=True, mode="json")
        )
