---
id: "0013"
title: Shared faculty reads and cursor paging
status: Implemented
owners: []
issues: ["#206", "#142", "Kritique-Backend#26"]
requirements: ["REQ-FAC-001", "REQ-FAC-002", "REQ-FAC-003"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-18
---

# 0013 — Shared faculty reads and cursor paging

## 1. Scope

Implement the network read model and paging for the existing faculty directory and faculty header.
The user-facing flows are specified in [0002](0002-faculty-list-and-search.md) and
[0003](0003-faculty-detail.md). The shared implementation follows
[ADR-0004](../../docs/adr/0004-ktor-and-kotlinx-serialization.md),
the [API contract](../architecture/api-contract.md) and [transport spec 0011](0011-shared-v2-http-transport.md).

## 2. Read contract

- Use the published OpenAPI operations [listFaculty, searchFaculty and getFaculty](https://github.com/iot-lab-kiit/Kritique-Backend/blob/main/openapi/v2.yaml).
  All require the active user's credentials and use the transport's existing typed errors and recovery.
  University selection remains a server responsibility.
- The shared faculty model carries the contract's opaque ID, name, nullable department and photo URL,
  optional experience, average rating, rating count and optional per-criterion averages. Preserve
  nullable fields and missing optional averages. Ignore additional response fields.
- Expose direct list and search page reads, and a detail read by opaque faculty ID. Page reads accept
  an optional opaque cursor and a limit in the contract's range of 1–50 (default 20). Omit cursor on the
  first page. A search sends the supplied nonblank query as the encoded `q` parameter.
- Expose forward-only AndroidX Paging 3 common paging for the same operations. Each paging source is
  associated with its own query. An absent or blank query selects the list. A refresh starts with no
  cursor and a new source is available for invalidation or a changed query. The feature owner discards
  paging data and sources when the active sign-in changes.
- Disable placeholders. Use a 20-item page size and clamp requested load sizes to the API maximum of 50.
  A page's `nextCursor` is its next key, and only a null next cursor means end-of-list. There is no
  previous key. Reject an empty or immediately repeated next cursor as a malformed response, with a
  sanitized error. Propagate coroutine cancellation. A paging error retains its typed `AppError`.

## 3. Acceptance tests

| ID | Verification |
| --- | --- |
| AC-0013-1 | MockEngine fixtures verify protected list and search requests, encoded query/cursor values, contract fields, optional fields and extra JSON. |
| AC-0013-2 | MockEngine fixtures verify an encoded detail path, successful faculty mapping and typed errors. |
| AC-0013-3 | PagingSource tests verify the initial load, next cursor, refresh with no cursor, search/list selection, end-of-list, requested limit and paging errors. Run on Android and iOS. |

## 4. Implementation boundaries

This slice implements the network data layer and pagination. Faculty detail caching and freshness follow
#212, review reads follow #207, and UI cutover, filters and sort follow their tracked feature work.
