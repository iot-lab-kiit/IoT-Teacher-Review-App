---
id: "0015"
title: Shared Koin graph
status: In Progress
owners: []
issues: ["#209", "#143"]
requirements: []
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-18
---

# 0015 — Shared Koin graph

## 1. Scope

Add the dependency-injection graph for the `shared` module, following the Koin decision in the
[target architecture](../architecture/target.md). This slice only adds shared bindings and graph
verification. Android startup, Swift access (`KoinHelper`, #210) and screen wiring are follow-ups.

## 2. Graph

`commonModule(config)` binds everything that does not depend on the platform:

| Binding | Provided by |
|---------|-------------|
| `V2ClientConfig` | Built from `SharedConfig` (base URL, app version, platform, language, debug flag). |
| `V2Auth` | The native `TokenProvider` and `SessionRejectionHandler`. |
| `KritiqueDatabase` | The platform `SqlDriver`. |
| `FacultyRepository` | The platform `V2Client`. |

Each platform entry point adds the bindings that cannot be shared and includes `commonModule`:

| Entry point | Adds |
|-------------|------|
| `androidSharedModule(context, config, tokenProvider, sessionRejectionHandler)` | `AndroidSqliteDriver`, OkHttp `V2Client`. |
| `iosSharedModule(config, tokenProvider, sessionRejectionHandler)` | `NativeSqliteDriver`, Darwin `V2Client`. |

The native app owns the `TokenProvider` and `SessionRejectionHandler` (spec
[0011](0011-shared-v2-http-transport.md)). They are the only route from the graph to Firebase or
any other SDK, and the shared module never imports one.

## 3. Rules

- Every binding is a singleton, so screens share one database and one HTTP client.
- `SharedConfig` carries plain values. Resolving the graph needs no Firebase, Google or Microsoft
  credentials.
- Objects that need request parameters or a sign-in are not bound. `FacultyPagingSource` takes a
  query, and `BookmarkRepository` takes the account identity and `TokenSession` together (spec
  [0014](0014-shared-bookmark-repository.md)). The native session owner creates the bookmark
  repository for each sign-in and discards it on a session change, so a singleton would outlive it.
- Later slices add their repositories to `commonModule` (account and reviews #207).

## 4. Acceptance criteria

- **AC-0015-1** — Given only fake native bindings, when the graph starts, then every shared binding
  resolves.
- **AC-0015-2** — Given a native `TokenProvider` and `SessionRejectionHandler`, when the transport is
  resolved, then it uses exactly those instances.
- **AC-0015-3** — Given a `SharedConfig`, when `V2ClientConfig` is resolved, then it carries the same
  values and debug logging is off by default.
- **AC-0015-4** — Given a started graph, when a binding is resolved twice, then both calls return
  the same instance.
- **AC-0015-5** — Given the iOS entry point, when the graph starts on the simulator, then the Darwin
  client, the native SQLite driver and the repositories resolve with fake native bindings.

## 5. Test plan

| AC | Test type | Location / name |
|----|-----------|-----------------|
| AC-0015-1 to 4 | Common unit | `shared/src/commonTest/.../di/SharedGraphTest.kt` |
| AC-0015-5 | iOS simulator | `shared/src/iosSimulatorArm64Test/.../di/IosSharedModuleTest.kt` |

`androidSharedModule` needs an Android `Context`, so it is compiled but not started in the host
tests. The Android cutover follow-up covers it.

## 6. Out of scope

- Starting Koin from the Android `Application` or the Swift app.
- Removing Hilt (#219) and moving screens onto shared state (#214 to #217).
- ViewModels and SKIE (#144).

## 7. Implementation

- #209
