# STEP Lookup

An unofficial Android share-target app that turns a shared Bible reference into the matching
page on a hosted STEP Bible server and opens it in the phone's default browser.

> **Disclaimer:** STEP Lookup is an unofficial app. It is not affiliated with, sponsored by, or
> endorsed by STEPBible.org or Tyndale House. STEP Bible is a trademark of its respective owner.

## What it does

- Adds two fixed entries to Android's share sheet for shared text: **Lookup** and
  **Lookup in Original Languages**.
- Adds two fixed entries to Android's text-selection Process text menu: **Lookup** and
  **Lookup OL**.
- Opens the corresponding hosted STEP Bible lookup URL in the user's default browser.
- Opens a Settings screen from the launcher to configure:
  - the hosted STEP server address (default `https://www.stepbible.org/`, HTTPS only, validated
    by requesting the base page and checking for the `step.version` meta tag);
  - each entry's enabled/disabled state, ordered version IDs, display options, and display mode;
  - reset-to-defaults, licenses/notices, and app version.

Default lookup targets:

| Share-sheet entry | Default versions | Default options | Display | Initially enabled |
| --- | --- | --- | --- | --- |
| Lookup | `ESV` | Headings, Verse numbers, Hebrew vowels, Greek accents (`HVUG`) | `INTERLEAVED` | Yes |
| Lookup in Original Languages | `ESV`, `SBLG`, `THOT` | same (`HVUG`) | `INTERLEAVED` | Yes |

Share-sheet and Process text entries are fixed by Android's activity-alias model; their labels
cannot be renamed at runtime. The four labels above are the only declared entries.

## Requirements

- Android 10 or newer (minSdk 29).
- JDK 17 (`JAVA_HOME`) and Android SDK platform 34 / build-tools 34.0.0 to build.
- For emulator end-to-end tests: an API 34 `google_apis` x86_64 emulator with Chrome as the
  default browser and working internet access.

The app is distributed as source and a sideloadable APK from GitHub releases; it is not submitted
to Google Play. `compileSdk` and `targetSdk` are both 34. The release build type is signed with
the local Android debug key so `assembleRelease` produces an installable APK without requiring
a production keystore.

## Build and install

Create `local.properties` with `sdk.dir=/path/to/android-sdk` (or set `ANDROID_HOME`), then:

```bash
export JAVA_HOME=/path/to/jdk-17
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk (debug-key signed)
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Typical use: share a Bible reference (for example `John 3:16`) from any app's share sheet and
pick **Lookup** or **Lookup in Original Languages**, or select text and use **Lookup** /
**Lookup OL** in the Process text menu. If no reference is found the app shows
`No Bible reference found` and does not open the browser.

## Tests

### Unit and Robolectric tests

```bash
export JAVA_HOME=/path/to/jdk-17
./gradlew testDebugUnitTest
```

Covers reference extraction/parsing parity, URL building and encoding parity, option/display
serialization, server URL normalisation, STEP marker validation with MockWebServer, settings
persistence, alias sync, and headless share flow.

### Live emulator end-to-end tests

The instrumentation suite in `app/src/androidTest` runs against a real Android emulator and the
real Android framework (PackageManager, ActivityManager, default browser, live HTTPS):

- settings defaults, system-bar insets, notices dialog, and disclaimer;
- edits persisting across relaunch, with real share and Process text alias enable/disable;
- live HTTPS validation against `https://www.stepbible.org/`, inline URL errors, and reset;
- share and Process text aliases opening the live STEP page in Chrome with the expected encoded URL;
- no-reference shares leaving the app in the foreground without opening a browser.

Start an emulator (or let the script start `AVD_NAME`) and run:

```bash
export JAVA_HOME=/path/to/jdk-17
AVD_NAME=step_test_clean ./scripts/run-e2e.sh
# or, with an emulator already running:
./gradlew connectedDebugAndroidTest
```

`scripts/run-e2e.sh` starts the AVD headless if no emulator is connected, waits for boot, disables
animations for reliable Espresso interaction, runs `connectedDebugAndroidTest`, and stops an
emulator it started. The script expects `adb` on `PATH` and the emulator under `ANDROID_HOME`,
`ANDROID_SDK_ROOT`, or `local.properties`.

To create a matching AVD (once):

```bash
sdkmanager "platform-tools" "emulator" "platforms;android-34" "build-tools;34.0.0" \
  "system-images;android-34;google_apis;x86_64"
avdmanager create avd -n step_test_clean -k "system-images;android-34;google_apis;x86_64" -d pixel
```

Run everything together with:

```bash
./gradlew testDebugUnitTest lintDebug && ./scripts/run-e2e.sh
```

## Privacy

- No accounts, analytics, ads, or tracking SDKs.
- Settings are stored only in the app's private `SharedPreferences`; backup and device transfer
  are excluded.
- Shared text is processed locally on the device; only the extracted reference is placed in the
  URL handed to the default browser.
- The only network request made by the app itself is the user-triggered HTTPS validation `GET`
  when saving a hosted address. That request contacts the configured server (which receives the
  request URL, IP address, and default OkHttp User-Agent).
- Lookup pages, their cookies, and any third-party content are served by the configured hosted
  server (by default `www.stepbible.org`) in the user's browser, under that site's own policy.

## Known limitations

- Reference parsing follows `step-bible-android` with deliberate extensions for lowercase book
  names and ordinal-prefixed references (`read 1st john 3:16` -> `1st john 3:16`):
  - book names must be ASCII letters; capitalized or lowercase names work (`John 3:16`, `john 3:16`), while non-English names are not found;
  - some ordinary words followed by numbers can be treated as references (for example `read 1 john 3:16` can match `read 1`);
  - version prefixes such as `KJV John 3:16` are preserved as part of the reference and sent as-is;
  - multi-word book names are not specially handled.
- Version IDs are syntax-checked (letters, digits, `.`, `_`, `-`) but not checked against the
  selected server; an unavailable version is reported by the hosted site in the browser.
- All 17 display options are offered; whether a particular option has an effect depends on the
  selected versions and the server's STEP version.
- Server validation only confirms an HTTPS 2xx base page containing the `step.version` meta tag
  within the first 512 KiB. It does not guarantee that lookup queries, versions, or options work
  on a custom server. Servers behind bot protection, authentication, or with self-signed
  certificates may fail validation. Redirects are followed (up to 5, HTTPS only) and the final
  validated base URL is saved; validation has a 20 s overall call timeout across redirects.
- Sharing requires plain, styled, or HTML text in `EXTRA_TEXT`/`EXTRA_HTML_TEXT` or the first
  clip-data item; Process text uses `EXTRA_PROCESS_TEXT` and does not replace the selected text.
  HTML non-breaking and other Unicode spaces/separators are normalised before parsing. Empty
  shared text shows `No Bible reference found`; absent text finishes silently.
- Process text entries appear only in apps whose text-selection menu supports standard Android
  Process text actions; some custom selection menus may only offer Share.
- No embedded browser or offline STEP data: the device needs a browser and internet access for
  the default hosted server.
- Not submitted to Google Play; no production signing, Play listing, or Play-specific target API
  requirement is pursued.

## Project layout

- `app/src/main/java/com/eratverbum/steplookup/parser/` — reference extraction/parsing (ported
  from `step-bible-android`).
- `app/src/main/java/com/eratverbum/steplookup/model/` — targets, options, display modes, URL
  building and encoding.
- `app/src/main/java/com/eratverbum/steplookup/net/` — hosted URL normalisation and validation.
- `app/src/main/java/com/eratverbum/steplookup/settings/` — Settings screen and storage.
- `app/src/main/java/com/eratverbum/steplookup/sharing/` — share/Process text aliases and `ShareActivity`.
- `app/src/androidTest/` — live emulator end-to-end tests.
- `scripts/run-e2e.sh` — emulator + instrumentation test runner.

## License and notices

STEP Lookup is licensed under the BSD 3-Clause License; see [LICENSE](LICENSE).
Portions are derived from `step-bible-android` (also BSD 3-Clause, © 2024 Erat Verbum), and the
app uses Apache-2.0 components. Full attributions and license texts are in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and in the app under **Settings → Licenses &
notices**.
