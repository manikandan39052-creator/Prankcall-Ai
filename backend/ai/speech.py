"""Optional pluggable STT/TTS bridge converting audio for Exotel 8kHz 16-bit mono PCM.

Important limitation:
Exotel AgentStream (Voicebot Applet) strictly relays raw linear16 PCM audio.
It does not include built-in speech-to-text or text-to-speech. Configure
STT_ENDPOINT_URL / TTS_ENDPOINT_URL (or ENABLE_EDGE_TTS=true with ffmpeg) to
enable live phone audio synthesis and transcription.
"""

from __future__ import annotations

import io
import shutil
import subprocess
import wave
from typing import Optional

import httpx

from config import Settings


def pcm16_to_wav(pcm_bytes: bytes, sample_rate: int = 8000) -> bytes:
    """Wrap raw 16-bit LE mono PCM samples into a valid WAV container for STT APIs."""
    buf = io.BytesIO()
    with wave.open(buf, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        wf.writeframes(pcm_bytes)
    return buf.getvalue()


def convert_audio_bytes_to_pcm8k(audio_bytes: bytes) -> Optional[bytes]:
    """Convert MP3/WAV/OGG audio bytes to 8kHz 16-bit signed LE mono PCM via ffmpeg."""
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg or not audio_bytes:
        return None
    try:
        proc = subprocess.run(
            [
                ffmpeg,
                "-hide_banner",
                "-loglevel",
                "error",
                "-i",
                "pipe:0",
                "-f",
                "s16le",
                "-acodec",
                "pcm_s16le",
                "-ac",
                "1",
                "-ar",
                "8000",
                "pipe:1",
            ],
            input=audio_bytes,
            capture_output=True,
            timeout=15,
            check=True,
        )
        return proc.stdout
    except Exception:
        return None


class SpeechPipeline:
    """Handles STT (caller PCM -> text) and TTS (AI text -> 8kHz PCM) when configured."""

    def __init__(self, settings: Settings) -> None:
        self.settings = settings

    async def transcribe_pcm(self, pcm_bytes: bytes, language: str = "en", sample_rate: int = 8000) -> Optional[str]:
        if not self.settings.stt_endpoint_url or len(pcm_bytes) < 3200:
            return None
        wav_bytes = pcm16_to_wav(pcm_bytes, sample_rate=sample_rate)
        lang_code = "ta" if "tamil" in language.lower() and "thanglish" not in language.lower() else "en"
        headers = {}
        if self.settings.stt_api_key:
            headers["Authorization"] = f"Bearer {self.settings.stt_api_key}"
        try:
            async with httpx.AsyncClient(timeout=15.0) as client:
                resp = await client.post(
                    self.settings.stt_endpoint_url,
                    headers=headers,
                    files={"file": ("caller.wav", wav_bytes, "audio/wav")},
                    data={"model": self.settings.stt_model, "language": lang_code},
                )
            if resp.status_code == 200:
                return str(resp.json().get("text", "")).strip() or None
        except Exception:
            return None
        return None

    async def synthesize_to_pcm8k(self, text: str, language: str = "English") -> Optional[bytes]:
        if not text.strip():
            return None

        # Option 1: Configured HTTP TTS endpoint (e.g. OpenAI-compatible /v1/audio/speech)
        if self.settings.tts_endpoint_url:
            headers = {"Content-Type": "application/json"}
            if self.settings.tts_api_key:
                headers["Authorization"] = f"Bearer {self.settings.tts_api_key}"
            try:
                async with httpx.AsyncClient(timeout=15.0) as client:
                    resp = await client.post(
                        self.settings.tts_endpoint_url,
                        headers=headers,
                        json={
                            "model": self.settings.tts_model or "tts-1",
                            "input": text,
                            "voice": "alloy",
                            "response_format": "wav",
                        },
                    )
                if resp.status_code == 200 and resp.content:
                    return convert_audio_bytes_to_pcm8k(resp.content)
            except Exception:
                return None

        # Option 2: Optional edge-tts when explicitly enabled
        if self.settings.enable_edge_tts:
            try:
                import edge_tts  # type: ignore

                voice = "ta-IN-ValluvarNeural" if "tamil" in language.lower() and "thanglish" not in language.lower() else "en-IN-PrabhatNeural"
                communicate = edge_tts.Communicate(text, voice)
                chunks = bytearray()
                async for part in communicate.stream():
                    if part.get("type") == "audio":
                        chunks.extend(part.get("data", b""))
                return convert_audio_bytes_to_pcm8k(bytes(chunks))
            except Exception:
                return None

        return None
