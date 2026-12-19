---
id: "0021"
title: Review editing and history on shared state
status: In Progress
owners: []
issues: ["#215", "#144"]
requirements: ["REQ-REV-001", "REQ-REV-002", "REQ-REV-005", "REQ-REV-006", "REQ-REV-007"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0021 — Review editing and history on shared state

## 1. Summary

Writing, editing and deleting reviews, and the review history screen, move onto shared ViewModels behind the `USE_SHARED_V2` build switch from [spec 0019](0019-faculty-screens-on-shared-state.md). Release builds stay on v1. The shared path uses the repository from [spec 0017](0017-shared-account-and-review-repositories.md), so **an edit is a PATCH in place**. v1 edits by deleting the review and posting a new one, which loses the original if the repost fails.

## 2. Behavior

1. **Write.** `ReviewFormViewModel.startCreate(facultyId)` then `submit(rating, feedback)` posts a new review. Feedback is trimmed. Blank feedback or a rating outside 1–5 fails as `Invalid` without a request.
2. **Edit.** `startEdit(EditingReview)` keeps the review as it was. `submit` sends a PATCH with only the fields that changed. If nothing changed, it finishes without a request.
3. **Failed edit.** The stored review is unchanged on the server and the form keeps `editing`, so the user can retry. No delete or create is sent.
4. **Errors.** Failures map to `ReviewSubmitError`: AlreadyReviewed, ContentRejected, Invalid, NotFound, Forbidden, Offline, SignedOut and Unknown. Each platform owns the copy.
5. **History.** `ReviewHistoryViewModel.history` pages `listMyReviews`. Each item carries its faculty member's name and photo, taken from the stored faculty copy or one fetch per faculty member (failed lookups are retried later). `refresh()` reloads the list. The Android screen calls it each time the screen opens, so an edit made in the meantime shows up.
6. **Delete.** `delete(reviewId)` sends a DELETE. On success the review disappears from the list at once. On failure it stays and `deleteState` reports the error.
7. **Android wiring.** The post screen, the history screen and the faculty screens use the shared ViewModels when the switch is on. The v1 `FacultyViewModel` is no longer created then. After a successful post or edit, the faculty detail and its reviews reload.

## 3. Acceptance and test plan

| Criterion | Given / When / Then |
|---|---|
| AC-0021-1 | Given a faculty member, when the user submits blank feedback, then it fails as `Invalid` with no request. When they submit valid feedback, then one POST creates the review. |
| AC-0021-2 | Given an existing review, when the user submits it unchanged, then nothing is sent. When they change the rating, then one PATCH carries only `rating` and history shows the new rating. |
| AC-0021-3 | Given an existing review, when the PATCH fails, then the server copy and the form's original are unchanged and no delete or create is sent. A retry succeeds. |
| AC-0021-4 | Given two reviews for one faculty member, when history loads, then both show with the faculty name from one lookup. A failed delete keeps the review. A successful delete removes it. |

Common tests run with MockEngine and real SQLite on the Android host and the arm64 iOS simulator.

## 4. Dependencies

Follows #207 (repositories) and #210 (Swift interop). Draft persistence is #218.
