---
id: "0017"
title: Shared account and review repositories
status: In Progress
owners: []
issues: ["#207", "#142", "Kritique-Backend#51"]
requirements: ["REQ-REV-001", "REQ-REV-002", "REQ-REV-005", "REQ-REV-006", "REQ-REV-007", "REQ-PRO-001", "REQ-PRO-002"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0017 — Shared account and review repositories

## 1. Scope

Port account, review history and review operations to the shared module on the v2 contract.
User-facing flows stay as specified in [0004](0004-write-and-edit-review.md),
[0005](0005-review-history.md) and [0007](0007-profile-and-account.md). The repositories follow the
[transport spec 0011](0011-shared-v2-http-transport.md) and the
[faculty read pattern 0013](0013-shared-faculty-reads.md). Screens move onto them in #215 and #216.

## 2. Operations

| Repository | Operation id | Method + path | Client behaviour |
|------------|--------------|---------------|------------------|
| `AccountRepository` | `getMe` | `GET /v2/me` | Decodes `Account`. |
| | `ensureMe` | `PUT /v2/me` | Idempotent. 200 and 201 both return the account. |
| | `deleteMe` | `DELETE /v2/me` | Bound to the confirmed `TokenSession`. If another sign-in replaced it, nothing is sent and the result is Unauthorized. |
| `ReviewRepository` | `listFacultyReviews` | `GET /v2/faculty/{facultyId}/reviews` | `sort` (`newest` or `helpful`), `limit` 1–50, opaque `cursor`. |
| | `listMyReviews` | `GET /v2/me/reviews` | Includes pending, hidden and rejected reviews. |
| | `createReview` | `POST /v2/reviews` | Sent once. The transport never retries a POST. |
| | `updateReview` | `PATCH /v2/reviews/{reviewId}` | Sends only the changed fields. |
| | `deleteReview` | `DELETE /v2/reviews/{reviewId}` | 204 on success. |

Pages use the same cursor rules as 0013: a missing cursor, an empty cursor or a cursor equal to the
request cursor is malformed. A review with out-of-range counters or vote is also malformed.

## 3. Rules

- **Edits are in place.** The v2.0.0 app deletes and re-posts a review to edit it, which loses the
  review if the post fails. Shared edits always use PATCH, so a failed edit leaves the stored review
  unchanged.
- **Mutations are sequenced.** Create, edit and delete on one `ReviewRepository` run one at a time
  in call order, so a later edit can't overtake an earlier edit or a delete.
- **Input is checked before sending.** Rating and criteria scores are 1–5, text fields are not
  blank, criteria name at least one score, and an edit changes at least one field.
- **Review errors** are read with `AppError.toReviewMutationError()`:

| Response | `ReviewMutationError` |
|----------|-----------------------|
| 409 `ALREADY_REVIEWED` | `AlreadyReviewed` |
| 422 `CONTENT_REJECTED` (field value `PROHIBITED_LANGUAGE`) | `ContentRejected(fields)` |
| 400 `VALIDATION_FAILED` | `Invalid(fields)` |
| 404 | `NotFound` |
| 403 | `Forbidden` |
| Anything else | `Other(appError)` |

- The repositories aren't bound in the Koin graph yet. The screen slices add them.

## 4. Acceptance criteria

- **AC-0017-1** — Given the published `Account` example, when `getMe` or `ensureMe` (200 or 201)
  succeeds, then the account decodes. A 404 maps to NotFound.
- **AC-0017-2** — Given a confirmed session, when `deleteMe` runs, then it deletes with that
  session's token. If the session changed, no request is sent.
- **AC-0017-3** — Given the published `ReviewPage` examples, when reviews or history are listed,
  then they decode with the sort, limit and cursor sent. Malformed cursors and counters fail.
- **AC-0017-4** — Given a new review, when it is created, then the `CreateReview` body is sent once
  and review errors map as in §3.
- **AC-0017-5** — Given edits and a delete, when they are called together, then they run in call
  order, each edit is a PATCH of only its changed fields, and invalid input is never sent.

## 5. Test plan

| AC | Test type | Location / name |
|----|-----------|-----------------|
| AC-0017-1, 2 | Common unit | `shared/src/commonTest/.../data/account/AccountRepositoryTest.kt` |
| AC-0017-3 to 5 | Common unit | `shared/src/commonTest/.../data/review/ReviewRepositoryTest.kt` |

## 6. Out of scope

- Review votes, replies and reports (0008 and later specs), terms acceptance (#178).
- ViewModels, screens and Koin bindings (#215, #216).

## 7. Implementation

- #207
