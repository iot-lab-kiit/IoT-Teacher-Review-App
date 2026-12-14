# Constitution

These principles override every other spec, convention, issue or instruction. A change that breaks one
of them is rejected, however useful. Changing this file needs approval from a maintainer of the IoT Lab
and a new ADR.

## 1. Students are anonymous to each other — always

1.1 Other users MUST never see a reviewer's real name, email, photo or roll number. Reviews, replies and
votes show only the reviewer's server-assigned anonymous name (and, in v3, reputation badges).
1.2 The API MUST NOT return another user's identifying fields. The client MUST NOT rely on hiding fields
it received — if it's in the response, treat it as leaked.
1.3 Faculty can see review content, never who wrote it.
1.4 Admins/moderators may see identity only through the admin dashboard, with every access audit-logged.

## 2. Reviews must be fair and safe

2.1 One review per user per faculty. Editing replaces it in place; it never creates duplicates.
2.2 Only verified students of a university can review that university's faculty. Membership comes from
the **verified** email domain on the server, never from a client parameter.
2.3 All user text (reviews, replies, suggestions, report notes) passes server-side profanity filtering
and AI moderation before or right after publishing. The client may warn early but is never the gate.
2.4 Users can report any review, reply or user, and block users. Reported content above the threshold is
hidden until a moderator decides.
2.5 Faculty have a published way to request takedown or respond (defamation risk).
2.6 We never let anyone pay, rank, or edit to promote or bury a faculty member.

## 3. The server is the authority

3.1 Every rule that protects data or fairness (auth, university scoping, limits, one-review rule,
moderation, rate limits, aggregates) is enforced on the server. Client checks are UX only.
3.2 The client never sends its own identity as data (no `createdBy: uid` in v2 bodies); the server takes
it from the verified token.

## 4. Privacy by default

4.1 Collect only what a spec justifies. New personal data needs a spec section "Data collected" and an
update to the privacy policy and Play/App Store data-safety forms.
4.2 Never log tokens, emails, names or review text — in the app, the backend, Crashlytics or analytics.
4.3 Account deletion removes or anonymises everything tied to the user (reviews become authorless or
are deleted per policy, votes, replies, reports, device tokens) within 30 days, and is reachable both
in-app and on the web.
4.4 Analytics use the Firebase uid only; no email, no free text.

## 5. Specs before code

5.1 Non-trivial behaviour is specified, reviewed and approved before it is built
([specs/README.md](README.md)).
5.2 The API contract (OpenAPI in Kritique-Backend) is changed before either side implements a change.
5.3 Architectural choices are recorded as ADRs and not silently reversed.

## 6. Quality bar

6.1 Every UI has loading, empty, error and offline states; no infinite spinners, no blank screens.
6.2 Accessibility is a requirement, not polish: TalkBack/VoiceOver labels, 4.5:1 contrast, 48 dp touch
targets, works at 200 % font scale.
6.3 Performance budgets ([requirements.md](product/requirements.md) `REQ-NFR-*`) are release blockers.
6.4 Every PR passes CI (`ci-ok`, `hygiene-ok`). Tests are never weakened or deleted to go green.
6.5 Crash-free users ≥ 99.5 % is a launch gate for every release.

## 7. Process integrity

7.1 No secrets in the repo, ever.
7.2 No AI attribution in commits, PRs or code. Humans own and sign every change.
7.3 Trunk-based: short-lived branches, squash merges, `master` always releasable.
