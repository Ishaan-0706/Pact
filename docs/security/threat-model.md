# Security Threat Model — Social Screentime

**Status:** Phase 0 Draft  
**Standards:** OWASP MASVS / MASTG, OWASP API Security Top 10

## 1. Assets to Protect

- Shared group allowance integrity (`daily_periods.remaining_seconds`).
- Member authentication tokens (Google OAuth / JWT).
- Individual usage records (`usage_events`).
- Group membership & authorization boundaries.

## 2. Threat Matrix

| # | Threat | Impact | Mitigation |
|---|---|---|---|
| 1 | **Fake usage events** (forged/inflated events to drain a friend's pool) | Denial of service for group | Require authenticated JWT; validate `member_id` matches JWT subject; bound `duration_seconds` per event; rate-limit ingestion per member. |
| 2 | **Manipulated device clocks** (changing time to bypass daily reset or shift periods) | Budget bypass / accounting corruption | Server-received UTC timestamp governs `daily_period` assignment; reject or clamp client `started_at` outside acceptable drift window. |
| 3 | **Forged member identities** | Impersonation | Verify Google ID tokens server-side; issue short-lived signed JWTs; bind device/session metadata where appropriate. |
| 4 | **Unauthorized group membership** (accessing or submitting events for other groups) | Privacy leak & budget tampering | Enforce `group_members` check (`joined_at <= now`, `left_at IS NULL`) on every API and WebSocket endpoint. |
| 5 | **Monitoring permission revocation** | Silent bypass of shared accountability | Poll permission state (`AppOpsManager` / overlay permission); immediately transition tracking health to `PERMISSION_REVOKED` and surface to group. |
| 6 | **Background service termination** (OEM battery optimization or force-stop) | Unreported usage | Foreground service with persistent notification; WorkManager periodic health check; mark `UNAVAILABLE` if heartbeat/health check lapses. |
| 7 | **Offline usage manipulation** (staying offline to get unlimited Instagram) | Unbounded consumption | Optimistic local cap at last-known `remaining_seconds`; reconcile queued local ledger on reconnect (negative balance/debt). |
| 8 | **Backend synchronization attacks** (replay / race conditions) | Double-counting or lost deductions | Idempotent `event_id` (`ON CONFLICT DO NOTHING`) inside PostgreSQL transactions with row-level locking on `daily_periods`. |
| 9 | **Malicious administrators** (changing timezone repeatedly to reset pool early) | Repeated daily resets | Timezone changes take effect only at the *next* reset boundary; historical periods are immutable; audit-log admin actions. |
| 10 | **Unauthorized access to individual usage data** | Privacy violation | Explicit consent at onboarding/join; only expose `com.instagram.android` aggregate minutes to authorized group members; never collect content or credentials. |

## 3. Security Verification Gates

- Automated secret scanning (Gitleaks) and static analysis (CodeQL, Detekt) in CI.
- Dependency vulnerability scanning on `backend/` and `android/`.
- OWASP MASVS / MASTG review prior to MVP release.
