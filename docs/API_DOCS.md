# PrankCall AI 2.0 — API Documentation

When `REQUIRE_API_AUTH=true`, pass `X-API-Key: <API_AUTH_TOKEN>` on protected endpoints.

## REST Endpoints

### `GET /api/health`
Returns service health, provider configuration boolean, and Ollama availability.

### `GET /api/providers/status`
Returns Exotel configuration status, authorized caller IDs, streaming readiness (`STT` + `TTS` + Exotel credentials), missing env vars, estimated INR/min cost, and mode explanations.

### `GET /api/characters`
Returns all 6 original fictional AI characters (`detective_kumar`, `delivery_anna`, `professor_ai`, `customer_care_bot`, `alien_visitor`, `random_character`).

### `POST /api/calls/initiate`
Validates rate limit, E.164 phone format, opt-out list, daily recipient cap, AI disclosure confirmation, and recipient consent confirmation.

```json
{
  "recipient_number": "+919876543210",
  "recipient_name": "Arun",
  "character_id": "detective_kumar",
  "language": "Thanglish",
  "scenario": "Missing Fridge Chocolate",
  "caller_id": "+918047491899",
  "duration_limit_sec": 180,
  "mode": "REAL_CALL",
  "ai_disclosure_confirmed": true,
  "recipient_consent_confirmed": true,
  "consent_to_transcribe": true
}
```
- `mode=REAL_CALL`: returns `503` if Exotel env vars are missing; calls Exotel `POST /Calls/connect.json` when configured; transitions through `VALIDATING → INITIATING → RINGING`.
- `mode=DEV_MODE`: creates a local ₹0 test session returning `opening_greeting` with mandatory PrankCall AI disclosure.

### `POST /api/calls/end`
```json
{ "call_id": "<uuid>", "reason": "Ended by user" }
```
Closes the active Exotel Voicebot WebSocket if attached and transitions state to `COMPLETED`.

### `GET /api/calls/status/{call_id}?sync_provider=true`
Returns real call state, Exotel `provider_call_sid`, `provider_raw_status`, duration, cost, events, and consented transcript.

### `GET /api/calls/history?limit=50`
Returns stored call records ordered newest first.

### `DELETE /api/calls/history/{call_id}` / `DELETE /api/calls/history`
Deletes one call record (with cascaded events/transcripts) or clears all user call data.

### `POST /api/ai/respond`
Generates a contextual, disclosing, non-repetitive AI reply using Ollama, optional OpenAI-compatible LLM, or rule-based fallback. Detects refusal phrases and returns `opt_out_requested=true` + `should_end_call=true`.

### `POST /api/webhooks/exotel/status`
Receives verified, idempotent Exotel `StatusCallback` webhooks (JSON or form-encoded), updates call status, and broadcasts to WebSocket watchers.

### `GET /api/opt-out`, `POST /api/opt-out`, `DELETE /api/opt-out/{phone_number}`
Manages opted-out recipient numbers. Opted-out numbers are strictly blocked from receiving calls (`HTTP 400`).

---

## WebSocket Endpoints

### `WS /ws/calls/{call_id}`
Live event stream pushed to the Android Live Call Screen:
- `snapshot`: initial call record JSON
- `status_update`: real state transitions from webhooks, Exotel polling, or Voicebot audio turns
- `ai_response`: generated AI turn metadata

### `WS /ws/exotel/stream`
Bidirectional Exotel AgentStream Voicebot WebSocket receiving/sending base64 raw 8kHz 16-bit LE mono PCM audio (`connected`, `start`, `media`, `dtmf`, `mark`, `stop`). Pressing DTMF `9` immediately opts out the recipient and closes the stream.
