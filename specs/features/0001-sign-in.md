---
id: 0001
title: Sign in
status: Implemented
owners: ["@harshkumarsingh12"]
issues: ["#132", "#160", "#152", "#130"]
requirements: ["REQ-AUTH-001", "REQ-AUTH-004"]
platforms: [android]
supersedes: null
superseded_by: null
updated: 2026-12-15
---

# 0001 — Sign in

> As-is baseline for v2.0.0. v3 changes: Microsoft sign-in (#160), university picker and domain errors
> (#152), per-request token refresh (#130/#141). Those issues amend this spec or add new ones.

## 1. Summary

A student signs in with their Google account. Firebase Auth verifies them; the backend creates their
user record (with an anonymous name) on first sign-in. The KIIT-only restriction is enforced by the
backend, not the app.

## 2. Requirements covered

| ID | How |
|----|-----|
| REQ-AUTH-001 | Google sign-in via Firebase, then `POST /authenticate`. |
| REQ-AUTH-004 | Firebase keeps the session across restarts; start route depends on `currentUser`. Token refresh per request is **not** done yet (#130). |

## 4. Behaviour

1. On launch, `MainNavGraph` opens **home** if `FirebaseAuth.currentUser != null`, else **auth**.
2. Auth shows an onboarding animation and a "Sign in with Google" button (`GoogleLoginButton`).
3. The Google credential goes to `AuthViewModel` → `UserRepo.loginUser(credential)`:
   1. `FirebaseAuth.signInWithCredential(credential)`.
   2. Get the ID token, `POST /authenticate { token }`.
   3. On any failure: **sign out of Firebase** (so the user isn't half-signed-in) and show the error.
4. On success, navigate to home and clear auth from the back stack.

Rules:
- The backend rejects non-KIIT accounts (`ALLOW_KIIT_ONLY` on v1); the app shows the server message.
- Every request carries `version: <versionName>`; the server can reject outdated versions.

## 5. UI states

| State | Shown |
|-------|-------|
| Idle | Onboarding + Google button |
| Loading | Button shows progress; disabled |
| Failed | Error message from the server or exception; button re-enabled (`ResetAuthApiState`) |
| InternetError | "No internet" message |
| Success | Navigates to home |

## 6. API

| Call | Behaviour |
|------|-----------|
| `POST /authenticate { token }` | Creates the user if missing. Non-success → sign out of Firebase, show error. |

## 8. Analytics

None today. v3: `login_completed`, `login_failed` (see registry).

## 10. Acceptance criteria (as built)

- **AC-0001-1** — Given a signed-out user, when they complete Google sign-in with an account the backend
  accepts, then they land on the home tab and back doesn't return to auth.
- **AC-0001-2** — Given the backend rejects the account, when sign-in completes, then the user stays on
  auth, sees the error, and `FirebaseAuth.currentUser` is null.
- **AC-0001-3** — Given a signed-in user, when they relaunch the app, then home opens without signing in again.

## 11. Test plan

Manual today (no tests exist). #149 adds shared tests when the logic moves to KMP.

## 12. Out of scope

Microsoft sign-in, university picker, App Check — separate specs.
