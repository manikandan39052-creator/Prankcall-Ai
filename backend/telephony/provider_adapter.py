"""Documented Exotel Voice v1 + AgentStream Voicebot telephony adapter.

Official references verified:
- Outbound Call to Flow: POST https://{subdomain}/v1/Accounts/{account_sid}/Calls/connect.json
  https://developer.exotel.com/docs/voice-v1/api-reference/connect-to-flow
- Single Call Details: GET https://{subdomain}/v1/Accounts/{account_sid}/Calls/{call_sid}.json?details=true
  https://developer.exotel.com/docs/voice-v1/api-reference/call-details
- AgentStream Voicebot WebSocket Protocol (raw 8kHz 16-bit mono PCM, base64):
  https://developer.exotel.com/docs/agentstream/websocket-protocol
"""

from __future__ import annotations

import base64
import hashlib
import hmac
import json
from typing import Any, Callable, Coroutine, Dict, List, Optional

import httpx

from config import Settings
from models.call import CallStatus
from telephony.base import (
    CallInitiationResult,
    CallStatusResult,
    ProviderStatus,
    TelephonyProviderAdapter,
    WebhookEvent,
)

# Exact Exotel chunking requirement: multiple of 320 bytes, 3,200 - 100,000 bytes recommended.
EXOTEL_PCM_CHUNK_BYTES = 3200


class WebhookVerificationError(PermissionError):
    """Raised when incoming webhook authenticity checks fail."""


class ExotelTelephonyAdapter(TelephonyProviderAdapter):
    """Exotel Voice v1 REST + AgentStream bidirectional WebSocket adapter."""

    def __init__(self, settings: Settings) -> None:
        self.settings = settings
        # Active bidirectional WebSocket connections keyed by internal call_id or stream_sid
        self._active_streams: Dict[str, Any] = {}
        self._stream_to_call: Dict[str, str] = {}
        self._call_to_stream: Dict[str, str] = {}

    def register_stream(self, stream_sid: str, call_id: str, websocket: Any) -> None:
        self._active_streams[stream_sid] = websocket
        self._stream_to_call[stream_sid] = call_id
        self._call_to_stream[call_id] = stream_sid

    def unregister_stream(self, stream_sid: str) -> None:
        call_id = self._stream_to_call.pop(stream_sid, None)
        if call_id and self._call_to_stream.get(call_id) == stream_sid:
            self._call_to_stream.pop(call_id, None)
        self._active_streams.pop(stream_sid, None)

    def get_stream_sid_for_call(self, call_id: str) -> Optional[str]:
        return self._call_to_stream.get(call_id)

    def get_provider_status(self) -> ProviderStatus:
        missing: List[str] = []
        if not self.settings.exotel_account_sid:
            missing.append("EXOTEL_ACCOUNT_SID")
        if not self.settings.exotel_api_key:
            missing.append("EXOTEL_API_KEY")
        if not self.settings.exotel_api_token:
            missing.append("EXOTEL_API_TOKEN")
        if not self.settings.exotel_flow_app_id:
            missing.append("EXOTEL_FLOW_APP_ID")
        if not self.settings.exotel_caller_ids:
            missing.append("EXOTEL_CALLER_IDS")

        notes: List[str] = [
            "Real calls require an active Exotel account, KYC, ExoPhone virtual number, and call credits.",
            "Exotel Voicebot Applet relays raw 8kHz 16-bit mono PCM only (no built-in STT/TTS).",
            "Call termination in Voice v1 closes the live Voicebot WebSocket so the flow advances to Hangup.",
        ]
        if not self.settings.is_stt_configured:
            notes.append("STT_ENDPOINT_URL not configured — real-time caller transcription requires an STT server.")
        if not self.settings.is_tts_configured:
            notes.append("TTS_ENDPOINT_URL / ENABLE_EDGE_TTS not configured — voice playback requires a TTS engine.")

        configured = len(missing) == 0
        streaming_ready = configured and self.settings.is_stt_configured and self.settings.is_tts_configured
        return ProviderStatus(
            provider="exotel",
            configured=configured,
            streaming_supported=True,
            streaming_ready=streaming_ready,
            authorized_caller_ids=list(self.settings.exotel_caller_ids),
            region=self.settings.exotel_subdomain,
            estimated_cost_per_min_inr=self.settings.exotel_estimated_cost_per_min_inr,
            notes=notes,
            missing_env_vars=missing,
        )

    def _base_api_url(self) -> str:
        return f"https://{self.settings.exotel_subdomain}/v1/Accounts/{self.settings.exotel_account_sid}"

    def _flow_url(self) -> str:
        return f"http://my.exotel.com/{self.settings.exotel_account_sid}/exoml/start_voice/{self.settings.exotel_flow_app_id}"

    async def initiate_call(
        self,
        internal_call_id: str,
        recipient_number: str,
        caller_id: str,
        max_duration_sec: int,
        status_callback_url: Optional[str] = None,
    ) -> CallInitiationResult:
        status = self.get_provider_status()
        if not status.configured:
            return CallInitiationResult(
                success=False,
                error_message=(
                    "Exotel is not configured. Missing environment variables: "
                    + ", ".join(status.missing_env_vars)
                ),
            )

        if caller_id not in self.settings.exotel_caller_ids:
            return CallInitiationResult(
                success=False,
                error_message="Selected caller ID is not an authorized ExoPhone configured on this server.",
            )

        url = f"{self._base_api_url()}/Calls/connect.json"
        form_data: List[tuple[str, str]] = [
            ("From", recipient_number),
            ("CallerId", caller_id),
            ("Url", self._flow_url()),
            ("CallType", self.settings.exotel_call_type),
            ("TimeLimit", str(min(max_duration_sec, 14400))),
            ("TimeOut", str(self.settings.exotel_ring_timeout_sec)),
            ("CustomField", internal_call_id),
        ]

        callback = status_callback_url
        if not callback and self.settings.public_base_url:
            callback = f"{self.settings.public_base_url}/api/webhooks/exotel/status"
            if self.settings.webhook_shared_token:
                callback = f"{callback}?token={self.settings.webhook_shared_token}"

        if callback:
            form_data.append(("StatusCallback", callback))
            form_data.append(("StatusCallbackEvents[]", "answered"))
            form_data.append(("StatusCallbackEvents[]", "terminal"))
            form_data.append(("StatusCallbackContentType", "application/json"))

        try:
            async with httpx.AsyncClient(timeout=15.0) as client:
                resp = await client.post(
                    url,
                    auth=(self.settings.exotel_api_key, self.settings.exotel_api_token),
                    data=form_data,
                )
            if resp.status_code in (200, 201):
                body = resp.json()
                call_obj = body.get("Call", {})
                sid = call_obj.get("Sid")
                raw_state = call_obj.get("Status", "queued")
                return CallInitiationResult(
                    success=bool(sid),
                    provider_call_sid=sid,
                    raw_status=raw_state,
                    error_message=None if sid else "Exotel returned success without a Call Sid.",
                    metadata={"response": call_obj},
                )
            return CallInitiationResult(
                success=False,
                error_message=f"Exotel API error HTTP {resp.status_code}: {resp.text[:300]}",
            )
        except Exception as exc:
            return CallInitiationResult(
                success=False,
                error_message=f"Could not reach Exotel API ({self.settings.exotel_subdomain}): {exc}",
            )

    async def terminate_call(self, provider_call_sid: str, internal_call_id: str) -> bool:
        """Close the active Voicebot WebSocket so Exotel advances to the Hangup Applet.

        Note: Exotel Voice v1 does not provide a Twilio-style HTTP hangup endpoint for in-flight
        Voicebot sessions. If the call is still ringing and no WebSocket is attached yet, this
        returns False so the caller is notified accurately instead of faking a hangup.
        """
        stream_sid = self._call_to_stream.get(internal_call_id)
        if stream_sid and stream_sid in self._active_streams:
            ws = self._active_streams[stream_sid]
            try:
                await ws.close(code=1000, reason="Call terminated by user")
            except Exception:
                pass
            self.unregister_stream(stream_sid)
            return True
        return False

    async def get_call_status(self, provider_call_sid: str) -> CallStatusResult:
        if not self.get_provider_status().configured:
            return CallStatusResult(
                success=False,
                provider_call_sid=provider_call_sid,
                normalized_status=CallStatus.FAILED.value,
                error_message="Exotel credentials not configured.",
            )

        url = f"{self._base_api_url()}/Calls/{provider_call_sid}.json"
        try:
            async with httpx.AsyncClient(timeout=10.0) as client:
                resp = await client.get(
                    url,
                    auth=(self.settings.exotel_api_key, self.settings.exotel_api_token),
                    params={"details": "true"},
                )
            if resp.status_code == 200:
                call_obj = resp.json().get("Call", {})
                raw = str(call_obj.get("Status") or "unknown").lower()
                duration_raw = call_obj.get("Duration") or (call_obj.get("Details") or {}).get("ConversationDuration") or 0
                price_raw = call_obj.get("Price")
                return CallStatusResult(
                    success=True,
                    provider_call_sid=provider_call_sid,
                    normalized_status=map_exotel_status(raw),
                    raw_status=raw,
                    duration_sec=int(float(duration_raw)) if str(duration_raw).strip() else 0,
                    price=float(price_raw) if price_raw not in (None, "") else None,
                    answered_by=call_obj.get("AnsweredBy"),
                )
            return CallStatusResult(
                success=False,
                provider_call_sid=provider_call_sid,
                normalized_status=CallStatus.FAILED.value,
                error_message=f"Exotel status check HTTP {resp.status_code}: {resp.text[:200]}",
            )
        except Exception as exc:
            return CallStatusResult(
                success=False,
                provider_call_sid=provider_call_sid,
                normalized_status=CallStatus.FAILED.value,
                error_message=str(exc),
            )

    def handle_call_webhook(
        self,
        payload: Dict[str, Any],
        headers: Dict[str, str],
        raw_body: bytes,
        client_ip: str = "",
        query_token: str = "",
    ) -> WebhookEvent:
        """Verify optional IP allowlist / token / HMAC signature and normalize callback."""
        self._verify_webhook_authenticity(headers, raw_body, client_ip, query_token)

        call_sid = str(payload.get("CallSid") or "").strip()
        if not call_sid:
            raise ValueError("Missing CallSid in Exotel webhook payload.")

        event_type = str(payload.get("EventType") or payload.get("event_type") or "status").lower()
        raw_status = str(payload.get("Status") or payload.get("CallStatus") or "").lower()
        internal_call_id = str(payload.get("CustomField") or "").strip() or None
        duration_val = payload.get("ConversationDuration") or payload.get("duration") or 0
        try:
            duration_sec = int(float(duration_val))
        except (TypeError, ValueError):
            duration_sec = 0

        answered_by = payload.get("AnsweredBy")
        normalized = (
            CallStatus.ANSWERED.value
            if event_type == "answered"
            else map_exotel_status(raw_status)
        )
        idempotency_key = f"{call_sid}:{event_type}:{raw_status}:{duration_sec}"

        return WebhookEvent(
            provider_call_sid=call_sid,
            internal_call_id=internal_call_id,
            event_type=event_type,
            raw_status=raw_status or event_type,
            normalized_status=normalized,
            duration_sec=duration_sec,
            answered_by=str(answered_by) if answered_by else None,
            idempotency_key=idempotency_key,
            payload=payload,
        )

    def _verify_webhook_authenticity(
        self,
        headers: Dict[str, str],
        raw_body: bytes,
        client_ip: str,
        query_token: str,
    ) -> None:
        if self.settings.exotel_allowed_ips and client_ip not in self.settings.exotel_allowed_ips:
            raise WebhookVerificationError(f"Webhook source IP '{client_ip}' is not in EXOTEL_ALLOWED_IPS.")

        if self.settings.webhook_shared_token:
            if not query_token or not hmac.compare_digest(query_token, self.settings.webhook_shared_token):
                raise WebhookVerificationError("Invalid or missing webhook token.")

        if self.settings.webhook_hmac_secret:
            lower_headers = {k.lower(): v for k, v in headers.items()}
            sig_header = lower_headers.get("x-exotel-signature") or lower_headers.get("x-webhook-signature") or ""
            provided = sig_header.removeprefix("sha256=").strip()
            expected = hmac.new(
                self.settings.webhook_hmac_secret.encode("utf-8"),
                raw_body,
                hashlib.sha256,
            ).hexdigest()
            if not provided or not hmac.compare_digest(provided, expected):
                raise WebhookVerificationError("Invalid HMAC-SHA256 webhook signature.")

    async def stream_audio(self, stream_sid: str, pcm_audio_bytes: bytes) -> bool:
        """Stream 8kHz 16-bit LE mono PCM audio frames to Exotel Voicebot WebSocket."""
        ws = self._active_streams.get(stream_sid)
        if ws is None or not pcm_audio_bytes:
            return False

        # Pad tail to multiple of 320 bytes as specified in AgentStream protocol.
        rem = len(pcm_audio_bytes) % 320
        padded = pcm_audio_bytes + (b"\x00" * (320 - rem) if rem else b"")

        try:
            for offset in range(0, len(padded), EXOTEL_PCM_CHUNK_BYTES):
                chunk = padded[offset : offset + EXOTEL_PCM_CHUNK_BYTES]
                payload = base64.b64encode(chunk).decode("ascii")
                await ws.send_text(
                    json.dumps(
                        {
                            "event": "media",
                            "stream_sid": stream_sid,
                            "media": {"payload": payload},
                        }
                    )
                )
            await ws.send_text(
                json.dumps(
                    {
                        "event": "mark",
                        "stream_sid": stream_sid,
                        "mark": {"name": "ai-turn-end"},
                    }
                )
            )
            return True
        except Exception:
            return False


def map_exotel_status(raw_status: str) -> str:
    """Map Exotel Voice v1 status strings to PrankCall AI 2.0 CallStatus values."""
    s = (raw_status or "").strip().lower()
    if s in ("queued", "initiated"):
        return CallStatus.INITIATING.value
    if s in ("ringing",):
        return CallStatus.RINGING.value
    if s in ("in-progress", "answered"):
        return CallStatus.ANSWERED.value
    if s in ("completed",):
        return CallStatus.COMPLETED.value
    if s in ("failed", "busy", "no-answer", "canceled", "cancelled"):
        return CallStatus.FAILED.value
    return CallStatus.INITIATING.value
