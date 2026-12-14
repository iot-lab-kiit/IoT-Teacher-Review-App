# Analytics

Firebase Analytics, behind the shared `AnalyticsSink` interface. Events let us measure the success
metrics in [overview.md](../product/overview.md) — nothing else. Implementation issue: F2 (#173).

## Rules

- Every event is listed in the registry below **before** it's implemented, via the feature spec PR.
- Names: `snake_case`, `object_action` past tense (`review_posted`), ≤ 40 chars. Params: `snake_case`,
  ≤ 25 per event, values ≤ 100 chars.
- **Never** send PII or free text: no emails, names, review/reply text, search query text. Faculty and
  review ids are allowed (opaque).
- User id = Firebase uid. User properties: `university_id`, `app_theme`, `notifications_enabled`.
- Respect consent: analytics collection is off until the user accepts terms (`REQ-LEG-002`), and can be
  turned off in settings.
- Screen views are logged automatically per route (`screen_view` with `screen_name` = route name).

## Registry

| Event | When | Params | Spec |
|-------|------|--------|------|
| `login_completed` | Sign-in succeeded and the backend accepted the user | `provider` (`google`/`microsoft`) | 0001 |
| `login_failed` | Sign-in failed | `provider`, `reason` (`cancelled`/`domain_not_allowed`/`network`/`other`) | 0001 |
| `faculty_searched` | Search submitted (debounced) | `result_count`, `query_length` | 0002 |
| `faculty_opened` | Faculty detail shown | `faculty_id`, `source` (`list`/`search`/`bookmark`/`deeplink`/`notification`) | 0003 |
| `review_started` | Write-review screen opened | `faculty_id`, `mode` (`new`/`edit`) | 0004 |
| `review_posted` | Review saved by the server | `faculty_id`, `mode`, `rating` (rounded int), `length_bucket` (`<100`/`100-500`/`>500`) | 0004 |
| `review_deleted` | Own review deleted | `faculty_id` | 0005 |
| `bookmark_toggled` | Bookmark added/removed | `faculty_id`, `state` (`on`/`off`) | 0006 |
| `review_vote_cast` | Vote set, changed or removed | `review_id`, `value` (`1`/`-1`/`0`) | 0008 |
| `review_sort_changed` | Review sort changed | `sort` (`helpful`/`newest`) | 0008 |
| `account_deleted` | Account deletion succeeded | — | 0007 |
| `logout_completed` | Sign out finished | — | 0007 |
