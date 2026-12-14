# ADR-0001: Record decisions as ADRs; spec-driven development

- **Status:** Accepted
- **Date:** 2026-12-15
- **Related:** #196, [specs/README.md](../../specs/README.md)

## Context

v3 is a large rewrite (multi-university, KMP, iOS, new backend) built by several developers and coding
agents in parallel. Without written agreements, people build incompatible things and re-argue decisions.

## Decision

- Behaviour is specified in `specs/` before it is built (lifecycle and gates in `specs/README.md`).
- Significant technical decisions are recorded here as ADRs.
- CI (`spec-link` in `pr-hygiene.yml`) requires `feat/` PRs to cite an Approved spec.

## Consequences

- Slightly slower start per feature; much less rework and conflict.
- Specs must be kept current: behaviour changes update the spec in the same PR.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Issues only | Issue text drifts, isn't versioned with code, and agents can't rely on it. |
| Wiki / Notion | Not versioned with code, not reviewed in PRs. |
