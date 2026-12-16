---
id: "0010"
title: Shared SQLDelight foundation
status: Implemented
owners: []
issues: ["#232", "#211", "#147"]
requirements: ["REQ-NFR-008", "REQ-REV-008", "REQ-FAC-008", "REQ-AUTH-005"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-17
---

# 0010 — Shared SQLDelight foundation

## 1. Summary

Create the shared database schema and Android and iOS driver factories for faculty, bookmarks and review drafts. The database can be created and exercised on both platforms without connecting it to a running app feature. This follows [ADR-0005](../../docs/adr/0005-sqldelight-local-cache.md) and the [target architecture](../architecture/target.md#caching-and-offline).

## 2. Requirements supported

| ID | Foundation delivered by #211 |
|---|---|
| REQ-NFR-008 | Typed local faculty storage for the offline faculty detail work in #212. |
| REQ-FAC-008 | Independent bookmark membership records for #213 and #217. |
| REQ-REV-008 | Local draft records for persistence and restoration in #218. |
| REQ-AUTH-005 | A local database for a future account cleanup integration. |

## 3. Schema and driver contract

- SQLDelight MUST generate one typed database from `shared/src/commonMain/sqldelight/`. Both platform factories MUST open that same schema and preserve supported data when reopening a database. Android uses the Android SQLite driver and iOS uses the native SQLite driver for both arm64 targets.
- The schema and generated queries MUST use SQL supported by Android's platform SQLite at the app's minimum API level, currently API 26, and by the supported iOS driver. Host JVM test results verify the shared queries, while platform compatibility remains a requirement on the statements used by those queries.
- The first schema MUST support a faculty record keyed by an opaque faculty ID, with a local display name, and one bookmark membership row per faculty ID. A bookmark MUST be representable before its faculty record is cached, and deleting a faculty cache entry MUST preserve the bookmark.
- The first schema MUST support a draft record keyed by an opaque local draft key, with its faculty ID and feedback text. Blank feedback is valid in a local draft. This storage key leaves the creation and editing policy to #218. The remaining form fields will be specified with that feature.
- Generated queries MUST support writing and reading a record by key for each table and deleting a faculty cache record by faculty ID. Repeated faculty and draft writes update the row for that key. Repeated bookmarks preserve one membership row per faculty ID. Test data uses synthetic identifiers and values. These rows are local models and contain no raw API response, reviewer identity or credentials.
- This is the first SQLDelight schema for the app. It MUST create a fresh database at version 1. The existing Android bookmark preferences are a separate store covered by #213. Future changes to a shipped schema MUST provide versioned `.sqm` migrations and test the supported upgrade paths, following ADR-0005.

## 4. Data and privacy

The foundation introduces no API calls, analytics events or production writes. Factories MUST keep persistent files in platform-private app storage. Before features use the database, their integration MUST exclude it from backups and ensure it is cleared on sign-out and account deletion, as specified in [storage privacy conventions](../conventions/security-privacy.md#storage-on-device). #211 adds no UI or session integration.

## 5. Acceptance criteria and test plan

| ID | Given / When / Then | Verification |
|---|---|---|
| AC-0010-1 | Given a fresh test database, when the generated queries write and read one row of each kind, then the stored IDs and values round-trip through the shared schema, including a blank draft. | Run the same `commonTest` smoke cases with a JVM SQLite test driver on Android's host unit-test target and SQLite on the iOS simulator. |
| AC-0010-2 | Given an uncached faculty ID, when the same faculty is bookmarked twice and its cache record is later inserted and deleted, then exactly one bookmark row remains and its lookup still succeeds. | Run the shared schema test on both targets. Verify that repeated writes update faculty and draft records by key. |
| AC-0010-3 | Given the Android and iOS production driver factories, when their targets compile against the generated database, then each platform can supply a driver for the same schema. Given a new on-disk database in the test harness, when it is closed and reopened, then its schema version and written rows are preserved. | Run `:shared:testDebugUnitTest` and inspect the smoke results. On ARM64 macOS, run `:shared:iosSimulatorArm64Test` and `:shared:assembleSharedDebugXCFramework` to cover simulator execution and compilation of both iOS slices. Use isolated temporary files for the reopen check. |

## 6. Out of scope

- Faculty detail caching, staleness and offline UI (#212).
- Android SharedPreferences import, remote bookmark sync and bookmark cutover (#213, #217).
- Draft autosave, process-death restoration, form fields and clearing after submission (#218).
- Wiring to DI, production features or account lifecycle.

## 7. Decisions for follow-up specs

- #212 will specify the faculty detail fields and freshness policy using the approved shared read model from #206. #211 does not mirror a proposed backend response shape.
- #213 and #217 will specify bookmark ordering and migration ownership using the legacy store documented in [spec 0006](0006-bookmarks.md). #211 only establishes membership identity.
- #218 will specify how new and edited drafts are keyed and how the form documented in [spec 0004](0004-write-and-edit-review.md) is serialized, restored and cleared. The app cutover must establish the backup exclusions and the session cleanup before this storage receives real user data.
