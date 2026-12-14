# ADR-0004: Ktor + kotlinx.serialization replace Retrofit + Gson

- **Status:** Accepted
- **Date:** 2026-12-14
- **Related:** #141, #142, [api-contract.md](../../specs/architecture/api-contract.md)

## Context

Retrofit and Gson are JVM-only. Gson is also reflection-based (fragile under R8, the
`UPPER_CAMEL_CASE` + `@SerializedName` setup is error-prone).

## Decision

- Ktor client (OkHttp engine on Android, Darwin on iOS) with plugins: auth (per-request token from
  `TokenProvider`, retry once on 401), timeouts, retry for idempotent calls, debug-only logging.
- kotlinx.serialization with `ignoreUnknownKeys = true`, `explicitNulls = false`.
- `androidx.paging` common for paging, cursor-based against v2.

## Consequences

- All DTOs rewritten as `@Serializable` classes matching OpenAPI.
- One place maps HTTP errors to `AppError`.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Keep Retrofit on Android, write Swift networking | Duplicated logic; violates ADR-0002. |
| OpenAPI codegen | Considered for later; generated KMP clients are uneven. Hand-written DTOs checked against fixtures for now. |
