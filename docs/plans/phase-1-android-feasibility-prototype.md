# Phase 1 Plan — Android Feasibility Prototype

**Owner:** Android Engineer  
**Files Owned:** `android/`  
**Status:** Ready for Approval  
**Goal:** Prove that native Kotlin Android can reliably detect Instagram (`com.instagram.android`) usage, emit 30s heartbeat/flush events, and present a transparent restriction overlay without `AccessibilityService`.

## 1. Scope & Contracts

### Input Contract
- Local mock or configurable remaining pool (in seconds), e.g., `120s` for prototype testing.

### Output Contract
- Emits structured usage events matching the draft schema:
  `{ event_id, app_id: "com.instagram.android", started_at, duration_seconds }`
- Exposes explicit tracking health state:
  `ACTIVE | DELAYED | PERMISSION_REVOKED | UNAVAILABLE | EXHAUSTED`

## 2. Deliverables

1. **Permission Onboarding Flow:**
   - Plain-language explanation of `PACKAGE_USAGE_STATS` and `SYSTEM_ALERT_WINDOW` before requesting.
   - Explicit consent confirmation.
2. **Usage Detection Service (`UsageStatsManager`):**
   - Foreground service detecting `com.instagram.android` foreground/background transitions.
   - 30-second heartbeat timer while foregrounded + final flush on background/exit.
3. **Local Offline Ledger (Room/SQLite):**
   - Persist generated events with UUID `event_id` and sync status.
   - Optimistic local cap against last-known remaining seconds.
4. **Transparent Restriction Overlay:**
   - Display restriction screen/overlay when remaining seconds reach `0`.
   - Never disguise as a system error or block permission revocation.
5. **Lifecycle & Health Recovery:**
   - `BOOT_COMPLETED` receiver / WorkManager to recover after device restart.
   - Periodic permission check to transition immediately to `PERMISSION_REVOKED` if revoked.

## 3. Exit Criteria (Physical Device Verification)

All 10 scenarios from the Architecture Review (P0.2) must be demonstrated and documented on at least 2 physical Android devices (different Android versions/OEMs):

1. Detecting Instagram foreground launch.
2. Handling foreground/background transitions accurately.
3. Tracking cumulative usage across multiple sessions.
4. Responding to budget exhaustion (`<= 0` seconds).
5. Displaying the restriction overlay/screen.
6. Detecting and surfacing permission revocation (`PERMISSION_REVOKED`).
7. Recovering after app restart / swipe-away.
8. Recovering after device restart.
9. Verifying behaviour across supported Android versions (e.g., Android 12–15).
10. Documenting OEM-specific quirks (battery optimization, overlay delays, `UsageStatsManager` latency).
