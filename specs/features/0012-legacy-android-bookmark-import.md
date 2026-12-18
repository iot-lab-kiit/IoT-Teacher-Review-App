---
id: "0012"
title: Legacy Android bookmark import
status: In Progress
owners: []
issues: ["#238", "#213", "#217", "#147"]
requirements: ["REQ-FAC-008", "REQ-AUTH-005"]
platforms: [android]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0012 — Legacy Android bookmark import

## 1. Summary

Move legacy Android bookmark membership into the shared SQLDelight store so users can keep saved faculty through the v3 cutover. [Spec 0006](0006-bookmarks.md) describes the v2 store, and [spec 0010](0010-shared-storage-foundation.md) defines the initial shared schema. #213 supplies the importer, and #217 activates it as part of the Android bookmark cutover.

## 2. Legacy source

- Read `bookmarked_faculties` from the app-private `kritique_bookmarks` SharedPreferences file. The value is a JSON array of faculty snapshots saved newest first. Each entry requires a nonblank string `_id`. Treat IDs as opaque and keep their exact value. Collapse repeated IDs using the first occurrence. Membership import can proceed when optional display fields are absent.
- A missing key means there is no legacy input. A valid empty array is a valid import with no rows. A wrong preference type, an invalid array, or an entry without a valid ID leaves the original preference intact and returns a recoverable invalid-source result. The importer does not log the source or its contents.
- The preferences belong to the device and contain no account identifier. The importer must not infer ownership from the active Firebase session. Activation and visibility require the ownership decision in section 6.

## 3. Transaction and recovery

1. Run the handoff before the shared bookmark screen first reads or changes membership. Serialize import and cleanup attempts with bookmark writes, and stop legacy writers before reading the final preferences snapshot.
2. Insert missing membership rows and a completion marker in a single SQLDelight transaction. Existing membership stays intact. A rollback leaves no imported rows or marker behind, so a later attempt can start again from the preserved source.
3. After the transaction commits, remove only `bookmarked_faculties` and check that removal succeeded. If cleanup fails or the app stops after commit, the next attempt retries cleanup using the durable marker. It must not replay the import or restore a bookmark removed after the commit.
4. The persisted marker is added by a versioned SQLite migration (schema 3 to 4, `3.sqm`, table `legacy_import`). Keep bookmark membership and the marker within app-private storage. The cutover must exclude the database and remaining legacy input from backup, and prevent residual source data from repopulating a cleared account database. Follow the [storage privacy conventions](../conventions/security-privacy.md#storage-on-device).

The importer operates offline. #208 owns the remote repository and its sync policy. #217 owns the first-launch presentation, which may need more display data than spec 0010 stores.

## 4. Acceptance and test plan

| Criterion | Given / When / Then |
|---|---|
| AC-0012-1 | Given a legacy list with repeated IDs and a destination with existing rows, when import commits, then each distinct legacy ID has one membership row and existing membership is preserved. |
| AC-0012-2 | Given invalid legacy input or a write failure midway through the transaction, when the importer returns, then the preference bytes and existing membership remain available. No completion marker is recorded. Retrying after a transient write failure converges to one row per ID. |
| AC-0012-3 | Given a commit followed by interrupted preference cleanup, when the app restarts and retries, then cleanup finishes without reimporting rows. A bookmark removed after the original commit remains removed. |
| AC-0012-4 | Given an existing schema 1 database with saved membership, when the marker migration runs, then the existing rows survive and a subsequent import can commit and resume cleanup safely. |

Run JVM tests with synthetic legacy preferences and a real test SQLite database. Inject transaction failures and preference cleanup failures separately. Reopen the database between attempts to verify recovery after process restart.

## 5. Dependencies

#213 follows #208 and #211. #217 follows #213 and #210. Backend [#71](https://github.com/iot-lab-kiit/Kritique-Backend/issues/71) tracks the v1-to-v2 ID cutover. The proposed importer preserves the source ID and leaves v2 identity reconciliation to the repository and cutover.

## 6. Implementation (#213)

`LegacyBookmarkImporter` (shared, commonMain) imports into device-scoped rows (`account_id = ''`), which no signed-in repository reads. `AndroidLegacyBookmarkSource` (androidMain) adapts the preferences. Nothing calls the importer yet, and no screen shows device-scoped rows, so the decisions below don't block this slice. They gate activation in #217.

## 7. Decisions for activation (#217)

Settled in [spec 0020](0020-bookmark-screen-on-shared-state.md) §2:

- [x] Device-scoped bookmarks are merged into the first account that signs in, without a prompt. Each merged row leaves the device, so sign-out or a second account on the same device doesn't receive it. Account cleanup on sign-out and deletion is #216.
- [x] Legacy order is kept (newest first). Display fields come from v2 or the stored faculty copy. A v1 ID that v2 doesn't know (404) stays on the device, unshown and not uploaded, until BE#71. An imported bookmark syncs only after its ID resolves in v2.
