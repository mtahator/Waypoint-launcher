# Changelog

## Unreleased
### Added
- **Phone actions in Wayfinder**: open an app, set a timer or alarm, start directions, open a Settings page,
  turn the flashlight on or off, and draft a call, text or email. Each action leaves a button under the
  answer; simple ones run straight away while the chat is on screen (*Do simple phone actions right away*,
  in Wayfinder → Tools). Calls, texts and emails only ever open as drafts the user sends.
- **Contacts by name** for those actions ("call mom", "text Sara", "email Dr Patel") and a contact lookup
  ("what's Reza's number?"). Asks before guessing between people with the same name. Needs the contacts
  permission, asked for from an *Allow* card in the chat or in Wayfinder → Tools; only matching contacts
  are sent to the provider.
### Changed
- **Settings reorganised** so every option has one home and a visible row. The main page is a short hub
  grouped by what it changes: *Home screen*, *Look and feel*, *App list*, *Wayfinder and tools*, *Privacy
  and about*. Theme mode, text size, bold font, status bar and wallpaper moved into **Appearance**; side
  swipes and double tap to lock moved into **Gestures**. The two "Appearance" and two "Gestures" sections
  are gone, as is the duplicate alignment setting.
- Nothing is hidden behind a long-press or a tappable title any more: *Hidden apps*, the *System* theme,
  turning a side swipe on or off, *Plain wallpaper* and *App list alignment* are ordinary rows.

### Fixed
- The **music widget** shows only while something plays: it stays 45 seconds after a pause (to tap play
  again), then leaves, instead of staying for as long as the app keeps a paused session.
- The **screen time score** always fits: on the Screen time page the dots size themselves to the inner
  ring for one, two or three digits (100 used to run past the ring and get cut), and on Home they shrink
  when the row is short of room.

## 1.1.0 (2026-10-27)
### Added
- **Space organiser**: written notes with images, screenshots (manual or automatic, on-device text
  reading), to-dos, goals with streaks and reminders, all auto-categorised; "remind me to … tomorrow at
  5" in a voice or written note becomes a reminder (on-phone parser, English + Persian). The Home pin opens
  Space ready to record.
- **Web search with sources** in Wayfinder (Perplexity-style): the model plans whether to search, the queries
  and whether *About you* matters; Waypoint searches (DuckDuckGo, Brave, or OpenRouter web), reads the top
  pages and answers with tappable `[n]` citations and source cards. Globe button forces a search.
- Clear composer icons: image, web, and a centred send/stop button.
- **Wayfinder** (Waypoint's assistant app, renamed from Chat) with a **Home corner button**: tap to open, long-press to record.
- **Space** voice notes: record (foreground service, screen off OK) → transcribe **on the phone** with
  Android's on-device recognizer (Android 13+, offline; language download in Setup), or optionally with
  your provider (audio chat models or Whisper-style `/audio/transcriptions`) → optional AI title + summary. Play, copy, share, ask Wayfinder about a note, rename, delete.
- **About you**: personal context the assistant uses only when relevant.
- Delete / rename / new chat from inside a conversation (⋯).
- **Image generation** in Chat with its own **Image model** setting (same provider and key): OpenRouter image
  models via chat `modalities`, or the OpenAI-style `/images/generations` (gpt-image-1, dall-e-3, Imagen).
  Image mode button or `/image …`; images saved with the conversation, share or save to Photos.
- **Assistant modes** for `?`: the Gemini app, or your own API (OpenAI-compatible or Anthropic; presets for
  OpenAI, Gemini API, Claude, OpenRouter, Groq, Ollama). API key encrypted with the Android Keystore.
- **Chat** app (its own entry in the app list): streamed replies saved as conversations you can continue,
  rename or delete; Markdown, stop, regenerate/retry, copy. Stored on the phone, excluded from backup.
- **Grapher**: inequalities with shading (`y > x^2`, `x <= 2`, `x^2+y^2 < 9`; strict ones dashed);
  intersection dots (tap for coordinates); tap a curve for its roots, maxima/minima and y-intercept.
- Search graphs accept unknown letters as sliders (`x^2+y^2=r` → `r = 1`).
- **Graphing calculator** (Desmos-style): multiple expressions, sliders, `f(x)` definitions, `y =`, `x =`,
  implicit equations (marching squares), points; pan, pinch-zoom, double-tap zoom, hold to trace. Mini
  graph in the drawer search for `sin(x)` and friends. Settings → Graphing calculator.
- **Math engine** for quick answers: trig/hyperbolic/inverse functions, `log`, `ln`, `√`, `!`, `°`,
  `nCr`, `mod`, `|x|`, implicit multiplication (`2x`, `3sin x`), Persian digits. `=` prefix forces
  calculator mode.
- **Units with dimensions**: powers and compounds (`m3`, `m^3`, `m³`, `sq ft`, `km/h`, `m/s^2`), plus energy,
  power, pressure, force, frequency, angle, time and data units.
- **Currency conversion** (`1$ to £`, `100 usd in toman`): public USD rates from open.er-api.com, fetched
  only when a currency conversion is typed and the cache is older than 6 hours; nothing typed is sent.
  Toggle and cache clearing in Privacy & data.
- **Ask Gemini** from the drawer search: type `?` (or `؟`) to open a multi-line composer for whole
  paragraphs; *Send* hands it to the Gemini app (share intent), or Gemini on the web if the app is missing.
- **Quick answers** in the drawer search, offline: arithmetic (`12×3+4`, `√2`, `2^10`), `15% of 80`, unit
  conversion (length, mass, volume, speed, temperature, data) and `time in <city>`. Tap or Enter copies.
### Changed
- Opening a graph from the search shows only that equation (a fresh sheet), and the plane shrinks while
  typing so the edited line stays above the keyboard (edge-to-edge keyboard insets).
- Fixed: the mini graph in the search didn't reappear after returning from the grapher.
- Drawer search: text starts at the left (Persian from the right) with a visible blinking cursor, and a
  hint that lists the shortcuts.
- **Glass is now reeded glass** (Nothing style): a fluted-glass backdrop rendered over the built-in
  *Aurora* gradient or your own photo, optional monochrome glass, three reed widths; the blurred system
  wallpaper stays as an option. Home shows a round-dot matrix clock and a dotted date (`TUE, 27 OCT`).
- **Glass theme redesigned** in the spirit of Nothing OS: whole-screen wallpaper blur on every screen, dot-matrix
  clock (Doto, OFL), monospaced captions, a single red accent, hairline cards; no more pills behind text.
- **World clock is a slider**: swipe between cities under the date; page dots; fixed height.
- **Home apps no longer move**: the world clock slot has a fixed height and is only rebuilt when it changes.
- **Home layout**: apps are right-aligned by default, and a new *Apps position* slider (Appearance) places
  the app list anywhere from top to bottom, resolved in one layout pass so it never shifts.
- Corner swipe is now opt-in and can never start in the status-bar / notification pull area.

### Fixed
- Wallpaper could disappear: pulling down notifications from the top-right corner (with the status bar hidden)
  was read as a corner swipe and turned on monochrome. A one-time migration turns monochrome off again.
- CI: APK publishing no longer fails when an earlier run already pushed.

### Removed
- The automation feature (rules, scheduler, boot receiver) and its permissions
  (`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`).

## 1.0.0 (2026-10-27)
First Waypoint release, forked from Olauncher v6.10.27.

### Added
- Waypoint identity: `app.waypoint.launcher`, new monochrome adaptive/themed icon, NOTICE and About attribution.
- Glass theme (frosted surfaces; wallpaper blur behind drawer/settings on Android 12+).
- World clock: home rows (max 3), panel, settings with offline search of 360 cities and all IANA zones.
- Corner swipe gesture with configurable corner, action and sensitivity, plus a "Try it" area.
- Launcher monochrome, OLED black, system grayscale guidance and ADB-granted advanced toggle.
- Notification capture for selected apps, transaction ledger with editing, CSV export, privacy screen.
- CI that builds, tests and publishes `apk/Waypoint.apk`.

### Changed
- Olauncher store-promotion prompts and links removed/hidden.
- Ledger excluded from backups.
