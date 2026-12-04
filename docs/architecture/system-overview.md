# System Overview — Social Screentime

**Status:** Phase 0 Draft (Pending Final Approval)  
**Scope:** MVP (Android-only client + Node.js/TypeScript backend)

## 1. Product Concept

Friends form a group with a shared daily Instagram usage allowance (a pure shared pool, with no individual caps in MVP). One member's Instagram usage reduces the remaining pool for everyone in the group.

## 2. High-Level Architecture

| Component | Technology | Responsibility |
|---|---|---|
| **Android Client** (`android/`) | Native Kotlin | Permission onboarding, `UsageStatsManager` monitoring, 30s heartbeat + session-end event generation, local offline ledger, transparent restriction overlay, WebSocket + FCM state sync. |
| **Backend API & Budget Engine** (`backend/`) | Node.js / TypeScript | OAuth (Google Sign-In) + JWT auth, group & membership management, idempotent usage event ingestion, transactional shared-budget accounting, daily period resets, WebSocket + FCM dispatch. |
| **Database** | PostgreSQL | Authoritative storage for users, groups, memberships, daily accounting periods, and immutable usage ledger events. |
| **Web Frontend** (`frontend/`) | Deferred | Reserved for post-MVP web dashboard/landing page. |

## 3. Core Architectural Principles

1. **Server-Authoritative Balance:** Clients never compute or mutate the authoritative group balance. They submit usage events; the backend validates, deduplicates, and updates the transactional ledger.
2. **Idempotent Event Ingestion:** Every usage event carries a client-generated UUID `event_id`. Duplicate submissions are safely ignored without double-counting.
3. **Optimistic Offline Cap + Reconciliation:** When offline, the Android client caps local Instagram usage at its last-known remaining balance and queues events in a local ledger. Upon reconnection, queued events are reconciled on the server (which may result in a negative/debt balance if other members exhausted the pool concurrently).
4. **Transparent, Policy-Compliant Enforcement:** Monitoring uses `UsageStatsManager` with explicit user consent and visible tracking health states. Enforcement uses a transparent restriction overlay/screen rather than `AccessibilityService`.
5. **Fixed Group Timezone:** Each group has an explicit timezone set at creation. An admin may change it, taking effect at the next daily reset boundary so historical periods are never rewritten.
6. **Minimum Data Collection:** Only Instagram usage duration (`com.instagram.android`) is tracked. Per-member minutes are visible to the group with explicit onboarding consent. Credentials, messages, and unrelated app activity are never collected.

## 4. Tracking Health States

The client and backend explicitly distinguish:

- `ACTIVE` — Permission granted, monitoring active, connected.
- `DELAYED` — Offline or sync delayed; local ledger has pending events.
- `PERMISSION_REVOKED` — Usage access or overlay permission revoked by user.
- `UNAVAILABLE` — Monitoring service stopped or OS-restricted.
- `EXHAUSTED` — Group pool is at or below zero; restriction active.
