# ADR-0007: Trunk-based development with squash merges and CI gates

- **Status:** Accepted
- **Date:** 2026-12-14
- **Related:** [docs/ci.md](../ci.md), [CONTRIBUTING.md](../../CONTRIBUTING.md)

## Context

Many contributors, short attention windows (students), and a goal of continuous delivery to the Play
internal track.

## Decision

- Short-lived branches `type/<issue#>-slug` off `master`, one issue per PR, squash merge with a
  conventional-commit title.
- Required checks: `ci-ok` (build, lint, detekt, tests, secrets, dependency review) and `hygiene-ok`
  (title, branch/issue link, spec link, no AI attribution).
- Unfinished features ship dark behind Remote Config flags rather than living on long branches.

## Consequences

- `master` must always be releasable.
- Feature flags need cleanup after rollout.

## Alternatives considered

| Option | Why not |
|--------|---------|
| GitFlow (develop/release branches) | Long-lived branches, painful merges, slower feedback. |
