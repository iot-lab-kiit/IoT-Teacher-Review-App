# ADR-0009: Firebase Auth with Google + Microsoft; native SDKs behind TokenProvider

- **Status:** Accepted
- **Date:** 2026-12-14
- **Related:** #160, #182, Kritique-Backend BE#47

## Context

Universities use either Google Workspace or Microsoft 365 for student email. The backend needs one
verifiable token format.

## Decision

- Firebase Auth with the Google and Microsoft (`microsoft.com` OAuth) providers on both platforms.
- Each platform uses the native Firebase SDK; shared code depends only on the `TokenProvider` interface.
- Sign in with Apple is not offered: App Store guideline 4.8 exempts apps that sign in with an
  education/enterprise account.

## Consequences

- Two native auth integrations to maintain.
- If Apple review disputes the 4.8 exemption, add Sign in with Apple (new ADR).

## Alternatives considered

| Option | Why not |
|--------|---------|
| GitLive Firebase KMP wrapper | Extra dependency layer; native SDKs are better supported. |
| Custom OAuth on the backend | More security surface; Firebase already verifies providers. |
