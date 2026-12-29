# Specifications

Technical decisions behind [REQUIREMENTS.md](REQUIREMENTS.md). Each record says what was chosen and why, so future changes are deliberate.

## At a glance

| Area | Choice |
| --- | --- |
| Platform | Android 10+ (API 29+), Kotlin, Android Views (no Compose) |
| Identity | App name `STEP Lookup`; application ID `com.eratverbum.steplookup` |
| Build | Single Gradle module; compile/target SDK 34; Java 17 |
| App shell | `SettingsActivity` (launcher) and headless `ShareActivity` behind two share-sheet aliases and two Process text aliases; edge-to-edge insets applied to the settings content |
| Release | Source and sideloadable APK on GitHub; release build signed with the local debug key (no Play Store or production signing) |
| Hosted page | Default `https://www.stepbible.org/`; user-configurable HTTPS URL, validated by base-page STEP meta tag |
| Lookup targets | Two fixed entries with editable versions, display-option flags, and display mode |
| Share intake | `ACTION_SEND` + `text/plain` (one text/HTML item) or `ACTION_PROCESS_TEXT` selected text; Unicode spaces normalised |
| URL handling | Same parsing and query format as `step-bible-android`; opened with `Intent.ACTION_VIEW` |
| Storage | Private `SharedPreferences` with backup/device-transfer excluded; no accounts or tokens |
| Network | Only a `GET` to validate a new hosted address (OkHttp) |
| Tests | JUnit/Robolectric unit tests + live instrumentation e2e tests on an API 34 emulator with Chrome |

## D1 — Platform and app shell

- Single Gradle module. Kotlin, Android Views, Material Components for standard controls and theming. No Compose, WebView, native code, or background services. The Material 3 theme maps its primary/secondary palette and neutral surfaces/outlines to `step-bible-android`'s teal and grey palette (day/night variants), uses the darker primary variant for the status bar with light icons, and matches the launcher background to the primary colour.
- `SettingsActivity` is the launcher activity and the only visible screen.
- `ShareActivity` has no layout. It resolves the chosen alias, extracts the reference, builds the URL, opens the browser, and finishes.
- Dependencies stay small: AndroidX + Material Components + OkHttp for validation. Unit tests use JUnit, Robolectric, OkHttp MockWebServer/TLS; emulator e2e tests use AndroidX Test, Espresso, and UiAutomator.
- **Distribution:** source and a sideloadable APK are published on GitHub. `compileSdk`/`targetSdk` stay at 34 and `minSdk` at 29; Play Store target-API, listing, and signing requirements do not apply. The release build type uses the debug signing config so `assembleRelease` produces an installable APK without a production keystore; it is not intended for Play upload.
- **Settings UI:** includes a licenses/notices dialog (notices bundled in `res/raw/notices.txt`), an unofficial-affiliation disclaimer, and system-bar/IME inset padding applied to the scroll content. Test-only validator/executor factories are consulted only in debug builds (`BuildConfig.DEBUG`).

## D2 — Hosted address and validation

- Default and reset value: `https://www.stepbible.org/`.
- Normalisation on save:
  - trim whitespace;
  - require an absolute HTTPS URI with a host and, if present, a port in 1–65535;
  - reject query strings, fragments, and user info;
  - keep any path and ensure it ends with `/` so the lookup query appends cleanly.
- Validation on Save:
  - `GET` the normalised base address with OkHttp (connect/read timeout 10 s, overall call timeout 20 s shared across all redirect hops), following up to 5 redirects only while every redirect target stays HTTPS;
  - read at most 512 KiB of response body; larger bodies count as not a STEP server;
  - accept when the response is HTTP 2xx and the HTML contains the STEP marker `<meta name="step.version" ...>` (case-insensitive scan of real `<meta>` tags, accepting quoted or unquoted attribute values and ignoring HTML comments); timeouts map to the unreachable error;
  - otherwise show a specific inline error (invalid address, not HTTPS, unreachable, HTTP or redirect error, not a STEP server) and keep the previous address.
- Save the **final validated base URL** (after any HTTPS redirects), normalised with a trailing slash, and update the field to it. A redirect whose final URL contains a query or fragment fails validation.
- Save the address only after a successful check. The default reset does not need a network check.
- Validation runs off the main thread; disable the Save action while it runs, cancel it when the screen closes, and restart any in-flight check (including for the already stored URL) after a configuration change. The validator supports cancellation before start and between redirect hops.

## D3 — Lookup targets and settings

Two targets with fixed IDs, fixed share-sheet labels, and fixed Process text labels:

| ID | Share-sheet label (string resource) | Process text label (string resource) | Default versions | Default flags | Display | Aliases (SEND / PROCESS_TEXT) |
| --- | --- | --- | --- | --- | --- | --- |
| `standard` | `Lookup` (`lookup_standard`) | `Lookup` (`lookup_standard`) | `ESV` | `H`, `V`, `U`, `G` | `INTERLEAVED` | `.ShareLookupStandard` / `.ProcessLookupStandard` |
| `original` | `Lookup in Original Languages` (`lookup_original`) | `Lookup OL` (`lookup_original_short`) | `ESV`, `SBLG`, `THOT` | `H`, `V`, `U`, `G` | `INTERLEAVED` | `.ShareLookupOriginal` / `.ProcessLookupOriginal` |

Per-target data: `enabled`, ordered `versions`, set of option flags, `displayMode`.

- **Versions editor:** comma-separated ordered text. Tokens must match `[A-Za-z0-9._-]+`; at least one token is required. First version is the master version. Invalid input shows an inline error and is not saved.
- **Option flags:** friendly checkboxes using the STEP display-option codes from the web UI:

  | Code | Meaning | Code | Meaning |
  | --- | --- | --- | --- |
  | `H` | Headings | `N` | Notes |
  | `V` | Verse numbers | `E` | English vocabulary |
  | `X` | Extended reference | `A` | Greek vocabulary |
  | `L` | Separate lines | `T` | Transliteration |
  | `R` | Red letter | `B` | Spanish vocabulary |
  | `Z` | Chinese vocabulary | `M` | Grammar |
  | `O` | Original-language transliteration | `D` | Divide Hebrew |
  | `G` | Greek accents/pointing | `U` | Hebrew vowels |
  | `P` | Include Hebrew pointing |  |  |

- **Display modes:** `INTERLEAVED`, `INTERLEAVED_COMPARE`, `INTERLINEAR`, `COLUMN`, `COLUMN_COMPARE` (labels: Interleaved, Interleaved with comparison, Interlinear, Column, Column with comparison).
- **Serialisation:** option flags become the `options` value by joining selected codes in canonical order `H, V, X, L, R, N, E, A, T, B, Z, M, O, D, U, G, P`. STEP checks for each letter's presence, so order is irrelevant; this yields `HVUG` for both default targets (the original app writes `VUGH` for `standard` and `HVUG` for `original`; a live check confirmed both return the same hosted page for `John 3:16`).
- **Saving:** enabled toggles, option toggles, and display-mode changes save immediately to `SharedPreferences`. Valid version edits save on the card's Save versions button, the keyboard Done action, when the field loses focus, or when the screen pauses; invalid edits are not saved. Missing preferences fall back to the defaults above.
- **Alias sync:** on app start and after each enabled toggle, set both the share-sheet alias and the Process text alias for each target to `DEFAULT` when enabled or `DISABLED` when disabled with `PackageManager.setComponentEnabledSetting`. Settings writes are committed synchronously before the component changes; do not assume the process survives the component change. The target switch is labelled “Show in share and text menus”.
- **Reset:** restores the default hosted address and both targets, persists them, and re-syncs aliases.
- **Settings screen:** one scrollable screen with the hosted-address field and Save/Reset controls, then one card per target (enabled switch, versions field, display-mode selector, option checkboxes), then the app version, a Licenses & notices button, and an unofficial-affiliation disclaimer. Standard labelled controls, with target-specific accessible labels, heading semantics, and validation status announced for screen readers. Card state is rendered from storage rather than restored by view ID, because both cards share a layout; view-state save is disabled on the card subtrees.

## D4 — Share-sheet and Process text aliases and intake

- Manifest declares two exported `activity-alias` entries for the share sheet targeting `ShareActivity`, each with `ACTION_SEND`, category `DEFAULT`, MIME type `text/plain`, its fixed label resource, and `android:enabled="true"` by default. It declares two more exported `activity-alias` entries targeting `ShareActivity` for the text-selection menu, each with `ACTION_PROCESS_TEXT`, category `DEFAULT`, MIME type `text/plain`, its fixed label resource (`Lookup` / `Lookup OL`), and `android:enabled="true"`.
- `ShareActivity` has no intent filters of its own. Target identity comes from `intent.component?.className` exactly matching `<packageName>` plus either alias class suffix (share or Process text); unknown or missing component finishes without opening a URL.
- Intake extends `step-bible-android`'s share handler with safer text extraction:
  1. For `ACTION_SEND`, require `type?.startsWith("text/") == true` and read the first non-empty value among `EXTRA_TEXT` (as `CharSequence`), `EXTRA_HTML_TEXT` (as `CharSequence`), the first clip-data item's text, and its `htmlText`. If no text value exists at all, finish silently; an explicitly empty text is processed as empty. Replace Unicode space/separator characters (e.g. U+00A0 from `&nbsp;`, U+2028/U+2029 line/paragraph separators, U+0085) with ASCII spaces before and after reducing HTML with `Html.fromHtml(text, Html.FROM_HTML_MODE_COMPACT).toString()` so parser `\s` patterns match.
  2. For `ACTION_PROCESS_TEXT`, read `EXTRA_PROCESS_TEXT` as a `CharSequence`, normalise Unicode space/separator characters to ASCII spaces, and do not HTML-reduce the selected text. Missing selection finishes silently; an explicitly empty selection is processed as empty. The lookup is read-only: no replacement text is returned and the browser opens as for a share.
  3. Any other action finishes silently.
  4. Extract references and normalise them (D5). If no reference survives (including empty text), show `No Bible reference found` and finish.
- No network calls and no UI in `ShareActivity` beyond toast messages.

## D5 — Reference parsing and URL generation

- Port `extractBibleReference` and `parseReference` from `step-bible-android` (`MainActivity.kt`) into a dedicated parser file, preserving the reference grammar and normalisation ordering with these documented deviations: book names may begin with a lowercase letter as well as uppercase (`[A-Za-z][a-z]+`), and a word immediately before an ordinal-prefixed reference (`read 1st john 3:16`) is not matched as a chapter-only reference. Extraction uses a deterministic non-backtracking scanner (equivalent grammar, linear on untrusted shared text) instead of a backtracking regex; `parseReference` regexes are hoisted and reused. Keep an attribution comment pointing at the source repository.
- Encode the combined reference equivalently to the original's `Uri.encode(parsed).replace("@", "%40")` (pure Kotlin encoder, kept in parity by test).
- Build URLs with a pure function:

  ```text
  <baseUrl>?q=version=<v1>@version=<v2>@...@reference=<encodedRef>&options=<flags>&display=<mode>
  ```

  where `baseUrl` already ends with `/`.
- Default examples:
  - `Lookup` + `John 3:16` → `https://www.stepbible.org/?q=version=ESV@reference=John%203%3A16&options=HVUG&display=INTERLEAVED`
  - `Lookup in Original Languages` + `John 3:16` → `https://www.stepbible.org/?q=version=ESV@version=SBLG@version=THOT@reference=John%203%3A16&options=HVUG&display=INTERLEAVED`
- Shared content is never fetched or uploaded; only the extracted reference appears in the URL.

## D6 — Browser handoff

- Launch `Intent(Intent.ACTION_VIEW, Uri.parse(url))` so the user's default browser handles it. No Custom Tabs, WebView, or chooser wrapper.
- Catch `ActivityNotFoundException` and show a short message such as `No browser available`, then finish.

## D7 — Storage, privacy, permissions

- `SharedPreferences` holds the hosted address and the two target configs. No secrets or sensitive data. `allowBackup="false"`, explicit `dataExtractionRules`/`fullBackupContent` exclude shared preferences from cloud backup and device transfer.
- Permissions: the source manifest declares `INTERNET` only (AndroidX Core merges its signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` into release builds). Cleartext traffic stays disabled (`usesCleartextTraffic="false"`).
- Components: AndroidX (Core, AppCompat, Activity, Lifecycle), Material Components, OkHttp/Okio, and Kotlin stdlib (Apache-2.0). No analytics, telemetry, ads, or tracking SDKs.
- README privacy summary: the only app-initiated request is the user-triggered validation `GET` to the configured server (which receives the request URL, IP address, and default OkHttp User-Agent). Shared text is processed locally; only the extracted reference is put in the URL handed to the browser, so the configured hosted page (and its cookies/third-party content, e.g. Google Analytics on `www.stepbible.org`) is governed by that site's policy. No accounts, ads, or analytics in the app.
- Licensing: project `LICENSE` (BSD-3-Clause), `THIRD_PARTY_NOTICES.md`, SPDX/copyright headers on copied parser files, and an in-app Licenses & notices dialog (`res/raw/notices.txt`) reproduce the BSD-3 and Apache-2.0 notices for binary distribution.

## D8 — Verification

- **Unit tests (JVM):**
  - parser and extractor cases copied from `step-bible-android`'s `ParseReferenceTest.kt`, including its known limitations, updated for the deliberate parser extensions (lowercase book names and ordinal-prefix handling) plus long-input/regression cases;
  - URL generation for default and custom versions, option flags, display modes, and reference encoding;
  - base URL normalisation/rejection (including invalid ports) and STEP-marker/response validation with MockWebServer (redirects including fragment final URLs, cancellation, body cap, overall timeout across redirects, meta-tag variants/comments/malformed input);
  - target defaults, validation, and option-flag serialisation.
- **Robolectric tests:** Settings persistence/reset, persistence across recreation and pause, share and Process text alias enable/disable sync and fixed labels, notices dialog (including dismissal on destroy), hosted URL IME Done, rotation/destroy cancellation and pending-URL restore, validator failure handling, and `ShareActivity` target selection for share and Process text aliases, `CharSequence`/HTML/clip-data intake (including precedence, `&nbsp;`, Unicode separators, styled HTML extras), Process text selected-text/empty/missing cases, exact no-reference toast, and `ACTION_VIEW` URL.
- **Live emulator e2e tests (`app/src/androidTest`, run with `./scripts/run-e2e.sh` or `./gradlew connectedDebugAndroidTest` on an API 34 `google_apis` emulator with Chrome):**
  - Settings defaults, insets applied to content, notices dialog content, disclaimer;
  - edits persist across Activity relaunch and real PackageManager share and Process text alias enable/disable/query;
  - live HTTPS validation of `https://www.stepbible.org/` (network), inline non-HTTPS URL error, reset to defaults;
  - both share aliases and the Process text alias launch Chrome with the expected encoded lookup URL and host (and the live STEP page renders for `Lookup`);
  - no-reference share keeps the app foregrounded without opening a browser.
- **Live checks performed during development (2026-12-27):** `www.stepbible.org` returned HTTP 200 with `<meta name="step.version" content="26.12.3">`; `HVUG` and `VUGH` lookup URLs returned the same John 3:16 page; Chrome loaded the shared lookup URL on the API 34 emulator. The bundled `step-web` 26.9.3 uses the same query parameters and marker.
- **Release check:** `testDebugUnitTest` + `scripts/run-e2e.sh` + `lintDebug assembleRelease` (debug-key signed APK) before attaching artifacts to a GitHub release.

## Deferred

- Google Play Store submission, production signing/upload keys, store listings, and Play-specific policies.
- User-created entries or custom-named targets beyond the two fixed targets.
- In-app browser (Custom Tabs) or embedded WebView; bundled STEP server/offline mode.
- Images, files, multiple items, replacing selected text via Process text, and a manual lookup screen.
- HTTP/self-signed server support and per-version presets.
