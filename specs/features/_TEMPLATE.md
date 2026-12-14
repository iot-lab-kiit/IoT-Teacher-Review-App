---
id: NNNN
title: Short feature name
status: Draft            # Draft | In Review | Approved | In Progress | Implemented | Superseded | Rejected
owners: ["@github-handle"]
issues: ["#123", "Kritique-Backend#45"]
requirements: ["REQ-XXX-001"]
platforms: [android, ios]
supersedes: null         # spec id this replaces, if any
superseded_by: null
updated: YYYY-MM-DD
---

# NNNN — Short feature name

## 1. Summary

Two or three sentences: what the user can do after this ships, and why it matters.

## 2. Requirements covered

| ID | How this spec satisfies it |
|----|----------------------------|
| REQ-XXX-001 | … |

## 3. User stories

- As a **reader**, I want … so that …
- As a **reviewer**, I want … so that …

## 4. Behaviour

Normative description (MUST/SHOULD/MAY). Cover the main flow, then every alternative and edge case.

### 4.1 Main flow
1. …

### 4.2 Rules and limits
- …

### 4.3 Edge cases
- …

## 5. UI

Link the design (Figma frame). List every screen/component touched and its states.

| State | What the user sees | Trigger |
|-------|--------------------|---------|
| Loading | | |
| Content | | |
| Empty | | |
| Error (per AppError) | | |
| Offline | | |

Copy strings (exact text, with string resource keys):

| Key | Text |
|-----|------|
| `feature_title` | "…" |

Accessibility notes: labels, focus order, non-color state.

## 6. API

OpenAPI operations used (Kritique-Backend `openapi.yaml`). Don't copy schemas — link them, and note
client-side behaviour per response.

| Operation id | Method + path | Client behaviour |
|--------------|---------------|------------------|
| `operationId` | `GET /v2/...` | … |

Error codes handled: `CODE` → behaviour.

## 7. Data and state

- Domain models added/changed (shared):
- Local storage (SQLDelight tables, keys):
- ViewModel state shape + intents:

```kotlin
data class XState(/* … */)
```

## 8. Analytics

Events (must be added to `conventions/analytics.md` registry in this PR):

| Event | When | Params |
|-------|------|--------|

## 9. Data collected / privacy

New personal data? Retention? Visible to whom? (Write "None" if none.)

## 10. Acceptance criteria

Each is testable and referenced by tests (`AC-NNNN-n`).

- **AC-NNNN-1** — Given … when … then …
- **AC-NNNN-2** — Given … when … then …

## 11. Test plan

| AC | Test type | Location / name |
|----|-----------|-----------------|
| AC-NNNN-1 | Unit (ViewModel) | `shared/.../XViewModelTest.ac_NNNN_1_...` |
| AC-NNNN-2 | Manual | Steps: … |

## 12. Out of scope

- …

## 13. Rollout

Feature flag? Remote Config key? Migration? Backward compatibility with older app versions?

## 14. Open questions

- [ ] … (blocking questions must be resolved before `Approved`)

## 15. Implementation

PRs that implement this spec (filled in during In Progress):

- #…
