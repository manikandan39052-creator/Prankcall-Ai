"""Provider-independent telephony adapter interface."""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional


@dataclass
class ProviderStatus:
    provider: str
    configured: bool
    streaming_supported: bool
    streaming_ready: bool
    authorized_caller_ids: List[str] = field(default_factory=list)
    region: str = ""
    estimated_cost_per_min_inr: Optional[float] = None
    notes: List[str] = field(default_factory=list)
    missing_env_vars: List[str] = field(default_factory=list)


@dataclass
class CallInitiationResult:
    success: bool
    provider_call_sid: Optional[str] = None
    raw_status: Optional[str] = None
    error_message: Optional[str] = None
    metadata: Dict[str, Any] = field(default_factory=dict)


@dataclass
class CallStatusResult:
    success: bool
    provider_call_sid: str
    normalized_status: str
    raw_status: Optional[str] = None
    duration_sec: int = 0
    price: Optional[float] = None
    answered_by: Optional[str] = None
    error_message: Optional[str] = None


@dataclass
class WebhookEvent:
    provider_call_sid: str
    internal_call_id: Optional[str]
    event_type: str
    raw_status: str
    normalized_status: str
    duration_sec: int = 0
    answered_by: Optional[str] = None
    idempotency_key: str = ""
    payload: Dict[str, Any] = field(default_factory=dict)


class TelephonyProviderAdapter(ABC):
    """Abstract contract isolating telecom-provider API specifics."""

    @abstractmethod
    def get_provider_status(self) -> ProviderStatus:
        """Return honest configuration, caller-ID, and audio-streaming readiness."""

    @abstractmethod
    async def initiate_call(
        self,
        internal_call_id: str,
        recipient_number: str,
        caller_id: str,
        max_duration_sec: int,
        status_callback_url: Optional[str] = None,
    ) -> CallInitiationResult:
        """Initiate a real outbound telephone call via the authorized provider."""

    @abstractmethod
    async def terminate_call(self, provider_call_sid: str, internal_call_id: str) -> bool:
        """Terminate an active call (via live stream close or provider control API)."""

    @abstractmethod
    async def get_call_status(self, provider_call_sid: str) -> CallStatusResult:
        """Fetch real call status from the provider's documented Call Details API."""

    @abstractmethod
    def handle_call_webhook(
        self,
        payload: Dict[str, Any],
        headers: Dict[str, str],
        raw_body: bytes,
        client_ip: str = "",
        query_token: str = "",
    ) -> WebhookEvent:
        """Verify authenticity and normalize a provider status callback webhook."""

    @abstractmethod
    async def stream_audio(self, stream_sid: str, pcm_audio_bytes: bytes) -> bool:
        """Send 16-bit mono PCM audio frames to an active bidirectional WebSocket stream."""
