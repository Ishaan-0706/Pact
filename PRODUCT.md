# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Close friend groups and roommates (2–10 people) who want to cut down on mindless Instagram scrolling together by sharing mutual accountability.

## Product Purpose

**Pact** (formerly working title *Social Screentime*) gives friend groups a single shared daily Instagram time allowance. One member's Instagram usage reduces the remaining pool for everyone in the group, turning screen-time limits into a lightweight social pact rather than a solo willpower battle.

Success means:
- Groups can create a shared daily pool, invite friends, and complete transparent permission onboarding.
- Usage is tracked accurately and fairly across simultaneous sessions, offline periods, and daily timezone resets.
- When the shared pool hits zero, a transparent, non-deceptive restriction screen reminds members when the pool resets.

## Positioning

Unlike solo screen-time blockers that are easy to ignore or override alone, Pact ties your Instagram minutes to a **shared group pool** with **explicit tracking health** (`ACTIVE`, `DELAYED`, `PERMISSION_REVOKED`, `UNAVAILABLE`, `EXHAUSTED`), so accountability is collective and honest.

## Operating Context

- **MVP Platform:** Native Android (Kotlin + Jetpack Compose); iOS is planned post-MVP.
- **Backend:** Node.js/TypeScript + PostgreSQL server-authoritative ledger (`backend/`).
- **Daily Rituals:** Checking the shared pool balance (`GroupPoolDashboardScreen`), viewing per-member minutes (`FriendsUsageScreen`), and respecting the pool-exhausted intervention (`PoolExhaustedScreen`).

## Capabilities and Constraints

- **Pure Shared Pool (MVP):** One daily group allowance in seconds; no individual caps, voting, or extensions in MVP.
- **Monitoring & Enforcement:** `UsageStatsManager` for `com.instagram.android` + `SYSTEM_ALERT_WINDOW` / transparent restriction overlay. **`AccessibilityService` is explicitly prohibited** due to Google Play policy and user-trust constraints.
- **Never Claim Tamper-Proof Blocking:** Revoked permissions or stopped monitoring are surfaced explicitly as `PERMISSION_REVOKED` / `UNAVAILABLE` states, never hidden.
- **Offline Policy:** Local offline ledger with optimistic cap at last-known remaining balance; reconciled on reconnect (allowing negative/debt balance if others exhausted the pool concurrently).
- **Privacy & Consent:** Explicit consent required during onboarding/join to share daily Instagram minutes with the group. Credentials, messages, and unrelated app activity are never collected.
- **Timezone & Resets:** Fixed group IANA timezone set at creation; admin changes take effect at the next reset boundary without rewriting historical periods.

## Brand Commitments

- **Official Name:** Pact
- **Reference Visual Inspiration:** `assets/ui-inspiration.jpg` (Playful Neo-Brutalist / Memphis-editorial aesthetic with warm cream surfaces, ink-black borders, sunshine yellow CTAs, and transparent, friendly copy).

## Evidence on Hand

- `docs/architecture/system-overview.md`, `docs/architecture/data-flow.md`, `docs/architecture/api-contract.md`
- `docs/architecture/decisions/ADR-001` through `ADR-004`
- `docs/security/threat-model.md` and `docs/security/audit-reports/phase-1-2-review.md`
- `assets/ui-inspiration.jpg`
- Working backend test suite (`18` backend tests + `7` QA/security tests passing); Android Phase 1 prototype scaffolded in `android/` (awaiting JDK/Gradle/device verification).

## Product Principles

1. **Collective, honest accountability** — Surface tracking health and shared pool impact clearly; never fake enforcement.
2. **Server-authoritative fairness** — The backend owns the balance, idempotency, and daily resets; clients only report events.
3. **Minimum necessary data** — Track only `com.instagram.android` duration with explicit group-sharing consent.
4. **Transparent permissions** — Explain Usage Access and Display Over Apps plainly before requesting system settings.

## Accessibility & Inclusion

- Standard Android accessibility compliance: minimum `48dp` touch targets, `sp`-scaled typography, TalkBack labels/roles, and edge-to-edge `WindowInsets` support.
