---
id: 0004
title: Write and edit a review
status: Implemented
owners: ["@harshkumarsingh12"]
issues: ["#156", "#131", "Kritique-Backend#51", "Kritique-Backend#52"]
requirements: ["REQ-REV-001", "REQ-REV-002", "REQ-REV-005"]
platforms: [android]
supersedes: null
superseded_by: null
updated: 2026-12-15
---

# 0004 — Write and edit a review

> As-is baseline for v2.0.0. Known defect: edit is delete-then-post (#131). v3 changes: multi-criteria
> stored server-side, course/semester, PATCH edit in place (BE#51/#52), drafts, profanity warning (#156).

## 1. Summary

From a faculty's detail page, a student rates the faculty on three sliders and writes feedback. From
History they can edit an existing review in the same screen.

## 4. Behaviour

### 4.1 New review
1. Screen shows three 1–5 star rows: **Teaching**, **Behaviour**, **Marks**, and a feedback text field.
2. The app computes `rating = (teaching + behaviour + marks) / 3` **on the client**; only this average is
   sent. The three values are not stored separately.
3. Submit with blank feedback → toast "Please enter your feedback"; nothing is sent.
4. Submit → `POST /reviews { createdBy: <uid>, createdFor: <facultyId>, rating, feedback }`.
5. The server filters profanity and enforces one review per user per faculty.

### 4.2 Edit (from History)
1. History puts the review in `SavedStateHandle["editing_review"]` and navigates to this screen.
2. The screen pre-fills all three sliders with the stored average and the feedback.
3. Submit → `DELETE /reviews/{reviewId}`; **only if that succeeds** → `POST /reviews` with the new values;
   then the detail data and reviews reload.
4. ⚠ If the POST fails after the DELETE succeeded, the review is lost (#131). v3 replaces this with
   `PATCH` (REQ-REV-005).

## 5. UI states

| State | Shown |
|-------|-------|
| Idle | Form |
| Loading | Submit progress animation |
| Success | Post animation, then back to detail |
| Failed / no internet | Error screen with "Try again" (re-submits the same values) |

## 10. Acceptance criteria (as built)

- **AC-0004-1** — Given ratings and non-blank feedback, when the user submits, then the review appears on
  the faculty's detail page with rating = mean of the three sliders.
- **AC-0004-2** — Given blank feedback, when the user submits, then a toast asks for feedback and no request is sent.
- **AC-0004-3** — Given the user opens edit from History, then the form is pre-filled with the existing review.

## 11. Test plan

Manual today. #131 adds a ViewModel test proving a failed edit keeps the original.

## 12. Out of scope

Drafts, course/semester, per-criterion storage — v3.
