---
id: "0020"
title: Bookmark screen on shared state
status: In Progress
owners: []
issues: ["#217", "#144"]
requirements: ["REQ-FAC-008", "REQ-AUTH-005"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0020 — Bookmark screen on shared state

## 1. Summary

The Android bookmark screen and the bookmark icon on the faculty detail screen move onto a shared `BookmarksViewModel`, behind the `USE_SHARED_V2` build switch from [spec 0019](0019-faculty-screens-on-shared-state.md). Release builds stay on v1. On first use, bookmarks saved by the v1 app are imported ([spec 0012](0012-legacy-android-bookmark-import.md)) and merged into the signed-in account ([spec 0014](0014-shared-bookmark-repository.md)).

## 2. Behavior

1. **Start.** On creation the ViewModel runs the legacy import (Android only), opens the account's `BookmarkRepository` for the current sign-in, merges device bookmarks, then refreshes from v2. The account ID comes from `ensureMe`, sent with the same `TokenSession` as the bookmark requests.
2. **Merge (decision for spec 0012 §7).** Device-scoped bookmarks are merged into the first account that signs in, **without a prompt**. Each ID must resolve with `getFaculty` first. A resolved ID is saved with `saveBookmark`, then its device row is deleted, so a later account on the same device doesn't receive it. IDs are merged oldest first, so the newest legacy bookmark ends up at the front.
   - A 404 means v2 doesn't know the ID (a v1-only ID before BE#71). The row stays on the device, isn't shown and isn't uploaded. It's retried on the next start.
   - Any other failure stops the merge. Remaining rows stay on the device and are retried on the next start or `retry()`.
3. **Display.** Items follow the repository's confirmed order. Each item's details come from `FacultyDetailRepository` (stored copy first, then v2). An item shows once its details load. Details that failed with nothing stored are fetched again on `retry()`.
4. **Changes.** `remove` and `toggle` go through the repository (optimistic, rolled back on failure). A failure sets `error`, and the list keeps the confirmed state.
5. **Lifetime.** One ViewModel per sign-in, owned by the home destination. The v1 bookmark repository isn't created when the switch is on, so the legacy writer is stopped before import.
6. **Backup.** The shared database (`kritique.db` and its journal files) is excluded from cloud backup and device transfer. The v1 preferences keep their current backup behavior until v1 is removed (#219).

Not in this slice: clearing account bookmarks on sign-out and account deletion belongs to #216, which routes sign-out through the session owner. Showing account bookmarks offline at launch needs the account ID without a request, which is also #216.

## 3. Acceptance and test plan

| Criterion | Given / When / Then |
|---|---|
| AC-0020-1 | Given a v1 bookmark list with an ID v2 knows, when the ViewModel starts signed in, then the bookmark is saved to the account, shown with its details, removed from device rows, and the v1 key is deleted. |
| AC-0020-2 | Given a merged bookmark, when the user removes it and the app restarts, then it stays removed on the server and in storage. |
| AC-0020-3 | Given one ID v2 doesn't know and one save that fails, when the ViewModel starts, then nothing is uploaded for the unknown ID, both stay on the device and an error shows. After `retry()`, the known ID is merged and the unknown one stays on the device. |
| AC-0020-4 | Given no sign-in, when the ViewModel starts, then nothing is merged or written and `SignedOut` is reported. |

Common tests run with MockEngine and real SQLite on the Android host and the arm64 iOS simulator.

## 4. Dependencies

Follows #213 (import) and #210 (Swift interop). Backend [#71](https://github.com/iot-lab-kiit/Kritique-Backend/issues/71) maps v1 IDs to v2. Until then, v1-only IDs wait on the device.
