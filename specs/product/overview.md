# Product overview

## Problem

When students choose electives, sections or plan for a course, they have no trustworthy way to know how
a faculty member teaches, grades and treats students. Word of mouth is patchy, biased and gone after
each batch graduates. Students won't share honest opinions where they can be identified.

## Product

**Kritique** lets verified students of a university rate and review their faculty **anonymously**, and
read what others said before they pick. Reviews are moderated, so the space stays useful and fair, not a
place for abuse.

## Users

| Persona | Who | Needs |
|---------|-----|-------|
| **Reader** (most users) | A student choosing courses or sections | Find a faculty fast, see an honest overall picture (ratings, breakdown, summary, most helpful reviews), compare two options. |
| **Reviewer** | A student who has taken a course | Post a quick, safe, anonymous review; edit it later; see if others found it helpful. |
| **Moderator / uni admin** | Lab or university volunteers | Handle reports, approve faculty suggestions, import faculty lists, ban abusers — through the admin dashboard (backend repo). |
| **Faculty** | The person being reviewed | Not an app user. Has a public takedown/response process (`REQ-LEG-004`). |

## Today vs v3

| | v2.0.0 (today) | v3 (this roadmap) |
|---|---|---|
| Universities | KIIT only | Many; KIIT migrated as the first |
| Platforms | Android | Android + iOS (KMP shared logic, Compose on Android, SwiftUI on iOS) |
| Sign-in | Google (KIIT domain enforced by server) | Google + Microsoft, per-university domain allow-list |
| Reviews | 3 sliders averaged into one rating + text; edit = delete + repost | Multi-criteria ratings stored separately, course/semester tag, edit in place, drafts |
| Community | — | Upvote/downvote, one-level replies, reputation & badges |
| Safety | Server profanity filter | + AI moderation, report, block, moderation queue, community guidelines |
| Discovery | List + name search | Filters, sort (rating, most reviewed, most helpful, trending), compare, AI summary |
| Platform | Play in-app update | Crashlytics, Analytics, FCM, Remote Config (force update, flags), App Check, Performance |
| Legal | — | Privacy policy, terms (versioned acceptance), guidelines, faculty takedown, in-app feedback |
| Backend | Express + MongoDB on Render (v1) | Cloudflare Workers + D1 (v2), OpenAPI-first |

## Goals (v3)

1. Launch on Android for KIIT + at least 2 more universities, then iOS.
2. Scale target: 200k registered users, 20k DAU, 500 requests/s at semester-end peaks, p95 API latency
   < 300 ms (`REQ-NFR-001`).
3. Crash-free users ≥ 99.5 %, Play rating ≥ 4.3.
4. Zero incidents of a reviewer's identity being exposed.

## Success metrics

| Metric | Target | Source |
|--------|--------|--------|
| Weekly active users / registered | ≥ 25 % in semester | Analytics |
| Reviews per active reviewer per semester | ≥ 2 | Backend |
| Faculty with ≥ 5 reviews (per university) | ≥ 60 % within one semester of launch | Backend |
| Median time from app open to a faculty detail page | < 10 s | Analytics |
| Reported content resolved | < 48 h median | Admin dashboard |
| Crash-free users | ≥ 99.5 % | Crashlytics |

## Non-goals

- Reviewing courses, hostels, food, or anything other than faculty (maybe later; not in v3).
- Public web reading of reviews (only deep-link landing pages, `REQ-PLT-005`).
- Direct messaging between users.
- Faculty accounts or replies from faculty inside the app.
- Paid features or ads.
- Web or desktop clients (beyond the admin dashboard in the backend repo).
- Offline writing beyond saving drafts locally.

## Milestones

| Milestone | Content |
|-----------|---------|
| **M0 Foundations** | CI/CD, admin setup, known bugs, specs (this system) |
| **M1 KMP core** | `shared` module, Ktor, Koin, SQLDelight, shared ViewModels; Android switched over |
| **M2 Multi-university** | University picker, Microsoft sign-in, scoping, faculty suggestions |
| **M3 Community** | Votes, replies, report, block, reputation, multi-criteria, discovery |
| **M4 Android launch** | Design revamp, Firebase platform, legal, Play readiness, v1→v2 cutover |
| **M5 iOS launch** | SwiftUI app, App Store submission |
| **Later** | AI summary and other deferred items |

Epics (app repo): #119 KMP migration · #120 Design system & UI revamp · #121 Multi-university ·
#122 Community · #123 Firebase platform · #124 Launch readiness · #125 iOS app · #126 Discovery.
