# Security and privacy

Implements constitution sections 1, 3 and 4. Applies to every PR.

## Data we handle

| Data | Where it lives | Who can see it |
|------|----------------|----------------|
| Firebase uid | Firebase, backend, analytics user id | Backend, the user |
| Name, email, photo URL | Firebase, backend user row | The user (profile), admins via audit-logged dashboard |
| Anonymous name | Backend | Everyone in the user's university |
| Reviews, replies, votes, reports, blocks | Backend (D1) | Content: university members (authorless); reports/blocks: the user + moderators |
| FCM device token | Backend | Backend only |
| Bookmarks, drafts, cache | Device (SQLDelight / today SharedPreferences) and backend (bookmarks) | The user |

Any new personal data needs a "Data collected" section in its spec plus updates to the privacy policy
(#177), Play Data safety and App Store privacy labels (`REQ-LEG-005`).

## Tokens and secrets

- Firebase ID tokens live only in memory inside the Firebase SDK; fetch per request through
  `TokenProvider`. Never persist, log, or put tokens in URLs.
- No API keys or secrets in code. `google-services.json` / `GoogleService-Info.plist` and
  `local.properties` are git-ignored; CI injects them from secrets. gitleaks runs on every push.
- Release builds are minified (R8) and signed by Play App Signing.

## Logging

- Release builds: **no HTTP body logging**, no request headers (#129). Debug builds may log
  method + path + status only.
- Never log: tokens, emails, names, review/reply/report text, search queries.
- Crashlytics: set the uid as user id; custom keys limited to `university_id`, `screen`, `request_id`.
- Use a single `Logger` wrapper that is a no-op in release for anything above `warn`.

## Network

- HTTPS only (`usesCleartextTraffic=false`; ATS on iOS). No certificate pinning (Cloudflare rotates certs).
- App Check token on every request (`REQ-PLT-004`).
- Treat every response as untrusted: validate/decode safely; tolerate unknown fields and enums.

## Storage on device

- SQLDelight cache in app-private storage; wiped on sign out and account deletion.
- No personal data in `SharedPreferences`/`UserDefaults` beyond preferences (theme, flags).
- Disable backups of cache/token-adjacent data (`android:dataExtractionRules` excludes the database).

## Anonymity checklist (every PR that shows user content)

- [ ] Only `anonName` (and badges) shown for other users — never name/email/photo.
- [ ] No identifying field read from another user's object, even if the API sent it (report it as a backend bug).
- [ ] Screenshots/share cards don't include the viewer's own identity.

## Compliance hooks

- Account deletion in-app and on the web (Play requirement) — `REQ-PRO-002`.
- UGC requirements (App Store 1.2 / Play UGC policy): filter, report, block, published contact — `REQ-MOD-*`, `REQ-LEG-*`.
- Terms acceptance versioned and stored server-side — `REQ-LEG-002`.
