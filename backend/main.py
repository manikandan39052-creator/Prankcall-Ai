"""PrankCall AI 2.0 FastAPI backend — Real Outgoing AI Calling + Free Dev Mode."""

from __future__ import annotations

import hmac
from contextlib import asynccontextmanager
from typing import Any, Dict, List, Optional

from dotenv import load_dotenv
from fastapi import Depends, FastAPI, Header, HTTPException, Query, Request, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from sqlalchemy.orm import Session

load_dotenv()

from ai.characters import CHARACTERS
from ai.conversation import ConversationEngine
from ai.speech import SpeechPipeline
from config import settings
from database.db import SessionLocal, get_db, init_db
from models.call import CallRecord, CallStatus
from models.customer import AuthorizedCallerId, OptOutEntry
from services.audio_service import AudioStreamService
from services.call_service import CallService, CallValidationError
from telephony.provider_adapter import ExotelTelephonyAdapter, WebhookVerificationError

telephony_adapter = ExotelTelephonyAdapter(settings)
conversation_engine = ConversationEngine(settings)
speech_pipeline = SpeechPipeline(settings)
call_service = CallService(settings, telephony_adapter)
audio_service = AudioStreamService(telephony_adapter, conversation_engine, speech_pipeline)


def _sync_authorized_caller_ids() -> None:
    """Seed env-configured authorized ExoPhones into SQLAlchemy."""
    db = SessionLocal()
    try:
        for num in settings.exotel_caller_ids:
            exists = db.query(AuthorizedCallerId).filter(AuthorizedCallerId.phone_number == num).first()
            if not exists:
                db.add(
                    AuthorizedCallerId(
                        phone_number=num,
                        label="Configured ExoPhone",
                        provider=settings.telephony_provider,
                        is_active=True,
                    )
                )
        db.commit()
    finally:
        db.close()


@asynccontextmanager
async def lifespan(_: FastAPI):
    init_db()
    _sync_authorized_caller_ids()
    yield


app = FastAPI(
    title="PrankCall AI 2.0 API",
    description="Real outgoing AI voice calling backend (Exotel Voice v1 + AgentStream WebSocket) with Free Development Mode.",
    version="2.0.0",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_allowed_origins,
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)


def verify_api_auth(x_api_key: Optional[str] = Header(default=None)) -> None:
    """Enforce API token authentication when REQUIRE_API_AUTH=true."""
    if not settings.require_api_auth:
        return
    if not settings.api_auth_token or not x_api_key or not hmac.compare_digest(x_api_key, settings.api_auth_token):
        raise HTTPException(status_code=401, detail="Invalid or missing X-API-Key header.")


# ---------------------------- Pydantic Schemas ---------------------------- #

class InitiateCallRequest(BaseModel):
    recipient_number: str = Field(..., examples=["+919876543210"])
    recipient_name: str = Field(default="Friend")
    character_id: str = Field(default="detective_kumar")
    language: str = Field(default="Thanglish")
    scenario: str = Field(default="Friendly Comedy Surprise")
    caller_id: Optional[str] = Field(default=None)
    duration_limit_sec: int = Field(default=180, ge=30, le=600)
    mode: str = Field(default="REAL_CALL", description="REAL_CALL or DEV_MODE")
    ai_disclosure_confirmed: bool = Field(default=False)
    recipient_consent_confirmed: bool = Field(default=False)
    consent_to_transcribe: bool = Field(default=False)


class EndCallRequest(BaseModel):
    call_id: str
    reason: str = Field(default="Ended by user")


class AiRespondRequest(BaseModel):
    call_id: Optional[str] = None
    character_id: str = Field(default="detective_kumar")
    recipient_name: str = Field(default="Friend")
    language: str = Field(default="Thanglish")
    scenario: str = Field(default="Friendly Comedy Surprise")
    history: List[Dict[str, str]] = Field(default_factory=list)
    user_message: str = Field(default="")


class OptOutRequest(BaseModel):
    phone_number: str
    reason: str = Field(default="Recipient requested opt-out")


# ---------------------------- REST Endpoints ---------------------------- #

@app.get("/api/health")
async def health() -> Dict[str, Any]:
    ollama = await conversation_engine.check_ollama_health()
    return {
        "status": "ok",
        "service": "prankcall-ai-2.0",
        "provider": settings.telephony_provider,
        "provider_configured": telephony_adapter.get_provider_status().configured,
        "ollama": ollama,
        "fallback_ai_ready": True,
    }


@app.get("/api/providers/status")
async def provider_status() -> Dict[str, Any]:
    status = telephony_adapter.get_provider_status()
    ollama = await conversation_engine.check_ollama_health()
    return {
        "provider": status.provider,
        "configured": status.configured,
        "streaming_supported": status.streaming_supported,
        "streaming_ready": status.streaming_ready,
        "authorized_caller_ids": status.authorized_caller_ids,
        "region": status.region,
        "estimated_cost_per_min_inr": status.estimated_cost_per_min_inr,
        "missing_env_vars": status.missing_env_vars,
        "stt_configured": settings.is_stt_configured,
        "tts_configured": settings.is_tts_configured,
        "llm_provider": settings.llm_provider,
        "ollama_available": ollama["available"],
        "ollama_model": ollama["selected_model"],
        "notes": status.notes,
        "modes": {
            "DEV_MODE": "Free local AI conversation testing — zero telecom charges.",
            "REAL_CALL": "Requires active Exotel account, authorized ExoPhone, credits, and STT/TTS pipeline.",
        },
    }


@app.get("/api/characters")
async def list_characters() -> Dict[str, Any]:
    return {"characters": CHARACTERS, "count": len(CHARACTERS)}


@app.post("/api/calls/initiate", dependencies=[Depends(verify_api_auth)])
async def initiate_call(req: InitiateCallRequest, request: Request, db: Session = Depends(get_db)) -> Dict[str, Any]:
    client_ip = request.client.host if request.client else "unknown"
    try:
        call_service.enforce_rate_limit(client_ip)
        mode = "DEV_MODE" if req.mode.upper() == "DEV_MODE" else "REAL_CALL"

        if mode == "REAL_CALL":
            prov_status = telephony_adapter.get_provider_status()
            if not prov_status.configured:
                raise HTTPException(
                    status_code=503,
                    detail={
                        "error": "REAL_CALL_PROVIDER_NOT_CONFIGURED",
                        "message": (
                            "Exotel credentials are missing on the server. Configure "
                            + ", ".join(prov_status.missing_env_vars)
                            + " or switch to FREE DEVELOPMENT MODE."
                        ),
                        "missing_env_vars": prov_status.missing_env_vars,
                    },
                )
            selected_caller_id = (req.caller_id or "").strip() or prov_status.authorized_caller_ids[0]
            if selected_caller_id not in prov_status.authorized_caller_ids:
                raise CallValidationError(
                    "Caller ID must be one of the provider-authorized ExoPhones configured on this server."
                )
        else:
            selected_caller_id = "DEV-LOCAL-AI"

        call = call_service.create_validated_call_record(
            db=db,
            recipient_number=req.recipient_number,
            recipient_name=req.recipient_name,
            character_id=req.character_id,
            language=req.language,
            scenario=req.scenario,
            caller_id=selected_caller_id,
            duration_limit_sec=req.duration_limit_sec,
            mode=mode,
            ai_disclosure_confirmed=req.ai_disclosure_confirmed,
            recipient_consent_confirmed=req.recipient_consent_confirmed,
            consent_to_transcribe=req.consent_to_transcribe,
        )

        # Free Development Mode: no telecom call placed, instant local AI greeting session.
        if mode == "DEV_MODE":
            call_service.record_event(
                db, call, "dev_session_ready", CallStatus.AI_GREETING.value, "Local Free Dev Mode — no phone call dialed."
            )
            greeting = conversation_engine.build_opening_greeting(call.character_id, call.recipient_name, call.language)
            call_service.append_transcript_if_consented(db, call, "AI", greeting.text, greeting.provider)
            payload = call_service.serialize_call(call, include_transcript=True)
            payload["opening_greeting"] = greeting.text
            return payload

        # Real Call Mode: initiate actual outbound call via Exotel API.
        call_service.record_event(
            db, call, "provider_request", CallStatus.INITIATING.value, f"Calling Exotel with CallerId={selected_caller_id}"
        )
        result = await telephony_adapter.initiate_call(
            internal_call_id=call.id,
            recipient_number=call.recipient_number,
            caller_id=selected_caller_id,
            max_duration_sec=call.duration_limit_sec,
        )

        if not result.success:
            call.failure_reason = result.error_message
            call_service.record_event(db, call, "provider_error", CallStatus.FAILED.value, result.error_message)
            raise HTTPException(
                status_code=502,
                detail={"error": "PROVIDER_CALL_FAILED", "message": result.error_message, "call_id": call.id},
            )

        call.provider_call_sid = result.provider_call_sid
        call.provider_raw_status = result.raw_status
        call_service.record_event(
            db,
            call,
            "provider_accepted",
            CallStatus.RINGING.value,
            f"Exotel CallSid={result.provider_call_sid} ({result.raw_status})",
        )
        serialized = call_service.serialize_call(call, include_transcript=True)
        await call_service.broadcast_state(call.id, {"event": "status_update", "call": serialized})
        return serialized
    except CallValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.post("/api/calls/end", dependencies=[Depends(verify_api_auth)])
async def end_call(req: EndCallRequest, db: Session = Depends(get_db)) -> Dict[str, Any]:
    call = db.query(CallRecord).filter(CallRecord.id == req.call_id).first()
    if not call:
        raise HTTPException(status_code=404, detail="Call record not found.")

    provider_terminated = True
    note = req.reason
    if call.mode == "REAL_CALL" and call.provider_call_sid:
        provider_terminated = await telephony_adapter.terminate_call(call.provider_call_sid, call.id)
        if not provider_terminated:
            note = (
                "No active Voicebot WebSocket stream to close yet (Exotel Voice v1 ends live bot calls "
                "by closing the stream once answered). Call marked completed locally."
            )

    call_service.record_event(db, call, "call_ended", CallStatus.COMPLETED.value, note)
    serialized = call_service.serialize_call(call, include_transcript=True)
    serialized["provider_stream_closed"] = provider_terminated
    await call_service.broadcast_state(call.id, {"event": "status_update", "call": serialized})
    return serialized


@app.get("/api/calls/status/{call_id}", dependencies=[Depends(verify_api_auth)])
async def get_call_status(call_id: str, sync_provider: bool = Query(default=True), db: Session = Depends(get_db)) -> Dict[str, Any]:
    call = db.query(CallRecord).filter(CallRecord.id == call_id).first()
    if not call:
        raise HTTPException(status_code=404, detail="Call record not found.")

    if (
        sync_provider
        and call.mode == "REAL_CALL"
        and call.provider_call_sid
        and call.status not in (CallStatus.COMPLETED.value, CallStatus.FAILED.value)
        and telephony_adapter.get_provider_status().configured
    ):
        remote = await telephony_adapter.get_call_status(call.provider_call_sid)
        if remote.success:
            call.provider_raw_status = remote.raw_status
            if remote.duration_sec:
                call.duration_sec = remote.duration_sec
            if remote.price is not None:
                call.actual_cost_inr = remote.price
            if remote.answered_by:
                call.answered_by = remote.answered_by
            if remote.normalized_status != call.status:
                call_service.record_event(
                    db,
                    call,
                    "provider_poll",
                    remote.normalized_status,
                    f"Exotel status={remote.raw_status}",
                )
            else:
                db.commit()

    return call_service.serialize_call(call, include_transcript=True)


@app.get("/api/calls/history", dependencies=[Depends(verify_api_auth)])
async def call_history(limit: int = Query(default=50, ge=1, le=200), db: Session = Depends(get_db)) -> Dict[str, Any]:
    calls = (
        db.query(CallRecord)
        .order_by(CallRecord.created_at.desc())
        .limit(limit)
        .all()
    )
    return {
        "calls": [call_service.serialize_call(c, include_transcript=True) for c in calls],
        "count": len(calls),
    }


@app.delete("/api/calls/history/{call_id}", dependencies=[Depends(verify_api_auth)])
async def delete_call_record(call_id: str, db: Session = Depends(get_db)) -> Dict[str, Any]:
    call = db.query(CallRecord).filter(CallRecord.id == call_id).first()
    if not call:
        raise HTTPException(status_code=404, detail="Call record not found.")
    db.delete(call)
    db.commit()
    return {"status": "deleted", "call_id": call_id}


@app.delete("/api/calls/history", dependencies=[Depends(verify_api_auth)])
async def clear_call_history(db: Session = Depends(get_db)) -> Dict[str, Any]:
    count = db.query(CallRecord).count()
    for record in db.query(CallRecord).all():
        db.delete(record)
    db.commit()
    return {"status": "cleared", "deleted_count": count}


@app.post("/api/ai/respond", dependencies=[Depends(verify_api_auth)])
async def ai_respond(req: AiRespondRequest, db: Session = Depends(get_db)) -> Dict[str, Any]:
    reply = await conversation_engine.generate_reply(
        character_key=req.character_id,
        recipient_name=req.recipient_name,
        language=req.language,
        scenario=req.scenario,
        history=req.history,
        user_message=req.user_message,
    )

    if req.call_id:
        call = db.query(CallRecord).filter(CallRecord.id == req.call_id).first()
        if call:
            if req.user_message.strip():
                call_service.append_transcript_if_consented(db, call, "RECIPIENT", req.user_message, "input")
            call_service.append_transcript_if_consented(db, call, "AI", reply.text, reply.provider)
            if reply.opt_out_requested:
                call_service.add_opt_out(db, call.recipient_number, reason="AI conversation opt-out")
            if reply.should_end_call:
                call_service.record_event(
                    db,
                    call,
                    "ai_completed",
                    CallStatus.COMPLETED.value,
                    "Recipient opted out" if reply.opt_out_requested else "Conversation ended politely",
                )
            else:
                call_service.record_event(db, call, "ai_turn", CallStatus.LISTENING.value, reply.provider)
            await call_service.broadcast_state(
                call.id,
                {
                    "event": "ai_response",
                    "status": call.status,
                    "text": reply.text,
                    "provider": reply.provider,
                    "should_end_call": reply.should_end_call,
                    "opt_out_requested": reply.opt_out_requested,
                },
            )

    return {
        "response": reply.text,
        "provider": reply.provider,
        "character_id": reply.character["id"],
        "character_name": reply.character["name"],
        "should_end_call": reply.should_end_call,
        "opt_out_requested": reply.opt_out_requested,
    }


@app.post("/api/opt-out", dependencies=[Depends(verify_api_auth)])
async def add_opt_out(req: OptOutRequest, db: Session = Depends(get_db)) -> Dict[str, Any]:
    try:
        entry = call_service.add_opt_out(db, req.phone_number, req.reason)
        return {"status": "opted_out", "phone_number": entry.phone_number, "reason": entry.reason}
    except CallValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.get("/api/opt-out", dependencies=[Depends(verify_api_auth)])
async def list_opt_outs(db: Session = Depends(get_db)) -> Dict[str, Any]:
    entries = db.query(OptOutEntry).order_by(OptOutEntry.created_at.desc()).all()
    return {
        "opt_outs": [
            {"phone_number": e.phone_number, "reason": e.reason, "created_at": e.created_at.isoformat()}
            for e in entries
        ]
    }


@app.delete("/api/opt-out/{phone_number}", dependencies=[Depends(verify_api_auth)])
async def delete_opt_out(phone_number: str, db: Session = Depends(get_db)) -> Dict[str, Any]:
    try:
        removed = call_service.remove_opt_out(db, phone_number)
        return {"status": "removed" if removed else "not_found", "phone_number": phone_number}
    except CallValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.post("/api/webhooks/exotel/status")
async def exotel_status_webhook(
    request: Request,
    token: str = Query(default=""),
    db: Session = Depends(get_db),
) -> Dict[str, Any]:
    """Receive verified, idempotent Exotel StatusCallback webhooks."""
    raw_body = await request.body()
    content_type = request.headers.get("content-type", "").lower()
    if "application/json" in content_type:
        payload = await request.json()
    else:
        form = await request.form()
        payload = dict(form)

    client_ip = request.client.host if request.client else ""
    try:
        event = telephony_adapter.handle_call_webhook(
            payload=payload,
            headers=dict(request.headers),
            raw_body=raw_body,
            client_ip=client_ip,
            query_token=token,
        )
    except WebhookVerificationError as exc:
        raise HTTPException(status_code=403, detail=str(exc))
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))

    call = None
    if event.internal_call_id:
        call = db.query(CallRecord).filter(CallRecord.id == event.internal_call_id).first()
    if not call:
        call = db.query(CallRecord).filter(CallRecord.provider_call_sid == event.provider_call_sid).first()
    if not call:
        # Return 200 so provider doesn't retry indefinitely for unknown test callbacks.
        return {"status": "ignored", "reason": "call_not_found"}

    call.provider_raw_status = event.raw_status
    if event.duration_sec:
        call.duration_sec = event.duration_sec
    if event.answered_by:
        call.answered_by = event.answered_by

    applied = call_service.record_event(
        db,
        call,
        event_type=f"webhook:{event.event_type}",
        status=event.normalized_status,
        detail=f"Exotel Status={event.raw_status}",
        idempotency_key=event.idempotency_key,
    )
    if applied:
        await call_service.broadcast_state(
            call.id, {"event": "status_update", "call": call_service.serialize_call(call, include_transcript=True)}
        )
    return {"status": "ok", "applied": applied, "call_id": call.id}


# ---------------------------- WebSocket Endpoints ---------------------------- #

@app.websocket("/ws/calls/{call_id}")
async def call_events_ws(websocket: WebSocket, call_id: str) -> None:
    """Real-time call status & AI event feed for the Android Live Call Screen."""
    await websocket.accept()
    call_service.attach_watcher(call_id, websocket)
    db = SessionLocal()
    try:
        call = db.query(CallRecord).filter(CallRecord.id == call_id).first()
        if call:
            await websocket.send_json(
                {"event": "snapshot", "call": call_service.serialize_call(call, include_transcript=True)}
            )
        while True:
            # Keep socket alive and accept optional ping messages from Android client.
            await websocket.receive_text()
    except WebSocketDisconnect:
        pass
    finally:
        db.close()
        call_service.detach_watcher(call_id, websocket)


@app.websocket("/ws/exotel/stream")
async def exotel_voicebot_ws(websocket: WebSocket) -> None:
    """Bidirectional AgentStream Voicebot WebSocket for real-time 8kHz PCM phone audio."""

    def get_call_context(call_id: str) -> Optional[Dict[str, Any]]:
        db = SessionLocal()
        try:
            call = db.query(CallRecord).filter(CallRecord.id == call_id).first()
            if not call:
                return None
            return {
                "character_id": call.character_id,
                "recipient_name": call.recipient_name,
                "language": call.language,
                "scenario": call.scenario,
                "history": [
                    {"role": "assistant" if t.speaker == "AI" else "user", "content": t.text}
                    for t in call.transcript
                ] if call.consent_to_transcribe else [],
            }
        finally:
            db.close()

    async def on_call_event(call_id: str, status: str, detail: Optional[str], speaker: Optional[str]) -> None:
        db = SessionLocal()
        try:
            call = db.query(CallRecord).filter(CallRecord.id == call_id).first()
            if not call:
                return
            if detail == "OPT_OUT":
                call_service.add_opt_out(db, call.recipient_number, reason="Opted out during live call")
            if speaker in ("AI", "RECIPIENT") and detail:
                call_service.append_transcript_if_consented(db, call, speaker, detail, "exotel-stream")
            call_service.record_event(db, call, "voice_stream", status, detail)
            await call_service.broadcast_state(
                call_id,
                {
                    "event": "status_update",
                    "status": status,
                    "speaker": speaker,
                    "detail": detail,
                    "call": call_service.serialize_call(call, include_transcript=True),
                },
            )
        finally:
            db.close()

    await audio_service.handle_exotel_websocket(
        websocket=websocket,
        on_call_event=on_call_event,
        get_call_context=get_call_context,
    )
