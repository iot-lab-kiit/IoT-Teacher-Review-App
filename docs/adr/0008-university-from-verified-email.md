# ADR-0008: University resolved server-side from the verified email domain

- **Status:** Accepted
- **Date:** 2026-12-14
- **Related:** Kritique-Backend BE#45, BE#46; app #152

## Context

Multi-university support must stop users from reading or writing another university's data, and stop
non-students from posting.

## Decision

- Each university has a list of allowed email domains and sign-in providers.
- The backend derives the user's university from the Firebase token's **verified** email; the client
  never sends a university id for scoping.
- The app's university picker only chooses which providers/branding to show before sign-in; the server
  decides membership. A mismatch returns `403 UNIVERSITY_NOT_SUPPORTED`.

## Consequences

- Students with personal Gmail accounts can't use the app — intended.
- Changing a user's university requires signing in with a different email.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Client sends `universityId` | Trivially spoofable. |
| Manual verification (student ID upload) | Slow, privacy-invasive, needs staff. |
