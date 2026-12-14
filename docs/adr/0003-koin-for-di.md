# ADR-0003: Koin replaces Hilt

- **Status:** Accepted
- **Date:** 2026-12-14
- **Related:** #143

## Context

Hilt (Dagger) is Android/JVM-only and can't be used in `commonMain`.

## Decision

Use Koin in `shared` and in the Android app. iOS obtains shared objects through a small `KoinHelper`
exposing factory functions to Swift.

## Consequences

- Runtime (not compile-time) graph validation — add a `checkModules`/`verify()` unit test.
- Hilt annotations are removed module by module during the migration.

## Alternatives considered

| Option | Why not |
|--------|---------|
| kotlin-inject | Compile-time safety, but smaller ecosystem and more setup for the team. |
| Manual DI | Fine for small graphs; ours spans many modules and platforms. |
