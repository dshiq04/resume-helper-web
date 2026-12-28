"""ORM 模型基类，后续业务表模型统一继承 Base。"""

from __future__ import annotations

from sqlalchemy.orm import DeclarativeBase


class Base(DeclarativeBase):
    pass
