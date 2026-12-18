---
id: "0016"
title: Swift interop for shared state
status: In Progress
owners: []
issues: ["#210", "#144"]
requirements: []
platforms: [ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0016 — Swift interop for shared state

## 1. Scope

Let Swift consume shared Kotlin state through the XCFramework, following the SKIE decision in the
[target architecture](../architecture/target.md). This slice enables SKIE and proves one
`StateFlow`, one sealed state and one `suspend` call cross the boundary. Real ViewModels (#144),
the Koin helper for Swift and the iOS app project (#145) are follow-ups.

## 2. Rules

- The `shared` module applies the SKIE plugin. Swift sees `StateFlow` as an `AsyncSequence`,
  `suspend` functions as `async throws`, and sealed types through `onEnum(of:)`.
- SKIE analytics are disabled in the build. Developer machines and CI never send build telemetry.
- Shared state exposed to Swift is a `StateFlow` of a sealed interface with one case per UI state.
- `InteropSmoke` is the fixture the Swift test drives. It is removed once the first shared
  ViewModel is covered by the same Swift test.

## 3. Acceptance criteria

- **AC-0016-1** — Given the debug XCFramework, when Swift reads `state.value`, then it gets the
  initial `Idle` case through `onEnum(of:)`.
- **AC-0016-2** — Given a Swift `await smoke.increment()`, when it returns, then `state.value` is
  `Counting(count: 1)`.
- **AC-0016-3** — Given a Swift `for await` over `state`, when `increment()` runs twice, then the
  loop sees `Counting(count: 2)`.

## 4. Test plan

| AC | Test type | Location / name |
|----|-----------|-----------------|
| AC-0016-1, 2 | Swift XCTest on the iOS simulator | `shared/swift-smoke/Tests/SharedSmokeTests/InteropSmokeTests.swift` `testStateFlowValueAndSealedStateReachSwift` |
| AC-0016-3 | Swift XCTest on the iOS simulator | same file, `testStateFlowEmitsAsAsyncSequence` |

Run locally with `shared/swift-smoke/run.sh`. CI runs it in the `iOS simulator tests` job.

## 5. Out of scope

- Shared ViewModels and `KoinHelper` (#144), the iOS app project (#145), the SwiftUI design system.
- Exposing the Koin graph (spec [0015](0015-shared-koin-graph.md)) to Swift.

## 6. Implementation

- #210
