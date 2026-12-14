# ADR-0005: SQLDelight for local cache and drafts

- **Status:** Accepted
- **Date:** 2026-12-14
- **Related:** #147, REQ-NFR-008, REQ-REV-008

## Context

Today only bookmarks are stored (SharedPreferences JSON). v3 needs offline reading, drafts and a cache
shared by Android and iOS.

## Decision

SQLDelight in `shared`, with typed queries and migrations. Stale-while-revalidate reads; database wiped on
sign out.

## Consequences

- Schema migrations (`.sqm`) are required for every change and tested.
- Existing SharedPreferences bookmarks are migrated once on first launch of v3.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Room KMP | Viable now, but SQLDelight is more mature on iOS and SQL-first suits the team. |
| DataStore / key-value | Not suited to queryable lists and paging. |
