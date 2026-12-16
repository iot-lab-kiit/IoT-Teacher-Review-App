---
id: "0009"
title: Kotlin Multiplatform foundation
status: Implemented
owners: []
issues: ["#198", "#139", "#199", "#200", "#201", "#202"]
requirements: []
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-16
---

# 0009 — Kotlin Multiplatform foundation

## 1. Summary

Establish the Gradle module that will host shared logic for Android and iOS. Android continues to use its existing production code paths while the module and framework build are verified. The architecture follows [ADR-0002](../../docs/adr/0002-kmp-shared-logic-native-ui.md) and the [v3 target architecture](../architecture/target.md).

## 2. Behaviour

- Register `:shared` with an Android library target and a `commonTest` source set. Add a small platform-independent smoke test that executes on Android and iOS.
- Add `iosArm64` and `iosSimulatorArm64`. On macOS, assemble one debug XCFramework containing both slices.
- Link `:app` to `:shared` while preserving the current navigation, runtime dependencies and user flows.
- Extract Android library and KMP Gradle conventions into `build-logic/`. Preserve existing Android SDK and JVM settings, with JDK 21 as the Gradle runtime. Keep a single source of those values for the migrated modules.

## 3. UI, API, data and privacy

This foundation adds no screens, API operations, data collection or runtime storage. The existing Android product specifications govern behaviour. The backend v2 OpenAPI contract is a dependency of shared networking in #141.

## 4. Acceptance and review sequence

| Criterion | Issue | Check |
|---|---|---|
| AC-0009-1 | #199 | The Android unit-test target executes the shared smoke test from `commonTest`. |
| AC-0009-2 | #200 | On macOS, `:shared:allTests` passes and the assembled debug XCFramework contains device and simulator arm64 slices. |
| AC-0009-3 | #201 | `:app:assembleDebug` and existing Android unit tests pass with the new dependency. |
| AC-0009-4 | #202 | The Android gates and macOS framework build still pass after extracting the conventions. SDK and JVM settings match the baseline. |

Merge #199 first. Then #200 and #201 can proceed separately. #202 follows both because it changes the shared Gradle configuration. Shared CI remains tracked by #140 and #203.

## 5. Out of scope

Ktor, Firebase adapters, Koin, SQLDelight, shared ViewModels, SKIE, SwiftUI app wiring, production traffic cutover and removal of legacy Android modules.

## 6. Rollout

This is a build-only change. No feature flag, API rollout or user data migration is required.

## 7. Implementation

- AC-0009-1, shared Android library and common smoke test. [PR #224](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/pull/224)
- AC-0009-2, Arm64 iOS XCFramework and simulator test. [PR #227](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/pull/227) · [macOS test run](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/actions/runs/49836426186)
- AC-0009-3, Android app dependency. [PR #225](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/pull/225)
- AC-0009-4, Android and KMP build conventions. [PR #228](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/pull/228)
