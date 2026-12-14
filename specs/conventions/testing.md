# Testing

Every acceptance criterion in a spec is covered by an automated test or, if automation is impractical,
a manual check written in the spec's test plan. Tests are part of "done", not a follow-up.

## Pyramid

| Level | Where | Tools | What |
|-------|-------|-------|------|
| Unit (most) | `shared/src/commonTest`, `*/src/test` | kotlin.test, Turbine, kotlinx-coroutines-test, Ktor `MockEngine` | ViewModels (state transitions per intent), repositories (cache + network merge), mappers, validators, error mapping |
| Contract fixtures | `shared/src/commonTest/resources/fixtures` | JSON from OpenAPI examples | DTO decoding, unknown fields/enums tolerated |
| UI (Android) | `*/src/androidTest` or Robolectric | Compose UI test | Each screen state renders; key interactions call the right intent; semantics/a11y labels present |
| Screenshot | `core:design` | Roborazzi (or Paparazzi) | Design-system components in light/dark, 1.0× and 2.0× font scale |
| E2E (few) | `maestro/` | Maestro, nightly on emulator (#137) | Sign-in (test account) → search → open faculty → write review → vote |
| iOS | `iosApp` tests | XCTest | Swift wrappers and critical views; shared logic is already tested in `commonTest` |
| Performance | `macrobenchmark` module | Jetpack Macrobenchmark | Cold start, list scroll jank (`REQ-NFR-002/003`) |

Today only `testDebugUnitTest` runs in CI; coverage ratchets up per CI6 (#138).

## Rules

- Name tests by behaviour, and carry the AC ID when one applies:
  `ac_0008_2_vote_rolls_back_when_server_rejects()` or a `// AC-0008-2` comment.
- Arrange / Act / Assert, one behaviour per test.
- Fakes over mocks: hand-written `FakeFacultyRepository` in `commonTest`. Mock frameworks only where a
  fake is impractical (none on iOS targets).
- No real network, no real Firebase, no sleeps. Use `runTest` + virtual time and `MockEngine`.
- Test every UI state the spec lists, including each `AppError` case the screen handles.
- A bug fix starts with a failing test that reproduces it.
- Never delete or weaken a test to make CI pass. If a spec change invalidates a test, change the test in
  the same PR and say why.

## Test data

- Fixture names: `<operationId>_<case>.json` (e.g. `listFacultyReviews_page1.json`).
- No real student names, emails or review text in fixtures — use obviously fake data.

## Commands

```bash
./gradlew testDebugUnitTest            # Android unit tests (CI)
./gradlew :shared:allTests             # KMP tests, once the shared module exists (CI7 #140)
./gradlew connectedDebugAndroidTest    # instrumented, on a device/emulator
maestro test maestro/                  # E2E (nightly)
```
