# AGENTS.md — Social Screentime Engineering Constitution

## 1. Core Principles

- Think before coding.
- Understand existing architecture before changing it.
- Prefer the simplest complete solution.
- No speculative features, abstractions or unnecessary dependencies.
- Never silently assume missing requirements.
- Preserve existing functionality.
- Security, privacy and reliability are non-negotiable.

## 2. Mandatory Skills

These skills are compulsory, not optional.

| Activity | Required Skill |
|---|---|
| Brainstorming and planning | Superpowers |
| Implementation planning | Superpowers Writing Plans |
| Coding and refactoring | Ponytail |
| UI/UX design and implementation | Impeccable |
| Security audits | Cloudflare Security Audit |
| Test-first development | Superpowers TDD |
| Debugging | Superpowers Systematic Debugging |
| Final verification | Superpowers Verification Before Completion |

### Enforcement

- No implementation before Superpowers planning and approval.
- No code-writing without Ponytail.
- No UI implementation without Impeccable.
- No security-sensitive release without a security audit.
- No task is complete without independent verification.
- If a required skill is unavailable, stop and report it. Never pretend it was used.

## 3. Lead Agent Responsibilities

The lead agent is the system architect and engineering coordinator.

The lead must:

1. Understand the complete task.
2. Inspect the existing codebase.
3. Identify affected modules and dependencies.
4. Use Superpowers brainstorming and planning.
5. Break work into independent tasks.
6. Assign tasks to appropriate specialist agents.
7. Define file ownership and shared interfaces.
8. Review implementation and test evidence.
9. Resolve integration conflicts.
10. Approve completion only after verification.

The lead should coordinate, not implement every task itself.

## 4. Specialist Agent Roles

### Architect
- Owns system architecture and technical decisions.
- Defines interfaces and module boundaries.
- Identifies dependencies and architectural risks.
- Does not make unrelated implementation changes.

### Backend Engineer
- Owns backend APIs, business logic and data models.
- Implements server-authoritative shared allowance calculations.
- Handles concurrency, idempotency and synchronization.

### Android Engineer
- Owns native Android functionality.
- Implements usage tracking and blocking mechanisms.
- Handles permissions, background execution and lifecycle.
- Tests actual device behaviour.

### Frontend Engineer
- Owns application UI integration.
- Follows Impeccable.
- Maintains reusable components and design consistency.

### QA Engineer
- Writes and executes independent tests.
- Tests edge cases, regressions and failure scenarios.
- Does not blindly trust implementation reports.

### Security Engineer
- Performs threat modelling and security audits.
- Reviews authentication, authorization, API boundaries and data exposure.
- Checks tampering, permission revocation and abuse scenarios.


### Reviewer
- Reviews implementation against requirements.
- Identifies correctness, maintainability and security issues.
- Checks whether the implementation is unnecessarily complex.
- Must not approve code merely because tests pass.

## 5. Coding Rules

- Ponytail is mandatory for every coding task.
- Read the existing implementation before editing.
- Reuse existing utilities and dependencies.
- Avoid unnecessary abstractions.
- Follow existing naming and architectural conventions.
- Keep changes focused and small.
- No unrelated refactoring.
- No hardcoded secrets or credentials.
- Validate all external inputs.
- Handle errors explicitly.
- Add tests for non-trivial logic.
- Never disable tests to make a build pass.

## 6. UI/UX Rules

- Impeccable is mandatory for UI work.
- Establish design tokens before building screens.
- Prioritize usability, clarity and consistency.
- Design for loading, empty, error and offline states.
- Support accessibility and responsive layouts.
- Avoid generic AI-generated UI patterns.
- Do not invent unnecessary visual elements.
- Test real interactions, not just screenshots.

## 7. Security and Privacy

- Collect only necessary data.
- Never expose private member usage details without group consent.
- Never trust client-reported group allowance balances.
- Backend is authoritative for shared budget calculations.
- Enforce group membership and resource ownership on the server.
- Protect sensitive data in transit and at rest.
- Treat revoked permissions and stopped tracking as explicit states.
- Never claim that app blocking is impossible to bypass.
- Do not use hidden monitoring or deceptive permission flows.
- Audit sensitive changes before release.

## 8. Testing Requirements

Every feature must have appropriate tests:

- Unit tests.
- Integration tests.
- API contract tests.
- UI tests.
- Android device tests.
- Regression tests.
- Security tests.

Important scenarios:

- Multiple friends consuming the budget simultaneously.
- Duplicate usage events.
- Network disconnection.
- Delayed synchronization.
- App restart.
- Device restart.
- Permission revocation.
- Timezone changes and daily resets.
- Member joining or leaving a group.
- Unauthorized API requests.

## 9. Git and Collaboration

- Every task must have a defined owner.
- Prefer isolated Git worktrees and branches.
- Never allow two agents to edit the same files simultaneously.
- Commit focused changes.
- Never overwrite another agent's work.
- No direct pushes to the main branch without approval.
- Resolve conflicts deliberately.
- Review the final diff before merging.

## 10. Definition of Done

A task is complete only when:

- Requirements are satisfied.
- Implementation follows the architecture.
- Tests pass.
- Relevant edge cases are tested.
- Security implications are reviewed.
- No unintended files are modified.
- Documentation is updated where necessary.
- Independent verification is complete.

**A successful build is not proof of a correct feature.**