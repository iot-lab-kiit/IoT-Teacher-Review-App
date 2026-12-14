---
id: 0006
title: Bookmarks
status: Implemented
owners: ["@harshkumarsingh12"]
issues: ["#128"]
requirements: ["REQ-FAC-008"]
platforms: [android]
supersedes: null
superseded_by: null
updated: 2026-12-15
---

# 0006 — Bookmarks

> As-is baseline for `master` (v2.0.0+). Bookmarks are **device-only**. Server sync is in progress on a
> feature branch (backend `/bookmark` routes exist; app bug #128). v3 moves storage to SQLDelight (#147).

## 1. Summary

Students save faculty to a Bookmarks tab for quick access.

## 4. Behaviour

1. Toggle from faculty detail (spec 0003). Adding puts the faculty at the top; toggling again removes it.
2. Storage: `BookmarkRepository` (singleton) keeps an in-memory `StateFlow<List<RemoteFaculty>>` as the
   source of truth and persists it as JSON in `SharedPreferences("kritique_bookmarks")` key
   `bookmarked_faculties`. Full faculty snapshots are stored, so the tab works offline but shows ratings
   as of the time of bookmarking.
3. The Bookmarks tab lists saved faculty; each has a remove button.
4. Tapping a bookmark navigates to the Home tab's faculty graph first, puts the id in
   `SavedStateHandle["selected_faculty_id"]`, then opens detail (so back returns to the list).
5. Empty state has an "Explore" action that switches to the Home tab.
6. Bookmarks are not cleared on sign out today (fixed by REQ-AUTH-005 in v3).

## 10. Acceptance criteria (as built)

- **AC-0006-1** — Given the user bookmarks a faculty, when they open the Bookmarks tab, then it's at the top.
- **AC-0006-2** — Given bookmarks exist, when the app restarts, then they're still there.
- **AC-0006-3** — Given the user taps a bookmark, then faculty detail opens, and back returns to the faculty list.

## 11. Test plan

Manual today.
