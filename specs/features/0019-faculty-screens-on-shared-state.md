---
id: "0019"
title: Faculty screens on shared state
status: In Progress
owners: []
issues: ["#214", "#144"]
requirements: ["REQ-FAC-001", "REQ-FAC-002", "REQ-FAC-003", "REQ-NFR-008"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0019 — Faculty screens on shared state

## 1. Scope

Port faculty discovery and detail to shared KMP ViewModels and let the Android faculty screens use
them, behind a build-time switch. User-facing behaviour stays as in
[0002](0002-faculty-list-and-search.md) and [0003](0003-faculty-detail.md). The ViewModels follow
[ADR-0002](../../docs/adr/0002-kmp-shared-logic-native-ui.md) (`androidx.lifecycle` KMP) and the
screen-state rules in the [target architecture](../architecture/target.md#screen-state). Reads use
[0013](0013-shared-faculty-reads.md), [0017](0017-shared-account-and-review-repositories.md) and the
offline detail from [0018](0018-offline-faculty-detail.md).

## 2. Shared presentation

| ViewModel | State and intents |
|-----------|-------------------|
| `FacultyListViewModel` | `query: StateFlow<String>`, `faculty: Flow<PagingData<FacultyUi>>`, `onQueryChange(query)`. A blank (trimmed) query lists the directory, otherwise it searches. |
| `FacultyDetailViewModel` | `state: StateFlow<FacultyDetailState>`, `reviews: Flow<PagingData<ReviewUi>>`, `select(facultyId)`, `retry()`. |

- `FacultyDetailState(faculty, isLoading, isRefreshing, error)`. An `error` with a `faculty` means
  the refresh failed and the stored copy is shown (for example `Offline`, for the offline banner).
  An `error` without a `faculty` means nothing could be shown.
- `ScreenError` is the public error type. The internal `AppError` doesn't cross the module boundary.
- UI models (`FacultyUi`, `ReviewUi`) are public, so Android and Swift can read them. Review authors
  stay pseudonymous.
- Koin binds the faculty, faculty detail, review and account repositories as singletons and the two
  ViewModels as factories. The platform's ViewModel store owns each ViewModel's lifetime.
- `androidx.lifecycle` moves to 2.8.7, the first line with KMP `ViewModel`, for the whole app.

## 3. Android switch

- v2 isn't deployed yet (Kritique-Backend#31, #35, #71), and the target architecture keeps v1 until
  the cutover. `BuildConfig.USE_SHARED_V2` is true only when `local.properties` sets `V2_BASE_URL`.
  **Release builds always set it to false.**
- With the switch on, `App` starts the shared Koin graph with `androidSharedModule`, the
  `AndroidFirebaseSessionOwner` token provider and a rejection handler that clears the rejected
  session. Hilt keeps serving the v1 screens.
- The faculty list and detail read the shared ViewModels. A small adapter in the review module maps
  shared state to the existing composables, so the UI is unchanged. A stored copy shown during a
  failed refresh appears as content. The offline banner itself is design work (#158).
- Posting and editing reviews stay on v1 until #215, so the shared list still passes the selected
  faculty to the v1 ViewModel.
- `SharedConfig.allowInsecureLoopback` permits `http://127.0.0.1/v2` for a local Prism mock and is
  only true in debug builds.

## 4. Acceptance criteria

- **AC-0019-1** — Given the list ViewModel, when the query is blank, then it lists the directory, and
  when it's set, then it searches with the trimmed query, mapped to `FacultyUi`.
- **AC-0019-2** — Given a selected faculty member, when the detail loads, then the state holds the
  detail and the reviews page holds its reviews.
- **AC-0019-3** — Given one successful visit, when the detail is opened offline, then the state shows
  the stored copy with `error = Offline`.
- **AC-0019-4** — Given nothing stored, when the detail is opened offline, then the state is an
  `Offline` error without content, and `retry()` loads the detail once back online.
- **AC-0019-5** — Given a release build, then `USE_SHARED_V2` is false. Given a debug build with
  `V2_BASE_URL`, then the app cold-starts with the shared graph and no crash.

## 5. Test plan

| AC | Test type | Location / name |
|----|-----------|-----------------|
| AC-0019-1 | Common unit (Android host and iOS simulator) | `shared/src/commonTest/.../presentation/faculty/FacultyListViewModelTest.kt` |
| AC-0019-2 to 4 | Common unit (Android host and iOS simulator) | `shared/src/commonTest/.../presentation/faculty/FacultyDetailViewModelTest.kt` |
| AC-0019-5 | Build check and emulator smoke | Release `BuildConfig`. Debug build with `V2_BASE_URL`, cold start on an emulator, logcat clean. Signing in needs real Firebase config, so the signed-in list is checked by a developer with it. |

## 6. Out of scope

- Review writing, editing and history (#215), bookmarks (#217), sign-in and profile (#216).
- Swift access to the Koin graph (`KoinHelper`) and the iOS screens.
- Removing Hilt and the v1 modules (#219), which waits for the backend cutover.

## 7. Implementation

- #214
