# SWARM.md — Multi-Agent Engineering Workflow

## 1. Objective

Coordinate multiple specialist agents to deliver independently testable, secure and integrated features.

The Lead Agent owns orchestration and final approval.

## 2. Workflow

### Phase 1 — Understand

Lead Agent:

- Read AGENTS.md and SWARM.md.
- Inspect repository structure.
- Understand existing architecture.
- Identify constraints, dependencies and risks.
- Do not modify code.

### Phase 2 — Plan (Mandatory)

Use Superpowers.

1. Brainstorm the feature.
2. Clarify requirements and assumptions.
3. Identify edge cases.
4. Define architecture and interfaces.
5. Create an implementation plan.
6. Define acceptance criteria.
7. Identify parallelizable tasks.

Save plans in `docs/plans/`.

No coding before this phase is approved.

### Phase 3 — Delegate

Create independent tasks with:

- Task objective.
- Expected deliverables.
- File ownership.
- Dependencies.
- Interface contracts.
- Acceptance criteria.
- Required tests.

Assign one owner per file.

### Phase 4 — Parallel Implementation

Dispatch specialist agents.

Each agent must:

1. Read AGENTS.md.
2. Read its assigned plan.
3. Use the mandatory skill for its task.
4. Inspect existing code.
5. Implement only its assigned scope.
6. Write and run tests.
7. Report modified files.
8. Report verification evidence.
9. Report unresolved issues.

Agents must not modify files outside their ownership without lead approval.

### Phase 5 — Independent Review

QA and Reviewer agents independently inspect:

- Requirement compliance.
- Correctness.
- Edge cases.
- Regression risks.
- Code quality.
- Test coverage.

Security Agent audits security-sensitive changes.

Reviewers must return actionable findings, not generic approval.

### Phase 6 — Integration

Lead Agent:

- Integrates completed branches.
- Resolves interface mismatches.
- Runs the complete test suite.
- Checks migrations and API compatibility.
- Reviews the combined diff.
- Requests fixes from the owning agents.

Never merge unverified work.

### Phase 7 — Final Verification

Use Superpowers Verification Before Completion.

Run applicable:

- Build checks.
- Unit tests.
- Integration tests.
- UI tests.
- Android device tests.
- Security checks.
- Regression tests.

The lead must verify the actual results.

### Phase 8 — Completion Report

Provide:

- What was implemented.
- Architecture or interface changes.
- Files modified.
- Tests executed and their results.
- Security review status.
- Known limitations.
- Remaining work.

## 3. Parallelization Rules

Parallelize independent work, not dependent work.

Good parallel tasks:

- Backend implementation.
- Android implementation.
- UI implementation.
- Test preparation.
- Security threat modelling.

Do not parallelize:

- Shared database migrations without coordination.
- Changes to the same files.
- Interface-dependent implementations before contracts are agreed.
- Multiple agents independently redesigning architecture.

## 4. Communication Protocol

Every agent reports:

STATUS: NOT_STARTED | IN_PROGRESS | BLOCKED | REVIEW | DONE

TASK:
OWNER:
FILES_MODIFIED:
DEPENDENCIES:
IMPLEMENTATION:
TESTS:
TEST_RESULTS:
RISKS:
BLOCKERS:

A DONE status requires evidence.

## 5. Failure Handling

- Do not hide failed tests.
- Do not silently change requirements.
- Do not repeatedly retry the same failed approach.
- Investigate root causes using Systematic Debugging.
- Escalate architectural conflicts to the lead.
- Reassign blocked work only after reviewing its current state.

## 6. Resource Management

- Use the smallest number of agents needed.
- Avoid unnecessary agent spawning.
- Keep agents focused on one bounded task.
- Do not let agents independently invent architecture.
- Prefer isolated worktrees for parallel code changes.
- Avoid duplicated research and implementation.

## 7. Final Authority

Only the Lead Agent can:

- Approve architecture changes.
- Change shared interfaces.
- Resolve ownership conflicts.
- Approve integration.
- Declare a feature complete.

The QA and Security agents retain independent review authority.

**Parallelism is useful only when integration costs less than the time it saves.**