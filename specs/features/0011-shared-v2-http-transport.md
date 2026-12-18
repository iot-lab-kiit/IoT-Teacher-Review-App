---
id: "0011"
title: Shared v2 HTTP transport
status: Implemented
owners: []
issues: ["#234", "#141", "#204", "#205", "#221", "Kritique-Backend#26"]
requirements: ["REQ-AUTH-004", "REQ-NFR-007"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0011 — Shared v2 HTTP transport

## 1. Summary

Use one shared Ktor client policy for Android and iOS so requests have consistent serialization, error mapping, authentication and retry behavior. [ADR-0004](../../docs/adr/0004-ktor-and-kotlinx-serialization.md), the [target architecture](../architecture/target.md) and the [API contract](../architecture/api-contract.md) govern the transport. The [published OpenAPI document](https://github.com/iot-lab-kiit/Kritique-Backend/blob/main/openapi/v2.yaml) defines operations, security requirements, response shapes and examples.

## 2. Scope and requirements

| Issue or requirement | Behavior in this spec |
| --- | --- |
| #204 | Ktor engines, client configuration, JSON, timeouts and v2 error mapping. |
| #205 / `REQ-AUTH-004` | Resolve the active token before protected sends, coordinate refresh and bounded retries, and restrict debug logging. |
| `REQ-NFR-007` | Keep tokens and personal content out of HTTP logs and crash diagnostics. |
| #221 | Implements the Android Firebase adapter and defines the Swift injection boundary after #205. |

The [sign-in spec](0001-sign-in.md) describes the Android session flow. The transport consumes that session through the token provider. App Check acquisition and enforcement are tracked in #176 and its backend dependency.

## 3. Client and responses (#204)

- Use a shared Ktor client with OkHttp on Android and Darwin on iOS. Inject the environment's HTTPS v2 base URL and request metadata. Resolve resource requests with exactly one `/v2` prefix. Resolve the OpenAPI's `/healthz` and `/readyz` probes at the same origin's root. Only local Prism validation may use a loopback HTTP URL in a test configuration. Do not automatically follow redirects or forward credentials to another origin.
- Set `X-App-Version`, `X-Platform` and `Accept-Language` from platform-supplied values per the API contract. An optional client-generated `X-Request-Id` is opaque and stable across attempts of one logical request. `X-Firebase-AppCheck` injection remains in #176. The backend returns `403 APP_CHECK_FAILED` for rejected attestation, which maps to `Forbidden` without bearer refresh or session invalidation.
- Use kotlinx.serialization with `ignoreUnknownKeys = true` and `explicitNulls = false`. DTOs consume the published OpenAPI shapes, preserve opaque IDs and tolerate new enum values. Decode a successful resource only when the operation declares a body. A 204 response succeeds without JSON decoding.
- Map errors in one place using the [HTTP-to-AppError table](../architecture/api-contract.md#http--apperror-single-mapping-in-the-shared-api-client). Use the actual HTTP status to select the category and the contract's machine fields to refine it. Use `Unknown` with a sanitized cause for malformed success bodies and unrecognized statuses. For malformed error bodies, retain the mapped status where possible, use empty validation fields or a nullable request ID where applicable, and use `Unknown` when a required machine code is missing. Never expose raw bodies, server prose or exception text to the UI or logs.
- Default to a configurable 10-second deadline per HTTP attempt and a 30-second deadline for the logical request. The logical deadline starts before credential lookup and includes backoff and replays. Either timeout maps to `Offline`. An attempt timeout may enter the transport retry policy while time remains. The logical deadline ends the operation and prevents any further send. External coroutine cancellation propagates immediately and cannot trigger a retry, sign-out or error report. Tests control time rather than relying on elapsed wall clock.

## 4. Authentication and recovery (#205)

- Choose bearer requirements from OpenAPI operation security. Public operations do not call `TokenProvider` or attach bearer auth. Before each ordinary send of a protected operation, call the injected `TokenProvider.idToken(forceRefresh = false)`. Attach the token only to that request; never cache it in shared credentials or set it as a global header. The provider owns active-account selection and refresh when token validity is below the target architecture's five-minute threshold. A session-scoped repository may provide its expected session for the first protected send, and the same check applies to later attempts.
- A signed-out result ends the request before a network send. Return `Unauthorized` for an absent or rejected session. A transient refresh or lookup failure maps to `Offline` when it is a network failure and otherwise to the applicable sanitized error. A transient error does not sign the user out. The caller's session owner handles terminal authentication invalidation for the affected session; shared transport does not call Firebase, own navigation or trigger sign-out on public responses.
- On a protected GET, PUT or DELETE that returns `401 UNAUTHORIZED`, force-refresh once and replay at most once with the result of `idToken(forceRefresh = true)`. A further 401 ends the request with `Unauthorized` and signals terminal session rejection to its owner. The OpenAPI provides no POST or PATCH replay guarantee after 401. Surface the original 401 for those methods without replay or treating the session as terminal based on that response alone. If the caller initiates another request, the normal token lookup applies.
- A request can return `AppError.Unauthorized` without ending the session. Send terminal session rejection through a separate, injected notification for the session that supplied credentials. The session owner clears that session only if it is still active. The transport emits this notification once when an authenticated replay returns a second 401. A public or unreplayed 401, a transient provider failure, and an App Check error do not emit it.
- Use the API contract's transport retry policy for GET, PUT and DELETE. Retry `Offline` and 5xx at most twice after the initial attempt, waiting 0.5 seconds then 1.5 seconds. Honor the same total deadline for all attempts. Keep the transport retry counter and the single auth replay counter for the logical request so neither resets the other. This allows at most four sends across both policies. Other HTTP responses and parsing failures do not enter the transport retry policy. Engine or client defaults must not add hidden retries beyond the chosen limits.
- Map 429 to `RateLimited`. Read a nonnegative integer `Retry-After` in seconds, as published in OpenAPI. Treat a missing, malformed or out-of-range header as an unknown delay. The caller uses the delay to re-enable the action. The transport does not resend on 429.

## 5. Privacy and diagnostics

- The native SDK manages the credential. The transport holds it in memory only for the request. It does not persist tokens, collect new personal data or add analytics events.
- Debug HTTP logging is limited to method, a route template without opaque IDs or query values, and status. Release has no HTTP logging. Do not emit headers, tokens, raw URLs, bodies, search terms, server messages or raw exception details. Verify this with a recording logger and synthetic values for each sensitive field.
- A terminal 5xx may produce a sanitized non-fatal diagnostic through the existing crash-reporting boundary with the backend request ID when available. Keep Crashlytics and other platform SDK wiring outside the transport.

## 6. API and dependency sequence

Use the [reviewed OpenAPI and examples](https://github.com/iot-lab-kiit/Kritique-Backend/blob/main/openapi/v2.yaml) and the [Prism quick start](https://github.com/iot-lab-kiit/Kritique-Backend/blob/main/README.md) from merged Backend [PR #72](https://github.com/iot-lab-kiit/Kritique-Backend/pull/72). For transport tests, use `listUniversities` for public requests, `getMe` for protected JSON and auth failures, and `deleteBookmark` for a documented empty response. Feature repositories select their own operation IDs in the applicable specs.

#204 requires an approved spec, #202 and Backend #26. #205 follows #204. #221 then supplies the Android adapter and Swift injection boundary. No production feature or traffic cutover is part of these slices.

### Native credentials (#221)

Create one `AndroidFirebaseSessionOwner` for the app's `FirebaseAuth` instance and inject its token provider
through `V2Auth`. Route sign-in and reauthentication through `updateSignIn` and sign-out through `signOut`.
A successful sign-in rotates the session identity even when Firebase reuses the same user object. The provider
resolves the active user for each lookup and refreshes tokens with under five minutes of validity.

On Android, an in-flight Firebase token task can have session side effects before it completes. The owner
holds the session gate until the SDK task completes, even when a transport caller stops waiting. Session
changes and terminal rejection share that gate. Before enabling this binding, route any remaining native
Firebase token lookups for the same auth instance through the owner or retire those paths. Firebase owns
token storage.

For #182, Swift supplies a native implementation of the exported `TokenProvider` protocol and a
`SessionRejectionHandler` when the iOS app creates `V2Auth`. The generated Swift protocol exposes
`idToken(forceRefresh:expectedSession:completionHandler:)`. The provider associates a new `TokenSession`
with each sign-in, even when the same account signs in again. It checks `expectedSession` before refreshing
and checks the active session again before returning the token. It completes lookup with
`TokenLookupAvailable(session:token:)` or with the typed result for an absent session (`SignedOut`),
a connectivity failure (`Offline`), or another transient failure (`Unavailable`).

The native owner serializes rejection handling with its session transitions and clears only the active
generation named in the notification. Android callers use the owner's `rejectIfCurrent` so the active-session
check and Firebase sign-out run together after any in-flight task.

## 7. Acceptance criteria and test plan

| Criterion | Issue | Evidence |
| --- | --- | --- |
| AC-0011-1 | #204 | With `MockEngine`, decode a backend-authored success fixture with an extra field, tolerate an unknown enum value where applicable and accept a 204 with no body. Verify v2 URL scoping and contract metadata. Compile both real engine bindings. |
| AC-0011-2 | #204 | Table-driven `MockEngine` tests exercise the contract's status mappings and safe fallbacks for missing or malformed fields, plus `Offline` on attempt and logical deadlines and propagation of caller cancellation. Verify the contract example through Prism. |
| AC-0011-3 | #205 | With a recording fake token provider, verify public requests skip bearer lookup, protected requests acquire a fresh token on each ordinary send, and a signed-out caller cannot send a protected request. |
| AC-0011-4 | #205 | Verify sequence, delay and call counts for refresh success, repeated 401, failed refresh, transient errors, exhausted retry budget, 429 and cancellation during backoff. Verify a POST/PATCH 401 sends once without a terminal notification, a `403 APP_CHECK_FAILED` triggers no refresh, a second 401 after replay signals terminal rejection once, and combined attempts stay within four sends and the logical deadline. |
| AC-0011-5 | #205 | Debug logs contain only method, safe route template and status. Release emits no HTTP log. Sentinel credentials, identifiers, queries, bodies, server messages and exception text appear in neither mode. |
| AC-0011-6 | #221 | Fake Android accounts cover signed-out lookup, expiry-based refresh, session replacement and cancellation while an SDK task is still pending. Launch an Android debug build with the CI configuration and typecheck a Swift conformer against the built XCFramework. |

## 8. Data and state

The shared layer adds transport configuration, transient request policy state and the centrally mapped `AppError` contract. Feature specs define repository behavior and cached offline presentation.

## 9. Rollout and implementation

Build and validate against fixtures and Prism first. Register Android and iOS platform bindings as their tracked integration slices land. The legacy Android client remains active until the corresponding feature cutovers. Transport setup shipped in [PR #241](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/pull/241). [#205](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/issues/205) tracks shared authentication, recovery and logging. [#221](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/issues/221) tracks the native credential bindings.
