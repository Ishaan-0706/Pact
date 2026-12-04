# Data Flow — Social Screentime

## 1. Active Usage & Heartbeat Flow

```
[Instagram Foregrounded on Android]
        │
        ▼ (every 30s + final flush on background/exit)
[Android Usage Tracker] ──► Assigns UUID event_id, records duration
        │
        ├──(Online)──► POST /v1/usage-events
        │                     │
        │                     ▼
        │              [Node.js/TS API]
        │               1. Verify JWT & active group membership
        │               2. Validate timestamps & clamp duration
        │               3. BEGIN TRANSACTION (PostgreSQL)
        │               4. Insert event (ON CONFLICT event_id DO NOTHING)
        │               5. Deduct from active daily_period remaining_seconds
        │               6. COMMIT
        │                     │
        │                     ▼
        │              [Realtime Sync]
        │               ├── WebSocket push to connected group members
        │               └── FCM push if pool exhausted or app backgrounded
        │
        └──(Offline)─► Store in Local SQLite/Room Ledger
                        │
                        ▼ (cap local usage at last-known remaining_seconds)
                       [On Reconnect] ──► Batch flush queued events to POST /v1/usage-events
```

## 2. Usage Event Contract (Draft)

```json
{
  "event_id": "uuid-v4",
  "group_id": "uuid-v4",
  "member_id": "uuid-v4",
  "app_id": "com.instagram.android",
  "started_at": "2026-12-04T10:30:00Z",
  "duration_seconds": 30,
  "is_offline_reconciliation": false
}
```

### Validation Rules

- `app_id` must be `com.instagram.android`.
- `duration_seconds` must be positive and bounded (e.g., `<= 300` per heartbeat/flush; longer offline sessions split or clamped).
- `member_id` must be an active member of `group_id` at `started_at` (checked against `joined_at` and `left_at`).
- Server timestamps govern accounting period assignment; skewed client clocks beyond tolerance are clamped or flagged.

## 3. Daily Reset & Timezone Flow

1. Each group stores `iana_timezone` (e.g., `Asia/Kolkata`, `America/New_York`) and an optional `pending_timezone`.
2. Daily accounting periods (`daily_periods`) are keyed by `(group_id, period_date)` where `period_date` is computed in the group's active `iana_timezone`.
3. When the current UTC time crosses midnight in `iana_timezone`:
   - A new `daily_period` row is initialized lazily (or via scheduled job) with `allowance_seconds`.
   - If `pending_timezone` is set, it promotes to `iana_timezone` at the reset boundary.
   - Historical `daily_periods` remain immutable.

## 4. State Recovery on App Open / Reconnect

Push notifications (FCM) and WebSockets are not the source of truth. Whenever the Android app opens, resumes, or regains connectivity:

1. Flush any pending events from the local offline ledger.
2. Fetch `GET /v1/groups/{groupId}/state` to obtain authoritative `remaining_seconds`, `member_usage`, and `tracking_health`.
3. Update local restriction state immediately if `remaining_seconds <= 0`.
