"""Real-time audio buffer & Exotel AgentStream WebSocket turn coordinator."""

from __future__ import annotations

import base64
import json
from typing import Any, Callable, Coroutine, Dict, Optional

from ai.conversation import ConversationEngine
from ai.speech import SpeechPipeline
from models.call import CallStatus
from telephony.provider_adapter import ExotelTelephonyAdapter

# ~1.6 seconds of 8kHz 16-bit mono PCM before flushing a speech utterance to STT
MIN_UTTERANCE_BYTES = 25600


class AudioStreamService:
    """Manages bidirectional raw PCM streaming between Exotel Voicebot and AI agent."""

    def __init__(
        self,
        adapter: ExotelTelephonyAdapter,
        conversation: ConversationEngine,
        speech: SpeechPipeline,
    ) -> None:
        self.adapter = adapter
        self.conversation = conversation
        self.speech = speech

    async def handle_exotel_websocket(
        self,
        websocket: Any,
        on_call_event: Callable[[str, str, Optional[str], Optional[str]], Coroutine[Any, Any, None]],
        get_call_context: Callable[[str], Optional[Dict[str, Any]]],
    ) -> None:
        """Handle Exotel AgentStream connected/start/media/dtmf/mark/stop JSON events."""
        await websocket.accept()
        stream_sid: Optional[str] = None
        call_id: Optional[str] = None
        sample_rate = 8000
        audio_buffer = bytearray()

        try:
            async for raw_msg in websocket.iter_text():
                ev = json.loads(raw_msg)
                event_name = ev.get("event")

                if event_name == "connected":
                    continue

                if event_name == "start":
                    start_info = ev.get("start") or {}
                    stream_sid = ev.get("stream_sid") or start_info.get("stream_sid")
                    custom = start_info.get("custom_parameters") or {}
                    call_id = custom.get("call_id") or start_info.get("call_sid")
                    fmt = start_info.get("media_format") or {}
                    try:
                        sample_rate = int(fmt.get("sample_rate", 8000))
                    except (TypeError, ValueError):
                        sample_rate = 8000

                    if stream_sid and call_id:
                        self.adapter.register_stream(stream_sid, call_id, websocket)
                        ctx = get_call_context(call_id)
                        await on_call_event(call_id, CallStatus.AI_GREETING.value, "AI voice stream connected.", None)
                        if ctx:
                            greeting = self.conversation.build_opening_greeting(
                                ctx["character_id"], ctx["recipient_name"], ctx["language"]
                            )
                            await on_call_event(call_id, CallStatus.SPEAKING.value, greeting.text, "AI")
                            pcm = await self.speech.synthesize_to_pcm8k(greeting.text, ctx["language"])
                            if pcm:
                                await self.adapter.stream_audio(stream_sid, pcm)
                            await on_call_event(call_id, CallStatus.LISTENING.value, "Listening for recipient…", None)

                elif event_name == "media" and stream_sid and call_id:
                    payload_b64 = ((ev.get("media") or {}).get("payload")) or ""
                    if not payload_b64:
                        continue
                    try:
                        audio_buffer.extend(base64.b64decode(payload_b64))
                    except Exception:
                        continue

                    if len(audio_buffer) >= MIN_UTTERANCE_BYTES:
                        chunk = bytes(audio_buffer)
                        audio_buffer.clear()
                        ctx = get_call_context(call_id)
                        if not ctx:
                            continue
                        transcript = await self.speech.transcribe_pcm(
                            chunk, language=ctx["language"], sample_rate=sample_rate
                        )
                        if not transcript:
                            continue

                        await on_call_event(call_id, CallStatus.THINKING.value, transcript, "RECIPIENT")
                        reply = await self.conversation.generate_reply(
                            character_key=ctx["character_id"],
                            recipient_name=ctx["recipient_name"],
                            language=ctx["language"],
                            scenario=ctx["scenario"],
                            history=ctx.get("history", []),
                            user_message=transcript,
                        )
                        await on_call_event(call_id, CallStatus.SPEAKING.value, reply.text, "AI")
                        pcm = await self.speech.synthesize_to_pcm8k(reply.text, ctx["language"])
                        if pcm:
                            await self.adapter.stream_audio(stream_sid, pcm)

                        if reply.should_end_call:
                            await on_call_event(
                                call_id,
                                CallStatus.COMPLETED.value,
                                "OPT_OUT" if reply.opt_out_requested else "AI ended conversation politely.",
                                "SYSTEM",
                            )
                            await websocket.close(code=1000, reason="Conversation complete")
                            break
                        await on_call_event(call_id, CallStatus.LISTENING.value, "Listening for recipient…", None)

                elif event_name == "dtmf" and call_id:
                    digit = (ev.get("dtmf") or {}).get("digit")
                    if digit == "9":
                        # Instant keypad opt-out: pressing 9 ends the call immediately.
                        await on_call_event(call_id, CallStatus.COMPLETED.value, "OPT_OUT", "SYSTEM")
                        await websocket.close(code=1000, reason="Recipient opted out via DTMF 9")
                        break

                elif event_name == "stop":
                    if call_id:
                        reason = (ev.get("stop") or {}).get("reason", "callended")
                        await on_call_event(call_id, CallStatus.COMPLETED.value, f"Stream stopped ({reason})", None)
                    break
        except Exception:
            if call_id:
                await on_call_event(call_id, CallStatus.COMPLETED.value, "WebSocket disconnected", None)
        finally:
            if stream_sid:
                self.adapter.unregister_stream(stream_sid)
