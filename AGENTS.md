# AGENTS.md — start here

This file is the entry point for **anyone** working on Kritique: a new developer, a reviewer, or a
coding agent (Claude Code, Copilot, Cursor, Codex, ...). Read it fully before changing anything.

Kritique is an anonymous faculty-review app for university students. Today it is an Android app for
KIIT (v2.0.0). v3 is expanding it to many universities and to iOS (Kotlin Multiplatform, shared logic +
native SwiftUI), with a serverless backend on Cloudflare.

## 1. We do spec-driven development

**The spec is the source of truth, not the code.** Code implements an approved spec; if they disagree,
the code is wrong or the spec gets amended first, in a reviewed PR.

```
issue ──▶ spec PR (Draft → Approved) ──▶ implementation PR(s) that cite the spec ──▶ spec marked Implemented
```

- Non-trivial change (new feature, behaviour change, API/data change, new screen, new dependency,
  architecture change) → **write or amend a spec first**. See [specs/README.md](specs/README.md).
- Trivial change (typo, copy tweak, dependency bump, refactor with no behaviour change, test-only) →
  no spec; label the PR `no-spec` if its branch is `feat/`.
- An implementation PR **must not** do anything its spec does not say. Found a gap? Stop and amend the
  spec in the same PR (reviewers will review both), or open a follow-up issue.

## 2. Reading order

| # | Read | Why |
|---|------|-----|
| 1 | [specs/constitution.md](specs/constitution.md) | Non-negotiable rules. Overrides everything else. |
| 2 | [specs/README.md](specs/README.md) | How specs work: lifecycle, IDs, templates, review. |
| 3 | [specs/glossary.md](specs/glossary.md) | Domain words used everywhere. |
| 4 | [specs/product/overview.md](specs/product/overview.md) | What we are building, for whom, and what we are not building. |
| 5 | [specs/product/requirements.md](specs/product/requirements.md) | Every requirement with a stable `REQ-*` ID, mapped to issues. |
| 6 | [specs/architecture/current.md](specs/architecture/current.md) | How the Android app works **today** (v2.0.0), including known defects. |
| 7 | [specs/architecture/target.md](specs/architecture/target.md) | Where v3 is going (KMP + SwiftUI). New code goes in this direction. |
| 8 | [specs/architecture/api-contract.md](specs/architecture/api-contract.md) | How the app talks to the backend. |
| 9 | [specs/conventions/](specs/conventions/) | Code, testing, design system, analytics, security & privacy rules. |
| 10 | [specs/features/](specs/features/) | One spec per feature. Read the one(s) your issue touches. |
| 11 | [docs/adr/](docs/adr/) | Why big decisions were made. Don't re-litigate without a new ADR. |
| 12 | [CONTRIBUTING.md](CONTRIBUTING.md), [docs/ci.md](docs/ci.md) | Branches, PRs, CI gates. |

## 3. How to do a task (humans and agents alike)

1. **Pick an issue** labeled `status:ready`, assign yourself, comment "taking this".
   Never start `status:blocked` work.
2. **Find the spec.** The issue or [specs/features/README.md](specs/features/README.md) links it. No
   spec yet and the change is non-trivial → your first PR is the spec (copy
   [specs/features/_TEMPLATE.md](specs/features/_TEMPLATE.md)).
3. **Stay inside "Touches".** Each issue lists the files/modules it may change. Editing outside that
   list causes merge conflicts with other devs — comment on the issue first.
4. **Branch** `type/<issue#>-slug` from `master`, e.g. `feat/163-review-votes`.
5. **Implement exactly the spec.** Every acceptance criterion maps to a test or a manual check listed in
   the spec's test plan. Reference requirement IDs in test names or KDoc where useful
   (`// REQ-COM-001`).
6. **Run the gates locally** (section 5). All must pass.
7. **Open the PR**: conventional-commit title, `Closes #N`, `Spec: specs/features/NNNN-slug.md`.
8. **After merge**, if this PR completes the spec, the same PR sets the spec `status: Implemented`.

## 4. Hard rules (CI enforces most of them)

- Never commit secrets: `local.properties`, `google-services.json`, keystores, `.env`, service accounts.
- **No AI attribution anywhere**: no `Co-Authored-By: <AI>` trailers, no "Generated with ..." lines in
  commits, PR descriptions or code comments. Commit under the human author's name only.
- Never push to `master`. Squash-merge PRs only; a maintainer merges.
- Don't regenerate `config/detekt/baseline.xml` or `app/lint-baseline.xml` to hide new findings.
- Don't weaken or delete a test to make CI green.
- Don't log tokens, emails or review text (see
  [security-privacy.md](specs/conventions/security-privacy.md)).
- API changes go into the backend OpenAPI spec (Kritique-Backend) **before** the app uses them.
- One issue per PR. Small PRs.

## 5. Commands

Requirements: JDK 21 (Android Studio's bundled JBR 21 or Temurin/Corretto 21 — **not** JDK 25),
`local.properties` with `BASE_URL="https://.../"`, and `app/google-services.json` (ask a maintainer, or
copy `ci/google-services.json` for a build that compiles but can't sign in).

```bash
./gradlew detekt :app:lintDebug testDebugUnitTest assembleDebug   # the CI gates
./gradlew :app:installDebug                                        # run on a device/emulator
git config core.hooksPath .githooks                                # once per clone
```

## 6. Repo map (today)

| Path | What |
|------|------|
| `app/` | Application, `MainActivity`, root + bottom-nav navigation, bookmarks screen |
| `auth/` | Onboarding + Google sign-in screen |
| `review/` | Faculty list/search, faculty detail with reviews, write/edit review |
| `history/` | The signed-in user's own reviews (edit, delete) |
| `profile/` | Profile, sign out, delete account |
| `core/design/` | Theme, shared Compose components, animations, UI-state handlers |
| `core/network/` | Retrofit/OkHttp setup, `ResponseState`/`UiState`, paging source, status codes |
| `data/` | API services, DTOs, repositories, Hilt modules, bookmark store |
| `specs/` | Specs (this system) |
| `docs/adr/` | Architecture decision records |
| `ci/`, `config/`, `.github/` | CI inputs, detekt config, workflows and templates |

Backend: [iot-lab-kiit/Kritique-Backend](https://github.com/iot-lab-kiit/Kritique-Backend). v1 is
Express + MongoDB on Render (live); v2 is Cloudflare Workers + D1 in its `worker/` folder (in build).
