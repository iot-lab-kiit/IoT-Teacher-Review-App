---
id: 0003
title: Faculty detail and reviews
status: Implemented
owners: ["@harshkumarsingh12"]
issues: ["#155"]
requirements: ["REQ-FAC-003"]
platforms: [android]
supersedes: null
superseded_by: null
updated: 2026-12-15
---

# 0003 — Faculty detail and reviews

> As-is baseline for v2.0.0. v3 changes: redesign (#155), rating breakdown (#168), votes (0008),
> replies (#164), report/block (#165/#166), AI summary (#171).

## 1. Summary

Shows one faculty's profile and rating, the list of reviews (anonymous), a bookmark toggle and a button
to write a review.

## 4. Behaviour

1. Entered from the list (selected id already set in `FacultyViewModel`) or from Bookmarks (id passed via
   `SavedStateHandle["selected_faculty_id"]` on the `review-root-route` entry, then removed).
2. On composition, `GetFacultyDetails` loads in parallel:
   - `GET /faculties/{id}` → header (photo, name, experience, average rating, count).
   - `GET /reviews/{id}?limit=10&page=…` → paginated reviews.
3. Each review card shows the reviewer's **anonymous name** (`createdBy.anon_name`; placeholder
   "Reviewer Name" if missing), rating, feedback and date (`createdAt`).
4. Bookmark icon reflects `BookmarkViewModel.bookmarkedIds` live; tapping toggles it (spec 0006).
5. A floating "write review" button (extended while scrolling up) opens spec 0004.
6. Back returns to the previous tab state.

## 5. UI states

| Part | Loading | Error | Empty |
|------|---------|-------|-------|
| Header | Shimmer | Error screen with "Try again" → `GetFacultyDetails` | — |
| Reviews | Review skeletons | Paging error + retry | "No reviews yet" animation |

## 10. Acceptance criteria (as built)

- **AC-0003-1** — Given a faculty with reviews, when detail opens, then the header and the first page of
  reviews show, and more load on scroll.
- **AC-0003-2** — Given a review, then only the anonymous name identifies its author.
- **AC-0003-3** — Given the user taps bookmark, then the icon changes immediately and the faculty appears in
  the Bookmarks tab.

## 11. Test plan

Manual today.
