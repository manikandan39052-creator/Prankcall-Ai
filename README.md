# PRANKCALL AI 2.0 — Real Outgoing AI Calling App

An Android + Python FastAPI + Exotel-ready AI outgoing calling platform supporting **two strictly separated modes**:

1. **FREE DEVELOPMENT MODE (`DEV_MODE`)** — Local AI conversation testing, Android TextToSpeech, SpeechRecognizer, zero telecom charges, no telecom account required.
2. **REAL CALL MODE (`REAL_CALL`)** — Places real outbound telephone calls via an authorized **Exotel** virtual number (**ExoPhone**) using documented Exotel Voice v1 REST APIs and **AgentStream** bidirectional WebSockets. Requires an active Exotel account, KYC, authorized caller ID, credits, and configured STT/TTS services.

> **Compliance & Safety:** Every call discloses it is from **PrankCall AI** at the start. Arbitrary caller-ID spoofing, impersonating real people/banks/officials/emergency services, automatic redialing after refusal, and secret recording are strictly prohibited and blocked in code.

---

## Architecture

```text
Android App (Kotlin + Jetpack Compose + Retrofit + OkHttp WebSocket + Room v2 + DataStore)
   ↓
FastAPI Backend (SQLAlchemy + SQLite/PostgreSQL + Rate Limiter + Opt-Out Guard + Auth)
   ↓
TelephonyProviderAdapter (Exotel Voice v1 + AgentStream Voicebot WSS)
   ↓
Real Mobile Phone Call (Authorized ExoPhone Caller ID)
   ↓
AI Voice Agent (Ollama / Compatible LLM / Rule Fallback + STT/TTS Bridge)
```

---

## Screens (Android)

- **A. Dashboard** — Logo, live Exotel connection status, authorized calling number, mode badge, *Start New Call*, quick stats, characters strip, recent calls.
- **B. Enter Number** — Mode switcher, friend's name, country code selector (`+91` default), live E.164 validation, authorized caller ID confirmation preview.
- **C. Character Selection** — 6 original fictional personas (*Detective Kumar*, *Delivery Anna*, *Professor AI*, *Customer Care Bot*, *Alien Visitor*, *Random Character*) with voice previews.
- **D. Call Configuration** — Language (*Tamil*, *English*, *Thanglish*), scenario, caller ID picker, duration limit, mandatory AI disclosure & recipient consent checkboxes, transcript opt-in, estimated cost notice, `START REAL CALL` / `START FREE DEV TEST`.
- **E. Live Call Screen** — Real provider call state (`IDLE`, `VALIDATING`, `INITIATING`, `RINGING`, `ANSWERED`, `AI_GREETING`, `LISTENING`, `THINKING`, `SPEAKING`, `COMPLETED`, `FAILED`), caller ID, Exotel `CallSid`, timeline events, live duration, End Call button, and interactive Dev Mode controls.
- **F. Call History** — Mode badge, caller ID, duration, status, consented transcripts, single delete & clear all.
- **G. Settings** — FastAPI URL, API auth token (`X-API-Key`), live provider status refresh, TTS voice picker, speech speed, language, sound effects, dark/light theme, opt-out blocklist manager, delete all user data.

---

## Documentation

- [Provider Integration & Authorized Caller ID Guide](docs/PROVIDER_INTEGRATION.md)
- [REST & WebSocket API Reference](docs/API_DOCS.md)
- [Database Schema (SQLAlchemy + Room v2)](docs/DATABASE_SCHEMA.md)

---

## Quick Start

### 1. Python Backend
```bash
cd backend
cp .env.example .env
# Edit .env with your Exotel credentials to enable REAL_CALL mode
python3 -m pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

Run backend tests:
```bash
cd backend
python3 -m pytest -v
```

### 2. Android App & Debug APK
```bash
cd android
gradle testDebugUnitTest assembleDebug
```

Debug APK output:
```text
android/app/build/outputs/apk/debug/app-debug.apk
```

In Android **Settings**, point the backend URL to:
- Android Emulator: `http://10.0.2.2:8000`
- Physical phone on same Wi-Fi: `http://<YOUR_PC_LAN_IP>:8000`
- Production HTTPS: `https://your-domain.example.com`
