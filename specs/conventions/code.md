# Code conventions

detekt (with ktlint formatting rules, `android_studio` style, max line 120) and Android Lint enforce the
mechanical parts. This file covers what tools can't.

## General

- Follow the spec. No speculative features, options or abstractions. One implementation → no interface,
  unless it's a platform seam (`TokenProvider`, `AnalyticsSink`) or needed for a test fake.
- Small functions, early returns, no deep nesting. Prefer boring code.
- Names say what, not how: `FacultyRepository.observeFaculty(id)`, not `getDataFromServerAndCache`.
- No `!!` in production code. No placeholder values for missing data (`"Invalid Uid"`); fail with a typed error.
- No magic numbers outside UI layout; name them (`const val REVIEW_MIN_LENGTH = 20`).
- Comments explain **why**. KDoc on public shared APIs. Reference requirement/AC IDs where it helps
  (`// REQ-REV-005: never delete before the new version is saved`).
- Delete dead code; don't comment it out.

## Kotlin

- Immutable by default: `val`, `data class`, read-only collections in public APIs.
- Coroutines: structured concurrency only (`viewModelScope`, injected scopes). No `GlobalScope`, no
  `runBlocking` outside tests. Dispatchers injected, not hard-coded, in shared code.
- `Flow` for streams, `suspend` for one-shots. Collect UI flows with `collectAsStateWithLifecycle()`.
- Sealed interfaces for closed sets (states, errors, routes). `when` over them must be exhaustive — no `else`.
- Serialization: `@Serializable` DTOs in `data`, separate from domain models; map at the repository
  boundary. Never expose DTOs to UI.
- Time: `kotlinx.datetime.Instant`; format in the UI layer with the device locale.

## Layer rules

| Layer | May depend on | Must not |
|-------|---------------|----------|
| UI (Compose / SwiftUI) | ViewModels, design system | Call repositories, Ktor, Firebase data APIs |
| ViewModel (shared) | Repositories / use cases, domain models | Import Android/iOS/Firebase classes |
| Repository (shared) | API client, SQLDelight, platform interfaces | Know about screens |
| Platform impls | Firebase SDKs, OS APIs | Contain business rules |

- One ViewModel per screen; one immutable `XState` + intent functions; effects via `Flow<Effect>`.
- ViewModels never hold `Context`, views or navigation controllers.
- Business rules shared by Android and iOS live in `shared` — never duplicated in Swift.

## Compose

- Screen = `XRoute` (gets ViewModel, collects state) + stateless `XScreen(state, onIntent…)`.
  Previews and tests target `XScreen`.
- Every screen composable renders all states from its spec: loading, content, empty, error, offline.
- Use design-system tokens and components only — no hard-coded colors, font sizes or raw `dp` spacing
  outside `core:design` ([design-system.md](design-system.md)).
- `Modifier` is the first optional parameter and is applied to the root.
- Hoist state; `remember` only UI-local state. Use stable/immutable params (`ImmutableList`) for lists.
- User-visible text in `strings.xml` (Android) / `Localizable.xcstrings` (iOS); no hard-coded copy.
- `contentDescription` for every icon-only control; `null` only for decorative images.

## SwiftUI (iOS)

- Views observe a Swift wrapper around the shared ViewModel's `StateFlow` (via SKIE `AsyncSequence`).
- No business logic in Swift; if Swift needs a rule, it belongs in `shared`.
- SwiftUI design system mirrors the tokens from D1 (#150, #183).

## Dependencies

- New dependency → justify it in the spec or an ADR (size, maintenance, license, KMP support).
  Prefer the platform/stdlib/already-installed library.
- All versions in `gradle/libs.versions.toml`. Dependabot updates them.
- Licenses must be Apache-2.0/MIT/BSD-compatible.

## Git

- Branch `type/<issue#>-slug`; conventional-commit PR titles; squash merge; `Closes #N`; `Spec: …`.
- No AI attribution in commits or PRs. Commit under your own name.
