# CI gates

There are two required checks. Each one is an aggregator job, so gates can be added or removed without touching branch protection.

| Required check | Workflow | Fails when |
|---|---|---|
| `ci-ok` | `.github/workflows/ci.yml` | any of the gates below fails or is cancelled (skipped counts as passing) |
| `hygiene-ok` | `.github/workflows/pr-hygiene.yml` | PR title, branch name, issue link, spec link or AI-attribution check fails |

## Gates in `ci-ok`

| Job | What it checks |
|---|---|
| `changes` | Separate path filters for Android and iOS. Docs-only PRs still run the shared Android unit tests. |
| `wrapper` | `gradle-wrapper.jar` is an official Gradle release. |
| `static` | `./gradlew detekt :app:lintDebug`. detekt (with ktlint formatting) and Android Lint each run against a committed baseline (`config/detekt/baseline.xml`, `app/lint-baseline.xml`). Only new findings fail. |
| `test` | Runs `testDebugUnitTest` for all modules on Android changes. Other PRs run `:shared:testDebugUnitTest`, which includes `commonTest`. All unit tests use the CI fixtures. It then publishes Kover JVM coverage for `shared` to the job summary and the `shared-coverage` artifact (HTML and XML). Coverage is reported, not gated. Native tests run separately in `ios-test`. |
| `ios-test` | Runs `:shared:iosSimulatorArm64Test` with the CI fixtures on an Arm64 macOS runner for changes to `shared/`, `iosApp/`, or build inputs used by the simulator job. Skips Android-only changes and publishes JUnit reports when it runs. |
| `build` | `assembleDebug` + `assembleRelease` (R8). Fails if the release APK is over the `APK_BUDGET_MB` budget (10 MB, about 2x the current 4.6 MB). The size is printed in the job summary. |
| `secrets` | gitleaks (pinned, SHA-256 verified) over the commits the PR or push adds. |
| `dependency-submission` | Sends the Gradle dependency graph of the release runtime classpaths (what ships in the APK) to GitHub. Skipped on fork PRs. Build tooling is covered by dependabot. |
| `dependency-review` | Fails a PR that adds a dependency with a known high or critical vulnerability. |

## Gates in `hygiene-ok`

| Job | What it checks |
|---|---|
| `pr-title` | Conventional commit title: `feat\|fix\|docs\|test\|chore\|refactor\|perf\|ci\|build: lowercase subject`. |
| `pr-links` | Branch is `type/<issue#>-slug` and the body has `Closes #N`. A maintainer can add the `no-issue` label for repo chores; the branch then only needs to be `type/slug`. Dependabot is exempt. |
| `no-ai-coauthor` | No AI co-author trailers or "generated with" lines in any commit, or in the PR body. |
| `spec-link` | `specs/check.sh` passes (front matter, unique spec numbers, requirement IDs). On `feat/` branches the body cites `Spec: specs/features/NNNN-slug.md`, the file exists and is `Approved`, `In Progress` or `Implemented`. A maintainer can add the `no-spec` label for trivial feature PRs. |

`codeql.yml` (java-kotlin, security-and-quality) runs on PRs that touch Kotlin, on master and weekly. Its findings show up under Security → Code scanning. An admin can make high-severity alerts block merges through the ruleset's code scanning rule.

On fork PRs, secrets aren't available. Jobs fall back to `ci/google-services.json` (a dummy Firebase config) and a placeholder `BASE_URL`, so the build still compiles.

## Secrets inventory

| Secret | Used by | Value |
|---|---|---|
| `BASE_URL` | static analysis, builds, dependency submission | Backend base URL with a trailing slash |
| `GOOGLE_SERVICES_JSON` | static analysis, builds, dependency submission | `base64 -w0 app/google-services.json` |
| *(later, CD)* `UPLOAD_KEYSTORE_BASE64`, `UPLOAD_KEYSTORE_PASSWORD`, `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD` | release build | Play upload key |
| *(later, CD)* `PLAY_SERVICE_ACCOUNT_JSON` | Play upload | Service account with release-manager access |

## Admin setup (requires repo admin)

```bash
REPO=iot-lab-kiit/IoT-Teacher-Review-App

# Secrets
gh secret set BASE_URL -R $REPO --body 'https://<backend-host>/'
base64 -w0 app/google-services.json | gh secret set GOOGLE_SERVICES_JSON -R $REPO

# Label used by the hygiene gate
gh label create no-issue -R $REPO --color cfd3d7 --description "Repo chore with no tracking issue" --force

# Environments for CD (production needs a manual approval)
gh api -X PUT repos/$REPO/environments/staging
gh api -X PUT repos/$REPO/environments/production --input - <<'JSON'
{ "reviewers": [{ "type": "User", "id": 76417029 }] }
JSON

# Ruleset on master: PR + both checks + squash only + no force-push/deletion
gh api -X POST repos/$REPO/rulesets --input - <<'JSON'
{
  "name": "master",
  "target": "branch",
  "enforcement": "active",
  "conditions": { "ref_name": { "include": ["~DEFAULT_BRANCH"], "exclude": [] } },
  "rules": [
    { "type": "deletion" },
    { "type": "non_fast_forward" },
    { "type": "pull_request", "parameters": {
        "required_approving_review_count": 1,
        "dismiss_stale_reviews_on_push": true,
        "require_code_owner_review": true,
        "require_last_push_approval": false,
        "required_review_thread_resolution": true,
        "allowed_merge_methods": ["squash"]
    } },
    { "type": "required_status_checks", "parameters": {
        "strict_required_status_checks_policy": true,
        "required_status_checks": [ { "context": "ci-ok" }, { "context": "hygiene-ok" } ]
    } }
  ]
}
JSON

# Repo settings: squash only, PR title as the commit message, delete merged branches
gh api -X PATCH repos/$REPO -F allow_merge_commit=false -F allow_rebase_merge=false \
  -F allow_squash_merge=true -f squash_merge_commit_title=PR_TITLE \
  -f squash_merge_commit_message=PR_BODY -F delete_branch_on_merge=true
```

The production reviewer id `76417029` is @harshkumarsingh12. Add more with `gh api users/<login> --jq .id`.
