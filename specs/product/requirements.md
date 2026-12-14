# Requirements catalog

Every product requirement has a **stable ID**. Specs, issues and tests cite these IDs. Never renumber or
reuse an ID; mark dropped ones `Dropped` instead of deleting them.

- **Priority:** P0 = launch blocker · P1 · P2 · Later.
- **Status:** `Shipped` (in v2.0.0) · `Planned` · `Specified` (feature spec Approved) · `Dropped`.
- **Issues:** `#N` = app repo; `BE#N` = [Kritique-Backend](https://github.com/iot-lab-kiit/Kritique-Backend).
- **Spec:** the feature spec that details it (`features/NNNN`). `—` = not yet specified; the first issue
  to implement it writes the spec.

## AUTH — sign-in and identity

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-AUTH-001 | A user MUST sign in with Google through Firebase Auth before using the app. | P0 | Shipped | — | 0001 |
| REQ-AUTH-002 | A user MUST be able to sign in with Microsoft (Entra ID) through Firebase Auth when their university allows it. | P0 | Planned | #160, BE#47 | — |
| REQ-AUTH-003 | Only users whose **verified** email domain belongs to an active university may use the app; others see a clear "your university isn't on Kritique yet" message. | P0 | Planned | #152, BE#46 | — |
| REQ-AUTH-004 | The app MUST stay signed in across restarts and refresh the ID token automatically; an expired token never surfaces as an error to the user. | P0 | Planned | #130, #141 | 0001 |
| REQ-AUTH-005 | Sign out MUST clear the Firebase session and all locally cached user data. | P0 | Shipped (partial: cache added in v3) | #147 | 0007 |

## UNI — multi-university

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-UNI-001 | The app MUST show a university picker (name, logo) before sign-in, sourced from `GET /v2/universities`. | P0 | Planned | #152, BE#45 | — |
| REQ-UNI-002 | All faculty, reviews and community data shown MUST belong to the user's university (server-scoped). | P0 | Planned | BE#46 | — |
| REQ-UNI-003 | The app SHOULD show the user's university branding (name, logo) in the home header and profile. | P1 | Planned | #161 | — |
| REQ-UNI-004 | A student MUST be able to suggest a missing faculty (name, department, optional courses); suggestions go to moderation. | P1 | Planned | #162, BE#50 | — |

## FAC — faculty discovery

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-FAC-001 | The user MUST be able to browse a paginated list of faculty with photo, name, average rating and review count. | P0 | Shipped | #154 | 0002 |
| REQ-FAC-002 | The user MUST be able to search faculty by name; partial and slightly misspelled names SHOULD match. | P0 | Shipped (exact substring) | #154, BE#67 | 0002 |
| REQ-FAC-003 | The user MUST be able to open a faculty detail page with profile info, rating summary and paginated reviews. | P0 | Shipped | #155 | 0003 |
| REQ-FAC-004 | The detail page MUST show a per-criterion rating breakdown. | P1 | Planned | #168, BE#52 | — |
| REQ-FAC-005 | The user SHOULD be able to filter (department, course) and sort (rating, most reviewed, trending) the list. | P1 | Planned | #169, BE#67, BE#68 | — |
| REQ-FAC-006 | The user SHOULD be able to compare two faculty side by side. | P2 | Planned | #170 | — |
| REQ-FAC-007 | The detail page MAY show an AI-generated "what students say" summary, clearly labeled AI-generated. | Later | Planned | #171, BE#69 | — |
| REQ-FAC-008 | The user MUST be able to bookmark faculty and see bookmarks in a dedicated tab. | P1 | Shipped (device-only) | #128 | 0006 |
| REQ-FAC-009 | The user SHOULD be able to share a faculty link that opens the app (App Links / Universal Links) or a web landing page. | P1 | Planned | #181, #188, BE#70 | — |

## REV — reviews

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-REV-001 | A signed-in user MUST be able to post one review per faculty: rating(s) + written feedback. | P0 | Shipped | #156 | 0004 |
| REQ-REV-002 | Feedback MUST be non-blank; length limits are enforced by the server (v2: 20–2000 characters). | P0 | Shipped (non-blank only) | #156 | 0004 |
| REQ-REV-003 | Ratings MUST be captured per criterion (1–5 each) and stored separately (multi-criteria). | P1 | Planned | #156, BE#52 | — |
| REQ-REV-004 | A review MAY carry the course and semester it refers to. | P1 | Planned | #156, BE#52 | — |
| REQ-REV-005 | The user MUST be able to edit their review in place; a failed edit MUST NOT lose the original. | P0 | Shipped (unsafe: delete+repost) | #131, BE#51 | 0004 |
| REQ-REV-006 | The user MUST be able to delete their own review after confirming. | P0 | Shipped | — | 0005 |
| REQ-REV-007 | The user MUST be able to see all their own reviews (history), paginated, with edit and delete. | P0 | Shipped | #157 | 0005 |
| REQ-REV-008 | An unfinished review SHOULD be autosaved as a local draft and restored when the user returns. | P2 | Planned | #156, #147 | — |
| REQ-REV-009 | Before submitting, the app SHOULD warn when the text contains likely profanity (the server still decides). | P1 | Planned | #156, BE#57 | — |

## COM — community

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-COM-001 | A user MUST be able to upvote or downvote another user's review, change or remove the vote, and see counts update immediately. | P1 | Specified | #163, BE#53 | 0008 |
| REQ-COM-002 | Reviews MUST be sortable by "Most helpful" (net votes) and "Newest". | P1 | Specified | #163, BE#53 | 0008 |
| REQ-COM-003 | A user MUST be able to reply to a review (one level deep), see paginated replies and delete their own. | P1 | Planned | #164, BE#54 | — |
| REQ-COM-004 | Reviewers SHOULD earn reputation from helpful votes and display badges next to their anonymous name. | P2 | Planned | #167, BE#59 | — |

## MOD — safety and moderation

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-MOD-001 | All user text MUST be profanity-filtered server-side (en + hi, leetspeak-aware); masked text is served. | P0 | Shipped (basic filter) | BE#57 | — |
| REQ-MOD-002 | All user text MUST pass AI moderation; flagged content is hidden and queued for moderators. | P0 | Planned | BE#58 | — |
| REQ-MOD-003 | A user MUST be able to report a review, reply or user with a reason (spam, harassment, personal info, false info, other + note). | P0 | Planned | #165, BE#55 | — |
| REQ-MOD-004 | A user MUST be able to block another user; the blocked user's content disappears for them everywhere. | P0 | Planned | #166, BE#56 | — |
| REQ-MOD-005 | A user MUST NOT be able to vote on, report or block themselves. | P0 | Planned | BE#53, BE#55, BE#56 | 0008 |

## NOT — notifications

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-NOT-001 | The app MUST register its FCM token with the backend after sign-in and remove it on sign out. | P1 | Planned | #174, BE#60 | — |
| REQ-NOT-002 | The user SHOULD be notified of replies to their reviews and (batched) upvotes; tapping opens the review. | P1 | Planned | #174, BE#60 | — |
| REQ-NOT-003 | The user MUST be able to turn each notification type on/off in settings; Android 13+ asks permission in context, not on launch. | P1 | Planned | #174, #157 | — |

## PRO — profile and account

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-PRO-001 | The profile MUST show the user's own name, email, photo and anonymous name (only they see the real ones). | P0 | Shipped | #157 | 0007 |
| REQ-PRO-002 | The user MUST be able to delete their account in-app (with confirmation) and via a web URL. | P0 | Shipped (in-app) | #180, BE#61 | 0007 |
| REQ-PRO-003 | Settings MUST offer theme (system/light/dark), notifications, legal links, feedback, sign out, delete account. | P1 | Planned | #157 | — |

## LEG — legal and compliance

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-LEG-001 | Privacy policy, terms of use and community guidelines MUST be published (GitHub Pages) and linked in-app and in store listings. | P0 | Planned | #177 | — |
| REQ-LEG-002 | Users MUST accept the current terms version on first sign-in and again when the version changes. | P0 | Planned | #178, BE#63 | — |
| REQ-LEG-003 | The user MUST be able to send feedback / report a problem in-app (category, text, optional screenshot, app + device info). | P1 | Planned | #179, BE#62 | — |
| REQ-LEG-004 | A faculty takedown/response process MUST be published with a contact address. | P0 | Planned | #177 | — |
| REQ-LEG-005 | Store compliance: Play Data safety form, App Store privacy labels and UGC review notes completed and accurate. | P0 | Planned | #180, #189 | — |

## PLT — platform

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-PLT-001 | Crashes and non-fatal errors MUST be reported to Crashlytics with deobfuscated stack traces. | P0 | Planned | #172, #187 | — |
| REQ-PLT-002 | Product analytics MUST follow the event registry in `conventions/analytics.md`; uid as user id, university as a user property. | P1 | Planned | #173 | — |
| REQ-PLT-003 | The app MUST force an update when its version is below Remote Config `min_supported_version`, and support feature flags. | P0 | Planned (Play in-app update shipped) | #175 | — |
| REQ-PLT-004 | Requests MUST carry a Firebase App Check token (Play Integrity / App Attest). | P0 | Planned | #176, BE#32 | — |
| REQ-PLT-005 | `assetlinks.json` / `apple-app-site-association` and a web fallback page MUST exist for faculty links. | P1 | Planned | BE#70 | — |
| REQ-PLT-006 | The app MUST work as an iOS app with feature parity for M5 scope. | P0 | Planned | #145, #182–#189 | — |

## NFR — non-functional

| ID | Requirement | Pri | Status | Issues | Spec |
|----|-------------|-----|--------|--------|------|
| REQ-NFR-001 | API p95 latency < 300 ms at 500 rps (server-side, measured with k6). | P0 | Planned | BE#43 | — |
| REQ-NFR-002 | Cold start to first content < 2 s (p90) on a mid-range Android device (e.g. 4 GB RAM, 2021). | P1 | Planned | #158 | — |
| REQ-NFR-003 | Scrolling lists MUST hold 60 fps without jank on a mid-range device (no dropped frames > 5 % in macrobenchmark). | P1 | Planned | #158 | — |
| REQ-NFR-004 | Release APK ≤ 10 MB (enforced by CI `APK_BUDGET_MB`). | P1 | Shipped | — | — |
| REQ-NFR-005 | Crash-free users ≥ 99.5 % per release. | P0 | Planned | #172 | — |
| REQ-NFR-006 | Accessibility: TalkBack/VoiceOver labels on every control, 4.5:1 text contrast, 48 dp targets, usable at 200 % font scale. | P0 | Planned | #159 | — |
| REQ-NFR-007 | Tokens, emails and review text MUST never be logged (app, backend, Crashlytics). | P0 | Planned (today: logged in debug+release) | #129 | — |
| REQ-NFR-008 | Read screens (faculty list/detail, bookmarks, history) SHOULD show cached content offline with an offline banner. | P1 | Planned | #147 | — |
| REQ-NFR-009 | Rate limits and App Check MUST protect every write endpoint. | P0 | Planned | BE#32 | — |
| REQ-NFR-010 | Supported OS: Android 8.0 (API 26)+, target the latest required API level; iOS 16+. | P0 | Shipped (Android) | #180 | — |
