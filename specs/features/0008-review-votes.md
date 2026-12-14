---
id: 0008
title: Upvote / downvote reviews
status: Draft
owners: ["@harshkumarsingh12"]
issues: ["#163", "Kritique-Backend#53"]
requirements: ["REQ-COM-001", "REQ-COM-002", "REQ-MOD-005"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-15
---

# 0008 — Upvote / downvote reviews

> Worked example of a complete v3 spec. Needs review by an app dev and a backend dev before `Approved`.

## 1. Summary

Readers can upvote or downvote other students' reviews to mark them helpful or not. Counts update
instantly. Reviews can be sorted by "Most helpful", so the most useful reviews surface first. Votes also
feed reviewer reputation later (REQ-COM-004).

## 2. Requirements covered

| ID | How this spec satisfies it |
|----|----------------------------|
| REQ-COM-001 | Vote control on every review card; set, switch and remove votes; optimistic counts. |
| REQ-COM-002 | Sort menu on faculty detail: Most helpful (default) / Newest. |
| REQ-MOD-005 | Own reviews show counts but no active vote control; server rejects self-votes. |

## 3. User stories

- As a **reader**, I want to upvote a review that helped me so others see it first.
- As a **reader**, I want to downvote a review that's unhelpful or misleading.
- As a **reader**, I want to sort reviews by most helpful so I read the best ones first.
- As a **reviewer**, I want to see how many people found my review helpful.

## 4. Behaviour

### 4.1 Main flow
1. Each review card on faculty detail shows a `VoteControl`: ▲ upvote, net score, ▼ downvote.
2. Tapping ▲ when no vote → vote `+1`. Tapping ▼ when no vote → vote `-1`.
3. Tapping the already-selected arrow → removes the vote (`0`).
4. Tapping the other arrow → switches the vote (`+1` ↔ `-1`).
5. The UI updates **immediately** (optimistic); the request is sent in the background.
6. On failure the vote and counts roll back to the server-confirmed state and a snackbar explains why.

### 4.2 Rules and limits
- One vote per user per review (server-enforced unique `(user, review)`).
- **Net score** displayed = `upvotes − downvotes`; may be negative. Formatting: `1.2k` above 999.
- Users MUST NOT vote on their own reviews: the control shows the score but arrows are hidden
  (`review.isMine == true`). The server returns `403 CANNOT_VOTE_OWN_REVIEW` regardless.
- Rapid taps: the client **debounces** to the final state within 400 ms and sends only that, so 5 taps send
  at most one request. Requests for the same review are serialized (latest wins).
- Votes on hidden/removed reviews → `404`; the card is removed from the list.
- Rate limit: server-defined (BE#32); on `429` the control is disabled for `Retry-After` seconds.

### 4.3 Sorting
- Faculty detail has a sort menu: **Most helpful** (default, `sort=helpful`) and **Newest** (`sort=newest`).
- "Most helpful" order is computed by the server (net score, then recency). The client never re-sorts
  locally after a vote (avoids cards jumping under the user's finger); the new order applies on the next
  refresh.
- The selected sort persists per session (not across app restarts).

### 4.4 Edge cases
- Offline tap → optimistic change, request fails → roll back + snackbar "You're offline".
- Signed out mid-request (401 after refresh) → standard sign-out flow; vote discarded.
- Review list refreshed while a vote request is in flight → the server response wins once it arrives.
- Blocked users' reviews never appear, so they can't be voted on (REQ-MOD-004).

## 5. UI

Design: D1 Figma → "Review card / vote control" (link when published, #150).

| State | What the user sees | Trigger |
|-------|--------------------|---------|
| No vote | Outline ▲ / ▼, neutral score | `myVote = 0` |
| Upvoted | Filled ▲ in `upvote` color, score bold | `myVote = 1` |
| Downvoted | Filled ▼ in `downvote` color | `myVote = -1` |
| Own review | Score only, no arrows | `isMine` |
| Disabled | Arrows dimmed, not tappable | 429 cooldown |
| Rollback | Previous state + snackbar | Request failed |

Copy:

| Key | Text |
|-----|------|
| `vote_upvote_cd` | "Upvote. %1$d points" |
| `vote_downvote_cd` | "Downvote. %1$d points" |
| `vote_upvoted_state` | "Upvoted" |
| `vote_downvoted_state` | "Downvoted" |
| `vote_error_generic` | "Couldn't save your vote. Try again." |
| `vote_error_offline` | "You're offline. Your vote wasn't saved." |
| `vote_error_rate_limited` | "You're voting too fast. Try again in a moment." |
| `reviews_sort_helpful` | "Most helpful" |
| `reviews_sort_newest` | "Newest" |

Accessibility: each arrow is a 48 dp toggle button with role `Button`, state announced ("Upvoted"); the
selected state is shown by fill **and** color; score changes are announced politely by TalkBack/VoiceOver.

## 6. API

OpenAPI (Kritique-Backend, BE#26 / BE#53):

| Operation id | Method + path | Client behaviour |
|--------------|---------------|------------------|
| `listFacultyReviews` | `GET /v2/faculty/{facultyId}/reviews?sort=helpful\|newest&cursor&limit` | Each item includes `upvotes`, `downvotes`, `myVote` (`-1\|0\|1`), `isMine`. |
| `castReviewVote` | `PUT /v2/reviews/{reviewId}/vote` body `{ "value": 1 \| -1 }` | `200 { upvotes, downvotes, myVote }` → replace optimistic state with server values. |
| `removeReviewVote` | `DELETE /v2/reviews/{reviewId}/vote` | `200 { upvotes, downvotes, myVote: 0 }` (idempotent; returns counts so the client can reconcile). |

Error codes handled: `CANNOT_VOTE_OWN_REVIEW` (403) → roll back, hide arrows; `404` → remove card;
`429` → disable + rate-limit copy; offline/5xx → roll back + generic/offline copy.

Both `PUT` and `DELETE` are idempotent, so the client MAY retry them per
[api-contract.md](../architecture/api-contract.md).

## 7. Data and state

Shared domain model additions:

```kotlin
data class Review(
    val id: String,
    // existing fields …
    val upvotes: Int,
    val downvotes: Int,
    val myVote: Vote,     // Vote.Up / Vote.Down / Vote.None
    val isMine: Boolean,
) { val score: Int get() = upvotes - downvotes }

enum class ReviewSort { MostHelpful, Newest }
```

Repository:

```kotlin
interface ReviewRepository {
    fun reviews(facultyId: String, sort: ReviewSort): Flow<PagingData<Review>>
    suspend fun setVote(reviewId: String, vote: Vote): Result<VoteCounts, AppError>
}
```

ViewModel (`FacultyDetailViewModel`): keeps a `Map<reviewId, PendingVote>` overlay applied on top of the
paging stream (`PagingData.map`), so optimistic state survives recomposition and page reloads.
Intents: `onVote(reviewId, Vote)`, `onSortChanged(ReviewSort)`.

Local cache: vote fields are part of the cached review row (SQLDelight) once #147 lands; pending votes are
**not** persisted across process death.

## 8. Analytics

| Event | When | Params |
|-------|------|--------|
| `review_vote_cast` | Server confirms a vote change | `review_id`, `value` (`1`/`-1`/`0`) |
| `review_sort_changed` | User picks a sort | `sort` (`helpful`/`newest`) |

(Already in the registry.)

## 9. Data collected / privacy

New: the backend stores `(userId, reviewId, value, createdAt)`. Individual votes are never exposed to
other users — only aggregate counts and the caller's own `myVote`. Deleted with the account (BE#61).

## 10. Acceptance criteria

- **AC-0008-1** — Given a review by someone else with score 4 and no vote from me, when I tap ▲, then
  ▲ is filled and the score shows 5 immediately, and one `PUT …/vote {value: 1}` is sent.
- **AC-0008-2** — Given I upvoted a review, when the server responds with an error, then ▲ returns to
  outline, the score returns to its previous value, and a snackbar shows the matching error copy.
- **AC-0008-3** — Given I upvoted a review, when I tap ▲ again, then the vote is removed (score −1) and a
  `DELETE …/vote` is sent.
- **AC-0008-4** — Given I upvoted a review, when I tap ▼, then ▼ is filled, the score drops by 2, and a
  `PUT …/vote {value: -1}` is sent.
- **AC-0008-5** — Given I tap ▲ five times within 400 ms, then at most one request is sent and the final UI
  state matches the request.
- **AC-0008-6** — Given my own review, then the score is visible and no vote arrows are shown.
- **AC-0008-7** — Given the sort menu, when I choose "Newest", then the list reloads ordered newest first;
  "Most helpful" is the default on opening a faculty.
- **AC-0008-8** — Given the server returns 429 with `Retry-After: 10`, then the arrows are disabled for 10
  seconds and the rate-limit copy shows.
- **AC-0008-9** — Given TalkBack is on, when I focus ▲, then it announces "Upvote. 4 points", and after
  tapping announces "Upvoted".

## 11. Test plan

| AC | Test type | Location / name |
|----|-----------|-----------------|
| AC-0008-1, 3, 4 | Unit (ViewModel, fake repo) | `shared/.../FacultyDetailViewModelTest.ac_0008_1_…`, `…_3_…`, `…_4_…` |
| AC-0008-2 | Unit (ViewModel, failing fake) | `…ac_0008_2_vote_rolls_back_on_error` |
| AC-0008-5 | Unit (virtual time) | `…ac_0008_5_rapid_taps_send_one_request` |
| AC-0008-1..4 | Unit (repository, MockEngine) | `ReviewRepositoryTest` — correct method/path/body per vote transition |
| AC-0008-6 | Compose UI test | `VoteControlTest.ac_0008_6_own_review_hides_arrows` |
| AC-0008-7 | Unit + manual | ViewModel passes `sort`; manual check of order against staging |
| AC-0008-8 | Unit | `…ac_0008_8_rate_limit_disables_control` |
| AC-0008-9 | Compose UI test (semantics) + manual TalkBack | `VoteControlTest.ac_0008_9_semantics` |

## 12. Out of scope

- Reputation/badges (REQ-COM-004, #167).
- Voting on replies.
- Showing who voted.
- Vote notifications (REQ-NOT-002, #174).

## 13. Rollout

- Remote Config flag `feature_review_votes` (default `false`) until BE#53 is live in production.
- Older app versions ignore the new fields (`ignoreUnknownKeys`).
- Requires v2 API; not built for v1.

## 14. Open questions

- [ ] Should a downvote require a reason (to reduce drive-by downvoting)? Proposed: no for v3. (non-blocking)
- [ ] Hide reviews below a score threshold (e.g. ≤ −5) behind "Show low-rated reviews"? Proposed: later. (non-blocking)

## 15. Implementation

- (none yet)
