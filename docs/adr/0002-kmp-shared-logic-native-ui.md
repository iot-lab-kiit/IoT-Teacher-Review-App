# ADR-0002: Kotlin Multiplatform for logic, native UI

- **Status:** Accepted
- **Date:** 2026-12-14
- **Related:** epic #119, #139–#149, iOS epic #125

## Context

We need an iOS app with the same behaviour as Android. The team knows Kotlin well; iOS users expect
native look and behaviour; App Store review favours native UX.

## Decision

- A `shared` KMP module (android, iosArm64, iosSimulatorArm64) holds models, networking, repositories,
  cache, paging and ViewModels (`androidx.lifecycle` KMP).
- Android keeps Jetpack Compose; iOS uses SwiftUI. SKIE bridges Flows/suspend/sealed types to Swift.

## Consequences

- Business rules are written once; UI twice.
- Swift code must not contain business logic.
- Needs a macOS CI runner for iOS (#146).

## Alternatives considered

| Option | Why not |
|--------|---------|
| Compose Multiplatform for iOS UI | Less native feel; riskier for App Store UX; team wanted native iOS. |
| Flutter / React Native | Full rewrite in a new stack; throws away Kotlin code and skills. |
| Separate native iOS app | Duplicates all logic; behaviour drifts. |
