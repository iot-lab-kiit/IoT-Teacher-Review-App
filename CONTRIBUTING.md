# Contributing to Kritique (IoT Teacher Review App)

Several people work on this repo at once. These rules exist so two people never build the same thing or edit the same files in parallel. CI enforces most of them. See [docs/ci.md](docs/ci.md) for every gate.

## 1. Pick an issue

- Browse [open issues](https://github.com/iot-lab-kiit/IoT-Teacher-Review-App/issues) and filter by label:
  - **`status:ready`**: free to pick. Avoid `status:blocked`; its "Blocked by" issues aren't done yet.
  - **`area:*`**: the part of the codebase (`area:android`, `area:shared`, `area:ios`, `area:design-system`, `area:firebase`, `area:ci`, `area:legal`).
  - **`P0`/`P1`/`P2`**: priority. `P0` blocks a launch.
  - **`size:S`/`M`/`L`**: roughly ≤1 day, 2–4 days, or a week or more.
  - **`good first issue`**: a good starting point.
- **Claim it:** assign yourself and comment "taking this". Unassigned means free. If you stop, unassign yourself.
- Each issue lists **Touches** (the files and modules it changes). Don't edit files outside that list. If you need to, comment on the issue first.
- Backend work happens in [Kritique-Backend](https://github.com/iot-lab-kiit/Kritique-Backend). API changes go into its OpenAPI spec first.

## 2. Spec first

- Find the feature spec for your issue in [specs/features/](specs/features/README.md). No spec and the change is non-trivial? Your first PR is the spec: copy `specs/features/_TEMPLATE.md`, open it on a `docs/<issue#>-slug` branch, get it reviewed and merged as `Approved`.
- `size:S` work may put spec and code in one `feat/` PR; set the spec to `In Progress`.
- `feat/` PRs must include `Spec: specs/features/NNNN-slug.md` in the description, and that spec must be `Approved`, `In Progress` or `Implemented` (CI job `spec-link`). Trivial `feat/` changes get the `no-spec` label from a maintainer.
- Implement only what the spec says. If it is wrong or incomplete, amend it in the same PR and say so at the top of the description.
- Big technical decisions (new library, module, pattern, platform) need an ADR in [docs/adr/](docs/adr/README.md).

## 3. Branch, commit, PR

We work trunk-based: short-lived branches off `master`, merged back by squash.

```bash
git switch master && git pull
git switch -c feat/123-short-slug        # type/<issue#>-slug
git config core.hooksPath .githooks      # once per clone: local no-AI-attribution check
```

- **Branch:** `feat|fix|docs|test|chore|refactor|perf|ci|build/<issue#>-slug`.
- **PR title:** a conventional commit, e.g. `feat: add upvote button to review card`. Start the subject in lowercase, with no trailing period. The squash commit takes this title.
- **PR description:** must include `Closes #123` and, on `feat/` branches, `Spec: specs/features/NNNN-slug.md`.
- **Commits:** no AI co-author trailers or "generated with" lines.
- **Scope:** one issue per PR. Keep PRs small. A PR touching 40 files will sit unreviewed.

## 4. Run the gates locally before pushing

You need JDK 21, a `local.properties` with `BASE_URL="https://.../"`, and `app/google-services.json`. Ask a maintainer for both, or copy `ci/google-services.json` for a build that compiles but can't log in.

```bash
./gradlew detekt :app:lintDebug testDebugUnitTest assembleDebug
```

- **detekt** (including ktlint formatting rules, Android Studio style via `.editorconfig`) and **Android Lint** run against committed baselines. Old findings are tolerated; anything new fails. Fix new findings. Don't regenerate the baselines to make them go away.
- Add a unit test for any new logic.

## 5. Review and merge

- `ci-ok` and `hygiene-ok` must be green, with one approving review. CODEOWNERS routes reviews.
- Merges are squash only. Delete the branch after merging.
- Merges to `master` will ship to the Play internal track once CD lands. Keep `master` releasable.

## Code guidelines

- Kotlin, Jetpack Compose (Android), SwiftUI (iOS). Shared logic goes in the KMP `shared` module once it exists.
- Specs, architecture and conventions: see [AGENTS.md](AGENTS.md) and [specs/](specs/README.md).
- Follow the existing module boundaries: `auth`, `review`, `history`, `profile`, `core:design`, `core:network`, `data`.
- Never commit secrets, `local.properties` or `google-services.json`. CI runs gitleaks on every commit.

Be kind in reviews. Thanks for contributing!
