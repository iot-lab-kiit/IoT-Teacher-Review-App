# Design system

The visual source of truth is the v3 Figma file from D1 (#150, link it here when published). This file
holds the rules that make implementation consistent across Android (Compose, `core:design`) and iOS
(SwiftUI). Until D1 lands, keep using the existing Material 3 theme in `core:design/theme` — but no new
cyberpunk/among-us visuals (removed in #151).

## Principles

1. **Calm and trustworthy.** Content (ratings, reviews) first; no gimmicky effects.
2. **Fast to scan.** A faculty's quality is readable in under 3 seconds: rating, count, breakdown.
3. **Accessible by default** (`REQ-NFR-006`).
4. **Same product, native feel.** Same tokens and information architecture on both platforms;
   platform-native navigation, controls and gestures.

## Tokens

Defined once (D1), generated/hand-mirrored to `core:design` (Kotlin) and the iOS design system (Swift).
Code uses token names only — never raw values in feature modules.

| Group | Tokens (names) | Notes |
|-------|----------------|-------|
| Color | `primary`, `onPrimary`, `surface`, `surfaceVariant`, `onSurface`, `onSurfaceVariant`, `outline`, `error`, `onError`, `success`, `warning`, `ratingStar`, `upvote`, `downvote` | Light + dark sets. Text/background pairs ≥ 4.5:1; large text/icons ≥ 3:1. |
| Type | `display`, `headline`, `title`, `body`, `label` (each `L/M/S`) | Scales with system font size; never fixed `sp` that blocks scaling. |
| Spacing | `space2, 4, 8, 12, 16, 24, 32, 48` | 4-pt grid. |
| Radius | `radiusS 8`, `radiusM 12`, `radiusL 20`, `radiusFull` | |
| Elevation | `level0–3` | Prefer tonal surfaces over shadows. |
| Motion | `durationShort 150ms`, `durationMedium 250ms`, `easingStandard` | Respect "reduce motion". |

## Components (inventory)

Every component has: all states (enabled, pressed, disabled, loading, error), light/dark, a11y labels,
a preview/screenshot test.

`AppScaffold` · `TopBar` · `BottomNavBar` · `SearchField` · `FacultyCard` · `RatingStars` (display +
input) · `RatingBreakdown` · `ReviewCard` · `VoteControl` · `ReplyThread` · `Chip`/`FilterChip` ·
`SortMenu` · `PrimaryButton`/`SecondaryButton`/`TextButton` · `TextField` (with counter + error) ·
`BottomSheet` · `Dialog` · `Snackbar` · `Avatar` (anonymous letter avatar) · `Badge` · `Skeleton` ·
`EmptyState` · `ErrorState` · `OfflineBanner` · `UpdateRequiredScreen`.

## Standard UI states

Every screen spec lists which of these apply, and implementations use the shared components:

| State | Component | Rule |
|-------|-----------|------|
| Loading (first load) | `Skeleton` shaped like the content | No full-screen spinner for lists. |
| Loading (more pages) | Inline row skeleton / progress at the list end | |
| Refreshing | Pull-to-refresh indicator; content stays visible | |
| Empty | `EmptyState(illustration, title, body, action?)` | Copy says what to do next. |
| Error | `ErrorState(title, body, Retry)` | Copy from the `AppError` mapping; include retry. |
| Offline | `OfflineBanner` over cached content, or `ErrorState` if nothing cached | |
| Action failed | `Snackbar` with retry when safe | Optimistic changes roll back visibly. |
| Update required | `UpdateRequiredScreen` (blocking) | From Remote Config / 426. |

## Error copy (defaults)

| AppError | Title | Body |
|----------|-------|------|
| Offline | "You're offline" | "Check your connection and try again." |
| Server | "Something went wrong" | "We couldn't load this. Try again in a moment." |
| RateLimited | "Slow down a little" | "You're doing that too often. Try again shortly." |
| Forbidden (`UNIVERSITY_NOT_SUPPORTED`) | "Your university isn't on Kritique yet" | "Sign in with your university email, or suggest your university." |
| NotFound | "Not available" | "This may have been removed." |

Feature specs may override copy for their context.

## Accessibility checklist (every UI PR)

- [ ] Every interactive element has a label (`contentDescription` / `accessibilityLabel`) that says what it does.
- [ ] Touch targets ≥ 48×48 dp (44×44 pt iOS).
- [ ] Contrast meets the token rules in light and dark.
- [ ] Usable at 200 % font scale; no clipped text; layouts scroll.
- [ ] Logical focus order; headings marked as headings.
- [ ] State conveyed by more than color (e.g. selected vote also changes icon fill + label "Upvoted").
- [ ] Animations respect reduce-motion.
