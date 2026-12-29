"""SQLAlchemy models for outbound calls, lifecycle events, and consented transcripts."""

from __future__ import annotations

import enum
from datetime import datetime, timezone

from sqlalchemy import Boolean, DateTime, Float, ForeignKey, Integer, String, Text
from sqlalchemy.orm import Mapped, mapped_column, relationship

from database.db import Base


class CallStatus(str, enum.Enum):
    IDLE = "IDLE"
    VALIDATING = "VALIDATING"
    INITIATING = "INITIATING"
    RINGING = "RINGING"
    ANSWERED = "ANSWERED"
    AI_GREETING = "AI_GREETING"
    LISTENING = "LISTENING"
    THINKING = "THINKING"
    SPEAKING = "SPEAKING"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"


class CallRecord(Base):
    __tablename__ = "calls"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    provider: Mapped[str] = mapped_column(String(32), default="exotel", nullable=False)
    provider_call_sid: Mapped[str | None] = mapped_column(String(128), index=True, nullable=True)
    mode: Mapped[str] = mapped_column(String(24), default="REAL_CALL", nullable=False)  # REAL_CALL | DEV_MODE

    recipient_number: Mapped[str] = mapped_column(String(32), index=True, nullable=False)
    recipient_name: Mapped[str] = mapped_column(String(64), default="Friend", nullable=False)
    caller_id: Mapped[str] = mapped_column(String(32), nullable=False)

    character_id: Mapped[str] = mapped_column(String(48), nullable=False)
    character_name: Mapped[str] = mapped_column(String(64), nullable=False)
    language: Mapped[str] = mapped_column(String(24), default="Thanglish", nullable=False)
    scenario: Mapped[str] = mapped_column(String(120), default="Friendly Comedy Surprise", nullable=False)
    duration_limit_sec: Mapped[int] = mapped_column(Integer, default=180, nullable=False)

    status: Mapped[str] = mapped_column(String(24), default=CallStatus.VALIDATING.value, index=True, nullable=False)
    provider_raw_status: Mapped[str | None] = mapped_column(String(64), nullable=True)
    failure_reason: Mapped[str | None] = mapped_column(Text, nullable=True)

    ai_disclosure_confirmed: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    recipient_consent_confirmed: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)
    consent_to_transcribe: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)

    duration_sec: Mapped[int] = mapped_column(Integer, default=0, nullable=False)
    estimated_cost_inr: Mapped[float | None] = mapped_column(Float, nullable=True)
    actual_cost_inr: Mapped[float | None] = mapped_column(Float, nullable=True)
    answered_by: Mapped[str | None] = mapped_column(String(32), nullable=True)

    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=lambda: datetime.now(timezone.utc), nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        onupdate=lambda: datetime.now(timezone.utc),
        nullable=False,
    )
    ended_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    events: Mapped[list["CallEvent"]] = relationship(
        back_populates="call", cascade="all, delete-orphan", order_by="CallEvent.id"
    )
    transcript: Mapped[list["TranscriptEntry"]] = relationship(
        back_populates="call", cascade="all, delete-orphan", order_by="TranscriptEntry.id"
    )


class CallEvent(Base):
    __tablename__ = "call_events"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    call_id: Mapped[str] = mapped_column(String(64), ForeignKey("calls.id", ondelete="CASCADE"), index=True)
    event_type: Mapped[str] = mapped_column(String(64), nullable=False)
    status: Mapped[str] = mapped_column(String(24), nullable=False)
    detail: Mapped[str | None] = mapped_column(Text, nullable=True)
    idempotency_key: Mapped[str | None] = mapped_column(String(128), unique=True, nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=lambda: datetime.now(timezone.utc), nullable=False
    )

    call: Mapped["CallRecord"] = relationship(back_populates="events")


class TranscriptEntry(Base):
    __tablename__ = "transcript_entries"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    call_id: Mapped[str] = mapped_column(String(64), ForeignKey("calls.id", ondelete="CASCADE"), index=True)
    speaker: Mapped[str] = mapped_column(String(16), nullable=False)  # AI | RECIPIENT | SYSTEM
    text: Mapped[str] = mapped_column(Text, nullable=False)
    provider: Mapped[str | None] = mapped_column(String(64), nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=lambda: datetime.now(timezone.utc), nullable=False
    )

    call: Mapped["CallRecord"] = relationship(back_populates="transcript")
