---
id: "0018"
title: Offline faculty detail
status: In Progress
owners: []
issues: ["#212", "#147"]
requirements: ["REQ-NFR-008", "REQ-FAC-003"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0018 — Offline faculty detail

## 1. Scope

After one successful visit, a faculty member's detail opens offline and refreshes when online. This
implements the stale-while-revalidate read path from the
[target architecture](../architecture/target.md#caching-and-offline) and
[ADR-0005](../../docs/adr/0005-sqldelight-local-cache.md) for the `getFaculty` read in
[0013](0013-shared-faculty-reads.md), using the storage from [0010](0010-shared-storage-foundation.md).
The detail screen moves onto it in #214. Reviews on the detail screen are not cached in this slice.

## 2. Read path

`FacultyDetailRepository.faculty(facultyId)` returns a `Flow<FacultyDetail>`. Each collection:

1. Emits the stored detail as `Content(refreshing = true)`, or `Loading` if nothing is stored.
2. Fetches `GET /v2/faculty/{facultyId}`.
3. On success, stores the detail and emits `Content(refreshing = false)`.
4. On failure, emits the stored detail as `Content(refreshing = false, refreshError = error)`, or
   `Failed(error)` if nothing is stored. `refreshError = Offline` drives the offline banner.
5. On 404, removes the stored detail and emits `Failed(NotFound)`, so a deleted faculty member
   isn't shown offline later.

## 3. Storage

- Schema 3 (`2.sqm`) adds the detail columns to `faculty_cache` with `ADD COLUMN` only, which works
  on Android API 26. Writes use `INSERT OR REPLACE`, because UPSERT needs SQLite 3.24.
- A row counts as offline detail only when its rating and rating count are stored. Name-only rows
  from schema 2 stay hidden until the next successful fetch.
- `has_criteria` keeps "no criteria averages" apart from "criteria averages with empty scores".
- Bookmarks are separate rows, so storing or removing a detail never changes bookmarks.
- Faculty detail is public university data, not personal data. Sign out wipes the database
  (REQ-AUTH-005, #216).

## 4. Acceptance criteria

- **AC-0018-1** — Given nothing stored, when the detail is opened online, then `Loading` and the
  fresh detail are emitted and the detail is stored.
- **AC-0018-2** — Given one successful visit, when the detail is opened offline (also after the
  database is reopened), then the stored detail is shown with `refreshError = Offline`.
- **AC-0018-3** — Given a stored detail, when it is opened online, then the stored detail shows
  first and is replaced by the fresh one, which is stored.
- **AC-0018-4** — Given nothing stored, when the detail is opened offline, then `Failed(Offline)` is
  emitted.
- **AC-0018-5** — Given a stored detail, when the fetch returns 404, then the stored detail is
  removed and `Failed(NotFound)` is emitted.
- **AC-0018-6** — Given a schema 2 database with a name-only faculty row and bookmarks, when it is
  opened, then it migrates to schema 3, keeps the row and the bookmarks, and doesn't treat the row
  as offline detail.

## 5. Test plan

| AC | Test type | Location / name |
|----|-----------|-----------------|
| AC-0018-1 to 5 | Common unit (Android host and iOS simulator) | `shared/src/commonTest/.../data/faculty/FacultyDetailRepositoryTest.kt` |
| AC-0018-6 | Common unit | `shared/src/commonTest/.../storage/StorageTest.kt` |

## 6. Out of scope

- Caching faculty lists, search results and review pages.
- The offline banner and detail screen (#214). The Koin binding is added with the screen.

## 7. Implementation

- #212
