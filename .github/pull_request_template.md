## What and why

<!-- One issue per PR. Keep it to the files the issue lists under "Touches". -->

Closes #

## How I tested it

<!-- Device/emulator, API level, steps. Screenshots or a short clip for UI changes. -->

## Definition of done

- [ ] Branch is `type/<issue#>-slug` and the title is a conventional commit (`feat: ...`, `fix: ...`)
- [ ] `./gradlew detekt :app:lintDebug testDebugUnitTest assembleDebug` passes locally
- [ ] New logic has a unit test; no test was weakened or deleted to go green
- [ ] No new entries added to `config/detekt/baseline.xml` or `app/lint-baseline.xml`
- [ ] API changes match the OpenAPI spec in Kritique-Backend
- [ ] No secrets, `local.properties` or `google-services.json` committed
- [ ] No AI attribution in any commit or in this description
