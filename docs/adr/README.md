# Architecture decision records

An ADR records one significant decision: the context, what we chose, and what it costs us. ADRs are
immutable once `Accepted`; to change a decision, write a new ADR that supersedes the old one.

Write an ADR when you add a library or framework, change module structure, pick a platform/infra
service, or change a cross-cutting pattern (errors, state, navigation, auth). Copy
[_TEMPLATE.md](_TEMPLATE.md), take the next number, open it as its own PR (or together with the spec
that needs it).

| ADR | Decision | Status |
|-----|----------|--------|
| [0001](0001-record-architecture-decisions.md) | Record decisions as ADRs; spec-driven development | Accepted |
| [0002](0002-kmp-shared-logic-native-ui.md) | Kotlin Multiplatform for logic, native UI (Compose / SwiftUI) | Accepted |
| [0003](0003-koin-for-di.md) | Koin replaces Hilt | Accepted |
| [0004](0004-ktor-and-kotlinx-serialization.md) | Ktor + kotlinx.serialization replace Retrofit + Gson | Accepted |
| [0005](0005-sqldelight-local-cache.md) | SQLDelight for local cache and drafts | Accepted |
| [0006](0006-backend-on-cloudflare.md) | Backend v2 on Cloudflare (Workers + D1), OpenAPI-first | Accepted |
| [0007](0007-trunk-based-development.md) | Trunk-based development with squash merges and CI gates | Accepted |
| [0008](0008-university-from-verified-email.md) | University resolved server-side from the verified email domain | Accepted |
| [0009](0009-firebase-auth-google-microsoft.md) | Firebase Auth with Google + Microsoft; native SDKs behind TokenProvider | Accepted |
