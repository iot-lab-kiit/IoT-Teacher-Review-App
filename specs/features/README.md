# Feature specs

One file per feature: `NNNN-slug.md`, copied from [_TEMPLATE.md](_TEMPLATE.md). Take the next free
number. Specs 0001–0007 describe what v2.0.0 does **today** (as-is baselines); v3 work amends them or
supersedes them with a new spec.

| # | Feature | Status | Requirements | Issues |
|---|---------|--------|--------------|--------|
| [0001](0001-sign-in.md) | Sign in | Implemented | REQ-AUTH-001, 004 | #132, #160 |
| [0002](0002-faculty-list-and-search.md) | Faculty list and search | Implemented | REQ-FAC-001, 002 | #154 |
| [0003](0003-faculty-detail.md) | Faculty detail and reviews | Implemented | REQ-FAC-003 | #155 |
| [0004](0004-write-and-edit-review.md) | Write and edit a review | Implemented | REQ-REV-001, 002, 005 | #156, #131 |
| [0005](0005-review-history.md) | Review history | Implemented | REQ-REV-006, 007 | #157 |
| [0006](0006-bookmarks.md) | Bookmarks | Implemented | REQ-FAC-008 | #128 |
| [0007](0007-profile-and-account.md) | Profile, sign out, delete account | Implemented | REQ-PRO-001, 002, REQ-AUTH-005 | #157, #180 |
| [0008](0008-review-votes.md) | Upvote / downvote reviews | Approved | REQ-COM-001, 002, REQ-MOD-005 | #163, BE#53 |
| [0010](0010-shared-storage-foundation.md) | Shared SQLDelight foundation | Implemented | REQ-NFR-008, REQ-REV-008, REQ-FAC-008, REQ-AUTH-005 | #232, #211 |
| [0011](0011-shared-v2-http-transport.md) | Shared v2 HTTP transport | Implemented | REQ-AUTH-004, REQ-NFR-007 | #234, #204, #205 |
| [0012](0012-legacy-android-bookmark-import.md) | Legacy Android bookmark import | In Progress | REQ-FAC-008, REQ-AUTH-005 | #213, #217 |
| [0013](0013-shared-faculty-reads.md) | Shared faculty reads and cursor paging | Implemented | REQ-FAC-001, 002, 003 | #206 |
| [0014](0014-shared-bookmark-repository.md) | Shared bookmark repository | Implemented | REQ-FAC-008, REQ-NFR-008, REQ-AUTH-005 | #208 |
| [0015](0015-shared-koin-graph.md) | Shared Koin graph | In Progress | — | #209 |
| [0016](0016-swift-interop-for-shared-state.md) | Swift interop for shared state | In Progress | — | #210 |
| [0017](0017-shared-account-and-review-repositories.md) | Shared account and review repositories | In Progress | REQ-REV-001, 002, 005, 006, 007, REQ-PRO-001, 002 | #207 |
| [0018](0018-offline-faculty-detail.md) | Offline faculty detail | In Progress | REQ-NFR-008, REQ-FAC-003 | #212 |
| [0019](0019-faculty-screens-on-shared-state.md) | Faculty screens on shared state | In Progress | REQ-FAC-001, 002, 003, REQ-NFR-008 | #214 |
| [0020](0020-bookmark-screen-on-shared-state.md) | Bookmark screen on shared state | In Progress | REQ-FAC-008, REQ-AUTH-005 | #217 |
| [0021](0021-review-editing-and-history-on-shared-state.md) | Review editing and history on shared state | In Progress | REQ-REV-001, 002, 005, 006, 007 | #215 |
| [0022](0022-review-drafts.md) | Review drafts | In Progress | REQ-REV-008 | #218 |
| [0023](0023-sign-in-and-profile-on-shared-state.md) | Sign-in and profile on shared state | In Progress | REQ-AUTH-001, 005, REQ-PRO-001, 002 | #216 |

## Specs still to write (first issue of each writes it)

| Area | Requirements | Issue that writes the spec |
|------|--------------|----------------------------|
| University picker + domain errors | REQ-UNI-001, REQ-AUTH-003 | #152 |
| Microsoft sign-in | REQ-AUTH-002 | #160 |
| University branding | REQ-UNI-003 | #161 |
| Suggest a faculty | REQ-UNI-004 | #162 |
| Replies | REQ-COM-003 | #164 |
| Report content / user | REQ-MOD-003 | #165 |
| Block user | REQ-MOD-004 | #166 |
| Reputation and badges | REQ-COM-004 | #167 |
| Multi-criteria breakdown | REQ-FAC-004, REQ-REV-003, 004 | #168 (+ amend 0004 in #156) |
| Filters and sort | REQ-FAC-005 | #169 |
| Compare faculty | REQ-FAC-006 | #170 |
| AI summary | REQ-FAC-007 | #171 |
| Notifications | REQ-NOT-001..003 | #174 |
| Force update + flags | REQ-PLT-003 | #175 |
| Terms acceptance | REQ-LEG-002 | #178 |
| In-app feedback | REQ-LEG-003 | #179 |
| Share + deep links | REQ-FAC-009 | #181 |
| Settings | REQ-PRO-003 | #157 |
| Offline cache | REQ-NFR-008 | #147 |
