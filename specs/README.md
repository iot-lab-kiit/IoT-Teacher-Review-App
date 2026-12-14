# Specs — how spec-driven development works here

Specs are short, precise documents that say **what** the software must do and **how we will know it
does**. They are written and approved before implementation, live next to the code, and are updated in
the same PR as any behaviour change. A dev or agent with only this folder should be able to build a
feature correctly without asking anyone.

## Folder layout

```
specs/
├── README.md                 ← you are here (the process)
├── constitution.md           ← non-negotiable principles; overrides every other spec
├── glossary.md               ← domain vocabulary
├── product/
│   ├── overview.md           ← vision, users, scope, non-goals, success metrics
│   └── requirements.md       ← requirement catalog with stable REQ-* IDs
├── architecture/
│   ├── current.md            ← the Android app as it is today (v2.0.0)
│   ├── target.md             ← v3 target architecture (KMP + SwiftUI)
│   └── api-contract.md       ← how the app consumes the backend API
├── conventions/
│   ├── code.md               ← Kotlin/Swift/Compose rules, state, errors, DI
│   ├── testing.md            ← what to test, how, and where
│   ├── design-system.md      ← tokens, components, UI states, accessibility
│   ├── analytics.md          ← event naming + event registry
│   └── security-privacy.md   ← PII, tokens, logging, storage, compliance
└── features/
    ├── README.md             ← index of every feature spec + status
    ├── _TEMPLATE.md          ← copy this for a new feature
    └── NNNN-slug.md          ← one file per feature
../docs/adr/                  ← architecture decision records (the "why")
```

## Which document do I write?

| Change | Write / amend |
|--------|---------------|
| New user-facing feature or behaviour change | A feature spec in `features/` |
| New or changed requirement (product level) | `product/requirements.md` (+ the feature spec) |
| Architectural decision (library, pattern, module, platform, infra) | An ADR in `docs/adr/`, then update `architecture/target.md` |
| New project-wide rule | `conventions/*` (or `constitution.md` — needs maintainer approval) |
| New analytics event | `conventions/analytics.md` registry + the feature spec |
| API change | Backend OpenAPI spec first (Kritique-Backend), then `api-contract.md` if a rule changes, then the feature spec |

Skip a spec only for: typo/copy fixes, dependency bumps, pure refactors with no behaviour change,
test-only changes, CI tweaks covered by `docs/ci.md`. If in doubt, write a short spec — a half-page spec
is fine.

## Lifecycle

```
Draft ──▶ In Review ──▶ Approved ──▶ In Progress ──▶ Implemented
                │                                         │
                └──▶ Rejected            Superseded ◀─────┘ (by a newer spec)
```

| Status | Meaning | Who moves it |
|--------|---------|--------------|
| `Draft` | Being written. Not safe to build from. | Author |
| `In Review` | Spec PR open, waiting for review. | Author (opens PR) |
| `Approved` | Merged. Safe to implement. Changing it needs a new spec PR. | Reviewer approves + maintainer merges |
| `In Progress` | Someone is implementing it (link the PRs under "Implementation"). | Implementer, in their first PR |
| `Implemented` | All acceptance criteria shipped and verified. | Implementer, in the last PR |
| `Superseded` | Replaced; `superseded_by` points at the new spec. | Author of the new spec |
| `Rejected` | Decided not to do it. Keep the file; record why. | Maintainer |

Rules:

- **Spec PRs are separate from code PRs** for `size:M`/`size:L` work, so the design is agreed before
  anyone writes code. For `size:S`, spec + code may share one PR (spec diff first in review).
- Approval needs one reviewer from the owning area (CODEOWNERS) and, for anything touching the API, a
  backend dev.
- An **Approved** spec is a contract. Discover it's wrong mid-implementation? Amend it in your PR and
  call it out at the top of the PR description. Reviewers approve the amendment explicitly.
- Never delete a spec. Supersede it.

## IDs and traceability

| Thing | Format | Example | Defined in |
|-------|--------|---------|------------|
| Product requirement | `REQ-<AREA>-<NNN>` | `REQ-COM-001` | `product/requirements.md` |
| Feature spec | `NNNN` (4 digits, next free number) | `0008` | `features/NNNN-slug.md` |
| Acceptance criterion | `AC-<spec>-<n>` | `AC-0008-3` | the feature spec |
| ADR | `ADR-NNNN` | `ADR-0002` | `docs/adr/NNNN-slug.md` |
| Analytics event | `snake_case` verb_object | `review_vote_cast` | `conventions/analytics.md` |

Areas: `AUTH` sign-in & identity · `UNI` multi-university · `FAC` faculty discovery · `REV` reviews ·
`COM` community (votes, replies, reputation) · `MOD` safety & moderation · `NOT` notifications ·
`PRO` profile & account · `LEG` legal & compliance · `PLT` platform (Firebase, updates, flags) ·
`NFR` non-functional (performance, security, accessibility, reliability).

Traceability chain — each link must exist:

```
REQ-COM-001 ──▶ spec 0008 (lists REQ-COM-001) ──▶ AC-0008-1..n ──▶ tests named for the AC ──▶ issue #163 / PR
```

- Issues reference their spec; specs list their issues and requirements.
- Tests for an acceptance criterion carry its ID in the name or a comment:
  `fun ac_0008_1_upvote_is_shown_immediately()` or `// AC-0008-1`.
- IDs are never reused, even after deletion or rejection.

## Writing a good spec

- Write for a reader with zero context: a new dev, or an agent with only this repo.
- **Precise over pretty.** Exact field names, limits, error codes, copy strings, states.
- Every requirement is testable. "Fast" is not; "p95 < 300 ms on a mid-range device" is.
- Use MUST / SHOULD / MAY ([RFC 2119](https://www.rfc-editor.org/rfc/rfc2119)) for normative statements.
- Acceptance criteria in **Given / When / Then**.
- Cover every UI state: loading, empty, content, error (each error type), offline.
- Say what is **out of scope** — it prevents scope creep in implementation.
- Link, don't copy: point at the OpenAPI operation, the design file, the ADR.
- Keep open questions in the spec's "Open questions" section; a spec can't be Approved with unanswered
  blocking questions.

## Agents: extra rules

- Before coding, read the constitution, the feature spec and every doc it links.
- If the spec is missing, ambiguous or contradicts the code: **do not guess**. Draft the spec change and
  ask for review, or stop and report the gap.
- Only implement what the acceptance criteria require. No extra features, no speculative abstractions.
- When you finish, list in the PR which AC each change satisfies and how it was tested.

## CI enforcement

`pr-hygiene.yml` → job **`spec-link`** (part of the required `hygiene-ok`):

- Runs `specs/check.sh`: every feature spec has valid front matter (`id`, `title`, `status`), numbers are
  unique and match the filename, and every `REQ-*` ID is defined exactly once.
- On `feat/` branches, the PR description must contain `Spec: specs/features/NNNN-slug.md`, the file must
  exist on the branch, and its status must be `Approved`, `In Progress` or `Implemented`. A maintainer can
  add the `no-spec` label for genuinely trivial `feat/` PRs.
