# Database Schema — PrankCall AI 2.0

## Backend Database (SQLAlchemy — SQLite dev / PostgreSQL prod)

Configured via `DATABASE_URL` in `backend/.env`.

### `calls`
| Column | Type | Notes |
| --- | --- | --- |
| `id` | `VARCHAR(64)` PK | Internal UUID |
| `provider` | `VARCHAR(32)` | `exotel` or `local-dev` |
| `provider_call_sid` | `VARCHAR(128)` IDX | Exotel `CallSid` |
| `mode` | `VARCHAR(24)` | `REAL_CALL` or `DEV_MODE` |
| `recipient_number` | `VARCHAR(32)` IDX | E.164 destination |
| `recipient_name` | `VARCHAR(64)` | Friendly name |
| `caller_id` | `VARCHAR(32)` | Authorized ExoPhone or `DEV-LOCAL-AI` |
| `character_id`, `character_name` | `VARCHAR` | Selected AI persona |
| `language`, `scenario` | `VARCHAR` | Language & comedy scenario |
| `duration_limit_sec` | `INTEGER` | Capped max call duration |
| `status` | `VARCHAR(24)` IDX | `IDLE`, `VALIDATING`, `INITIATING`, `RINGING`, `ANSWERED`, `AI_GREETING`, `LISTENING`, `THINKING`, `SPEAKING`, `COMPLETED`, `FAILED` |
| `provider_raw_status` | `VARCHAR(64)` | Raw Exotel status string |
| `failure_reason` | `TEXT` | Exact error if failed |
| `ai_disclosure_confirmed` | `BOOLEAN` | Mandatory consent flag |
| `recipient_consent_confirmed` | `BOOLEAN` | Mandatory consent flag |
| `consent_to_transcribe` | `BOOLEAN` | Controls transcript storage |
| `duration_sec` | `INTEGER` | Duration in seconds |
| `estimated_cost_inr`, `actual_cost_inr` | `FLOAT` | Estimated / billed cost |
| `answered_by` | `VARCHAR(32)` | `Human`, `Machine`, `NotSure`, `NA` |
| `created_at`, `updated_at`, `ended_at` | `TIMESTAMP` | UTC timestamps |

### `call_events`
| Column | Type | Notes |
| --- | --- | --- |
| `id` | `INTEGER` PK | Auto-increment |
| `call_id` | `VARCHAR(64)` FK | Cascades on delete |
| `event_type` | `VARCHAR(64)` | e.g., `webhook:answered`, `provider_poll` |
| `status` | `VARCHAR(24)` | Normalized `CallStatus` |
| `detail` | `TEXT` | Event note |
| `idempotency_key` | `VARCHAR(128)` UQ | Prevents duplicate webhook processing |
| `created_at` | `TIMESTAMP` | UTC timestamp |

### `transcript_entries`
Stored **only** when `calls.consent_to_transcribe = true`.
| Column | Type | Notes |
| --- | --- | --- |
| `id` | `INTEGER` PK | Auto-increment |
| `call_id` | `VARCHAR(64)` FK | Cascades on delete |
| `speaker` | `VARCHAR(16)` | `AI`, `RECIPIENT`, or `SYSTEM` |
| `text` | `TEXT` | Utterance text |
| `provider` | `VARCHAR(64)` | LLM/source tag |
| `created_at` | `TIMESTAMP` | UTC timestamp |

### `opt_out_numbers`
| Column | Type | Notes |
| --- | --- | --- |
| `id` | `INTEGER` PK | Auto-increment |
| `phone_number` | `VARCHAR(32)` UQ IDX | E.164 blocked number |
| `reason` | `TEXT` | Reason recorded |
| `created_at` | `TIMESTAMP` | UTC timestamp |

### `authorized_caller_ids`
| Column | Type | Notes |
| --- | --- | --- |
| `id` | `INTEGER` PK | Auto-increment |
| `phone_number` | `VARCHAR(32)` UQ IDX | Provider-verified ExoPhone |
| `label` | `VARCHAR(64)` | Display name |
| `provider` | `VARCHAR(32)` | `exotel` |
| `is_active` | `BOOLEAN` | Whether selectable |
| `created_at` | `TIMESTAMP` | UTC timestamp |

---

## Android Local Database (Room v2 — `prankcall_ai.db`)

Schema exported to `android/app/schemas/com.prankcallai.app.data.local.AppDatabase/`.

- **`characters`** — `id` (PK), `name`, `personality`, `language`
- **`calls`** — `id` (PK), `remoteCallId`, `mode`, `characterName`, `friendNickname`, `recipientNumber`, `callerId`, `scenario`, `startTime`, `duration`, `language`, `status`, `consentToTranscribe`, `estimatedCostInr`
- **`messages`** — `id` (PK), `callId` (FK → `calls.id` `ON DELETE CASCADE`), `sender`, `message`, `timestamp`
- **Migration:** `DatabaseMigrations.MIGRATION_1_2` upgrades v1 installs non-destructively.
