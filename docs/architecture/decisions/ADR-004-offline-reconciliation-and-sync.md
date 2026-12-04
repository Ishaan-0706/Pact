# ADR-004: Offline Reconciliation and Realtime Sync

**Status:** Proposed  
**Date:** 2026-12-04

## Context

A member may lose internet connectivity while using Instagram, or while other group members exhaust the remaining shared allowance.

## Decision

1. **Local Offline Ledger & Optimistic Cap:** While offline, the Android client queues usage events in a local ledger and caps local Instagram usage at its last-known `remaining_seconds`.
2. **Reconciliation on Reconnect:** Queued events are flushed to `POST /v1/usage-events` on reconnection. If other members already exhausted the pool, the server still records the reconciled usage, allowing the daily balance to go negative (debt) for transparency.
3. **Realtime Transport:** Use **WebSockets** when the app is open and **FCM push notifications** for background/exhaustion alerts.
4. **Pull as Source of Truth:** Notifications are never authoritative; on app open or reconnect, the client fetches `GET /v1/groups/{groupId}/state`.

## Consequences

- Offline users cannot consume unbounded time, and offline usage is never silently lost.
- Groups may occasionally see a negative remaining balance after offline reconciliation, which is an intentional, transparent reflection of concurrent offline usage.
