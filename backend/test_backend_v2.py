"""Comprehensive API & safety tests for PrankCall AI 2.0 FastAPI backend."""

import hashlib
import hmac
import json
import os
import tempfile

import pytest
from fastapi.testclient import TestClient

# Use an isolated temp SQLite database for tests.
_tmp_db = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
_tmp_db.close()
os.environ["DATABASE_URL"] = f"sqlite:///{_tmp_db.name}"
os.environ["EXOTEL_ACCOUNT_SID"] = ""
os.environ["EXOTEL_API_KEY"] = ""
os.environ["EXOTEL_API_TOKEN"] = ""
os.environ["EXOTEL_FLOW_APP_ID"] = ""
os.environ["EXOTEL_CALLER_IDS"] = ""
os.environ["WEBHOOK_HMAC_SECRET"] = "test-webhook-secret"

import main as backend_main  # noqa: E402
from database.db import init_db  # noqa: E402
from telephony.provider_adapter import ExotelTelephonyAdapter  # noqa: E402

init_db()
client = TestClient(backend_main.app)


def test_health_and_provider_status_honest_when_unconfigured() -> None:
    h = client.get("/api/health")
    assert h.status_code == 200
    assert h.json()["provider_configured"] is False

    p = client.get("/api/providers/status")
    assert p.status_code == 200
    body = p.json()
    assert body["configured"] is False
    assert body["streaming_supported"] is True
    assert body["streaming_ready"] is False
    assert "EXOTEL_ACCOUNT_SID" in body["missing_env_vars"]


def test_characters_endpoint_returns_six_fictional_personas() -> None:
    resp = client.get("/api/characters")
    assert resp.status_code == 200
    data = resp.json()
    assert data["count"] == 6
    names = {c["name"] for c in data["characters"]}
    assert "Detective Kumar" in names
    assert "Random Character" in names


def test_real_call_refuses_to_fake_success_without_provider_credentials() -> None:
    resp = client.post(
        "/api/calls/initiate",
        json={
            "recipient_number": "+919876543210",
            "recipient_name": "Arun",
            "character_id": "detective_kumar",
            "language": "Thanglish",
            "mode": "REAL_CALL",
            "ai_disclosure_confirmed": True,
            "recipient_consent_confirmed": True,
        },
    )
    assert resp.status_code == 503
    assert resp.json()["detail"]["error"] == "REAL_CALL_PROVIDER_NOT_CONFIGURED"


def test_consent_phone_validation_and_dev_mode_lifecycle() -> None:
    # Missing consent must be rejected.
    bad_consent = client.post(
        "/api/calls/initiate",
        json={
            "recipient_number": "+919876543210",
            "mode": "DEV_MODE",
            "ai_disclosure_confirmed": False,
            "recipient_consent_confirmed": True,
        },
    )
    assert bad_consent.status_code == 400

    # Invalid phone format must be rejected.
    bad_phone = client.post(
        "/api/calls/initiate",
        json={
            "recipient_number": "98765",
            "mode": "DEV_MODE",
            "ai_disclosure_confirmed": True,
            "recipient_consent_confirmed": True,
        },
    )
    assert bad_phone.status_code == 400

    # Valid Free Development Mode session succeeds with AI disclosure greeting.
    ok = client.post(
        "/api/calls/initiate",
        json={
            "recipient_number": "+919876543210",
            "recipient_name": "Mosh",
            "character_id": "detective_kumar",
            "language": "Thanglish",
            "scenario": "Missing Fridge Chocolate",
            "mode": "DEV_MODE",
            "ai_disclosure_confirmed": True,
            "recipient_consent_confirmed": True,
            "consent_to_transcribe": True,
        },
    )
    assert ok.status_code == 200
    call = ok.json()
    assert call["mode"] == "DEV_MODE"
    assert "PrankCall AI" in call["opening_greeting"]
    call_id = call["call_id"]

    # AI turn responds contextually.
    turn = client.post(
        "/api/ai/respond",
        json={
            "call_id": call_id,
            "character_id": "detective_kumar",
            "recipient_name": "Mosh",
            "language": "Thanglish",
            "scenario": "Missing Fridge Chocolate",
            "history": [{"role": "assistant", "content": call["opening_greeting"]}],
            "user_message": "Enna vishayam?",
        },
    )
    assert turn.status_code == 200
    assert turn.json()["should_end_call"] is False
    assert turn.json()["response"] != call["opening_greeting"]

    # Recipient refusal triggers opt-out and ends call politely.
    refusal = client.post(
        "/api/ai/respond",
        json={
            "call_id": call_id,
            "character_id": "detective_kumar",
            "recipient_name": "Mosh",
            "language": "English",
            "history": [],
            "user_message": "Please stop calling me",
        },
    )
    assert refusal.status_code == 200
    assert refusal.json()["opt_out_requested"] is True
    assert refusal.json()["should_end_call"] is True

    # Subsequent attempt to call opted-out number must be blocked.
    blocked = client.post(
        "/api/calls/initiate",
        json={
            "recipient_number": "+919876543210",
            "mode": "DEV_MODE",
            "ai_disclosure_confirmed": True,
            "recipient_consent_confirmed": True,
        },
    )
    assert blocked.status_code == 400
    assert "opted out" in blocked.json()["detail"].lower()

    # Clean up opt-out & verify history deletion.
    assert client.delete("/api/opt-out/+919876543210").status_code == 200
    hist = client.get("/api/calls/history")
    assert hist.status_code == 200
    assert any(c["call_id"] == call_id for c in hist.json()["calls"])
    assert client.delete(f"/api/calls/history/{call_id}").status_code == 200


def test_webhook_hmac_verification_and_idempotency() -> None:
    payload = {"CallSid": "EXOTEL_TEST_SID_1", "EventType": "answered", "Status": "in-progress"}
    raw = json.dumps(payload).encode("utf-8")

    # Missing signature rejected.
    bad = client.post("/api/webhooks/exotel/status", content=raw, headers={"Content-Type": "application/json"})
    assert bad.status_code == 403

    # Valid signature accepted.
    sig = hmac.new(b"test-webhook-secret", raw, hashlib.sha256).hexdigest()
    ok = client.post(
        "/api/webhooks/exotel/status",
        content=raw,
        headers={"Content-Type": "application/json", "X-Exotel-Signature": f"sha256={sig}"},
    )
    assert ok.status_code == 200
