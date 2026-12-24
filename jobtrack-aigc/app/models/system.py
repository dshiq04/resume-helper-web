"""系统与账号相关 ORM 实体。

表名、列名、类型与 Java 项目 Flyway 迁移后的结构保持一致（主键统一 VARCHAR(50) 雪花字符串）。
"""

from __future__ import annotations

from datetime import date, datetime

from sqlalchemy import (
    Boolean,
    Date,
    DateTime,
    ForeignKey,
    Integer,
    String,
    UniqueConstraint,
)
from sqlalchemy.orm import Mapped, mapped_column

from app.core.snowflake import next_id
from app.db.base import Base


def _now() -> datetime:
    return datetime.now()


class SysTenant(Base):
    __tablename__ = "sys_tenant"

    id: Mapped[str] = mapped_column(String(50), primary_key=True, default=next_id)
    code: Mapped[str] = mapped_column(String(64), nullable=False, unique=True)
    name: Mapped[str] = mapped_column(String(128), nullable=False)
    created_at: Mapped[datetime | None] = mapped_column(DateTime, default=_now)


class SysUser(Base):
    __tablename__ = "sys_user"

    id: Mapped[str] = mapped_column(String(50), primary_key=True, default=next_id)
    tenant_id: Mapped[str] = mapped_column(String(50), nullable=False, index=True)
    username: Mapped[str] = mapped_column(String(64), nullable=False, index=True)
    password_hash: Mapped[str] = mapped_column(String(255), nullable=False)
    display_name: Mapped[str | None] = mapped_column(String(128))
    role: Mapped[str] = mapped_column(String(32), nullable=False, default="USER")
    status: Mapped[str] = mapped_column(String(16), nullable=False, default="NORMAL")
    enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    totp_secret: Mapped[str | None] = mapped_column(String(255))
    totp_enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    totp_enabled_at: Mapped[datetime | None] = mapped_column(DateTime)
    created_at: Mapped[datetime | None] = mapped_column(DateTime, default=_now)
    updated_at: Mapped[datetime | None] = mapped_column(
        DateTime, default=_now, onupdate=_now
    )


class SysPermission(Base):
    __tablename__ = "sys_permission"

    id: Mapped[str] = mapped_column(String(50), primary_key=True, default=next_id)
    code: Mapped[str] = mapped_column(String(32), nullable=False, unique=True)
    name: Mapped[str] = mapped_column(String(64), nullable=False)
    description: Mapped[str | None] = mapped_column(String(255))
    created_at: Mapped[datetime | None] = mapped_column(DateTime, default=_now)


class SysUserPermission(Base):
    __tablename__ = "sys_user_permission"
    __table_args__ = (
        UniqueConstraint("user_id", "permission_id", name="uk_sys_user_permission"),
    )

    id: Mapped[str] = mapped_column(String(50), primary_key=True, default=next_id)
    user_id: Mapped[str] = mapped_column(String(50), nullable=False, index=True)
    permission_id: Mapped[str] = mapped_column(
        String(50), ForeignKey("sys_permission.id"), nullable=False
    )
    created_at: Mapped[datetime | None] = mapped_column(DateTime, default=_now)


class SysUserBan(Base):
    __tablename__ = "sys_user_ban"

    id: Mapped[str] = mapped_column(String(50), primary_key=True, default=next_id)
    tenant_id: Mapped[str] = mapped_column(String(50), nullable=False)
    user_id: Mapped[str] = mapped_column(String(50), nullable=False, index=True)
    ban_type: Mapped[str] = mapped_column(String(16), nullable=False)
    reason: Mapped[str | None] = mapped_column(String(255))
    banned_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=_now)
    ban_until: Mapped[datetime | None] = mapped_column(DateTime)
    unbanned_at: Mapped[datetime | None] = mapped_column(DateTime)
    operator_id: Mapped[str | None] = mapped_column(String(50))
    created_at: Mapped[datetime | None] = mapped_column(DateTime, default=_now)


class UserProfile(Base):
    __tablename__ = "user_profile"

    id: Mapped[str] = mapped_column(String(50), primary_key=True, default=next_id)
    tenant_id: Mapped[str] = mapped_column(String(50), nullable=False)
    user_id: Mapped[str] = mapped_column(String(50), nullable=False, unique=True)
    real_name: Mapped[str | None] = mapped_column(String(64))
    gender: Mapped[str | None] = mapped_column(String(16))
    birthday: Mapped[date | None] = mapped_column(Date)
    phone: Mapped[str | None] = mapped_column(String(32))
    email: Mapped[str | None] = mapped_column(String(128))
    location: Mapped[str | None] = mapped_column(String(64))
    hometown: Mapped[str | None] = mapped_column(String(64))
    website: Mapped[str | None] = mapped_column(String(255))
    github: Mapped[str | None] = mapped_column(String(128))
    linkedin: Mapped[str | None] = mapped_column(String(128))
    wechat: Mapped[str | None] = mapped_column(String(64))
    target_position: Mapped[str | None] = mapped_column(String(128))
    expected_salary: Mapped[str | None] = mapped_column(String(64))
    work_mode: Mapped[str | None] = mapped_column(String(16))
    job_status: Mapped[str | None] = mapped_column(String(16))
    available_date: Mapped[date | None] = mapped_column(Date)
    school: Mapped[str | None] = mapped_column(String(128))
    major: Mapped[str | None] = mapped_column(String(128))
    degree: Mapped[str | None] = mapped_column(String(32))
    graduation_year: Mapped[int | None] = mapped_column(Integer)
    experience_years: Mapped[int | None] = mapped_column(Integer)
    current_company: Mapped[str | None] = mapped_column(String(128))
    current_title: Mapped[str | None] = mapped_column(String(128))
    skills: Mapped[str | None] = mapped_column(String(1000))
    languages: Mapped[str | None] = mapped_column(String(255))
    bio: Mapped[str | None] = mapped_column(String(2000))
    avatar_url: Mapped[str | None] = mapped_column(String(255))
    created_at: Mapped[datetime | None] = mapped_column(DateTime, default=_now)
    updated_at: Mapped[datetime | None] = mapped_column(
        DateTime, default=_now, onupdate=_now
    )


class UserAgreement(Base):
    __tablename__ = "user_agreement"

    id: Mapped[str] = mapped_column(String(50), primary_key=True, default=next_id)
    tenant_id: Mapped[str] = mapped_column(String(50), nullable=False)
    user_id: Mapped[str] = mapped_column(String(50), nullable=False, unique=True)
    accepted_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=_now)
    language: Mapped[str] = mapped_column(String(16), nullable=False, default="zh-CN")
    signer_name: Mapped[str | None] = mapped_column(String(128))
    location: Mapped[str | None] = mapped_column(String(255))
    timezone: Mapped[str | None] = mapped_column(String(64))
    signed_ip: Mapped[str | None] = mapped_column(String(64))
