# API contract

How the app consumes the backend. The **source of truth for every endpoint, field and error code is the
OpenAPI v2 document in Kritique-Backend** (BE#26). This file holds the rules both sides follow; it never
duplicates endpoint definitions.

## Contract-first workflow

1. Need a new endpoint or field? Open/extend a backend issue and change the OpenAPI document first
   (backend PR, reviewed by an app dev and a backend dev).
2. App devs build against the **Prism mock** of that document (`bun run mock` in Kritique-Backend,
   BE#34) while the backend implements it.
3. The feature spec links the OpenAPI operation ids it uses (e.g. `castReviewVote`).
4. Breaking changes are not allowed within `/v2`. Add fields; never rename or remove. A breaking change
   needs `/v3` and a sunset plan.

## Versions

| | v1 (live until cutover BE#71) | v2 (target) |
|---|---|---|
| Base | `BASE_URL` (Render) | `https://api.<domain>/v2` (`api-staging.<domain>` for staging) |
| Status | HTTP 200 + body `status` | Real HTTP status codes |
| Body | `{ status, data, message }` | Resource JSON on success; error envelope on failure |
| Identity | Client sends `createdBy`/uid | From the token only |
| Pagination | `page` + `limit` (0-based) | Cursor |

New app code MUST target v2 shapes behind the shared API client. v1 is touched only for bug fixes.

## Request rules (v2)

| Header | Value |
|--------|-------|
| `Authorization` | `Bearer <Firebase ID token>` — every endpoint except `GET /v2/universities` and health |
| `X-Firebase-AppCheck` | App Check token (enforced per environment, `REQ-PLT-004`) |
| `X-App-Version` | `versionName` (e.g. `3.0.0`) |
| `X-Platform` | `android` / `ios` |
| `X-Request-Id` | Optional client UUID; the server echoes or generates one |
| `Accept-Language` | Device locale (for server-generated copy) |

- JSON field names are `camelCase`. Ids are opaque strings (don't parse them).
- Timestamps are ISO-8601 UTC strings (`2026-12-15T10:20:30Z`); parse with kotlinx-datetime.
- Unknown JSON fields MUST be ignored by the client (`ignoreUnknownKeys = true`), so the server can add fields.
- Enums: the client MUST tolerate unknown values (map to an `Unknown` case), never crash.

## Responses

### Success

| Code | When |
|------|------|
| 200 | Read, or update returning the resource |
| 201 | Created; body is the resource |
| 204 | Deleted / no content |

### Error envelope

```json
{
  "error": {
    "code": "ALREADY_REVIEWED",
    "message": "You have already reviewed this faculty.",
    "fields": { "feedback": "TOO_SHORT" },
    "requestId": "8f1c..."
  }
}
```

- `code` is a stable `UPPER_SNAKE_CASE` machine code; the app switches on `code`, never on `message`.
- `message` is for logs/debugging; user-facing copy comes from the app's string resources keyed by `code`.
- Always include `requestId` in Crashlytics non-fatal logs for 5xx.

### HTTP → AppError (single mapping in the shared API client)

| HTTP | `AppError` | Client behaviour |
|------|-----------|------------------|
| no response / timeout | `Offline` | Show offline state; cached content if any |
| 400, 422 | `Validation(fields)` | Inline field errors |
| 401 | `Unauthorized` | Protected GET, PUT and DELETE may refresh and replay once. A second 401 on that replay signals terminal session rejection. POST and PATCH surface 401 without automatic replay. See [transport spec 0011](../features/0011-shared-v2-http-transport.md). |
| 403 | `Forbidden` | e.g. `UNIVERSITY_NOT_SUPPORTED`, `BANNED` — dedicated screen |
| 404 | `NotFound` | "No longer available" state |
| 409 | `Conflict(code)` | e.g. `ALREADY_REVIEWED` → open edit instead |
| 426 | `UpdateRequired` | Force-update screen |
| 429 | `RateLimited(retryAfter)` | "Slow down" message, disable the action for `Retry-After` |
| 5xx | `Server(requestId)` | Generic error + retry; non-fatal to Crashlytics |

## Pagination (v2)

```
GET /v2/faculty/{id}/reviews?limit=20&cursor=<opaque>&sort=helpful
→ 200 { "items": [...], "nextCursor": "abc" | null }
```

- `limit` default 20, max 50. `nextCursor = null` means the end.
- The cursor is opaque; never build or parse it.
- `PagingSource.getRefreshKey` returns `null` for cursor paging (restart from the top).

## Rate limits and retries

- The client retries **idempotent** requests (GET, PUT, DELETE) at most 2 times on `Offline`/5xx with
  exponential backoff (0.5 s, 1.5 s). Never auto-retry POST.
- Respect `Retry-After` on 429.

## Mocks and tests

- Shared tests use Ktor `MockEngine` with JSON fixtures copied from OpenAPI examples
  (`shared/src/commonTest/resources/fixtures/`).
- A contract test in the backend validates real responses against the OpenAPI document (BE#30); the app
  does not duplicate it.
