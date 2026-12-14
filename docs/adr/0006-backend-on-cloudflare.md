# ADR-0006: Backend v2 on Cloudflare, OpenAPI-first

- **Status:** Accepted
- **Date:** 2026-12-15
- **Related:** Kritique-Backend epics BE#20–BE#24, cutover BE#71

## Context

v1 (Express + MongoDB on Render's free tier) has cold starts of 30–60 s, uses non-standard status codes,
and won't scale to the multi-university target (200k users, 500 rps peaks). A self-hosted Docker Compose
server was considered and rejected (single point of failure, ops burden on volunteers).

## Decision

- v2 runs entirely on Cloudflare: Workers + Hono, D1 (Drizzle), KV, Queues, Cron Triggers, Workers AI
  (moderation + summaries), R2, Pages + Access for the admin dashboard.
- The OpenAPI document in Kritique-Backend is the contract; the app builds against its Prism mock.
- v1 keeps serving KIIT until the data migration and cutover (BE#71).

## Consequences (for the app)

- New code targets `/v2` shapes (real HTTP codes, error envelope, cursor paging).
- No cold starts → OkHttp's 60 s timeouts can drop to normal values after cutover.
- Force update via Remote Config is needed at cutover to retire v1 clients.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Self-hosted Compose on a personal server | Single point of failure; volunteer ops burden. |
| Stay on Render + MongoDB | Cold starts, cost at scale, weak scoping guarantees. |
| Workers + Neon Postgres | Viable; D1 keeps everything in one platform and is cheaper at our size. |
