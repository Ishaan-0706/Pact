# ADR-003: Android Monitoring and Enforcement

**Status:** Proposed  
**Date:** 2026-12-04

## Context

The app must detect Instagram usage (`com.instagram.android`) and restrict access when the group pool reaches zero, while complying with Android platform constraints and Google Play policies.

## Decision

- Use **`UsageStatsManager`** for foreground app detection and session duration tracking.
- Use a **transparent restriction overlay/screen** (`SYSTEM_ALERT_WINDOW` or full-screen redirect activity) when the shared pool is exhausted.
- **Do not use `AccessibilityService`** for MVP enforcement to avoid Google Play policy rejection risks.
- Obtain **explicit user consent** during onboarding, clearly explain required permissions, and display **explicit tracking health states** (`ACTIVE`, `DELAYED`, `PERMISSION_REVOKED`, `UNAVAILABLE`, `EXHAUSTED`).
- Show per-member minutes consumed on the group dashboard only with explicit consent at onboarding/join.

## Consequences

- Lower Play Store policy risk and simpler user trust story.
- Enforcement is not tamper-proof (users can revoke permissions or force-stop the app); this is treated as an explicit `PERMISSION_REVOKED` / `UNAVAILABLE` state visible to the group, never hidden.
- Must be validated on physical devices across OEMs in Phase 1 before full build-out.
