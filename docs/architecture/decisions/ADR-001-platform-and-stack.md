# ADR-001: Platform and Technology Stack

**Status:** Proposed  
**Date:** 2026-12-04

## Context

Social Screentime requires reliable background app usage monitoring (`UsageStatsManager`), transparent restriction overlays, and low-latency shared-budget accounting across group members.

## Decision

- **Mobile Client (`android/`):** Native Kotlin Android app (Android-first MVP).
- **Backend (`backend/`):** Node.js with TypeScript and PostgreSQL.
- **Web Frontend (`frontend/`):** Deferred post-MVP.

## Alternatives Considered

- **Cross-platform (React Native / Flutter):** Still requires native Kotlin bridges for `UsageStatsManager`, foreground services, and overlay permissions, adding complexity without saving effort for an Android-first MVP.
- **Cloudflare Workers + D1/Durable Objects:** Viable for edge state, but Node.js/TypeScript + PostgreSQL provides standard relational transactions (`SELECT ... FOR UPDATE`), mature WebSocket support, and straightforward local/CI testing.

## Consequences

- Full direct access to Android system APIs and lifecycle controls.
- Standard SQL transactions for concurrent shared-pool accounting.
- iOS is out of scope for MVP.

## Reconsideration Conditions

- If iOS support is prioritized before Android product-market fit, evaluate shared business logic in Kotlin Multiplatform or backend-driven UI.
