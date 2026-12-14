# Target architecture — v3 (KMP + native UI)

Where the app is going. New code moves toward this. The decisions behind it are in
[docs/adr/](../../docs/adr/); change this file only with a new ADR.

## Overview

```
┌──────────────── Android app (Compose) ────────────────┐   ┌──────── iOS app (SwiftUI) ────────┐
│ screens, navigation, design system (core:design),     │   │ views, navigation, design system,  │
│ Firebase SDKs, AndroidTokenProvider                   │   │ Firebase SDKs, IosTokenProvider    │
└──────────────────────────┬────────────────────────────┘   └────────────────┬──────────────────┘
                           │  Kotlin API                         Swift API (via SKIE)
┌──────────────────────────▼───────────────────────────────────────────────────▼─────────────────┐
│                                   shared (Kotlin Multiplatform)                                  │
│  presentation: ViewModels (androidx.lifecycle KMP) exposing StateFlow<ScreenState>              │
│  domain:       models, use cases where logic is non-trivial, Result/AppError                     │
│  data:         repositories ─▶ Ktor API client (v2 OpenAPI) + SQLDelight cache + paging          │
│  platform:     TokenProvider, AppCheckProvider, AnalyticsSink, CrashReporter (expect/interfaces) │
└──────────────────────────────────────────────┬──────────────────────────────────────────────────┘
                                               │ HTTPS, Bearer ID token + App Check
                                   Cloudflare Workers v2 API (/v2)
```

## Modules (target)

| Module | Targets | Contents |
|--------|---------|----------|
| `shared` | android, iosArm64, iosSimulatorArm64 | Everything below the UI. Split into packages `domain`, `data`, `presentation`, `platform` (one module until build times say otherwise). |
| `androidApp` (today `app`) | Android | Activity, navigation, Koin Android start, platform implementations. |
| `feature/*` (today `auth`, `review`, `history`, `profile`) | Android | Compose screens per feature, using shared ViewModels. |
| `core:design` | Android | Design tokens + components ([design-system.md](../conventions/design-system.md)). |
| `iosApp` | iOS | Xcode project, SwiftUI screens, SwiftUI design system, Firebase iOS SDK. |
| `build-logic` | — | Gradle convention plugins (KMP library, Android feature, detekt). |

`data` and `core:network` are deleted once `shared` replaces them (#148).

## Libraries (decided)

| Concern | Choice | ADR |
|---------|--------|-----|
| Cross-platform | KMP shared logic, native UI (Compose / SwiftUI) | 0002 |
| DI | Koin (shared + Android); Swift gets objects via a small `KoinHelper` | 0003 |
| HTTP + JSON | Ktor client + kotlinx.serialization (OkHttp engine on Android, Darwin on iOS) | 0004 |
| Local cache | SQLDelight | 0005 |
| Paging | `androidx.paging` common (KMP); Swift consumes pages via a shared adapter | 0004 |
| ViewModels | `androidx.lifecycle:lifecycle-viewmodel` (KMP) | 0002 |
| Swift interop | SKIE (Flows → AsyncSequence, suspend → async, sealed → enums) | 0002 |
| Auth | Native Firebase SDK on each platform behind `TokenProvider` | 0009 |
| Crash | Crashlytics (+ CrashKiOS for Kotlin crashes on iOS) | — |
| Dates | kotlinx-datetime | — |

## Key contracts

### TokenProvider

```kotlin
interface TokenProvider {
    /** Fresh Firebase ID token. Refreshes when < 5 min of validity is left. Throws NotSignedIn. */
    suspend fun idToken(forceRefresh: Boolean = false): String
}
```

The Ktor auth plugin calls it **per request** (fixes the stale-token bug, #130). On HTTP 401 it retries
once with `forceRefresh = true`, then signs the user out.

### Errors

```kotlin
sealed interface AppError {
    data object Offline : AppError                       // no connectivity / timeout
    data object Unauthorized : AppError                  // 401 after refresh → sign out
    data object Forbidden : AppError                     // 403, e.g. university not supported
    data object NotFound : AppError
    data class Conflict(val code: String) : AppError     // 409, e.g. ALREADY_REVIEWED
    data class Validation(val fields: Map<String, String>) : AppError // 400/422
    data class RateLimited(val retryAfterSec: Int?) : AppError        // 429
    data object UpdateRequired : AppError                // 426 / Remote Config
    data class Server(val requestId: String?) : AppError // 5xx
    data class Unknown(val cause: Throwable) : AppError
}
```

Repositories return `Result<T, AppError>`-style values (or throw `AppException(AppError)` inside flows);
the HTTP-to-`AppError` mapping lives in one place in the API client
([api-contract.md](api-contract.md)). User-facing copy for each error lives in the design system.

### Screen state

Each screen has one immutable state object; ViewModels expose `StateFlow<XState>` and accept
intent methods (`onVote(reviewId, value)`), not a generic event bus:

```kotlin
data class FacultyDetailState(
    val faculty: Faculty? = null,
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val sort: ReviewSort = ReviewSort.MostHelpful,
)
```

One-off effects (navigate, toast) go through a `Channel`-backed `Flow<Effect>`.

### Caching and offline

- SQLDelight tables mirror read models (faculty, review pages, bookmarks, own profile, drafts).
- Read path: emit cache → fetch → upsert → emit fresh (stale-while-revalidate).
- Writes are online-only, except drafts (local) and optimistic votes/bookmarks (rolled back on failure).
- Sign out wipes the database (`REQ-AUTH-005`).

### Navigation

- Android: Navigation Compose with **type-safe routes** (`@Serializable` route objects), no
  `SavedStateHandle` hand-offs between screens — pass ids, load from the repository/cache.
- iOS: `NavigationStack` with a typed path.
- Deep links: `https://<domain>/f/<facultyId>` → faculty detail (`REQ-FAC-009`).

### Platform services in shared code

`AnalyticsSink`, `CrashReporter`, `RemoteFlags`, `AppCheckProvider` are interfaces in `shared/platform`,
implemented natively and injected via Koin. Shared code never imports Firebase directly.

## Backend (context)

- v2: Cloudflare Workers + Hono + D1 (Drizzle), KV, Queues, Workers AI, R2; OpenAPI-first.
- The app talks only to `/v2` once the cutover (BE#71) is done; until then v1 code paths stay as-is.
- University is resolved on the server from the verified email domain (ADR-0008).

## Migration path

1. **K1 #139** create `shared` + convention plugins → **K2 #141** Ktor client → **K3 #142** repositories,
   `TokenProvider`, paging → **K4 #143** Koin → **K5 #144** ViewModels + SKIE → **K6 #147** SQLDelight →
   **K7 #148** Android switches over, delete `data`/`core:network` → **K8 #149** shared tests.
2. Feature work during migration targets the shared module as soon as K3 lands; don't add new Retrofit
   endpoints after that.
3. iOS (#145 onward) starts after K5.
