---
id: "0023"
title: Sign-in and profile on shared state
status: In Progress
owners: []
issues: ["#216", "#144"]
requirements: ["REQ-AUTH-001", "REQ-AUTH-005", "REQ-PRO-001", "REQ-PRO-002"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0023 — Sign-in and profile on shared state

## 1. Summary

Sign-in, the profile, sign-out and account deletion move onto shared ViewModels behind the `USE_SHARED_V2` build switch from [spec 0019](0019-faculty-screens-on-shared-state.md). Release builds stay on v1 ([spec 0001](0001-sign-in.md), [spec 0007](0007-profile-and-account.md)). Firebase SDK calls stay in the Android app. Shared code reaches them only through `NativeSignIn` and `NativeSignOut`, and all of them go through `AndroidFirebaseSessionOwner`, so the token provider sees every sign-in change.

## 2. Behavior

1. **Sign-in.** The Android screen gets a Google credential as today. `SignInViewModel.signIn` runs the native Firebase sign-in, then `ensureMe` with that session, which creates the v2 account on first sign-in. If the native step fails, nothing is sent. If the account step fails, the native sign-in is undone, so the app never stays half signed in. Errors map to `ScreenError`. Forbidden (an email the server doesn't accept) and UpdateRequired get their own copy.
2. **Profile.** `AccountViewModel` loads `getMe`: name, anonymous name, email and photo, seen only by the user. It shows loading, error and retry states.
3. **Local data wipe.** Sign-out and account deletion clear, in one transaction: account bookmarks, all review drafts and the faculty cache ([storage privacy conventions](../conventions/security-privacy.md#storage-on-device)). Device bookmarks imported from v1 stay for the next sign-in ([spec 0020](0020-bookmark-screen-on-shared-state.md)). This settles the cleanup that specs 0020 and 0022 left to #216.
4. **Sign-out.** Wipe, then native sign-out, then the auth screen. If the wipe fails, the user stays signed in and can retry.
5. **Account deletion.** After the existing confirmation dialog, `deleteMe` is sent bound to the current session ([spec 0017](0017-shared-account-and-review-repositories.md)). On success: wipe, native sign-out, auth screen. The native sign-out happens even if the wipe fails, because the account is already gone. On failure, nothing changes and an error shows.

Not in this slice: showing account bookmarks offline at launch. It needs the account ID stored locally and gets its own follow-up issue. Terms acceptance is a separate feature.

## 3. Acceptance and test plan

| Criterion | Given / When / Then |
|---|---|
| AC-0023-1 | Given a failed native sign-in, then no request is sent. Given a successful one, then `PUT /v2/me` runs and the account is shown signed in. Given the account step fails (403), then the native sign-in is undone and `Forbidden` is reported. |
| AC-0023-2 | Given the profile can't load, then an error shows. After `load()` succeeds, the user's own details show. |
| AC-0023-3 | Given stored account bookmarks, drafts, faculty cache and a v1 device bookmark, when the user signs out, then everything except the device bookmark is deleted and the native sign-out runs. No delete request is sent. |
| AC-0023-4 | Given a failed `DELETE /v2/me`, then nothing is wiped and the user stays signed in. After it succeeds, the data is wiped and the native sign-out runs. |
| AC-0023-5 | Manual on staging (issue #216): with the switch on and a staging Firebase config, sign in, view the profile, sign out, sign in again, then delete the account. Each lands where spec 0007 says. |

AC-0023-1..4 are common tests with MockEngine and real SQLite on the Android host and the arm64 iOS simulator. AC-0023-5 needs the v2 staging backend and real Firebase.

## 4. Dependencies

Follows #207 (account repository) and #210 (Swift interop).
