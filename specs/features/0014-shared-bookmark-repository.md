---
id: "0014"
title: Shared bookmark repository
status: Implemented
owners: []
issues: ["#208", "#213", "#217", "Kritique-Backend#26"]
requirements: ["REQ-FAC-008", "REQ-NFR-008", "REQ-AUTH-005"]
platforms: [android, ios]
supersedes: null
superseded_by: null
updated: 2026-12-19
---

# 0014 — Shared bookmark repository

## 1. Scope

Implement the shared bookmark state and persistent membership behind the existing bookmark feature
[0006](0006-bookmarks.md). Follow the [target architecture](../architecture/target.md#caching-and-offline),
[transport spec 0011](0011-shared-v2-http-transport.md) and [SQLDelight foundation 0010](0010-shared-storage-foundation.md).
Use the published [v2 bookmark operations](https://github.com/iot-lab-kiit/Kritique-Backend/blob/main/openapi/v2.yaml).

## 2. Account ownership and storage

- Create one repository for the active sign-in. The native owner supplies the stable authenticated account
  identifier and the opaque `TokenSession` for that sign-in together. Keep the account identifier local
  to the app-private database as the membership ownership key.
- SQLDelight stores confirmed membership and newest-first order per account. A new repository reads
  its account's confirmed rows from disk, including when the network is unavailable. Faculty IDs are
  opaque and membership is independent of cached faculty display fields.
- Migrate schema 1 to schema 2, preserving every existing bookmark as ownerless membership. Ownerless
  rows stay independent from confirmed account rows, even for the same faculty ID. They are neither
  displayed by this repository nor uploaded by a background refresh. #213 preserves legacy input and
  #217 resolves each ID in v2 before associating it with the signed-in account, without a prompt
  (decision recorded in spec 0020 §2).
- Feature activation must discard the old repository and its state when the sign-in changes. A serialized
  clear operation revokes that repository and deletes its confirmed rows. Failed cleanup can be retried.
  A successful cleanup makes subsequent clears of that repository a no-op. The owner completes cleanup
  before recreating the repository for that account and does so outside the native token-task gate. On sign-out or account deletion the native session
  owner also clears account-scoped data, including storage cleanup and backup exclusion
  under the existing privacy conventions.

## 3. Synchronization and mutations

- Read `listBookmarks` with the active session, a limit of 50 and the opaque next cursor until an explicit
  null cursor ends the list. Retain server order, collapsing duplicate faculty IDs at their first occurrence.
  Reject missing, malformed, empty or repeated cursors. A complete successful read replaces confirmed
  membership for that account in a single transaction. Incomplete reads leave the confirmed list available.
- Bind **every** protected read and mutation, including the first send of each logical request, to the
  repository's originating `TokenSession`. Existing transport retries and refresh policy apply. An unavailable
  or replaced session must not cause a write with a different account's credentials.
- Serialize mutations and refreshes in the repository. Publish successful additions at the front, preserve
  existing order for duplicate saves, and remove the selected ID on deletion. Show each proposed state
  optimistically in memory while the request is in progress.
- Send the idempotent `saveBookmark` PUT or `deleteBookmark` DELETE for the opaque faculty ID. On 204,
  persist confirmed membership in one transaction. On transport error, cancellation before the local
  commit or failed local persistence, restore the preceding visible state and preserve the prior confirmed data. Return typed
  errors and propagate cancellation. A later complete refresh reconciles a server commit whose response
  or local write was interrupted.
- The shared repository exposes ordered membership IDs. Faculty display enrichment, the Android preference
  importer and screen integration are separate slices.

## 4. Acceptance tests

| ID | Verification |
| --- | --- |
| AC-0014-1 | A schema-1 database upgrades without losing bookmarks, faculty or drafts. Confirmed ordered membership persists across reopen and ownerless or other-account rows remain isolated. |
| AC-0014-2 | MockEngine verifies session-bound, encoded PUT and DELETE, optimistic updates, idempotent repeat behavior, confirmed persistence and exact rollback on failure or cancellation. |
| AC-0014-3 | MockEngine verifies opaque cursor traversal, atomic complete refresh, preservation on malformed or failed pages, rejection of swapped-session credentials before a send, and revocation/clear behavior. |

Run common tests with real SQLite on Android host and arm64 iOS simulator. Use synthetic identifiers and
the OpenAPI bookmark examples.
