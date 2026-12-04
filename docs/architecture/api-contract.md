# Shared API Contract — Social Screentime (MVP v1)

**Owner:** Lead Agent  
**Consumers:** `backend/` (implements), `android/` (consumes), `tests/` (verifies)

## 1. Authentication & Headers

- `Authorization: Bearer <jwt>` (issued via `POST /v1/auth/google` from Google ID token; dev/test mode supports signed test JWT).
- All timestamps in ISO-8601 UTC (`YYYY-MM-DDTHH:mm:ssZ`).

## 2. Tracking Health Enum

```ts
type TrackingHealth =
  | "ACTIVE"
  | "DELAYED"
  | "PERMISSION_REVOKED"
  | "UNAVAILABLE"
  | "EXHAUSTED";
```

## 3. Endpoints

### `POST /v1/groups`
Create a group with a fixed IANA timezone and daily pool in seconds.
- **Request:** `{ "name": string, "iana_timezone": string, "daily_allowance_seconds": number, "share_usage_consent": boolean }`
- **Response `201`:** `{ "group_id": string, "invite_code": string, "period_date": string, "remaining_seconds": number }`

### `POST /v1/groups/join`
Join a group via invite code with explicit usage-sharing consent.
- **Request:** `{ "invite_code": string, "share_usage_consent": boolean }`
- **Response `200`:** `{ "group_id": string, "member_id": string, "joined_at": string }`

### `POST /v1/usage-events`
Idempotent ingestion of a single event or batch of events.
- **Request:**
```json
{
  "events": [
    {
      "event_id": "uuid-v4",
      "group_id": "uuid-v4",
      "app_id": "com.instagram.android",
      "started_at": "2026-12-04T10:30:00Z",
      "duration_seconds": 30,
      "is_offline_reconciliation": false
    }
  ]
}
```
- **Validation:** `app_id === "com.instagram.android"`, `1 <= duration_seconds <= 300`, active membership at `started_at`.
- **Response `200`:**
```json
{
  "accepted_event_ids": ["uuid-v4"],
  "duplicate_event_ids": [],
  "rejected_events": [],
  "group_state": {
    "group_id": "uuid-v4",
    "period_date": "2026-12-04",
    "daily_allowance_seconds": 10800,
    "consumed_seconds": 5700,
    "remaining_seconds": 5100,
    "is_exhausted": false
  }
}
```

### `GET /v1/groups/:groupId/state`
Authoritative group state pull (used on app open, resume, and reconnect).
- **Response `200`:**
```json
{
  "group_id": "uuid-v4",
  "name": "Weekend Crew",
  "iana_timezone": "Asia/Kolkata",
  "period_date": "2026-12-04",
  "resets_at_utc": "2026-12-04T18:30:00Z",
  "daily_allowance_seconds": 10800,
  "consumed_seconds": 5700,
  "remaining_seconds": 5100,
  "is_exhausted": false,
  "members": [
    {
      "member_id": "uuid-v4",
      "display_name": "Rohan Kapoor",
      "consumed_seconds": 1920,
      "tracking_health": "ACTIVE"
    }
  ]
}
```

### `POST /v1/groups/:groupId/health`
Report client tracking health transitions (`ACTIVE`, `DELAYED`, `PERMISSION_REVOKED`, `UNAVAILABLE`).
- **Request:** `{ "tracking_health": TrackingHealth }`
- **Response `204`**

### `PATCH /v1/groups/:groupId/timezone` (Admin only)
Schedule a timezone change for the next daily reset boundary.
- **Request:** `{ "iana_timezone": string }`
- **Response `200`:** `{ "active_timezone": string, "pending_timezone": string }`

## 4. WebSocket Events (`/v1/ws?group_id=...`)
- Server pushes `group_state_updated` with the same payload shape as `GET /v1/groups/:groupId/state` whenever `usage-events` or `health` updates state.
