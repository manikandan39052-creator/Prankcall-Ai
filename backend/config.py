"""Environment-driven configuration for PrankCall AI 2.0 backend."""

from __future__ import annotations

import os
from dataclasses import dataclass, field
from typing import List


def _csv_env(name: str) -> List[str]:
    raw = os.getenv(name, "").strip()
    if not raw:
        return []
    return [item.strip() for item in raw.split(",") if item.strip()]


@dataclass(frozen=True)
class Settings:
    app_name: str = "PrankCall AI 2.0"
    environment: str = os.getenv("ENVIRONMENT", "development")

    # Database: SQLite for development, PostgreSQL URL supported for production
    database_url: str = os.getenv("DATABASE_URL", "sqlite:///./prankcall_ai_v2.db")

    # Security / API auth (optional in local dev when empty, strongly required in production)
    api_auth_token: str = os.getenv("API_AUTH_TOKEN", "")
    require_api_auth: bool = os.getenv("REQUIRE_API_AUTH", "false").lower() == "true"
    cors_allowed_origins: List[str] = field(
        default_factory=lambda: _csv_env("CORS_ALLOWED_ORIGINS") or ["*"]
    )

    # Rate limits & abuse prevention
    rate_limit_per_minute: int = int(os.getenv("RATE_LIMIT_PER_MINUTE", "15"))
    max_calls_per_recipient_per_day: int = int(os.getenv("MAX_CALLS_PER_RECIPIENT_PER_DAY", "3"))
    default_max_call_duration_sec: int = int(os.getenv("DEFAULT_MAX_CALL_DURATION_SEC", "180"))
    hard_max_call_duration_sec: int = int(os.getenv("HARD_MAX_CALL_DURATION_SEC", "600"))

    # Public backend URLs for Exotel webhooks & AgentStream Voicebot WSS
    public_base_url: str = os.getenv("PUBLIC_BASE_URL", "").rstrip("/")
    public_ws_url: str = os.getenv("PUBLIC_WS_URL", "").rstrip("/")

    # Documented Indian telecom provider: Exotel (Voice v1 + AgentStream Voicebot)
    telephony_provider: str = os.getenv("TELEPHONY_PROVIDER", "exotel").lower()
    exotel_account_sid: str = os.getenv("EXOTEL_ACCOUNT_SID", "")
    exotel_api_key: str = os.getenv("EXOTEL_API_KEY", "")
    exotel_api_token: str = os.getenv("EXOTEL_API_TOKEN", "")
    # Official regions: Mumbai -> api.in.exotel.com, Singapore -> api.exotel.com
    exotel_subdomain: str = os.getenv("EXOTEL_SUBDOMAIN", "api.in.exotel.com")
    # App/Flow ID configured in Exotel App Bazaar with Voicebot Applet
    exotel_flow_app_id: str = os.getenv("EXOTEL_FLOW_APP_ID", "")
    # Authorized ExoPhone virtual numbers owned by your Exotel account (comma-separated)
    exotel_caller_ids: List[str] = field(default_factory=lambda: _csv_env("EXOTEL_CALLER_IDS"))
    exotel_call_type: str = os.getenv("EXOTEL_CALL_TYPE", "trans")
    exotel_ring_timeout_sec: int = int(os.getenv("EXOTEL_RING_TIMEOUT_SEC", "30"))
    exotel_estimated_cost_per_min_inr: float = float(
        os.getenv("EXOTEL_ESTIMATED_COST_PER_MIN_INR", "1.20")
    )

    # Webhook authenticity checks (Exotel recommends HTTPS + IP allowlist + idempotency;
    # optional shared secret HMAC-SHA256 / token header supported for reverse-proxy verification)
    webhook_hmac_secret: str = os.getenv("WEBHOOK_HMAC_SECRET", "")
    webhook_shared_token: str = os.getenv("WEBHOOK_SHARED_TOKEN", "")
    exotel_allowed_ips: List[str] = field(default_factory=lambda: _csv_env("EXOTEL_ALLOWED_IPS"))

    # AI LLM configuration (local Ollama default, optional OpenAI-compatible hosted endpoint)
    llm_provider: str = os.getenv("LLM_PROVIDER", "ollama").lower()
    ollama_base_url: str = os.getenv("OLLAMA_BASE_URL", "http://localhost:11434").rstrip("/")
    ollama_model: str = os.getenv("OLLAMA_MODEL", "llama3.2:3b")
    compatible_llm_base_url: str = os.getenv("COMPATIBLE_LLM_BASE_URL", "").rstrip("/")
    compatible_llm_api_key: str = os.getenv("COMPATIBLE_LLM_API_KEY", "")
    compatible_llm_model: str = os.getenv("COMPATIBLE_LLM_MODEL", "")

    # Speech pipeline configuration for Exotel AgentStream (8kHz mono 16-bit PCM)
    # Exotel relays raw PCM only; STT/TTS must be provided by your server.
    stt_endpoint_url: str = os.getenv("STT_ENDPOINT_URL", "").rstrip("/")
    stt_api_key: str = os.getenv("STT_API_KEY", "")
    stt_model: str = os.getenv("STT_MODEL", "whisper-1")

    tts_endpoint_url: str = os.getenv("TTS_ENDPOINT_URL", "").rstrip("/")
    tts_api_key: str = os.getenv("TTS_API_KEY", "")
    tts_model: str = os.getenv("TTS_MODEL", "")
    enable_edge_tts: bool = os.getenv("ENABLE_EDGE_TTS", "false").lower() == "true"

    @property
    def is_exotel_configured(self) -> bool:
        return bool(
            self.exotel_account_sid
            and self.exotel_api_key
            and self.exotel_api_token
            and self.exotel_flow_app_id
            and len(self.exotel_caller_ids) > 0
        )

    @property
    def is_stt_configured(self) -> bool:
        return bool(self.stt_endpoint_url)

    @property
    def is_tts_configured(self) -> bool:
        return bool(self.tts_endpoint_url or self.enable_edge_tts)


settings = Settings()
