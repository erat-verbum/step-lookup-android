# AGENTS.md

Android share-target app that turns shared Bible references into hosted STEP Bible lookup URLs and opens them in the default browser.

## Start here

- [REQUIREMENTS.md](REQUIREMENTS.md) — what the app does, from the user's point of view.
- [SPECIFICATIONS.md](SPECIFICATIONS.md) — technical decisions and what to verify.

These two documents are the source of truth. Read both before changing code and check the relevant requirement and decision IDs.

## Working rules

- Build the simplest, cleanest implementation that conforms to both documents. Avoid features, settings, or abstractions the docs and the task do not call for.
- Keep docs and code in sync. Behaviour changes start in REQUIREMENTS.md; technical decisions and deviations start in SPECIFICATIONS.md, with the reason. Keep existing IDs stable; add new ones instead of renumbering.
- When code and docs disagree, fix one of them rather than leaving the gap.
- Reference extraction and parsing in `extractBibleReference` / `parseReference` come from `../step-bible-android`; keep parity except for documented deliberate changes (currently: lowercase book names, the ordinal-prefix guard, and the non-backtracking extraction scanner; see SPECIFICATIONS.md D5), and update the parity tests for any change.
- Keep the share-sheet and Process text labels static and fixed; Android cannot rename activity aliases at runtime.
- Match the structure, naming, and style of the surrounding code, and keep changes focused.

## Tests

- Every behaviour change comes with tests that show the app behaves as REQUIREMENTS.md says. If a test is not practical, explain why.
- Prefer fast JVM tests for parsing, URL building, target config, and validation logic. Use Robolectric for Settings/alias/ShareActivity behaviour and MockWebServer or fakes for server validation.
- Instrumentation e2e tests live in `app/src/androidTest` and run on an API 34 emulator with Chrome (`./scripts/run-e2e.sh` or `./gradlew connectedDebugAndroidTest`); they include live network validation and real browser handoff. Keep them runnable headless and clean up app state.
- The parser test suite is copied from `step-bible-android`; keep those cases verbatim apart from documented deliberate parser changes and added regression tests so drift is visible.
- Before finishing, run `./gradlew testDebugUnitTest` and the emulator e2e suite when an emulator is available; also run `./gradlew lintDebug assembleRelease`.
