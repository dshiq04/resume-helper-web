"""Pydantic 公共模型基类：字段使用 snake_case，JSON 使用 Java 后端的 camelCase。"""

from __future__ import annotations

from datetime import datetime
from typing import Annotated

from pydantic import BaseModel, ConfigDict, PlainSerializer
from pydantic.alias_generators import to_camel

from app.core.time_utils import format_local_datetime

# 响应 DateTime 类型：序列化为服务器本地时区 `yyyy-MM-dd HH:mm:ss`
LocalDateTime = Annotated[
    datetime,
    PlainSerializer(format_local_datetime, return_type=str, when_used="json"),
]


class CamelModel(BaseModel):
    model_config = ConfigDict(
        alias_generator=to_camel,
        populate_by_name=True,
        from_attributes=True,
    )
