## What and why

<!-- One issue per PR. Keep it to the files the issue lists under "Touches". -->

Closes #
Spec: specs/features/NNNN-slug.md <!-- required on feat/ branches; delete the line for non-feature PRs -->

## Acceptance criteria covered

<!-- List each AC from the spec this PR satisfies and how it's verified. -->

| AC | Verified by |
|----|-------------|
| AC-NNNN-1 | `TestClass.ac_NNNN_1_...` / manual steps |

## Spec changes

<!-- "None", or what this PR amends in the spec and why. Reviewers must approve amendments explicitly. -->

## How I tested it

<!-- Device/emulator, API level, steps. Screenshots or a short clip for UI changes. -->

## Definition of done

- [ ] Branch is `type/<issue#>-slug` and the title is a conventional commit (`feat: ...`, `fix: ...`)
- [ ] Implements only what the spec says; spec updated in this PR if behaviour changed (status set to `In Progress` / `Implemented`)
- [ ] `./gradlew detekt :app:lintDebug testDebugUnitTest assembleDebug` and `bash specs/check.sh` pass locally
- [ ] Every AC covered by a test (named with its AC ID) or a manual check from the spec's test plan
- [ ] No test was weakened or deleted to go green
- [ ] No new entries added to `config/detekt/baseline.xml` or `app/lint-baseline.xml`
- [ ] All UI states from the spec handled; accessibility checklist (`specs/conventions/design-system.md`) done
- [ ] New analytics events are in `specs/conventions/analytics.md`; no PII logged
- [ ] API changes match the OpenAPI spec in Kritique-Backend
- [ ] No secrets, `local.properties` or `google-services.json` committed
- [ ] No AI attribution in any commit or in this description
