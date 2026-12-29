# Requirements

**App:** a small Android share-target app. It turns a Bible reference shared from another app into the matching page on a STEP Bible web server and opens that page in the phone's default browser.

**First release:** Android 10+ · Kotlin · two configurable lookup entries in the share sheet and text-selection menu · one configurable hosted STEP Bible server · default server `https://www.stepbible.org/`.

## Goals

- Reuse the share-to-lookup behaviour of `step-bible-android` without bundling its server or WebView.
- Put two familiar entries in Android's share sheet — **Lookup** and **Lookup in Original Languages** — and two short entries in the text-selection menu — **Lookup** and **Lookup OL**.
- Let the user point the app at any HTTPS STEP Bible server and adjust what each entry looks up.
- Open results in the browser the user already uses, with no intermediate screen.

## Functional requirements

### Settings and hosted server

- **R1 — Entry point.** The launcher icon opens Settings. Settings contains the hosted server address, both lookup targets, a reset-to-defaults action, a licenses-and-notices dialog, an unofficial-affiliation disclaimer, and the app version. There is no other screen.
- **R2 — Hosted address.** The app uses `https://www.stepbible.org/` until the user changes it. Only HTTPS addresses are accepted. The address may include a path for servers hosted under a subpath. Query strings, fragments, and embedded credentials are rejected.
- **R3 — Server validation.** Before saving a new hosted address, the app requests its base page over HTTPS and checks that it returns a successful response containing the STEP version meta tag. The user sees that the check is running; on failure an error explains why and the previous address stays in use. Validation needs internet access and is a heuristic check of the base page only; it does not guarantee that lookup queries, version IDs, or display options work on a custom server.
- **R4 — Reset to defaults.** A reset action restores the default hosted address and both lookup targets to the defaults in R7.

### Share and text-selection entries and lookup targets

- **R5 — Share and text-selection entries.** The app appears in Android's share sheet for shared text under two fixed, pre-declared names — **Lookup** and **Lookup in Original Languages** — and in the text-selection Process text menu under two fixed names — **Lookup** and **Lookup OL**. Each entry can be switched on or off in Settings; switching an entry off removes both its share-sheet and text-selection entries. Entry names are fixed; they cannot be renamed at runtime.
- **R6 — Configurable targets.** Each of the two entries has its own lookup settings:
  - an ordered list of one or more STEP version IDs (for example `ESV`, `SBLG`, `THOT`);
  - friendly toggles for STEP display options (for example Headings, Verse numbers, Hebrew vowels, Greek accents);
  - a display mode: Interleaved, Interleaved with comparison, Interlinear, Column, or Column with comparison.

  Changes persist across restarts. An empty or malformed version list is rejected with a visible message. Entry names are fixed; they cannot be renamed.
- **R7 — Default targets.**

  | Entry | Default versions | Default display options | Default display mode | Initial state |
  | --- | --- | --- | --- | --- |
  | Lookup | `ESV` | Headings, Verse numbers, Hebrew vowels, Greek accents | Interleaved | On |
  | Lookup in Original Languages | `ESV`, `SBLG`, `THOT` | Headings, Verse numbers, Hebrew vowels, Greek accents | Interleaved | On |

### Sharing and lookup

- **R8 — Share and selection intake.** A lookup entry accepts one shared text item (`ACTION_SEND`, `text/plain`), from plain/styled text or HTML in `EXTRA_TEXT`, `EXTRA_HTML_TEXT`, or a single clip-data item; HTML is reduced to plain text. From the text-selection menu it accepts `ACTION_PROCESS_TEXT` selected text (`EXTRA_PROCESS_TEXT`, plain or styled) without returning replacement text. Unicode spaces (such as `&nbsp;`) are normalised before lookup. The app shows no input screen; it builds the URL and opens the browser.
- **R9 — Reference extraction and parsing.** Finding and normalising Bible references uses the same rules as `step-bible-android` with deliberate extensions: book names may begin with lowercase letters as well as uppercase, and a word immediately before an ordinal-prefixed reference (`read 1st john 3:16`) is not mistaken for a chapter-only reference. Remove URLs and quotes, extract references, combine them, and normalise punctuation, ordinals, ranges, and separators. Extraction handles long or malformed shared text safely without pathological delays or crashes. Other existing behaviour and known limitations are preserved deliberately.
- **R10 — Hosted page URL.** The app builds the STEP web URL from the configured hosted address and the selected target using the same query parameters and reference encoding as `step-bible-android` (`q=version=...@reference=...`, `options=...`, `display=...`). The defaults reproduce the two `step-bible-android` lookups on the hosted site.
- **R11 — Open in default browser.** The page opens directly in the phone's external default browser. The app does not embed a browser or WebView. If no browser can open the link, show a short message.
- **R12 — No reference.** If shared text contains no usable Bible reference, show the message `No Bible reference found` and do not open the browser.

## Non-functional requirements

- **N1 — Privacy and security.** No accounts, analytics, ads, or third-party tracking. Settings stay on the device and are excluded from backup/device transfer. Shared text is processed locally; only the extracted reference is placed in the URL handed to the browser. The only network request the app makes is the user-triggered HTTPS check when saving a hosted address (which contacts the configured server with the request URL, IP address, and default OkHttp User-Agent). Hosted addresses must use HTTPS; lookup pages and their cookies/third-party content are governed by the configured server's own policy.
- **N2 — Accessibility.** Fields, switches, and option toggles have readable labels for screen readers and comfortable touch targets, following standard Android accessibility practice.
- **N3 — Lightweight.** No background services, notifications, or work while idle. Sharing a reference performs no network request in the app.
- **N4 — Server compatibility.** Built for STEP Bible web servers that serve the STEP page with the `step.version` meta tag and accept the same query parameters as the bundled `step-bible-android` web UI (checked against the default hosted server and bundled UI). Custom deployments are validated only by the base-page marker check, and their version/option support is server-dependent.

## Known limitations

- **Reference parsing:** book names must be ASCII letters; capitalized and all-lowercase names both work (`John 3:16`, `john 3:16`), but non-English names are not found. Version prefixes such as `KJV John 3:16` are preserved and sent as-is. Some words followed by numbers can match as chapter-only references, and multi-word book names are not handled specially.
- **Versions:** version IDs are syntax-checked (`[A-Za-z0-9._-]+`) but not checked against the chosen server; unavailable versions are reported by the server page in the browser.
- **Display options:** all 17 STEP option flags are offered; whether an option changes the page depends on the selected versions and the server's STEP build.
- **Server validation:** checks HTTPS, up to 5 HTTPS redirects, 2xx status, a 512 KiB response cap, timeouts, and the STEP meta marker. Servers behind bot protection, authentication, custom certificates, or unusual redirects may fail; after redirects the final validated base URL is saved. Validation does not verify that lookup queries or options render.
- **Share and selection labels:** the share-sheet and Process text labels are fixed by Android activity aliases and cannot be renamed at runtime. Process text entries appear only in apps whose text-selection menu supports standard Android Process text actions; some custom selection menus may only offer Share.
- **Process text replacement:** selection lookups open the browser and do not replace the selected text.
- **Browser/network:** requires an installed browser and internet access for the default hosted server; no offline data or embedded browser is bundled.
- **Empty shared text:** an empty text item shows `No Bible reference found`; absent text finishes silently.

## Out of scope for v1

- Google Play Store submission, Play-specific target API requirements, production signing/upload keys, store listings, and Play compliance metadata; distribution is source plus a sideloadable APK on GitHub.
- User-created entries or renamable entries; only the two fixed targets exist.
- Images, files, non-text shares, multiple shared items, or replacing selected text via Process text.
- Embedded WebView, Custom Tabs, bundled STEP server, or offline Bible data.
- A manual lookup screen on the launcher; the launcher opens Settings only.
- HTTP servers, self-signed certificates, or saving an unvalidated server address.
- Accounts, sync, notifications, analytics, iOS.

## Assumptions

- A STEP Bible server's base page responds to an HTTPS `GET` and identifies itself with the STEP version meta tag (`<meta name="step.version" ...>`).
- The hosted default accepts the same lookup query parameters as the bundled STEP web UI in `step-bible-android`.
- The device has a browser installed and the system share sheet and Process text menu reflect enabled and disabled activity aliases.
- Parsing parity with `step-bible-android` is required, including its current edge-case behaviour.
