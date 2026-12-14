---
id: 0002
title: Faculty list and search
status: Implemented
owners: ["@harshkumarsingh12"]
issues: ["#154", "Kritique-Backend#67"]
requirements: ["REQ-FAC-001", "REQ-FAC-002"]
platforms: [android]
supersedes: null
superseded_by: null
updated: 2026-12-15
---

# 0002 — Faculty list and search

> As-is baseline for v2.0.0. v3 changes: redesigned list (#154), typo-tolerant search on D1 FTS5
> (BE#67), filters/sort (#169, new spec).

## 1. Summary

The Home tab lists all faculty, paginated, with a search bar that filters by name.

## 4. Behaviour

1. On first composition, `FacultyEvent.FetchFacultyList` loads `GET /faculties?limit=10&page=0..n`
   (page numbers 0-based, prefetch distance 5).
2. Search bar:
   - Typing **3 or more characters** runs `FetchFacultyByName(query)` → `GET /faculties/?name=…` (paged).
   - Pressing search runs it for any length.
   - Clearing the text (empty) or tapping clear reloads the full list.
3. Tapping a faculty sets the selected id in the shared `FacultyViewModel` and opens detail (spec 0003).

Each row shows: photo (`photoUrl`, letter avatar fallback), name, average rating (`avgRating`), number of
ratings (`totalRatings`), experience when present.

## 5. UI states

Rendered by `HandlePagingData`:

| State | Shown |
|-------|-------|
| First load | Skeleton/shimmer |
| Content | List |
| Empty (status 206 / no items) | Empty animation |
| Error | Error animation + retry |
| No internet | Internet-error animation + retry |

## 6. API

| Call | Notes |
|------|-------|
| `GET /faculties?limit&page` | Body `status` 200 → page; 206 → empty |
| `GET /faculties/?name&limit&page` | Same; server does a substring match |

## 10. Acceptance criteria (as built)

- **AC-0002-1** — Given the Home tab opens, then the first 10 faculty appear and more load while scrolling.
- **AC-0002-2** — Given the user types "sha", then only faculty whose names match are listed.
- **AC-0002-3** — Given the user types 1–2 characters, then the list doesn't change until they press search.
- **AC-0002-4** — Given the user clears the query, then the full list returns.

## 11. Test plan

Manual today.

## 12. Out of scope

Filters, sort, typo tolerance, offline cache — v3 specs.
