---
id: 0007
title: Profile, sign out, delete account
status: Implemented
owners: ["@harshkumarsingh12"]
issues: ["#157", "#180", "Kritique-Backend#61", "Kritique-Backend#29"]
requirements: ["REQ-PRO-001", "REQ-PRO-002", "REQ-AUTH-005"]
platforms: [android]
supersedes: null
superseded_by: null
updated: 2026-12-15
---

# 0007 — Profile, sign out, delete account

> As-is baseline for v2.0.0. v3 changes: settings screen (#157), web deletion URL (#180), full deletion
> cascade (BE#61), no semester row for non-KIIT users.

## 1. Summary

The Profile tab shows the user's own details and lets them sign out or delete their account.

## 4. Behaviour

1. Loads `POST /authenticate { token }` → `RemoteUser` (name, email, photo, anonymous name). Only the user
   sees their real details.
2. **Semester** row: derived on the client by `findSemester(rollNumber)` from the first two digits of the
   email local part (KIIT roll number = joining year) and the current month (July–December = odd
   semester). Shows "Not Found" if unavailable. ⚠ Throws for emails that don't start with two digits;
   v3 removes this.
3. **Sign out** → `FirebaseAuth.signOut()` → navigate to auth.
4. **Delete account** → confirmation dialog → `DELETE /authenticate/{uid}` → on success Firebase sign-out
   → auth. (Server-side ownership check missing: BE#29.)

## 5. UI states

Loading shimmer · profile · error + retry. Sign-out/delete show progress, then navigate.

## 10. Acceptance criteria (as built)

- **AC-0007-1** — Given a signed-in user, when Profile opens, then their name, email, photo and anonymous name show.
- **AC-0007-2** — Given the user signs out, then they land on auth and relaunching keeps them signed out.
- **AC-0007-3** — Given the user confirms deletion, then the backend user is deleted and they land on auth.

## 11. Test plan

Manual today.
