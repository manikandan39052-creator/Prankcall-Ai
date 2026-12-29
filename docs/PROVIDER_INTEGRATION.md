# Telephony Provider Integration — Exotel (India)

PrankCall AI 2.0 isolates all telecom API details behind `backend/telephony/base.py` (`TelephonyProviderAdapter`) and provides a documented implementation for **Exotel** in `backend/telephony/provider_adapter.py`.

## Official Documented Endpoints Used

1. **Outbound Call to Flow**
   - `POST https://{subdomain}/v1/Accounts/{account_sid}/Calls/connect.json`
   - Regions: Mumbai `api.in.exotel.com`, Singapore `api.exotel.com`
   - Auth: HTTP Basic Auth (`EXOTEL_API_KEY` : `EXOTEL_API_TOKEN`)
   - Form fields (`application/x-www-form-urlencoded`):
     - `From`: recipient number in E.164 format (e.g., `+919876543210`)
     - `CallerId`: authorized Exotel virtual number (**ExoPhone**)
     - `Url`: `http://my.exotel.com/{account_sid}/exoml/start_voice/{app_id}`
     - `CallType`: `trans`
     - `TimeLimit`: max duration in seconds (max `14400`)
     - `TimeOut`: ring timeout in seconds
     - `StatusCallback`: `https://<your-public-host>/api/webhooks/exotel/status`
     - `StatusCallbackEvents[]`: `answered`, `terminal`
     - `StatusCallbackContentType`: `application/json`
     - `CustomField`: internal `call_id`
   - Docs: https://developer.exotel.com/docs/voice-v1/api-reference/connect-to-flow

2. **Single Call Details (Status Sync)**
   - `GET https://{subdomain}/v1/Accounts/{account_sid}/Calls/{call_sid}.json?details=true`
   - Docs: https://developer.exotel.com/docs/voice-v1/api-reference/call-details

3. **AgentStream Bidirectional Voicebot WebSocket**
   - Protocol: JSON messages carrying base64-encoded raw **16-bit signed LE mono PCM** (`audio/x-raw`, 8,000 Hz default; chunk size 3,200–100,000 bytes, multiple of 320).
   - Incoming events from Exotel: `connected`, `start`, `media`, `dtmf`, `mark`, `stop`
   - Outgoing events from backend: `media`, `mark`, `clear`
   - Docs: https://developer.exotel.com/docs/agentstream/websocket-protocol

## Step-by-Step Setup & Authorized Caller ID Configuration

1. Create an Exotel account, complete **KYC verification**, and add calling credits.
2. Acquire one or more virtual numbers (**ExoPhones**) in the Exotel Dashboard.
   - Only numbers owned by your account can be placed in `EXOTEL_CALLER_IDS`.
   - Arbitrary spoofing of third-party or random numbers is **not supported** and rejected by both Exotel and this backend (`HTTP 400`).
   - If you configure multiple authorized ExoPhones (comma-separated in `EXOTEL_CALLER_IDS`), the Android app lets you select which authorized number to display.
3. In **Exotel Dashboard → App Bazaar → My Apps**, create a new Call Flow:
   - Add a **Voicebot Applet** (bidirectional) configured with your public WSS URL:
     ```text
     wss://<your-public-domain>/ws/exotel/stream
     ```
   - Follow it with a **Hangup Applet** so closing the WebSocket ends the call cleanly.
   - Copy the Flow `app_id` into `EXOTEL_FLOW_APP_ID`.
4. Copy `backend/.env.example` to `backend/.env` and fill in:
   - `EXOTEL_ACCOUNT_SID`
   - `EXOTEL_API_KEY`
   - `EXOTEL_API_TOKEN`
   - `EXOTEL_SUBDOMAIN` (`api.in.exotel.com` for India/Mumbai)
   - `EXOTEL_FLOW_APP_ID`
   - `EXOTEL_CALLER_IDS` (e.g., `+918047491899`)
   - `PUBLIC_BASE_URL` and `PUBLIC_WS_URL`
   - Optional webhook hardening: `WEBHOOK_HMAC_SECRET`, `WEBHOOK_SHARED_TOKEN`, `EXOTEL_ALLOWED_IPS`
5. Configure the speech pipeline (required for live phone audio):
   - Exotel AgentStream relays raw PCM only — it does **not** include STT or TTS.
   - Set `STT_ENDPOINT_URL` (OpenAI-compatible `/v1/audio/transcriptions` or local Whisper server) and `TTS_ENDPOINT_URL` (or `ENABLE_EDGE_TTS=true` with `ffmpeg` installed).

## Important Limitations & Honest Behavior

- **Call Termination:** Exotel Voice v1 does not provide a Twilio-style HTTP hangup endpoint for active Voicebot calls. When you tap **End Call**, the backend closes the active Voicebot WebSocket so the call flow moves immediately to the **Hangup Applet**. If the call is still ringing and no WebSocket is attached yet, the backend returns `provider_stream_closed: false` rather than faking a hangup.
- **Webhook Signatures:** Exotel Voice v1 recommends HTTPS, source IP allowlisting, payload validation, and idempotency on `CallSid`. This backend supports all of those plus optional `WEBHOOK_SHARED_TOKEN` and `WEBHOOK_HMAC_SECRET` (`X-Exotel-Signature: sha256=...`).
- **Missing Credentials:** Without Exotel credentials, `POST /api/calls/initiate` with `mode=REAL_CALL` returns **`503 REAL_CALL_PROVIDER_NOT_CONFIGURED`** and never simulates a fake connected call. Use **`DEV_MODE`** to test AI conversations and Android TTS for free.
- **Alternative Providers:** To add Plivo or Twilio later, subclass `TelephonyProviderAdapter` in `backend/telephony/base.py` without changing Android UI or call validation logic.
