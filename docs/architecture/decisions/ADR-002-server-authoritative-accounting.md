# ADR-002: Server-Authoritative Shared-Budget Accounting

**Status:** Proposed  
**Date:** 2026-12-04

## Context

Multiple group members can use Instagram simultaneously. Naive client-side balance updates or non-idempotent reporting will cause double-counting, race conditions, or bypassed limits.

## Decision

1. **Pure Shared Pool:** One daily group allowance in seconds; any active member can consume from the pool with no individual caps in MVP.
2. **Server-Authoritative Ledger:** The Node.js/TS backend owns `daily_periods` and `usage_events` in PostgreSQL. Clients never mutate balances directly.
3. **Reporting Cadence:** Android clients send 30-second heartbeats while Instagram is foregrounded, plus a final flush on background/exit.
4. **Idempotency & Concurrency:** Each event includes a client-generated UUID `event_id`. Ingestion runs inside a PostgreSQL transaction using `ON CONFLICT (event_id) DO NOTHING` and row-level locking on `daily_periods`.
5. **Daily Reset & Timezone:** Each group has a fixed IANA timezone set at creation. Admins may change it, taking effect at the next daily reset boundary. Historical periods are never rewritten.
6. **Membership Boundaries:** Effective `joined_at` and `left_at` timestamps govern event acceptance; historical usage stays with the group.

## Consequences

- Prevents double-counting on network retries and concurrent usage race conditions.
- Requires server-side timestamp validation/clamping to mitigate manipulated device clocks.
