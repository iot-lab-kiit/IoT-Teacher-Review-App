# Glossary

| Term | Meaning |
|------|---------|
| **Kritique** | The product: an anonymous faculty-review app for university students. Repo name: IoT-Teacher-Review-App. |
| **University** (tenant) | An institution on the platform (KIIT first). Has a slug, name, allowed email domains and allowed sign-in providers. All data is scoped to one university. |
| **University scoping** | Every read and write is limited to the signed-in user's university, resolved on the server from the verified email domain. |
| **Faculty** | A teacher/professor being reviewed. Belongs to one university. Called "teacher" in old code (`getTeacherList`). |
| **Student / user** | A signed-in person with a verified university email. Can review, vote, reply, report, block. |
| **Anonymous name** (`anon_name`) | Server-assigned pseudonym shown on everything a user posts. The only identity other users see. |
| **Review** | A student's rating + written feedback about one faculty. One per user per faculty. |
| **Rating** | Today: one number 1–5, the client-side average of three sliders (Teaching, Behaviour, Marks). v3: separate per-criterion ratings stored server-side (multi-criteria, `REQ-REV-003`). |
| **Criteria** | The rating dimensions, e.g. teaching, grading fairness, attendance strictness, approachability. Defined in spec 0004 / backend B21. |
| **Average rating** (`avgRating`) | Mean of a faculty's review ratings. |
| **Bayesian average** | Average pulled toward the global mean when a faculty has few reviews; used for ranking so 1 review at 5★ doesn't beat 200 at 4.8★. |
| **Vote** | An upvote (+1) or downvote (−1) by a user on someone else's review. One per user per review. |
| **Helpful score** | Net votes on a review; drives the "Most helpful" sort. |
| **Reply** | A comment under a review. One level deep (no replies to replies). |
| **Report** | A user flagging a review, reply or user, with a reason. Enough reports auto-hide content pending moderation. |
| **Block** | A user hides another user's content from themselves. Silent to the blocked user. |
| **Moderation** | Server-side checks: profanity filter (synchronous) + AI moderation (Workers AI Llama Guard, async) + human moderators via the admin dashboard. |
| **Masked text** | Review text with profanity replaced by `****`. Original stored server-side; masked version served. |
| **Reputation / karma** | Score from net helpful votes received; unlocks badges. |
| **Bookmark** | A saved faculty for quick access. |
| **History** | The list of the signed-in user's own reviews. |
| **Suggestion** | A student-submitted "add this faculty" request, reviewed by moderators. |
| **Trending** | Faculty whose review activity is rising, by a time-decayed score. |
| **AI summary** | A short generated "what students say" for a faculty with enough reviews. Labeled as AI-generated. |
| **v1 API** | Current backend: Express + MongoDB on Render. HTTP 200 with a `status` field in the body. |
| **v2 API** | New backend: Cloudflare Workers + Hono + D1, `/v2/...`, real HTTP status codes, defined in OpenAPI. |
| **Cutover** | The switch from v1 to v2 (backend issue #71). |
| **KMP** | Kotlin Multiplatform. The `shared` module holds models, networking, repositories, cache and ViewModels for Android and iOS. |
| **SKIE** | Tool that makes Kotlin Flows/suspend functions natural to call from Swift. |
| **TokenProvider** | Shared interface that returns a fresh Firebase ID token; one implementation per platform. |
| **App Check** | Firebase attestation (Play Integrity / App Attest) proving requests come from the genuine app. |
| **Remote Config** | Firebase key/value flags; used for force-update minimum version and feature flags. |
| **Spec** | A document in `specs/` describing required behaviour. See [README.md](README.md). |
| **ADR** | Architecture Decision Record in `docs/adr/`. |
| **AC** | Acceptance criterion, ID `AC-<spec>-<n>`. |
| **Touches** | The files/modules an issue is allowed to change, listed in the issue. |
| **`ci-ok` / `hygiene-ok`** | The two required CI checks that aggregate all gates. |
