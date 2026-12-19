---
id: "0022"
title: Review drafts
status: In Progress
owners: []
issues: ["#218", "#147"]
requirements: ["REQ-REV-008"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0022 — Review drafts

## 1. Summary

The shared review form ([spec 0021](0021-review-editing-and-history-on-shared-state.md)) stores its draft in the SQLDelight `review_draft` table from [spec 0010](0010-shared-storage-foundation.md). A draft survives process death and clears after a successful submit. This settles the open items spec 0010 left to #218.

## 2. Behavior

1. **Keys.** A new review's draft is keyed `new:<facultyId>` and an edit's draft `edit:<reviewId>`. An edit never restores into a new review, and the reverse doesn't happen either.
2. **Stored fields.** Faculty ID, feedback text (blank is valid) and the rating. The rating is null until the user rates. Android's form has three sub-ratings and stores their average, which is what it submits.
3. **Saving.** `ReviewFormViewModel.updateDraft` runs on each user change. The empty form shown on open is never saved, so it can't overwrite a stored draft.
4. **Restoring.** `startCreate` or `startEdit` reads the draft for its key into `state.draft`. The platform prefills from the draft first, then from the review being edited.
5. **Clearing.** A successful submit deletes the draft. So does the explicit discard action. A failed submit, giving up after an error, or leaving with back all keep it.
6. **Failures.** Drafts are best effort. A storage error loses the draft but never blocks the form or the submit.
7. **Storage.** Schema 5 (`4.sqm`) adds the nullable `rating` column. Existing drafts keep their text, with no rating. `kritique.db` is already excluded from backup ([spec 0020](0020-bookmark-screen-on-shared-state.md)). Clearing drafts on sign-out and account deletion belongs with the session cleanup in #216.

## 3. Acceptance and test plan

| Criterion | Given / When / Then |
|---|---|
| AC-0022-1 | Given a form with a draft (including a blank one), when the database connection and ViewModel are recreated, then `startCreate` restores the same rating and feedback. |
| AC-0022-2 | Given a draft, when a submit fails, then the draft is still restored after a restart. When a submit succeeds, then the draft row is deleted and a new form has no draft. |
| AC-0022-3 | Given an edit's draft, when the user starts a new review for the same faculty member, then no draft is restored. Starting the edit again restores it, and discard deletes it. |
| AC-0022-4 | Given a schema 4 database with a draft, when it migrates, then the draft keeps its text with a null rating, and new drafts save a rating. |

Common tests run with MockEngine and real SQLite on the Android host and the arm64 iOS simulator, reopening the database between steps.

## 4. Dependencies

Follows #211 (storage) and #215 (shared form).
