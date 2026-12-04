# Phase 1–2 Independent QA & Security Audit Report

**Scope:** `backend/` and `android/` (read-only audit + independent test suite in `tests/backend-security.test.ts`)  
**References:** `AGENTS.md`, `SWARM.md`, `docs/architecture/api-contract.md`, `docs/security/threat-model.md`

---

## 1. Test Execution Evidence

### Existing Backend Suite (`cd backend && npm test`)
- **Result:** 18 passed, 0 failed (4 suites: `HTTP API integration`, `jwt`, `timezone`, `BudgetStore`).

### Independent Security & QA Suite (`node --test tests/backend-security.test.ts`)
- **Result:** 7 passed, 0 failed:
  - `prevents replay / duplicate event_id across concurrent batches` (8 concurrent requests across 2 members -> 1 accepted, 7 duplicates, `consumed_seconds === 45`)
  - `rejects tampered JWT, alg=none JWT, expired JWT, forged member_id, and cross-group access`
  - `enforces clock skew bounds (>60s future, >7d past) and duration bounds (0, 301, -5, 1, 300)`
  - `prevents malicious admin timezone flip from resetting current period early and blocks non-admin`
  - `rejects usage events from a member who left with 403 Forbidden`
  - `reconciles offline usage into negative remaining_seconds debt`
  - `rejects JWT without exp, rejects non-object JSON with 400, and throws if JWT_SECRET is missing`

---

## 2. Findings Ranked by Severity

### P0 — Critical / Release-Blocking

1. **[RESOLVED] Hardcoded Fallback JWT Secret (`backend/src/server.ts`)**
   - **Resolution:** `createAppServer()` now throws on startup if neither `options.jwtSecret` nor `process.env.JWT_SECRET` is provided (verified by `backend/test/` and `tests/backend-security.test.ts`).

2. **Android `ApiClient` Not Wired & Hardcoded Prototype Group ID (`android/app/src/main/java/com/socialscreentime/service/UsageMonitorService.kt:56,241`)**
   - **Evidence:** `UsageMonitorService` initializes `LocalUsageLedger` with `DEFAULT_GROUP_ID = "00000000-0000-4000-8000-000000000001"` and never calls `ApiClient.postUsageEvents`, `ApiClient.getGroupState`, or `ApiClient.postTrackingHealth`.
   - **Risk:** Shared pool deductions, remote exhaustion, and `DELAYED`/`EXHAUSTED` health states are local-only until network sync is wired.

### P1 — High Severity

3. **[RESOLVED] Left Member Can Call `POST /v1/usage-events` and Read `group_state` (`backend/src/store.ts`)**
   - **Resolution:** `ingestUsageEvents` now rejects members with `leftAt !== null` with HTTP `403` (verified in `tests/backend-security.test.ts`).

4. **[RESOLVED] JWTs Missing `exp` Claim Never Expire (`backend/src/jwt.ts`)**
   - **Resolution:** `verifyJwt` now requires a numeric `exp` claim and rejects tokens without `exp` with `401` (verified in `backend/test/` and `tests/backend-security.test.ts`).

5. **Android `ApiClient` Mis-parses `rejected_events` (`android/app/src/main/java/com/socialscreentime/data/ApiClient.kt:90,136-140`)**
   - **Evidence:** `rejectedEventIds = json.optJSONArray("rejected_events").toStringList()` calls `optString(i)` on JSON objects (`{"event_id": "...", "reason": "..."}`) instead of reading `getJSONObject(i).getString("event_id")`.

6. **Consent Toggle Not Persisted or Enforced (`android/app/src/main/java/com/socialscreentime/MainActivity.kt:60,67-68,113-118`)**
   - **Evidence:** `shareConsent` is stored in transient `remember { mutableStateOf(true) }` and is never persisted or checked before starting `UsageMonitorService`.

7. **Missing HTTP Routes for `POST /v1/auth/google` and `POST /v1/groups/:groupId/leave` (`backend/src/server.ts`)**
   - **Evidence:** `docs/architecture/api-contract.md` references `POST /v1/auth/google`, and `BudgetStore.leaveGroup` exists (`store.ts:281`), but neither route is registered in `server.ts`.

### P2 — Medium / Hardening

8. **[PARTIALLY RESOLVED] Missing Per-Member Rate Limiting & Event-Element Null Guards (`backend/src/server.ts`, `backend/src/store.ts:302`)**
   - Top-level malformed/non-object JSON (e.g., `null`) now returns `400` (verified in `tests/backend-security.test.ts`).
   - Remaining: `POST /v1/usage-events` with `{"events":[null]}` still throws `TypeError` (`500`) at `store.ts:302`, and per-member ingestion rate limiting (Threat Model #1) is not yet implemented.

9. **Offline Reconciliation Across Timezone Changes (`backend/src/store.ts:365-366`)**
   - Past-day events are bucketed using current `group.ianaTimezone` rather than the historical period's timezone, and mutate historical `daily_periods` rather than keeping historical periods immutable (Threat Model #9).

10. **PostgreSQL Schema Not Wired (`backend/db/schema.sql` vs `backend/src/store.ts`)**
    - `BudgetStore` is currently an in-memory `Map` implementation; `backend/db/schema.sql` is not yet connected via a DB driver with row-level locking.

11. **Android Overlay Permission Check & HTTPS Enforcement (`UsageMonitorService.kt:173-181`, `ApiClient.kt:61`)**
    - `maybeLaunchRestrictionOverlay` should verify `AndroidPermissionHelper.hasOverlayPermission(this)` before `startActivity`, and `ApiClient` should reject non-`https://` `baseUrl` values in release builds.

---

## 3. Verified Compliant Areas

- **No `AccessibilityService`:** `AndroidManifest.xml` and all Kotlin sources use `UsageStatsManager` (`PACKAGE_USAGE_STATS`) + `SYSTEM_ALERT_WINDOW` only.
- **Manifest Hardening:** `android:allowBackup="false"`, no `usesCleartextTraffic="true"`, `exported="false"` on `UsageMonitorService` and `RestrictionOverlayActivity`, and `BootReceiver` validates `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` + `hasUsageStatsPermission`.
- **Transparent Consent & Restriction UI:** `PermissionOnboardingScreen.kt` clearly explains both permissions and provides an explicit consent toggle; `RestrictionOverlayActivity.kt` never disguises itself as a system error.
- **Tracking Health State Machine:** `TrackingHealthMonitor.kt` implements all 5 contract states (`ACTIVE`, `DELAYED`, `PERMISSION_REVOKED`, `UNAVAILABLE`, `EXHAUSTED`).
- **Backend Core Protections:** Concurrent `withGroupLock`, `event_id` deduplication, clock skew clamping/rejection, duration bounds (`1..300`), `com.instagram.android` filtering, negative debt reconciliation, and deferred admin-only timezone changes all verified passing.
