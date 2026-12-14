---
id: 0005
title: Review history
status: Implemented
owners: ["@harshkumarsingh12"]
issues: ["#157"]
requirements: ["REQ-REV-006", "REQ-REV-007"]
platforms: [android]
supersedes: null
superseded_by: null
updated: 2026-12-15
---

# 0005 — Review history

> As-is baseline for v2.0.0. v3 changes: redesign inside Profile/History (#157).

## 1. Summary

The History tab lists the signed-in user's own reviews, newest first, with edit and delete.

## 4. Behaviour

1. Loads `GET /reviews/{uid}/history?limit=10&page=…` (paged). Each item has the faculty
   (`createdFor`), rating, feedback and date.
2. **Edit** → opens spec 0004 in edit mode with the review.
3. **Delete** → confirmation dialog → `DELETE /reviews/{id}` → delete animation → list refreshes.

## 5. UI states

Loading skeleton · list · empty ("no reviews yet") · error + retry · no internet.

## 10. Acceptance criteria (as built)

- **AC-0005-1** — Given the user has posted reviews, when History opens, then all their reviews are listed (paged).
- **AC-0005-2** — Given the user confirms delete, then the review disappears from History and from the faculty's detail page.
- **AC-0005-3** — Given the user cancels the dialog, then nothing is deleted.

## 11. Test plan

Manual today.
