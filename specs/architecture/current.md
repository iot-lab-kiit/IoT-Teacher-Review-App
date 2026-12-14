# Current architecture — Android v2.0.0

How the app works **today** on `master`. Read this before touching existing code. Where v3 changes
something, [target.md](target.md) says so; until the matching issue lands, this file is the truth.

## Stack

| Concern | Choice |
|---------|--------|
| Language / UI | Kotlin 2.0.21, Jetpack Compose (BOM 2024.03), Material 3 |
| Build | AGP 8.9.3, Gradle 8.13, version catalog `gradle/libs.versions.toml`, JDK 21 |
| DI | Hilt 2.57 (`@HiltViewModel`, `SingletonComponent` modules) |
| Networking | Retrofit 2.11 + Gson + OkHttp 4.12 |
| Paging | Paging 3 (`AppPagingSource`) |
| Auth | Firebase Auth (Google credential) via Firebase BOM 32.8 |
| Images | Coil 2.5 |
| Animations | Lottie |
| Updates | Play Core in-app updates (flexible, falls back to immediate) in `MainActivity` |
| App id / SDK | `in.iot.lab.kritique`, minSdk 26, targetSdk 34, versionCode 4, versionName 2.0.0 |
| Static analysis | detekt 1.23.8 + detekt-formatting (baseline), Android Lint (baseline) |

## Modules

```
app ──▶ auth, review, history, profile, core:design, core:network, data
auth / review / history / profile ──▶ core:design, core:network, data
data ──▶ core:network
```

| Module | Package | Contents |
|--------|---------|----------|
| `app` | `in.iot.lab.kritique` | `App` (`@HiltAndroidApp`), `MainActivity` (in-app update, theme, `MainNavGraph`), `HomeNavGraph` (bottom bar + tab NavHost), `BottomNavOptions`, Bookmark screen + `BookmarkViewModel` |
| `auth` | `in.iot.lab.auth` | Onboarding (Lottie), `GoogleLoginButton`, `AuthScreen`, `AuthViewModel`, `AuthEvent` |
| `review` | `in.iot.lab.review` | `FacultyListScreen`, `ReviewDetailScreen`, `PostReviewScreen`, `FacultyViewModel`, `FacultyEvent`, `facultyNavGraph` |
| `history` | `in.iot.lab.history` | `HistoryScreen`, `HistoryViewModel`, delete dialog |
| `profile` | `in.iot.lab.profile` | `ProfileScreen`, `ProfileViewModel`, delete-account dialog, `findSemester` |
| `core:design` | `in.iot.lab.design` | Theme (`Color`, `Type`, `Shape`), components (`AppScaffold`, `SearchBar`, `StarUI`, `LetterAvatar`, review cards, cyberpunk effects), animations, `HandleUiState`, `HandlePagingData` |
| `core:network` | `in.iot.lab.network` | `NetworkModule` (OkHttp/Gson/Retrofit), `CustomResponse<T>`, `ResponseState`, `UiState`, `NetworkUtil`, `NetworkStatusCodes`, `AppPagingSource` |
| `data` | `in.iot.lab.kritique` | `FacultyApiService`, `UserApiService`, DTOs (`RemoteFaculty`, `RemoteFacultyReview`, `RemoteReviewHistoryResponse`, `RemoteUser`, `PostReviewBody`, `AccessTokenBody`), `FacultyRepo(Impl)`, `UserRepo(Impl)`, `BookmarkRepository`, Hilt modules, `Constants` |

The package root is `` `in` `` (a Kotlin keyword, hence backticks). detekt's package-naming rules are
disabled for this reason.

## Layers and data flow

```
Composable ──event──▶ ViewModel.uiListener(Event)
    ▲                       │
    │ StateFlow<UiState<T>> │ repo call (suspend → Flow<ResponseState<T>> or Flow<PagingData<T>>)
    │                       ▼
    └──── toUiState() ◀── Repository ──▶ Retrofit service ──▶ v1 API
```

- **Events:** each feature has a sealed `*Event` class; screens call `viewModel::uiListener`.
- **State:** ViewModels expose `StateFlow<UiState<T>>` (single calls) or `StateFlow<PagingData<T>>`.
- `NetworkUtil.getFlowState { … }` wraps a call: emits `Loading`, maps the body `status` via
  `checkApiResponseStatusCode()`, and maps exceptions (`IOException`/timeout/Firebase network → `NoInternet`,
  HTTP 502/512 → "server under maintenance", else `Failed`).
- `ResponseState.toUiState()` converts to the UI type; `HandleUiState` / `HandlePagingData` in
  `core:design` render loading / error / empty / content.

### Status codes (v1)

The v1 API returns HTTP 200 for almost everything with a `status` field in the body
(`CustomResponse { status, data, message }`). See `NetworkStatusCodes`:

| Body `status` | Meaning | Maps to |
|---------------|---------|---------|
| 200 / 201 / 202 / 203 | OK / created / deleted / updated | `Success` |
| 204 / 205 / 206 | user / review / faculty not found | `NoDataFound` |
| 404 | internal server error (sic) | `InternalServerError` |
| other | — | `Failed(message)` |

### Navigation

- `MainNavGraph`: start = home if `FirebaseAuth.currentUser != null`, else auth.
- `HomeNavGraph`: `AppScaffold` + floating bottom bar with 4 tabs — **Home** (faculty), **History**,
  **Bookmark**, **Profile**. String routes; each tab saves/restores state.
- Values are passed between destinations through `SavedStateHandle` keys: `selected_faculty_id`
  (bookmark → faculty detail) and `editing_review` (history → write review).
- `review` destinations share one `FacultyViewModel` scoped to the `review-root-route` graph
  (`getViewModel` helper).

### Networking details

- Base URL from `local.properties` `BASE_URL` → `BuildConfig.BASE_URL`.
- OkHttp: 60 s timeouts (Render free-tier cold starts), `version: <versionName>` header on every request
  (the server can reject old versions), `HttpLoggingInterceptor` at `BODY`.
- Gson: `UPPER_CAMEL_CASE` field naming — every DTO field needs `@SerializedName` or it won't map.
- Auth header: `Bearer <Firebase ID token>`, read with `getIdToken(false)` when a repository call starts.
- Paging: page-number based, 0-indexed, `limit = 10`, prefetch distance 5.

### Local storage

- Bookmarks: `SharedPreferences("kritique_bookmarks")`, key `bookmarked_faculties`, a JSON array of full
  `RemoteFaculty` snapshots. Device-only on `master`.
- Nothing else is persisted; all other screens load from the network.

## Endpoints used (v1)

| App call | Method + path | Body / query |
|----------|---------------|--------------|
| `loginUser` | `POST /authenticate` | `{ token }` — creates the user on first sign-in |
| `getUserData` | `POST /authenticate` | `{ token }` — returns `RemoteUser` |
| `deleteUserData` | `DELETE /authenticate/{uid}` | auth header |
| `getFacultyList` | `GET /faculties` | `limit`, `page` |
| `getTeacherByName` | `GET /faculties/` | `name`, `limit`, `page` |
| `getFacultyById` | `GET /faculties/{id}` | — |
| `getFacultyReviewData` | `GET /reviews/{facultyId}` | `limit`, `page` |
| `getReviewHistory` | `GET /reviews/{uid}/history` | `limit`, `page` |
| `postUserReview` | `POST /reviews` | `{ createdBy, createdFor, rating, feedback }` |
| `deleteUserReview` | `DELETE /reviews/{id}` | — |

## Known defects and risks (tracked)

| Issue | Problem |
|-------|---------|
| #129 | `HttpLoggingInterceptor` at `BODY` in release builds logs Bearer tokens and review text. |
| #130 | Paging captures the token once per `Pager` (stale after ~1 h); `getRefreshKey` returns an item index, not a page; `data!!` crashes on successful null data. |
| #131 | Editing a review = DELETE then POST; if the POST fails the review is lost. |
| #128 | Bookmark server sync (in progress on a feature branch) uses `@DELETE` with `@Body`, which Retrofit rejects. |
| #132 | "Not able to login" reports (#109). |
| — | `findSemester` assumes the email starts with a 2-digit year (KIIT roll numbers); it throws on other formats. Removed with multi-university (v3 drops the semester row or sources it from the server). |
| — | `getUserUid()` / `getUserToken()` return placeholder strings ("Invalid Uid", "No Token Found") instead of failing. |
| — | The client sends `createdBy: uid` in review bodies; v2 takes identity from the token (constitution 3.2). |
| — | Cyberpunk / among-us visuals are being removed in the design revamp (#151). |
