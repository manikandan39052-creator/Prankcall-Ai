"""SQLAlchemy models for recipient opt-outs and authorized outbound caller IDs."""

from __future__ import annotations

from datetime import datetime, timezone

from sqlalchemy import Boolean, DateTime, Integer, String, Text
from sqlalchemy.orm import Mapped, mapped_column

from database.db import Base


class OptOutEntry(Base):
    """Numbers that refused or opted out of receiving AI calls. Never auto-redialed."""

    __tablename__ = "opt_out_numbers"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    phone_number: Mapped[str] = mapped_column(String(32), unique=True, index=True, nullable=False)
    reason: Mapped[str | None] = mapped_column(Text, nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=lambda: datetime.now(timezone.utc), nullable=False
    )


class AuthorizedCallerId(Base):
    """Provider-verified virtual/business numbers authorized for outbound calling."""

    __tablename__ = "authorized_caller_ids"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    phone_number: Mapped[str] = mapped_column(String(32), unique=True, index=True, nullable=False)
    label: Mapped[str] = mapped_column(String(64), default="Primary ExoPhone", nullable=False)
    provider: Mapped[str] = mapped_column(String(32), default="exotel", nullable=False)
    is_active: Mapped[bool] = mapped_column(Boolean, default=True, nullable=False)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=lambda: datetime.now(timezone.utc), nullable=False
    )
