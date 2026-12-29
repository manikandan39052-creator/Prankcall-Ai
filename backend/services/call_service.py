"""Business logic for real call validation, rate limiting, opt-out enforcement, and state sync."""

from __future__ import annotations

import re
import time
import uuid
from collections import defaultdict, deque
from datetime import datetime, timedelta, timezone
from typing import Any, Deque, Dict, List, Optional, Set

from fastapi import WebSocket
from sqlalchemy import func
from sqlalchemy.orm import Session

from ai.characters import resolve_character
from config import Settings
from models.call import CallEvent, CallRecord, CallStatus, TranscriptEntry
from models.customer import OptOutEntry
from telephony.provider_adapter import ExotelTelephonyAdapter

E164_REGEX = re.compile(r"^\+[1-9]\d{7,14}$")


class CallValidationError(ValueError):
    """Raised when call initiation fails safety, consent, or phone-number validation."""


class CallService:
    def __init__(self, settings: Settings, adapter: ExotelTelephonyAdapter) -> None:
        self.settings = settings
        self.adapter = adapter
        self._rate_hits: Dict[str, Deque[float]] = defaultdict(deque)
        self._live_watchers: Dict[str, Set[WebSocket]] = defaultdict(set)

    def normalize_and_validate_phone(self, raw_number: str) -> str:
        cleaned = re.sub(r"[\s\-()]", "", (raw_number or "").strip())
        if not E164_REGEX.match(cleaned):
            raise CallValidationError(
                "Phone number must be in valid E.164 international format (e.g., +919876543210)."
            )
        return cleaned

    def enforce_rate_limit(self, client_key: str) -> None:
        now = time.monotonic()
        q = self._rate_hits[client_key]
        while q and now - q[0] > 60.0:
            q.popleft()
        if len(q) >= self.settings.rate_limit_per_minute:
            raise CallValidationError(
                f"Rate limit exceeded ({self.settings.rate_limit_per_minute} requests/minute). Please wait."
            )
        q.append(now)

    def is_opted_out(self, db: Session, phone_number: str) -> bool:
        return (
            db.query(OptOutEntry)
            .filter(OptOutEntry.phone_number == phone_number)
            .first()
            is not None
        )

    def add_opt_out(self, db: Session, phone_number: str, reason: str = "Recipient requested") -> OptOutEntry:
        normalized = self.normalize_and_validate_phone(phone_number)
        existing = db.query(OptOutEntry).filter(OptOutEntry.phone_number == normalized).first()
        if existing:
            return existing
        entry = OptOutEntry(phone_number=normalized, reason=reason)
        db.add(entry)
        db.commit()
        db.refresh(entry)
        return entry

    def remove_opt_out(self, db: Session, phone_number: str) -> bool:
        normalized = self.normalize_and_validate_phone(phone_number)
        deleted = db.query(OptOutEntry).filter(OptOutEntry.phone_number == normalized).delete()
        db.commit()
        return deleted > 0

    def check_daily_frequency_cap(self, db: Session, recipient_number: str) -> None:
        since = datetime.now(timezone.utc) - timedelta(hours=24)
        count = (
            db.query(func.count(CallRecord.id))
            .filter(
                CallRecord.recipient_number == recipient_number,
                CallRecord.mode == "REAL_CALL",
                CallRecord.created_at >= since,
                CallRecord.status != CallStatus.FAILED.value,
            )
            .scalar()
            or 0
        )
        if count >= self.settings.max_calls_per_recipient_per_day:
            raise CallValidationError(
                f"Daily call limit reached ({self.settings.max_calls_per_recipient_per_day} real calls/24h to this number)."
            )

    def attach_watcher(self, call_id: str, ws: WebSocket) -> None:
        self._live_watchers[call_id].add(ws)

    def detach_watcher(self, call_id: str, ws: WebSocket) -> None:
        watchers = self._live_watchers.get(call_id)
        if watchers:
            watchers.discard(ws)
            if not watchers:
                self._live_watchers.pop(call_id, None)

    async def broadcast_state(self, call_id: str, payload: Dict[str, Any]) -> None:
        watchers = list(self._live_watchers.get(call_id, ()))
        for ws in watchers:
            try:
                await ws.send_json(payload)
            except Exception:
                self.detach_watcher(call_id, ws)

    def record_event(
        self,
        db: Session,
        call: CallRecord,
        event_type: str,
        status: str,
        detail: Optional[str] = None,
        idempotency_key: Optional[str] = None,
    ) -> bool:
        if idempotency_key:
            exists = db.query(CallEvent).filter(CallEvent.idempotency_key == idempotency_key).first()
            if exists:
                return False
        call.status = status
        call.updated_at = datetime.now(timezone.utc)
        if status in (CallStatus.COMPLETED.value, CallStatus.FAILED.value) and not call.ended_at:
            call.ended_at = datetime.now(timezone.utc)
        db.add(
            CallEvent(
                call_id=call.id,
                event_type=event_type,
                status=status,
                detail=detail,
                idempotency_key=idempotency_key,
            )
        )
        db.commit()
        return True

    def append_transcript_if_consented(
        self,
        db: Session,
        call: CallRecord,
        speaker: str,
        text: str,
        provider: Optional[str] = None,
    ) -> None:
        if not call.consent_to_transcribe or not text.strip():
            return
        db.add(
            TranscriptEntry(
                call_id=call.id,
                speaker=speaker,
                text=text.strip(),
                provider=provider,
            )
        )
        db.commit()

    def create_validated_call_record(
        self,
        db: Session,
        recipient_number: str,
        recipient_name: str,
        character_id: str,
        language: str,
        scenario: str,
        caller_id: str,
        duration_limit_sec: int,
        mode: str,
        ai_disclosure_confirmed: bool,
        recipient_consent_confirmed: bool,
        consent_to_transcribe: bool,
    ) -> CallRecord:
        if not ai_disclosure_confirmed:
            raise CallValidationError("You must confirm AI call disclosure before starting a call.")
        if not recipient_consent_confirmed:
            raise CallValidationError("You must confirm the recipient consented to receive this AI call.")

        normalized_mode = "DEV_MODE" if mode.upper() == "DEV_MODE" else "REAL_CALL"
        normalized_recipient = self.normalize_and_validate_phone(recipient_number)
        if self.is_opted_out(db, normalized_recipient):
            raise CallValidationError("This recipient has opted out of AI calls. Respecting their refusal.")

        if normalized_mode == "REAL_CALL":
            self.check_daily_frequency_cap(db, normalized_recipient)

        char = resolve_character(character_id)
        bounded_duration = max(30, min(duration_limit_sec, self.settings.hard_max_call_duration_sec))
        est_cost = None
        if normalized_mode == "REAL_CALL":
            est_cost = round((bounded_duration / 60.0) * self.settings.exotel_estimated_cost_per_min_inr, 2)

        call = CallRecord(
            id=str(uuid.uuid4()),
            provider="local-dev" if normalized_mode == "DEV_MODE" else self.settings.telephony_provider,
            mode=normalized_mode,
            recipient_number=normalized_recipient,
            recipient_name=(recipient_name or "Friend").strip()[:60],
            caller_id=caller_id,
            character_id=char["id"],
            character_name=char["name"],
            language=language,
            scenario=(scenario or "Friendly Comedy Surprise").strip()[:120],
            duration_limit_sec=bounded_duration,
            status=CallStatus.VALIDATING.value,
            ai_disclosure_confirmed=ai_disclosure_confirmed,
            recipient_consent_confirmed=recipient_consent_confirmed,
            consent_to_transcribe=consent_to_transcribe,
            estimated_cost_inr=est_cost,
        )
        db.add(call)
        db.commit()
        db.refresh(call)
        self.record_event(db, call, "call_created", CallStatus.VALIDATING.value, f"Mode={normalized_mode}")
        return call

    def serialize_call(self, call: CallRecord, include_transcript: bool = False) -> Dict[str, Any]:
        data: Dict[str, Any] = {
            "call_id": call.id,
            "provider": call.provider,
            "provider_call_sid": call.provider_call_sid,
            "mode": call.mode,
            "recipient_number": call.recipient_number,
            "recipient_name": call.recipient_name,
            "caller_id": call.caller_id,
            "character_id": call.character_id,
            "character_name": call.character_name,
            "language": call.language,
            "scenario": call.scenario,
            "duration_limit_sec": call.duration_limit_sec,
            "status": call.status,
            "provider_raw_status": call.provider_raw_status,
            "failure_reason": call.failure_reason,
            "duration_sec": call.duration_sec,
            "estimated_cost_inr": call.estimated_cost_inr,
            "actual_cost_inr": call.actual_cost_inr,
            "answered_by": call.answered_by,
            "consent_to_transcribe": call.consent_to_transcribe,
            "created_at": call.created_at.isoformat() if call.created_at else None,
            "ended_at": call.ended_at.isoformat() if call.ended_at else None,
        }
        if include_transcript:
            data["transcript"] = [
                {
                    "speaker": t.speaker,
                    "text": t.text,
                    "provider": t.provider,
                    "created_at": t.created_at.isoformat() if t.created_at else None,
                }
                for t in call.transcript
            ] if call.consent_to_transcribe else []
            data["events"] = [
                {
                    "event_type": e.event_type,
                    "status": e.status,
                    "detail": e.detail,
                    "created_at": e.created_at.isoformat() if e.created_at else None,
                }
                for e in call.events
            ]
        return data
