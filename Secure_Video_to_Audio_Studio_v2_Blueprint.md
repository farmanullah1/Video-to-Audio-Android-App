# Clip → Audio (working name: "Secure Video-to-Audio Studio")

## Complete Product, UX, Design, Architecture and Code Blueprint — v2.0

**For:** Google AI Studio / Android Studio build agent
**Platform:** Native Android (Kotlin, Jetpack Compose, Material3 as a base, custom iOS-style skin)
**Look:** iOS 26/27-style "Liquid Glass" inspired — pure white light mode, true black dark mode, very minimal
**Processing:** 100% on-device. No uploads. No account.

---

# PART G — INSTRUCTIONS TO THE BUILD AGENT (put this at the very top of your AI Studio prompt)

You are building a **real, installable Android app** from this document. Follow these rules:

1. Work **stage by stage** (Part F.1). Create real files at real paths. After each stage, build and fix errors before continuing. Report build results truthfully.
2. Use the code in Part D as the starting point. If a library API differs from the snippet, adapt the code to the installed version and keep the behavior. Mark anything you could not verify as "unverified" in the README.
3. Never invent library coordinates. If you are unsure of a dependency (especially FFmpeg), use the verification steps in §C.3 or build without it and hide the formats that need it.
4. Keep the UI minimal (3 tabs, sheets for detail). Do not add screens that are not listed. Do not add decorative badges.
5. Do not simulate anything. If a feature cannot work, hide it and say why in About.
6. Honor the Hard Rules in §A.2 at all times.
7. When finished with a stage, output: files created/changed, build command run, result, known gaps.

---

# PART A — READ FIRST

## A.1 Audit of the previous spec (what was wrong or missing)

The v1 spec had strong rules but several technical mistakes and gaps that would make an AI agent build something that does not compile, does not work, or is too heavy. v2 fixes all of these.

| # | Problem in v1 | Why it matters | Fix in v2 |
|---|---|---|---|
| 1 | Assumed MediaCodec can produce every output format | Android ships **no MP3 encoder**; FLAC/OGG muxing is limited | Engine **router** (§C.2): Media3 Transformer for M4A/AAC, native PCM writer for WAV, FFmpeg for MP3/FLAC/OGG/Opus, stream-copy for "no re-encode" |
| 2 | Said "use a maintained FFmpeg replacement" without naming a strategy | Agent may pick a dead artifact (FFmpegKit was retired) | Pluggable `FfmpegRunner` interface + verification checklist (§C.3). App still builds and runs without FFmpeg (MP3/FLAC/OGG simply hidden) |
| 3 | Missed **16 KB page-size** requirement | Native libs (FFmpeg, whisper.cpp) must be 16 KB-aligned for Android 15+ devices / current Play policy | Explicit build rule (§C.3) |
| 4 | Foreground service type described vaguely | `mediaProcessing` exists only on **API 35+**; Android 14 needs `dataSync` | Exact manifest + code (§D.8) |
| 5 | Input via SAF path assumptions | FFmpeg cannot open `content://` directly | Open a `ParcelFileDescriptor` and pass `/proc/self/fd/N` (§D.6) |
| 6 | **25 screens**, 5 tabs, many badges | Opposite of "simple and minimal" | **3 tabs, 9 screens**, progressive disclosure (§B) |
| 7 | No "copy without re-encoding" mode | Fastest, lossless, most-wanted option when the source is AAC | Added **Original quality (no re-encode)** (§B.6) |
| 8 | No share-target | Users want to share a video from Gallery/WhatsApp straight into the app | Added `ACTION_SEND` / `SEND_MULTIPLE` intent filters |
| 9 | Only `ACTION_OPEN_DOCUMENT` | System **Photo Picker** is simpler, needs no permission, supports multi-select videos | Photo Picker first, "Browse files" second |
| 10 | Progress callbacks `(ProgressUpdate)->Unit` | Hard to cancel/collect safely | `Flow<EngineEvent>` with structured cancellation |
| 11 | No edge-to-edge / predictive back / themed icon | Required/expected on current Android | Added (§B.8, §D.9) |
| 12 | No minSdk/targetSdk guidance | Agent picks inconsistent values | minSdk 26, compile/target 35 (raise to latest stable when building) |
| 13 | MP3 offered at 88.2/96 kHz | MP3 max is 48 kHz | Capability table drives which options appear (§C.4) |
| 14 | Transcription vs lyrics blur | Whisper-type models handle speech well, singing poorly | Separate engines, honest labelling, always editable (§B.7) |
| 15 | No ringtone/voice/podcast presets | Common real-world uses | Added one-tap **Presets** (§B.6) |
| 16 | "Never claim X" rules scattered | Agent forgets them | Consolidated into **Hard Rules** (§A.2) |
| 17 | Visual design asked for "iOS-inspired" with no concrete tokens for glass, concentric corners, haptics | Agent produces generic Material look | Full token set + code (§B.3, §D.1) |
| 18 | No icon specification | Agent ships default Android icon | Full adaptive icon, themed icon, notification icon, splash, Play asset (§B.4, §D.12) |

## A.2 Hard Rules (the agent must obey all of these)

1. All media processing is local. Never upload video, audio, text, names, thumbnails or metadata.
2. No account, contacts, location, or broad storage permission. Use Photo Picker + SAF.
3. Nothing starts until the user taps **Convert**.
4. No fake progress, fake results, sample data or decorative buttons. Every control works.
5. Never claim a format/codec/model works until verified at runtime by capability probing.
6. Never modify, overwrite or delete a source video. Deleting outputs never deletes sources.
7. Transcription or lyrics failing must **never** discard the extracted audio.
8. Heavy work never runs on the main thread or inside a Composable.
9. Queue state lives in Room. Rotating, backgrounding or killing the process must not lose it.
10. Write to a temp file → verify → publish to the final location → only then mark COMPLETED.
11. Build in stages (§F). Never say "build succeeded" unless the build was actually run.
12. If something cannot be done on the device/library available, **hide the option** and show the honest reason. Do not stub.
13. Do not call the app ISO-certified. Allowed labels: "On-device", "No uploads".
14. Do not copy Apple assets, fonts (San Francisco), SF Symbols or trademarks. Imitate the *feel*, not the assets.

## A.3 One-paragraph product definition

A calm, minimal Android app that turns videos into audio. Pick one or many videos, choose a preset, optionally trim/rename/transcribe, press **Convert**, and get clean audio files saved on the device. Optional offline transcription (speech) and a lyrics editor with timestamp sync (manual first, automatic where a local model can do it). Everything stays on the phone.

---

# PART B — PRODUCT, DESIGN AND UX

## B.1 Design philosophy: "Quiet by default, powerful on demand"

- **One primary action per screen.** The big "Convert" pill is always the loudest thing.
- **Progressive disclosure.** Advanced options live behind a single "Options" row that expands.
- **No dashboards, no stat tiles, no badges.** Show real recent files only; hide empty sections.
- **Content first.** Large title, generous whitespace, thin separators.
- **Honest.** Unknown values say "—". Unsupported formats are not shown.
- **Fast.** Defaults produce a good result in two taps.

## B.2 Information architecture (minimal)

Three tabs in a floating glass tab bar:

| Tab | Purpose | Contains |
|---|---|---|
| **Convert** | Import, queue, run | Empty state / queue list / progress / results |
| **Library** | Finished audio | Search, list, player, details, transcript, lyrics |
| **Settings** | Preferences | Appearance, defaults, naming, models, storage, privacy |

Everything else is a **sheet** or a **pushed detail screen** — never a tab.

### Screen list (9)

1. **Convert** (home: empty or queue)
2. **Add videos** (system Photo Picker / file browser — system UI, not ours)
3. **Item sheet** (per-video: audio track, trim, name, overrides)
4. **Options sheet** (global: preset, format, quality, naming, text tasks)
5. **Review & Convert** (summary sheet, confirm)
6. **Progress** (inline on Convert; also notification)
7. **Library**
8. **Audio detail** (player, waveform trim, transcript, lyrics, metadata, share)
9. **Settings** (with sub-pages: Models, Naming templates, Storage, Privacy, About)

## B.3 iOS-style visual system (white & black)

Target feel: iOS 26/27 "Liquid Glass" direction — floating translucent bars, large titles, concentric rounded corners, soft depth. (iOS 27 specifics are not publicly documented in detail to me; this spec uses the established Liquid Glass design language and a token set that is easy to adjust.)

### Color tokens

| Token | Light | Dark |
|---|---|---|
| `background` | `#FFFFFF` | `#000000` |
| `surface` (cards) | `#F2F2F7` | `#1C1C1E` |
| `surfaceElevated` | `#FFFFFF` | `#2C2C2E` |
| `glass` (bars/sheets fill) | `#FFFFFF` @ 72% | `#1C1C1E` @ 72% |
| `glassStroke` | `#000000` @ 8% | `#FFFFFF` @ 12% |
| `label` | `#000000` | `#FFFFFF` |
| `labelSecondary` | `#3C3C43` @ 60% | `#EBEBF5` @ 60% |
| `labelTertiary` | `#3C3C43` @ 30% | `#EBEBF5` @ 30% |
| `separator` | `#3C3C43` @ 18% | `#545458` @ 40% |
| `accent` | `#007AFF` | `#0A84FF` |
| `success` | `#34C759` | `#30D158` |
| `warning` | `#FF9500` | `#FF9F0A` |
| `danger` | `#FF3B30` | `#FF453A` |

Rules: one accent only. Never gray text on gray surface below 4.5:1 contrast. Waveform bars use `labelTertiary` (inactive) and `accent` (played/selected).

### Glass rules (performance-safe)

- Glass is used **only** on: floating tab bar, bottom sheets, top bar after scroll.
- Android 12+ (API 31+): `Modifier.blur`/`RenderEffect` or the Haze library for real background blur, radius 24dp.
- Below API 31 **or** if "Reduce transparency" / battery saver: use the solid `surfaceElevated` color. No fake blur.
- Never put glass on scrolling list rows.

### Shape (concentric corners)

- Cards: 24dp. Buttons: full pill. Sheets: 32dp top. Tab bar: full pill, floating 12dp above the bottom inset.
- Inner radius = outer radius − padding (concentric look).

### Typography

- Bundle **Inter** (OFL license) as the iOS-like sans; set `letterSpacing = -0.2sp` on titles. Do **not** bundle San Francisco.
- Large title 34/40 bold · Title 22/28 semibold · Headline 17/22 semibold · Body 17/24 regular · Subhead 15/20 · Footnote 13/18 · Caption 12/16. Minimum text 12sp.
- Technical values (bitrate, hash): `JetBrains Mono` or system monospace.

### Spacing & touch

Scale: 4 · 8 · 12 · 16 · 20 · 24 · 32. Screen horizontal padding 20dp. Minimum touch 48dp. List row height 56–64dp.

### Motion & haptics

- Spring (damping 0.85, stiffness medium) for sheets and tab-bar press; 200–300 ms ease for fades.
- Haptics: `CONFIRM` on Convert, `CLOCK_TICK` on trim handle detents, `REJECT` on error, `TEXT_HANDLE_MOVE` on reorder.
- Respect system "Remove animations": replace springs with instant changes.

### Icons

Rounded, 1.75 dp stroke, 24dp grid, outline when inactive / filled when active (tab bar). Use Material Symbols *Rounded* at weight 300 exported as individual vector drawables (do not pull in `material-icons-extended`, it is huge). Icons needed: `film`, `waveform`, `folder`, `plus`, `gear`, `play`, `pause`, `scissors`, `text.quote`, `music.note.list`, `tag`, `share`, `trash`, `check`, `xmark`, `chevron.right`, `arrow.clockwise`, `sparkles` (auto-name), `lock.shield`.

## B.4 App icon and brand assets (the "favicon")

Android has no favicon; the equivalent assets are below. **All must be created as real files** (code in §D.12).

**Concept:** a rounded play triangle whose right edge dissolves into three audio-wave bars → "video becomes sound". Minimal, two shapes, readable at 48 px.

| Asset | Spec |
|---|---|
| Adaptive icon background | Vertical gradient `#2E9BFF` → `#0A62E0` (accent family) |
| Adaptive icon foreground | White play-triangle + 3 round-capped bars, centered inside the 66dp safe zone of a 108dp canvas |
| **Themed (monochrome) icon** | Same shapes in a single flat layer for Android 13+ themed icons |
| Play Store icon | 512×512 PNG, 32-bit, exported from the same vector |
| Notification small icon | White-only silhouette of triangle + bars, 24dp, no gradient |
| Splash screen | `core-splashscreen` API: background `#FFFFFF` / `#000000`, icon = foreground, no text, no animation longer than 400 ms |
| Web favicon (only if a landing page exists) | 32×32 and 180×180 PNG from the same SVG |

Dark-mode note: the icon itself is the same in both modes (accent gradient reads well on light and dark wallpapers).

## B.5 Screen-by-screen UX

### 1. Convert — empty state

```
┌───────────────────────────────┐
│ Convert                       │  ← large title
│                               │
│                               │
│            ( ◣≋ )             │  ← app mark, 64dp, tertiary color
│    Turn videos into audio     │  ← Title
│  Everything stays on your     │  ← Subhead, secondary
│  phone. No uploads.           │
│                               │
│  ┌─────────────────────────┐  │
│  │      Choose Videos      │  │  ← primary pill (accent)
│  └─────────────────────────┘  │
│        Browse files           │  ← text button
│                               │
│   ╭─────────────────────╮     │
│   │  ▣    ♪     ⚙      │     │  ← floating glass tab bar
│   ╰─────────────────────╯     │
└───────────────────────────────┘
```

- **Choose Videos** → system Photo Picker, multi-select (`PickMultipleVisualMedia` with `VideoOnly`).
- **Browse files** → `OpenMultipleDocuments(["video/*"])` for MKV/AVI/etc. the Photo Picker may not list.
- Share-target: videos shared to the app land here with a toast-free silent import.
- No fake examples, no counters.

### 2. Convert — queue with items

```
┌───────────────────────────────┐
│ Convert              [ + ]    │
│ 3 videos · 12:48 total        │  ← real computed values
│                               │
│ ┌───────────────────────────┐ │
│ │ ▢ Holiday.mp4      04:12  │ │  ← thumbnail, name, duration
│ │   MP3 · 192 kbps · Auto   │ │  ← current output summary
│ │                       ⋯   │ │
│ ├───────────────────────────┤ │
│ │ ▢ Interview.mkv ⚠  38:02  │ │  ← inline warning if any
│ │   No audio track          │ │
│ └───────────────────────────┘ │
│                               │
│  Options  Preset: Music  ›    │  ← opens Options sheet
│ ┌───────────────────────────┐ │
│ │ Convert 2 videos          │ │  ← disabled when 0 valid
│ └───────────────────────────┘ │
└───────────────────────────────┘
```

Row actions (swipe or ⋯): **Edit**, **Remove**. Long-press: multi-select → Remove, Apply preset. Drag handle appears in edit mode for reorder. Invalid items stay visible with the reason and a Remove button; they never block valid ones.

### 3. Item sheet (per video)

Sections as a single scroll list inside a bottom sheet:
- Audio track picker (only shown if >1 track): "Track 1 · English · AAC 2ch · default".
- Trim: compact waveform with two handles, exact time fields (hh:mm:ss.mmm), "Reset".
- Name: text field with live final-filename preview, ✨ **Auto** chip (re-applies the template), conflict warning inline.
- "Use custom settings for this file" toggle → reveals format/quality (otherwise inherits global; shows "Using global settings").
- Text: Transcribe / Lyrics switches (disabled with explanation if no model).

### 4. Options sheet (global)

- **Preset** (segmented chips): `Music` · `Voice` · `Podcast` · `Ringtone` · `Original` · `Lossless`.
- **Format**: MP3 · M4A · WAV · FLAC · OGG (only available ones are shown).
- **Quality**: bitrate stepper (disabled for lossless), sample rate, channels — inside an "Advanced" disclosure.
- **Naming**: template picker with live example (§D.3).
- **Extras** (disclosure): Normalize loudness, Fade in/out, Noise reduction.
- **Text tasks**: Transcription (Off/Auto), Lyrics (Off/Manual/Auto if model).
- **Save to**: Music/VideoToAudio (default) or Choose folder.
- Footer: "Apply to all 3" and a note "2 files keep custom settings" with a **Replace all** text button.

### 5. Review & Convert sheet

Compact summary: count, format/quality, estimated total size (labelled "≈"), save location, text tasks, warnings. Buttons: **Convert** (primary) and **Back**. This is the only confirmation step.

### 6. Progress (inline, replaces the list header)

- Overall bar (determinate only when real data exists, else indeterminate shimmer).
- Current file name + stage text: "Extracting audio… 42%".
- Rows show: waiting (gray dot) · running (spinner/ring) · done (green check) · failed (red ! + reason) · cancelled.
- Controls: **Pause**, **Cancel** (confirmation dialog), per-row cancel.
- Notification mirrors progress with Cancel action.
- Result: "2 of 3 finished" + buttons **Open Library**, **Retry failed**.

### 7. Library

Large title, search field, segmented filter (All · Favorites · With text). Rows: title, duration, format chip, date. Swipe: Favorite / Delete (with confirm). Mini-player floats above the tab bar when playing.

### 8. Audio detail

- Top: title, play/pause, scrubber, speed (0.5–2×), A-B loop optional.
- Segmented: **Player · Trim · Text · Info**.
  - **Trim**: waveform editor → "Save as new file" (never overwrites silently).
  - **Text**: Transcript tab and Lyrics tab. Transcript = timed segments, tap to seek, edit inline, export SRT/TXT/JSON. Lyrics = editable lines with timestamps, **Tap to sync** button (stamps the current playback time onto the next line), shift all ±, export LRC/TXT.
  - **Info**: size, duration, format, bitrate, sample rate, channels, source name, location. Metadata editor (title, artist, album, cover).
- Actions: Share, Rename, Favorite, Delete, Reconvert.

### 9. Settings

Grouped inset lists: Appearance (System/Light/Dark, Reduce motion) · Defaults (preset, format, destination) · Naming templates · Text models (download/delete, consent) · Storage (usage, clear temp) · Privacy (statement, clear history) · About (version, licenses, **actual supported formats from capability probe**).

## B.6 Features list (v2, grouped, with what is new)

**Core**
- Single and **batch** conversion (queue, pause/resume, cancel one/all, retry failed, reorder).
- Multi-audio-track selection.
- Formats: MP3, M4A/AAC, WAV, FLAC, OGG (Vorbis/Opus) — shown only if the engine proves support.
- **Original quality (no re-encode)**: copies the audio stream as-is when the container allows (fast and lossless relative to source). *New.*
- **Presets**: Music (192 kbps MP3/AAC), Voice (mono 64–96 kbps), Podcast (mono 96 kbps, loudness −16 LUFS), Ringtone (≤ 30 s trim, 128 kbps), Original, Lossless. *New.*
- Trim with waveform; fade in/out; normalize; volume; optional noise reduction; optional silence trim at start/end. *Silence trim new.*
- Estimated size (labelled approximate).

**Naming (automatic + manual)** — see §D.3
- Templates with variables, live preview, per-file override, batch rename (prefix/suffix/find-replace/numbering), conflict resolution (auto-number / replace with confirm / skip).
- Auto-name chip ✨ uses template + metadata only (title tag, file name, date). No AI guessing from content.
- **Smart clean-up**: strips `VID_`, `IMG_`, `WhatsApp Video`, duplicate spaces, trailing numbers `(1)`; optional. *New.*

**Text (transcription + lyrics)** — see §B.7
- Offline speech transcription (whisper.cpp-class model), timed segments, edit, export SRT/TXT/JSON/VTT.
- Manual lyrics + tap-to-sync + LRC import/export; optional auto lyrics only if a suitable local model is installed.
- Subtitles import (SRT/VTT) from the video's sidecar file as a starting transcript. *New.*

**Library & player**
- Media3 player with background playback and notification/lock-screen controls.
- Favorites, search, share, rename, metadata/cover editing.
- **Merge audio** (reorder, gap, crossfade) — hidden in a "⋯" menu to keep UI minimal.
- **Split by chapters or silence** (only when chapters exist in the container). *New.*

**System**
- Share-target (Send / Send multiple videos).
- Foreground processing + notification, crash/kill recovery.
- Batch report export (CSV/JSON) and optional "Open output folder".
- Themed icon, edge-to-edge, predictive back, per-app language (Android 13+).
- Optional "Delete source after success" — **off by default**, requires an explicit system delete-request dialog per batch (`MediaStore.createDeleteRequest` for MediaStore items; for SAF items use `DocumentsContract.deleteDocument` only after confirmation; explain that it may be irreversible).

## B.7 Transcription vs lyrics (be honest in UI and code)

| | Transcription | Lyrics |
|---|---|---|
| Intended for | Spoken audio | Sung audio |
| Engine | Local Whisper-class model (whisper.cpp JNI) | Manual first; "Auto" only if a model that targets singing is installed |
| Output | Segments `{startMs,endMs,text}` | Lines `{startMs,text,section?}` |
| Editor | Segment list | Line list + tap-to-sync |
| Export | SRT, VTT, TXT, JSON | LRC, TXT, JSON |
| Caveat text | "Accuracy depends on audio quality and language." | "Automatic lyrics for singing can be unreliable. Review before using." |

Rules: never copy a transcript into lyrics automatically; offer "Use transcript as a starting point" as an explicit user action that is labelled as a draft. Model download needs explicit consent and shows size, license, languages. Media is never sent anywhere.

## B.8 Accessibility and platform behavior

- TalkBack labels on every icon button; `Role`, `stateDescription` on toggles; progress announces at 10% steps via `liveRegion = Polite`.
- Font scale up to 200% without clipping (use `heightIn`, not fixed heights).
- Color is never the only status signal (icon + text).
- Edge-to-edge with `enableEdgeToEdge()`; handle `WindowInsets` for the floating tab bar.
- Predictive back: sheets and detail screens animate back.
- Tablets/foldables: ≥ 600dp wide → navigation rail + two-pane (list | detail).
- Reference test device: 6.78″ 1080×2436 AMOLED phone (Infinix, Android 14); also test a small 5.5″ phone and a tablet emulator.

## B.9 Error handling UX (principles)

- Errors appear **where they happen** (on the row, in the sheet field), not as generic toasts.
- Each error has: plain title, one-line reason, one primary recovery button.
- Never show stack traces; "Copy diagnostics" in a ⋯ menu exports sanitized logs.
- Batch: one failure never stops others.
- Full matrix in Part E.

---

# PART C — ARCHITECTURE AND ENGINES

## C.1 Tech stack and versions

Use the **latest stable** versions at build time. The numbers below are known-good starting points; if Gradle sync fails, move *all* related libraries to the latest compatible set together (never mix Compose BOM generations or KSP/Kotlin mismatches).

| Concern | Choice |
|---|---|
| Language | Kotlin (current stable, K2 compiler) |
| UI | Jetpack Compose (BOM), Material3 as a base, custom `StudioTheme` on top |
| Architecture | MVVM + Clean (ui → domain → data/processing), unidirectional state (`StateFlow<UiState>`) |
| DI | Hilt |
| Async | Coroutines + Flow |
| Persistence | Room (+ KSP), DataStore Preferences |
| Background | WorkManager `CoroutineWorker` with `setForeground` |
| Playback | Media3 ExoPlayer + MediaSessionService |
| Audio engine A | Media3 **Transformer** (AAC/M4A, trim, volume/fades via audio processors) |
| Audio engine B | **FFmpeg** via a pluggable runner (MP3, FLAC, OGG/Opus, filters, loudnorm) |
| Audio engine C | MediaExtractor + MediaMuxer (stream copy) and a small PCM→WAV writer |
| Speech | whisper.cpp via JNI/CMake (optional module), models downloaded on consent |
| Image loading | Coil (video frame thumbnails) |
| Blur | Haze (or `RenderEffect` on API 31+) |
| Splash | `androidx.core:core-splashscreen` |
| Tests | JUnit5/4, Turbine, Robolectric, Compose UI test, AndroidX Test |

```
minSdk = 26          // Android 8.0 — adaptive icons, foreground services, Media3 OK
compileSdk = 35      // raise to latest stable
targetSdk = 35       // raise to latest stable required by Play when you publish
JVM target 17
```

`gradle/libs.versions.toml` (starting point — verify/upgrade at build time):

```toml
[versions]
agp = "8.7.3"
kotlin = "2.0.21"
ksp = "2.0.21-1.0.28"
composeBom = "2024.12.01"
activityCompose = "1.9.3"
navigation = "2.8.5"
lifecycle = "2.8.7"
hilt = "2.52"
hiltNavCompose = "1.2.0"
room = "2.6.1"
datastore = "1.1.1"
work = "2.10.0"
media3 = "1.5.0"
coil = "2.7.0"
splash = "1.0.1"
haze = "1.1.0"
coroutines = "1.9.0"

[libraries]
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
androidx-compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { module = "androidx.compose.ui:ui" }
androidx-compose-ui-tooling-preview = { module = "androidx.compose.ui:ui-tooling-preview" }
androidx-compose-material3 = { module = "androidx.compose.material3:material3" }
androidx-compose-animation = { module = "androidx.compose.animation:animation" }
androidx-navigation-compose = { module = "androidx.navigation:navigation-compose", version.ref = "navigation" }
androidx-lifecycle-runtime-compose = { module = "androidx.lifecycle:lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-core-splashscreen = { module = "androidx.core:core-splashscreen", version.ref = "splash" }
hilt-android = { module = "com.google.dagger:hilt-android", version.ref = "hilt" }
hilt-compiler = { module = "com.google.dagger:hilt-android-compiler", version.ref = "hilt" }
hilt-navigation-compose = { module = "androidx.hilt:hilt-navigation-compose", version.ref = "hiltNavCompose" }
androidx-hilt-work = { module = "androidx.hilt:hilt-work", version = "1.2.0" }
androidx-hilt-compiler = { module = "androidx.hilt:hilt-compiler", version = "1.2.0" }
room-runtime = { module = "androidx.room:room-runtime", version.ref = "room" }
room-ktx = { module = "androidx.room:room-ktx", version.ref = "room" }
room-compiler = { module = "androidx.room:room-compiler", version.ref = "room" }
androidx-datastore = { module = "androidx.datastore:datastore-preferences", version.ref = "datastore" }
androidx-work-runtime-ktx = { module = "androidx.work:work-runtime-ktx", version.ref = "work" }
media3-exoplayer = { module = "androidx.media3:media3-exoplayer", version.ref = "media3" }
media3-session = { module = "androidx.media3:media3-session", version.ref = "media3" }
media3-ui = { module = "androidx.media3:media3-ui", version.ref = "media3" }
media3-transformer = { module = "androidx.media3:media3-transformer", version.ref = "media3" }
media3-effect = { module = "androidx.media3:media3-effect", version.ref = "media3" }
media3-common = { module = "androidx.media3:media3-common", version.ref = "media3" }
coil-compose = { module = "io.coil-kt:coil-compose", version.ref = "coil" }
coil-video = { module = "io.coil-kt:coil-video", version.ref = "coil" }
haze = { module = "dev.chrisbanes.haze:haze", version.ref = "haze" }
kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
hilt = { id = "com.google.dagger.hilt.android", version.ref = "hilt" }
```

`app/build.gradle.kts` essentials:

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.studio.clip2audio"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.studio.clip2audio"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { jniLibs { useLegacyPackaging = false } }   // required for 16 KB alignment with AGP 8.5.1+
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.hilt.android); ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work); ksp(libs.androidx.hilt.compiler)
    implementation(libs.room.runtime); implementation(libs.room.ktx); ksp(libs.room.compiler)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.media3.exoplayer); implementation(libs.media3.session); implementation(libs.media3.ui)
    implementation(libs.media3.transformer); implementation(libs.media3.effect); implementation(libs.media3.common)
    implementation(libs.coil.compose); implementation(libs.coil.video)
    implementation(libs.haze)
    implementation(libs.kotlinx.coroutines.android)
    // FFmpeg runner: see §C.3 — add ONE verified artifact here, or leave out for the FFmpeg-free build.
}
```

## C.2 Engine router (most important architectural decision)

No single Android API produces every format. The app owns **one** interface (`AudioEngine`) and a **router** that picks an implementation from *probed capabilities*, never from assumptions.

| Request | Engine | Notes |
|---|---|---|
| **Original** (no re-encode), source audio is AAC/ALAC-less/etc. | `StreamCopyEngine` (MediaExtractor → MediaMuxer) | Output container chosen from source codec: AAC → `.m4a` (MPEG-4 muxer), Opus/Vorbis → `.ogg`/`.opus` (OGG muxer, API 29+). If muxer rejects the track, fall back to re-encode and tell the user |
| **M4A/AAC** with trim/volume/fade | `TransformerEngine` (Media3) | `removeVideo = true`; `ClippingConfiguration` for trim; `ChannelMixing`/`ScaleAndRotate` not needed; use `SonicAudioProcessor` for sample rate/speed |
| **WAV** | `WavEngine` | Decode with `MediaCodec` to PCM via `MediaExtractor`, write 16-bit PCM + RIFF header (code §D.6b). Streamed, bounded memory |
| **MP3 / FLAC / OGG / Opus**, `loudnorm`, noise filters, silence trim | `FfmpegEngine` | Only registered if the runner passes `selfTest()` |
| Anything the available engines cannot do | none | Option hidden; honest reason in About → Supported formats |

Router contract:

```kotlin
interface AudioEngine {
    val id: String
    fun capabilities(): EngineCapabilities           // computed once, cached
    fun canHandle(job: JobSpec, media: MediaProbe): Boolean
    fun run(job: JobSpec, media: MediaProbe, io: EngineIo): Flow<EngineEvent>   // cold flow, cancel = collector cancel
}
```

Policy: iterate engines in priority `[StreamCopy, Transformer, Wav, Ffmpeg]`, choose the first with `canHandle == true`. If none: `AppError.EncoderUnavailable`.

## C.3 FFmpeg — how to integrate without picking a dead library

FFmpegKit's original distribution was retired. The agent must **not** blindly paste an old coordinate. Procedure:

1. Look for a currently maintained Android FFmpeg wrapper or a reproducible build (e.g., community forks of FFmpegKit, or build FFmpeg + libmp3lame + libvorbis + libopus + flac yourself with the NDK).
2. Verify **before adding**: last release date, Android ABIs (arm64-v8a mandatory), **16 KB page-size alignment** (required for current Android 15+ targets), license.
3. **License rule:** use an **LGPL** configuration (no `--enable-gpl`, no `libx264`). libmp3lame is LGPL. Disclose licenses in About → Open-source licenses.
4. Wrap it behind this interface so the rest of the app never imports the library:

```kotlin
interface FfmpegRunner {
    /** Runs ffmpeg with an argument LIST (never a single shell string). Emits log/progress lines. */
    fun run(args: List<String>): Flow<FfmpegEvent>
    suspend fun probe(path: String): FfmpegProbe?      // ffprobe JSON → parsed
    fun listEncoders(): Set<String>                    // "libmp3lame", "flac", "libvorbis", "libopus", "aac"
    fun cancelAll()
}
sealed interface FfmpegEvent {
    data class Time(val outTimeMs: Long) : FfmpegEvent
    data class Log(val line: String) : FfmpegEvent
    data class Done(val exitCode: Int) : FfmpegEvent
}
```

5. At startup, run `selfTest()` = `listEncoders()` ∩ required. Register only formats that pass. If the runner is absent, the app still ships and works for M4A, WAV, and Original.
6. Never concatenate file names into a command string. Pass `listOf("-i", path, …)`.

## C.4 Capability table (drives which UI options appear)

| Output | Container | Codec | Bitrate | Sample rates | Channels | Source of support |
|---|---|---|---|---|---|---|
| MP3 | .mp3 | libmp3lame | 64–320 kbps | 22.05, 32, 44.1, 48 kHz | 1–2 | FFmpeg only |
| M4A | .m4a | AAC-LC | 64–320 kbps | 22.05–48 kHz | 1–2 (more if probed) | Transformer / FFmpeg |
| WAV | .wav | PCM 16-bit | n/a | any ≤ source | 1–2 | WavEngine |
| FLAC | .flac | flac | n/a (compression 0–8) | 22.05–96 kHz | 1–2+ | FFmpeg only |
| OGG | .ogg | libvorbis (or libopus → `.opus`) | 64–320 kbps | 22.05–48 kHz (Opus: 48 kHz) | 1–2 | FFmpeg only |
| Original | per source | copy | n/a | source | source | StreamCopy |

Rules the UI must apply from this table: hide bitrate for WAV/FLAC/Original; clamp sample-rate list to the format maximum; warn "Upsampling does not add detail"; label FLAC/WAV from a lossy source "Lossless container — source was lossy".

## C.5 Package structure (keep it flat and small)

```
com.studio.clip2audio
├─ App.kt                    // @HiltAndroidApp, WorkManager config
├─ MainActivity.kt           // enableEdgeToEdge, splash, share-intent handling
├─ ui/
│  ├─ theme/                 // Color.kt Type.kt Shape.kt Theme.kt Glass.kt
│  ├─ components/            // StudioButton, GlassBar, FloatingTabBar, Sheet, Row, Waveform
│  ├─ convert/               // ConvertScreen, ConvertViewModel, ItemSheet, OptionsSheet, ReviewSheet
│  ├─ library/               // LibraryScreen, DetailScreen, PlayerViewModel
│  ├─ text/                  // TranscriptEditor, LyricsEditor
│  └─ settings/
├─ domain/                   // models, UseCases (pure Kotlin)
├─ naming/                   // NamingEngine, Sanitizer, ConflictResolver
├─ engine/                   // AudioEngine, Router, Transformer/Wav/StreamCopy/Ffmpeg engines
├─ batch/                    // JobStateMachine, BatchCoordinator, ConvertWorker, Notifications
├─ data/                     // Room (db, dao, entities), DataStore, OutputRepository, MediaProbe
├─ text/                     // TranscriptionEngine, WhisperEngine, LrcCodec, SrtCodec
├─ player/                   // PlaybackService (Media3)
└─ di/
```

## C.6 Data model (Room)

Keep it to six tables. Never store media bytes. Never store transcript text in logs.

| Table | Key columns |
|---|---|
| `source` | id, uri, displayName, sizeBytes, durationMs, mimeType, importedAt, probeJson |
| `job` | id, batchId, sourceId, state, stage, progress (nullable float), specJson (format/quality/trim/effects/naming/destination), outputName, outputUri, errorCode, errorDetail, position, createdAt, updatedAt, completedAt |
| `audio` | id, jobId?, uri, name, format, durationMs, sizeBytes, bitrate, sampleRate, channels, favorite, createdAt, sourceName |
| `transcript` / `transcript_segment` | audioId, language, engine / transcriptId, startMs, endMs, text, speaker? |
| `lyrics` / `lyrics_line` | audioId, title / lyricsId, startMs, text, section? |
| `naming_preset` | id, name, template, isDefault |
| `event` (local history) | id, type, audioOrJobId, timestamp, status (no content) |

Foreign keys: `job.sourceId → source` (RESTRICT), `audio.jobId → job` (SET NULL), `transcript.audioId → audio` (CASCADE), `lyrics.audioId → audio` (CASCADE). Deleting an `audio` row never touches a `source`. Provide `Migration` objects from version 1 onward; export schemas.

---

# PART D — CORE CODE (copy, then compile and fix)

> These are **reference implementations of the important parts**. They are written to compile against the versions in §C.1, but APIs move: if a signature differs in the installed library version, adapt it — do **not** remove the behavior. Package root: `com.studio.clip2audio`. Anything marked `// VERIFY` must be checked against the installed library version.

## D.1 Theme (iOS-style, white / black, DataStore-persisted)

`ui/theme/Color.kt`

```kotlin
package com.studio.clip2audio.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class StudioColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val glass: Color,
    val glassStroke: Color,
    val label: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val separator: Color,
    val accent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
)

val LightColors = StudioColors(
    isDark = false,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFF2F2F7),
    surfaceElevated = Color(0xFFFFFFFF),
    glass = Color(0xB8FFFFFF),
    glassStroke = Color(0x14000000),
    label = Color(0xFF000000),
    labelSecondary = Color(0x993C3C43),
    labelTertiary = Color(0x4D3C3C43),
    separator = Color(0x2E3C3C43),
    accent = Color(0xFF007AFF),
    success = Color(0xFF34C759),
    warning = Color(0xFFFF9500),
    danger = Color(0xFFFF3B30),
)

val DarkColors = StudioColors(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceElevated = Color(0xFF2C2C2E),
    glass = Color(0xB81C1C1E),
    glassStroke = Color(0x1FFFFFFF),
    label = Color(0xFFFFFFFF),
    labelSecondary = Color(0x99EBEBF5),
    labelTertiary = Color(0x4DEBEBF5),
    separator = Color(0x66545458),
    accent = Color(0xFF0A84FF),
    success = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A),
    danger = Color(0xFFFF453A),
)
```

`ui/theme/Type.kt` (add Inter `.ttf` files under `res/font/`: `inter_regular`, `inter_medium`, `inter_semibold`, `inter_bold`)

```kotlin
package com.studio.clip2audio.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.studio.clip2audio.R

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

object StudioType {
    val largeTitle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.4).sp)
    val title = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp)
    val headline = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)
    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 24.sp)
    val subhead = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp)
    val footnote = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
    val caption = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp)
}

val M3Typography = Typography(
    headlineLarge = StudioType.largeTitle, titleLarge = StudioType.title, titleMedium = StudioType.headline,
    bodyLarge = StudioType.body, bodyMedium = StudioType.subhead, bodySmall = StudioType.footnote, labelSmall = StudioType.caption,
)
```

`ui/theme/Theme.kt`

```kotlin
package com.studio.clip2audio.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class AppearanceMode { SYSTEM, LIGHT, DARK }

val LocalStudioColors = staticCompositionLocalOf { LightColors }

object Studio {
    val colors: StudioColors @Composable get() = LocalStudioColors.current
    val cardShape = RoundedCornerShape(24.dp)
    val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val pill = RoundedCornerShape(percent = 50)
    val screenPadding = 20.dp
}

@Composable
fun StudioTheme(mode: AppearanceMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(primary = c.accent, background = c.background, surface = c.surface,
            onBackground = c.label, onSurface = c.label, error = c.danger)
    } else {
        lightColorScheme(primary = c.accent, background = c.background, surface = c.surface,
            onBackground = c.label, onSurface = c.label, error = c.danger)
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val ctrl = WindowCompat.getInsetsController(window, view)
            ctrl.isAppearanceLightStatusBars = !dark
            ctrl.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalStudioColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            typography = M3Typography,
            shapes = Shapes(medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp)),
            content = content,
        )
    }
}
```

`ui/theme/Glass.kt` — translucent surface, honest fallback (no fake blur)

```kotlin
package com.studio.clip2audio.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape

/**
 * Glass = translucent fill + hairline stroke.
 * On API 31+ you may ALSO apply real background blur with Haze (hazeSource on content, hazeEffect on this bar) // VERIFY Haze API
 * When "reduce transparency" is on, or blur is unavailable, [opaque] = true uses the solid elevated surface.
 */
@Composable
fun Modifier.glass(shape: Shape, opaque: Boolean = false): Modifier {
    val c = Studio.colors
    return this
        .clip(shape)
        .background(if (opaque) c.surfaceElevated else c.glass)
        .border(0.5.dp, c.glassStroke, shape)
}
```

`data/SettingsRepository.kt`

```kotlin
package com.studio.clip2audio.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.studio.clip2audio.ui.theme.AppearanceMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore("settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val ctx: Context) {
    private object K {
        val appearance = stringPreferencesKey("appearance")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val namingTemplate = stringPreferencesKey("naming_template")
        val preset = stringPreferencesKey("preset")
        val destinationTree = stringPreferencesKey("destination_tree_uri")
    }
    val appearance: Flow<AppearanceMode> = ctx.dataStore.data.map {
        runCatching { AppearanceMode.valueOf(it[K.appearance] ?: "SYSTEM") }.getOrDefault(AppearanceMode.SYSTEM)
    }
    val namingTemplate: Flow<String> = ctx.dataStore.data.map { it[K.namingTemplate] ?: "{source_name_clean}" }
    val preset: Flow<String> = ctx.dataStore.data.map { it[K.preset] ?: "MUSIC" }
    val destinationTree: Flow<String?> = ctx.dataStore.data.map { it[K.destinationTree] }

    suspend fun setAppearance(m: AppearanceMode) = ctx.dataStore.edit { it[K.appearance] = m.name }
    suspend fun setNamingTemplate(t: String) = ctx.dataStore.edit { it[K.namingTemplate] = t }
    suspend fun setPreset(p: String) = ctx.dataStore.edit { it[K.preset] = p }
    suspend fun setDestinationTree(uri: String?) = ctx.dataStore.edit { if (uri == null) it.remove(K.destinationTree) else it[K.destinationTree] = uri }
}
```

## D.2 Domain models

`domain/Models.kt`

```kotlin
package com.studio.clip2audio.domain

import android.net.Uri

enum class OutputFormat(val ext: String, val mime: String, val lossless: Boolean, val maxSampleRate: Int, val hasBitrate: Boolean) {
    MP3("mp3", "audio/mpeg", false, 48_000, true),
    M4A("m4a", "audio/mp4", false, 48_000, true),
    WAV("wav", "audio/wav", true, 192_000, false),
    FLAC("flac", "audio/flac", true, 96_000, false),
    OGG("ogg", "audio/ogg", false, 48_000, true),
    ORIGINAL("", "", false, Int.MAX_VALUE, false),   // stream copy: ext/mime resolved from the source codec
}

enum class Preset(val label: String) { MUSIC("Music"), VOICE("Voice"), PODCAST("Podcast"), RINGTONE("Ringtone"), ORIGINAL("Original"), LOSSLESS("Lossless") }

data class AudioTrack(
    val index: Int,               // audio-relative index (0 = first audio stream) — matches ffmpeg 0:a:N
    val codec: String?, val language: String?, val sampleRate: Int?, val channels: Int?,
    val bitrate: Long?, val isDefault: Boolean,
)

data class MediaProbe(
    val uri: Uri, val displayName: String, val sizeBytes: Long?, val mimeType: String?,
    val durationMs: Long?, val container: String?, val videoCodec: String?,
    val audioTracks: List<AudioTrack>,
) { fun track(i: Int) = audioTracks.firstOrNull { it.index == i } }

data class Trim(val startMs: Long?, val endMs: Long?)

data class Effects(
    val normalizeLoudness: Boolean = false,
    val volumeDb: Float = 0f,
    val fadeInMs: Long = 0, val fadeOutMs: Long = 0,
    val noiseReduction: Boolean = false,
    val trimSilence: Boolean = false,
) { fun any() = normalizeLoudness || volumeDb != 0f || fadeInMs > 0 || fadeOutMs > 0 || noiseReduction || trimSilence }

sealed interface Destination {
    data object MusicFolder : Destination                  // MediaStore: Music/<AppName>/
    data class Tree(val treeUri: Uri) : Destination        // user-picked SAF folder
}

data class JobSpec(
    val jobId: String,
    val format: OutputFormat,
    val audioTrackIndex: Int = 0,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,           // null = keep source (never upsample by default)
    val channels: Int? = null,               // null = keep source
    val trim: Trim? = null,
    val effects: Effects = Effects(),
    val outputBaseName: String,              // without extension
    val destination: Destination = Destination.MusicFolder,
    val transcribe: Boolean = false,
)

sealed interface EngineEvent {
    data class Stage(val stage: String) : EngineEvent
    data class Progress(val fraction: Float?) : EngineEvent        // null = indeterminate
    data class Finished(val tempFile: java.io.File, val durationMs: Long?) : EngineEvent
}

sealed interface AppError {
    data object UnsupportedFormat : AppError
    data object MissingAudioStream : AppError
    data object PermissionDenied : AppError
    data object InsufficientStorage : AppError
    data object CorruptedMedia : AppError
    data object EncoderUnavailable : AppError
    data object ModelUnavailable : AppError
    data object OutputWriteFailed : AppError
    data object Cancelled : AppError
    data class Failed(val code: String, val technical: String?) : AppError
}
class AppException(val error: AppError, cause: Throwable? = null) : Exception(cause)

/** Request validation — run before enqueue. Returns the first problem or null. */
fun JobSpec.validate(media: MediaProbe): AppError? {
    if (media.audioTracks.isEmpty()) return AppError.MissingAudioStream
    if (media.track(audioTrackIndex) == null) return AppError.MissingAudioStream
    val s = trim?.startMs; val e = trim?.endMs
    if (s != null && s < 0) return AppError.Failed("trim_negative", null)
    if (s != null && e != null && e <= s) return AppError.Failed("trim_order", "End must be after start")
    if (e != null && media.durationMs != null && e > media.durationMs) return AppError.Failed("trim_range", "End is beyond the video length")
    if (sampleRateHz != null && sampleRateHz > format.maxSampleRate) return AppError.Failed("rate_unsupported", "${format.name} max is ${format.maxSampleRate} Hz")
    return null
}
```

## D.3 Naming engine (automatic + manual) — full implementation

`naming/NamingEngine.kt`

```kotlin
package com.studio.clip2audio.naming

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class NamingContext(
    val sourceName: String,              // original display name incl. extension
    val durationMs: Long?,
    val formatExt: String,               // "mp3"
    val bitrateKbps: Int?,
    val sampleRateHz: Int?,
    val trackLabel: String?,             // e.g. "Track 2"
    val language: String?,
    val sequence: Int,                   // 1-based within the batch
    val now: LocalDateTime = LocalDateTime.now(),
    val customText: String = "",
)

/**
 * Variables: {source_name} {source_name_clean} {source_extension} {date} {time} {datetime} {timestamp}
 *            {duration} {format} {bitrate} {sample_rate} {audio_track} {language} {sequence[:N]} {counter[:N]} {custom_text}
 * Padding rule: {sequence} = 2 digits by default; {sequence:3} = 3 digits. Unknown variables are kept literally so the user sees the typo.
 */
object NamingEngine {
    private val token = Regex("""\{([a-z_]+)(?::(\d{1,2}))?\}""")
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val timeFmt = DateTimeFormatter.ofPattern("HH-mm-ss", Locale.US)
    private val dtFmt = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

    val KNOWN = setOf("source_name", "source_name_clean", "source_extension", "date", "time", "datetime", "timestamp",
        "duration", "format", "bitrate", "sample_rate", "audio_track", "language", "sequence", "counter", "custom_text")

    fun render(template: String, ctx: NamingContext): String {
        val base = Sanitizer.stripExtension(ctx.sourceName)
        val ext = ctx.sourceName.substringAfterLast('.', "")
        val out = token.replace(template) { m ->
            val name = m.groupValues[1]
            val pad = m.groupValues[2].toIntOrNull()
            when (name) {
                "source_name" -> base
                "source_name_clean" -> Sanitizer.cleanSourceName(base)
                "source_extension" -> ext
                "date" -> ctx.now.format(dateFmt)
                "time" -> ctx.now.format(timeFmt)
                "datetime" -> ctx.now.format(dtFmt)
                "timestamp" -> ctx.now.atZone(ZoneId.systemDefault()).toEpochSecond().toString()
                "duration" -> ctx.durationMs?.let(::fmtDuration) ?: "unknown"
                "format" -> ctx.formatExt
                "bitrate" -> ctx.bitrateKbps?.let { "${it}k" } ?: ""
                "sample_rate" -> ctx.sampleRateHz?.let { "${it / 1000}k" } ?: ""
                "audio_track" -> ctx.trackLabel ?: ""
                "language" -> ctx.language ?: ""
                "sequence", "counter" -> ctx.sequence.toString().padStart(pad ?: 2, '0')
                "custom_text" -> ctx.customText
                else -> m.value
            }
        }
        return Sanitizer.sanitize(out)
    }

    private fun fmtDuration(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%dh%02dm%02ds".format(h, m, sec) else "%dm%02ds".format(m, sec)
    }

    /** Which {variables} in a template are unknown? Used for live validation in the template editor. */
    fun unknownVariables(template: String): List<String> =
        token.findAll(template).map { it.groupValues[1] }.filter { it !in KNOWN }.distinct().toList()
}

object Sanitizer {
    private val invalid = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private val reserved = setOf("CON","PRN","AUX","NUL","COM1","COM2","COM3","COM4","COM5","COM6","COM7","COM8","COM9","LPT1","LPT2","LPT3","LPT4","LPT5","LPT6","LPT7","LPT8","LPT9")
    private val audioExt = setOf("mp3","m4a","aac","wav","flac","ogg","opus","wma")
    private const val MAX_BYTES = 180      // leaves room for " (99)" + extension inside the 255-byte filesystem limit

    fun stripExtension(name: String): String {
        val i = name.lastIndexOf('.')
        return if (i > 0 && name.length - i <= 6) name.substring(0, i) else name
    }

    /** Safe base name (no extension). Never returns empty. */
    fun sanitize(raw: String, fallback: String = "Audio"): String {
        var s = raw.replace(invalid, "_").replace(Regex("\\s+"), " ").trim().trim('.', ' ')
        // avoid duplicated audio extension typed by the user: "song.mp3" → "song"
        val dot = s.lastIndexOf('.')
        if (dot > 0 && s.substring(dot + 1).lowercase() in audioExt) s = s.substring(0, dot).trim()
        if (s.uppercase() in reserved) s = "_$s"
        s = truncateBytes(s, MAX_BYTES).trim().trim('.', ' ')
        return s.ifEmpty { fallback }
    }

    /** Optional "smart clean-up": strips camera/messaging prefixes and copy suffixes. Pure string rules, no guessing of content. */
    fun cleanSourceName(base: String): String {
        var s = base
        s = s.replace(Regex("^(VID|IMG|MOV|PXL|Screen[ _]?Recording)[_-]?", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("^WhatsApp Video ", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("\\s*\\(\\d+\\)$"), "")
        s = s.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
        return s.ifEmpty { base }
    }

    private fun truncateBytes(s: String, max: Int): String {
        if (s.toByteArray(Charsets.UTF_8).size <= max) return s
        val sb = StringBuilder(); var bytes = 0
        for (cp in s.codePoints().toArray()) {
            val ch = String(Character.toChars(cp)); val b = ch.toByteArray(Charsets.UTF_8).size
            if (bytes + b > max) break
            sb.append(ch); bytes += b
        }
        return sb.toString()
    }
}

data class ResolvedName(val requested: String, val finalName: String, val changed: Boolean, val skipped: Boolean = false)
enum class ConflictPolicy { AUTO_NUMBER, SKIP, REPLACE }   // REPLACE requires explicit user confirmation in the UI before it is ever chosen

object ConflictResolver {
    /**
     * Preflight for a whole batch. [existingLower] = lower-cased file names (with extension) already in the destination.
     * Case-insensitive. Names inside the batch also collide with each other.
     */
    fun preflight(requested: List<String>, existingLower: Set<String>, policy: ConflictPolicy): List<ResolvedName> {
        val taken = existingLower.toMutableSet()
        return requested.map { req ->
            val key = req.lowercase()
            if (key !in taken) { taken += key; return@map ResolvedName(req, req, false) }
            when (policy) {
                ConflictPolicy.SKIP -> ResolvedName(req, req, changed = false, skipped = true)
                ConflictPolicy.REPLACE -> { ResolvedName(req, req, changed = false) }      // caller overwrites after confirmation
                ConflictPolicy.AUTO_NUMBER -> {
                    val dot = req.lastIndexOf('.')
                    val stem = if (dot > 0) req.substring(0, dot) else req
                    val ext = if (dot > 0) req.substring(dot) else ""
                    var n = 2
                    var cand: String
                    do { cand = "$stem ($n)$ext"; n++ } while (cand.lowercase() in taken)
                    taken += cand.lowercase()
                    ResolvedName(req, cand, true)
                }
            }
        }
    }
}
```

Batch rename helpers (manual naming): `applyPrefixSuffix(base, prefix, suffix)`, `findReplace(base, find, replace, ignoreCase)`, `numbered(base, start, pad)` — all pure functions returning a new base name, passed through `Sanitizer.sanitize` and shown in a live preview list before applying.

## D.4 Job state machine

`batch/JobState.kt`

```kotlin
package com.studio.clip2audio.batch

enum class JobState { IMPORTED, VALIDATING, READY, QUEUED, RUNNING, POST_PROCESSING, SAVING, VERIFYING, COMPLETED, FAILED, CANCELLED, PAUSED, INTERRUPTED }

object JobTransitions {
    private val allowed: Map<JobState, Set<JobState>> = mapOf(
        JobState.IMPORTED to setOf(JobState.VALIDATING, JobState.CANCELLED),
        JobState.VALIDATING to setOf(JobState.READY, JobState.FAILED, JobState.CANCELLED),
        JobState.READY to setOf(JobState.QUEUED, JobState.VALIDATING, JobState.CANCELLED),
        JobState.QUEUED to setOf(JobState.RUNNING, JobState.PAUSED, JobState.CANCELLED),
        JobState.RUNNING to setOf(JobState.POST_PROCESSING, JobState.SAVING, JobState.FAILED, JobState.CANCELLED, JobState.PAUSED, JobState.INTERRUPTED),
        JobState.POST_PROCESSING to setOf(JobState.SAVING, JobState.FAILED, JobState.CANCELLED, JobState.INTERRUPTED),
        JobState.SAVING to setOf(JobState.VERIFYING, JobState.FAILED, JobState.CANCELLED, JobState.INTERRUPTED),
        JobState.VERIFYING to setOf(JobState.COMPLETED, JobState.FAILED, JobState.INTERRUPTED),
        JobState.PAUSED to setOf(JobState.QUEUED, JobState.CANCELLED),
        JobState.INTERRUPTED to setOf(JobState.QUEUED, JobState.FAILED, JobState.CANCELLED),   // recovery re-queues safely
        JobState.FAILED to setOf(JobState.QUEUED),        // explicit Retry only
        JobState.CANCELLED to setOf(JobState.QUEUED),     // explicit Retry only
        JobState.COMPLETED to emptySet(),                 // terminal: a "reconvert" creates a NEW job
    )
    fun canMove(from: JobState, to: JobState) = to in (allowed[from] ?: emptySet())
    fun require(from: JobState, to: JobState) { check(canMove(from, to)) { "Illegal transition $from → $to" } }
    val terminal = setOf(JobState.COMPLETED, JobState.FAILED, JobState.CANCELLED)
}
```

## D.5 FFmpeg argument builder (safe list, no shell string)

`engine/ffmpeg/FfmpegArgs.kt`

```kotlin
package com.studio.clip2audio.engine.ffmpeg

import com.studio.clip2audio.domain.*
import java.util.Locale

object FfmpegArgs {
    private fun sec(ms: Long) = String.format(Locale.US, "%.3f", ms / 1000.0)

    fun build(job: JobSpec, media: MediaProbe, inputPath: String, outputPath: String): List<String> {
        val a = mutableListOf("-hide_banner", "-nostdin", "-y")
        val start = job.trim?.startMs ?: 0L
        if (start > 0) a += listOf("-ss", sec(start))                  // before -i: fast seek; re-encode keeps it sample-accurate enough
        a += listOf("-i", inputPath)
        val end = job.trim?.endMs
        val spanMs: Long? = when {
            end != null -> end - start
            media.durationMs != null -> media.durationMs - start
            else -> null
        }
        if (end != null) a += listOf("-t", sec(end - start))

        a += listOf("-map", "0:a:${job.audioTrackIndex}", "-vn", "-sn", "-dn", "-map_chapters", "-1")

        val f = mutableListOf<String>()
        val e = job.effects
        if (e.trimSilence) f += "silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.2"
        if (e.noiseReduction) f += "afftdn=nf=-25"
        if (e.volumeDb != 0f) f += String.format(Locale.US, "volume=%.1fdB", e.volumeDb)
        if (e.normalizeLoudness) f += "loudnorm=I=-16:TP=-1.5:LRA=11"
        if (e.fadeInMs > 0) f += "afade=t=in:st=0:d=${sec(e.fadeInMs)}"
        if (e.fadeOutMs > 0 && spanMs != null && spanMs > e.fadeOutMs)
            f += "afade=t=out:st=${sec(spanMs - e.fadeOutMs)}:d=${sec(e.fadeOutMs)}"
        // If spanMs is unknown the fade-out is skipped and the UI must have warned the user at review time.
        if (f.isNotEmpty()) a += listOf("-af", f.joinToString(","))

        job.channels?.let { a += listOf("-ac", it.toString()) }
        job.sampleRateHz?.let { a += listOf("-ar", it.toString()) }

        when (job.format) {
            OutputFormat.MP3  -> a += listOf("-c:a", "libmp3lame") + bitrate(job, 192) + listOf("-id3v2_version", "3")
            OutputFormat.M4A  -> a += listOf("-c:a", "aac") + bitrate(job, 192) + listOf("-movflags", "+faststart")
            OutputFormat.OGG  -> a += listOf("-c:a", "libvorbis") + bitrate(job, 192)
            OutputFormat.FLAC -> a += listOf("-c:a", "flac", "-compression_level", "5")
            OutputFormat.WAV  -> a += listOf("-c:a", "pcm_s16le")
            OutputFormat.ORIGINAL -> a += listOf("-c:a", "copy")
        }
        a += listOf("-f", muxer(job.format), outputPath)
        return a
    }

    private fun bitrate(job: JobSpec, default: Int) = listOf("-b:a", "${job.bitrateKbps ?: default}k")
    private fun muxer(f: OutputFormat) = when (f) {
        OutputFormat.MP3 -> "mp3"; OutputFormat.M4A -> "ipod"; OutputFormat.OGG -> "ogg"
        OutputFormat.FLAC -> "flac"; OutputFormat.WAV -> "wav"; OutputFormat.ORIGINAL -> "matroska"   // router must not use FFmpeg for ORIGINAL; kept for completeness
    }
}
```

Progress mapping: `FfmpegEvent.Time(outTimeMs)` ÷ `spanMs` → `EngineEvent.Progress`. If `spanMs == null` → `Progress(null)` (indeterminate). Never exceed 0.99 until the process exits with code 0 and the output verifies.

## D.6 Input access, probing, WAV engine, stream copy

`data/media/InputAccess.kt` — FFmpeg cannot open `content://`; give it a file descriptor path.

```kotlin
package com.studio.clip2audio.data.media

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.studio.clip2audio.domain.AppError
import com.studio.clip2audio.domain.AppException

/** Keep the PFD open for the whole run; close in finally. Path works for FFmpeg ("/proc/self/fd/N"). */
class OpenInput(val pfd: ParcelFileDescriptor) : AutoCloseable {
    val procPath: String get() = "/proc/self/fd/${pfd.fd}"
    override fun close() = runCatching { pfd.close() }.let { }
}

fun Context.openInput(uri: Uri): OpenInput {
    val pfd = try { contentResolver.openFileDescriptor(uri, "r") } catch (e: SecurityException) {
        throw AppException(AppError.PermissionDenied, e)
    } catch (e: java.io.FileNotFoundException) { throw AppException(AppError.PermissionDenied, e) }
    return OpenInput(pfd ?: throw AppException(AppError.PermissionDenied))
}
```

> Seekable formats (MP4/MKV) work over `/proc/self/fd`. If a provider returns a non-seekable pipe (some cloud providers), copy the file to `cacheDir/jobs/<jobId>/input.tmp` first (bounded, with free-space check) and delete it when the job ends.

`data/media/MediaProber.kt` — Android-native probe (works without FFmpeg)

```kotlin
package com.studio.clip2audio.data.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.studio.clip2audio.domain.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaProber @Inject constructor(@ApplicationContext private val ctx: Context) {

    suspend fun probe(uri: Uri): Result<MediaProbe> = withContext(Dispatchers.IO) {
        runCatching {
            val (name, size) = queryNameAndSize(uri)
            val mime = ctx.contentResolver.getType(uri)
            val ex = MediaExtractor()
            val tracks = mutableListOf<AudioTrack>()
            var vCodec: String? = null
            var durationMs: Long? = null
            try {
                ex.setDataSource(ctx, uri, null)
                var audioIdx = 0
                for (i in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(i)
                    val m = f.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (m.startsWith("audio/")) {
                        tracks += AudioTrack(
                            index = audioIdx++,
                            codec = m.removePrefix("audio/"),
                            language = f.optString(MediaFormat.KEY_LANGUAGE)?.takeIf { it != "und" },
                            sampleRate = f.optInt(MediaFormat.KEY_SAMPLE_RATE),
                            channels = f.optInt(MediaFormat.KEY_CHANNEL_COUNT),
                            bitrate = f.optInt(MediaFormat.KEY_BIT_RATE)?.toLong(),
                            isDefault = false,
                        )
                    } else if (m.startsWith("video/") && vCodec == null) vCodec = m.removePrefix("video/")
                    if (f.containsKey(MediaFormat.KEY_DURATION)) {
                        val d = f.getLong(MediaFormat.KEY_DURATION) / 1000
                        durationMs = maxOf(durationMs ?: 0L, d)
                    }
                }
            } finally { ex.release() }

            if (durationMs == null) durationMs = retrieverDuration(uri)
            val marked = tracks.mapIndexed { i, t -> t.copy(isDefault = i == 0 && tracks.size == 1) } // "default" is unknown to MediaExtractor; only claim it when unambiguous
            MediaProbe(uri, name, size, mime, durationMs, container = null, videoCodec = vCodec, audioTracks = marked)
        }.recoverCatching { e ->
            throw if (e is AppException) e else AppException(AppError.UnsupportedFormat, e)
        }
    }

    private fun retrieverDuration(uri: Uri): Long? = runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(ctx, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        }
    }.getOrNull()

    private fun queryNameAndSize(uri: Uri): Pair<String, Long?> {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getString(0) ?: uri.lastPathSegment ?: "video"
                val s = if (c.isNull(1)) null else c.getLong(1)
                return n to s
            }
        }
        return (uri.lastPathSegment ?: "video") to null
    }
}

private fun MediaFormat.optString(k: String) = if (containsKey(k)) getString(k) else null
private fun MediaFormat.optInt(k: String) = if (containsKey(k)) getInteger(k) else null
```

Notes: a file with zero audio tracks is **not** thrown away — it's kept in the list marked "No audio track" with a Remove button. `MediaMetadataRetriever` is `AutoCloseable` from API 29; for minSdk 26 use `try/finally { release() }` instead of `.use` // VERIFY.

`engine/WavEngine.kt` — streaming PCM writer (bounded memory)

```kotlin
package com.studio.clip2audio.engine

import android.content.Context
import android.media.*
import com.studio.clip2audio.data.media.openInput
import com.studio.clip2audio.domain.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavEngine(private val ctx: Context) {

    fun run(job: JobSpec, media: MediaProbe, outFile: File): Flow<EngineEvent> = channelFlow {
        send(EngineEvent.Stage("Extracting audio"))
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ctx.openInput(media.uri).use { input ->
                ex.setDataSource(input.pfd.fileDescriptor)
                val trackIdx = audioTrackToExtractorIndex(ex, job.audioTrackIndex)
                    ?: throw AppException(AppError.MissingAudioStream)
                ex.selectTrack(trackIdx)
                val inFmt = ex.getTrackFormat(trackIdx)
                val mime = inFmt.getString(MediaFormat.KEY_MIME)!!
                codec = try { MediaCodec.createDecoderByType(mime) } catch (e: Exception) { throw AppException(AppError.UnsupportedFormat, e) }
                codec!!.configure(inFmt, null, null, 0); codec!!.start()

                val startUs = (job.trim?.startMs ?: 0L) * 1000
                val endUs = job.trim?.endMs?.times(1000)
                if (startUs > 0) ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

                val raf = RandomAccessFile(outFile, "rw"); raf.setLength(0)
                raf.write(ByteArray(44))                      // placeholder header
                var sr = inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                var ch = inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                var dataBytes = 0L
                val info = MediaCodec.BufferInfo()
                var inputDone = false; var outputDone = false
                val spanUs = (endUs ?: media.durationMs?.times(1000)) ?.minus(startUs)

                while (!outputDone) {
                    currentCoroutineContext().ensureActive()
                    if (!inputDone) {
                        val i = codec!!.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val buf = codec!!.getInputBuffer(i)!!
                            val n = ex.readSampleData(buf, 0)
                            val t = ex.sampleTime
                            if (n < 0 || (endUs != null && t > endUs)) {
                                codec!!.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true
                            } else { codec!!.queueInputBuffer(i, 0, n, t, 0); ex.advance() }
                        }
                    }
                    val o = codec!!.dequeueOutputBuffer(info, 10_000)
                    when {
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val f = codec!!.outputFormat
                            sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        o >= 0 -> {
                            val out = codec!!.getOutputBuffer(o)!!
                            // Skip samples before the requested start (decoder pre-roll after seek) and after the end.
                            val pts = info.presentationTimeUs
                            if (info.size > 0 && pts >= startUs && (endUs == null || pts <= endUs)) {
                                val bytes = ByteArray(info.size); out.position(info.offset); out.get(bytes)
                                raf.write(bytes); dataBytes += bytes.size
                                if (spanUs != null && spanUs > 0) send(EngineEvent.Progress(((pts - startUs).toFloat() / spanUs).coerceIn(0f, 0.99f)))
                                else send(EngineEvent.Progress(null))
                            }
                            codec!!.releaseOutputBuffer(o, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                        }
                    }
                }
                // Header — decoder output is 16-bit PCM by default (check KEY_PCM_ENCODING on API 24+ // VERIFY: convert float PCM if present)
                raf.seek(0); raf.write(wavHeader(dataBytes, sr, ch)); raf.close()
                send(EngineEvent.Finished(outFile, dataBytes * 1000 / (sr.toLong() * ch * 2)))
            }
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }; ex.release()
        }
    }.flowOn(Dispatchers.IO)

    private fun audioTrackToExtractorIndex(ex: MediaExtractor, audioIndex: Int): Int? {
        var n = -1
        for (i in 0 until ex.trackCount) if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { n++; if (n == audioIndex) return i }
        return null
    }

    private fun wavHeader(dataLen: Long, sr: Int, ch: Int): ByteArray {
        val b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt((36 + dataLen).toInt()).put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(ch.toShort()).putInt(sr).putInt(sr * ch * 2).putShort((ch * 2).toShort()).putShort(16)
        b.put("data".toByteArray()).putInt(dataLen.toInt())
        return b.array()
    }
}
```

Limit: classic WAV is capped at 4 GB. Above that (≈ 6.5 h of 44.1 kHz stereo) show "Too long for WAV — choose FLAC" instead of writing a corrupt file. Resample/channel-mix for WAV (when the user picks a different rate) is done by routing to FFmpeg if available; otherwise hide those options for WAV and say why.

`engine/StreamCopyEngine.kt` (core loop)

```kotlin
// MediaExtractor → MediaMuxer, no decoding. Container: AAC → MUXER_OUTPUT_MPEG_4 (.m4a);
// Opus/Vorbis → MUXER_OUTPUT_OGG (API 29+, .ogg/.opus); anything else → router falls through to re-encode.
// Steps: selectTrack(audio) → muxer.addTrack(format) → muxer.start() → loop readSampleData/writeSampleData with BufferInfo
//        (flags = extractor.sampleFlags, presentationTimeUs = sampleTime - startUs) → stop at endUs.
// addTrack() throws IllegalArgumentException if the muxer cannot take the codec: catch → AppError.UnsupportedFormat → router retries with a re-encode engine and tells the user.
// Trim is keyframe/packet aligned for copy mode: label it "Approximate trim" in the UI when copy mode + trim are both on.
```

## D.7 Output: reserve → temp → verify → publish

`data/OutputRepository.kt`

```kotlin
package com.studio.clip2audio.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.studio.clip2audio.domain.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OutputRepository @Inject constructor(@ApplicationContext private val ctx: Context) {

    fun jobTempFile(jobId: String, ext: String): File {
        val dir = File(ctx.cacheDir, "jobs/$jobId").apply { mkdirs() }
        return File(dir, "out.$ext.part")
    }

    /** Lower-cased names already present in the destination, for conflict preflight. */
    suspend fun existingNamesLower(dest: Destination): Set<String> = withContext(Dispatchers.IO) {
        when (dest) {
            is Destination.Tree -> DocumentFile.fromTreeUri(ctx, dest.treeUri)?.listFiles()?.mapNotNull { it.name?.lowercase() }?.toSet().orEmpty()
            Destination.MusicFolder -> {
                val out = mutableSetOf<String>()
                val col = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                ctx.contentResolver.query(col, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    while (c.moveToNext()) c.getString(0)?.let { out += it.lowercase() }
                }
                out
            }
        }
    }

    /** Free-space check before starting: need roughly the estimated output size × 1.2 in cache. */
    fun hasSpace(bytesNeeded: Long) = ctx.cacheDir.usableSpace > bytesNeeded * 12 / 10

    /** Publish the verified temp file to its final location. Returns the final URI. */
    suspend fun publish(temp: File, fileName: String, mime: String, dest: Destination, replace: Boolean = false): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (dest) {
                    Destination.MusicFolder -> publishToMediaStore(temp, fileName, mime)
                    is Destination.Tree -> publishToTree(temp, fileName, mime, dest.treeUri, replace)
                }
            }.onSuccess { temp.delete() }
             .recoverCatching { throw AppException(AppError.OutputWriteFailed, it) }
        }

    private fun publishToMediaStore(temp: File, name: String, mime: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Clip2Audio")
                put(MediaStore.Audio.Media.IS_PENDING, 1)        // invisible to other apps until finished
            }
        }
        val col = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        // minSdk 26–28: writing to MediaStore Music/ needs WRITE_EXTERNAL_STORAGE (maxSdkVersion=28 in manifest). If denied, fall back to app-private Music dir via getExternalFilesDir.
        val uri = ctx.contentResolver.insert(col, values) ?: error("MediaStore insert failed")
        try {
            ctx.contentResolver.openOutputStream(uri)!!.use { out -> temp.inputStream().use { it.copyTo(out, 256 * 1024) } }
            if (Build.VERSION.SDK_INT >= 29) ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { ctx.contentResolver.delete(uri, null, null); throw e }   // never leave a half-written visible file
        return uri
    }

    private fun publishToTree(temp: File, name: String, mime: String, tree: Uri, replace: Boolean): Uri {
        val dir = DocumentFile.fromTreeUri(ctx, tree)?.takeIf { it.canWrite() } ?: throw AppException(AppError.PermissionDenied)
        if (replace) dir.findFile(name)?.delete()
        val doc = dir.createFile(mime, name.substringBeforeLast('.')) ?: error("createFile failed")   // provider appends the extension from mime — re-check the final name after creation
        try { ctx.contentResolver.openOutputStream(doc.uri)!!.use { out -> temp.inputStream().use { it.copyTo(out, 256 * 1024) } } }
        catch (e: Exception) { doc.delete(); throw e }
        return doc.uri
    }

    /** Verify the published (or temp) output: non-empty, decodable, duration within tolerance. */
    fun verifyTemp(temp: File, expectedMs: Long?): Boolean {
        if (!temp.exists() || temp.length() < 1024) return false
        return runCatching {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(temp.absolutePath)
                val d = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return false
                expectedMs == null || kotlin.math.abs(d - expectedMs) <= maxOf(1500L, expectedMs / 50)   // 2 % or 1.5 s
            } finally { r.release() }
        }.getOrDefault(false)
    }
}
```

> The `.part` suffix blocks `MediaMetadataRetriever` from guessing the type for some formats. For verification, name the temp `out.<ext>` inside the job dir and rename only on publish, or probe with the exact extension. Keep one convention and test it.

## D.8 Background work: Worker + foreground service type + notification

`AndroidManifest.xml`

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <!-- No storage-read, no location, no contacts, no internet-for-media. Internet is ONLY for optional model download. -->
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROCESSING" />   <!-- API 35+ -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />           <!-- API 34 fallback -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="28" />

    <application
        android:name=".App"
        android:allowBackup="false"
        android:dataExtractionRules="@xml/data_extraction_rules"
        android:icon="@mipmap/ic_launcher"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:label="@string/app_name"
        android:enableOnBackInvokedCallback="true"
        android:supportsRtl="true"
        android:localeConfig="@xml/locales_config"
        android:theme="@style/Theme.Clip2Audio.Splash">

        <activity android:name=".MainActivity" android:exported="true" android:windowSoftInputMode="adjustResize"
            android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden|uiMode">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
            <!-- Share-target: send one or many videos straight into the queue -->
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="video/*" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.SEND_MULTIPLE" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="video/*" />
            </intent-filter>
        </activity>

        <!-- Overrides WorkManager's default foreground service so we can declare the right types -->
        <service
            android:name="androidx.work.impl.foreground.SystemForegroundService"
            android:exported="false"
            android:foregroundServiceType="mediaProcessing|dataSync"
            tools:node="merge" />
        <!-- NOTE: "mediaProcessing" is recognized on API 35+. On API 34 the "dataSync" bit applies; older versions ignore types. Declare both and pass the right type in ForegroundInfo (below). // VERIFY lint -->

        <service android:name=".player.PlaybackService" android:exported="true" android:foregroundServiceType="mediaPlayback">
            <intent-filter><action android:name="androidx.media3.session.MediaSessionService" /></intent-filter>
        </service>

        <provider android:name="androidx.core.content.FileProvider" android:authorities="${applicationId}.files"
            android:exported="false" android:grantUriPermissions="true">
            <meta-data android:name="android.support.FILE_PROVIDER_PATHS" android:resource="@xml/file_paths" />
        </provider>

        <!-- Opt out of WorkManager's auto-init only if you init it manually in App.kt for Hilt -->
    </application>
</manifest>
```

`batch/ConvertWorker.kt`

```kotlin
package com.studio.clip2audio.batch

import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class ConvertWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted params: WorkerParameters,
    private val coordinator: BatchCoordinator,
    private val notifications: ProgressNotifications,
) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val batchId = inputData.getString(KEY_BATCH) ?: return Result.failure()
        setForeground(foregroundInfo(notifications.initial(batchId)))
        return try {
            coordinator.runBatch(batchId) { snapshot ->
                setForegroundAsync(foregroundInfo(notifications.progress(snapshot)))   // real numbers only
            }
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            coordinator.markInterruptedOrCancelled(batchId); throw e
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(notifications.initial(inputData.getString(KEY_BATCH).orEmpty()))

    private fun foregroundInfo(n: Notification): ForegroundInfo {
        val type = when {
            Build.VERSION.SDK_INT >= 35 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            Build.VERSION.SDK_INT >= 29 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTIF_ID, n, type) else ForegroundInfo(NOTIF_ID, n)
    }

    // API 35 media-processing foreground services have a time limit; the system calls onTimeout. WorkManager surfaces this by stopping the
    // worker (isStopped / stopReason). On stop: mark the running job INTERRUPTED, keep completed jobs, and re-enqueue the remaining jobs
    // as a new unique work so the batch continues. Do NOT swallow the cancellation.
    companion object { const val KEY_BATCH = "batchId"; const val NOTIF_ID = 4107
        fun enqueue(ctx: Context, batchId: String) {
            val req = OneTimeWorkRequestBuilder<ConvertWorker>()
                .setInputData(workDataOf(KEY_BATCH to batchId))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork("batch-$batchId", ExistingWorkPolicy.KEEP, req)
        }
    }
}
```

Notification channel `progress` (low importance, silent, `setOnlyAlertOnce(true)`), `completion` (default), `failure` (default). Notification actions: **Cancel** (PendingIntent → `WorkManager.cancelUniqueWork`) and **Open** (deep link). Request `POST_NOTIFICATIONS` (API 33+) only on the first Convert tap, after a one-line rationale; if denied, processing still runs (foreground service still works) and the in-app progress is the source of truth.

## D.9 Batch coordinator (core logic)

`batch/BatchCoordinator.kt`

```kotlin
package com.studio.clip2audio.batch

import com.studio.clip2audio.data.*
import com.studio.clip2audio.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class BatchSnapshot(val total: Int, val done: Int, val failed: Int, val cancelled: Int,
                         val currentName: String?, val stage: String?, val currentFraction: Float?)

@Singleton
class BatchCoordinator @Inject constructor(
    private val jobs: JobRepository,
    private val router: EngineRouter,
    private val outputs: OutputRepository,
    private val audioLibrary: AudioRepository,
    private val text: PostProcessor,         // transcription/lyrics, runs AFTER audio is safely published
) {
    private val activeJobs = mutableSetOf<String>()
    private val guard = Mutex()
    private val runningJob = MutableStateFlow<Job?>(null)

    /** Runs the batch sequentially (concurrency = 1 by default). One failure never stops the others. */
    suspend fun runBatch(batchId: String, onSnapshot: suspend (BatchSnapshot) -> Unit) = coroutineScope {
        val list = jobs.queuedInBatch(batchId)            // ordered by position
        for (row in list) {
            ensureActive()
            if (!claim(row.id)) continue                    // never run one job twice
            try { runOne(row, batchId, onSnapshot) } finally { release(row.id) }
        }
    }

    private suspend fun claim(id: String) = guard.withLock { activeJobs.add(id) }
    private suspend fun release(id: String) = guard.withLock { activeJobs.remove(id) }

    private suspend fun runOne(row: JobRow, batchId: String, onSnapshot: suspend (BatchSnapshot) -> Unit) {
        val spec = row.spec; val media = row.media
        try {
            jobs.transition(row.id, JobState.RUNNING, stage = "Preparing")
            spec.validate(media)?.let { throw AppException(it) }
            if (!outputs.hasSpace(estimateBytes(spec, media))) throw AppException(AppError.InsufficientStorage)

            val ext = router.resolveExtension(spec, media)
            val temp = outputs.jobTempFile(spec.jobId, ext)
            var finished: EngineEvent.Finished? = null

            router.select(spec, media).run(spec, media, temp).collect { ev ->
                when (ev) {
                    is EngineEvent.Stage -> jobs.setStage(row.id, ev.stage)
                    is EngineEvent.Progress -> { jobs.setProgress(row.id, ev.fraction); onSnapshot(jobs.snapshot(batchId)) }
                    is EngineEvent.Finished -> finished = ev
                }
            }
            val f = finished ?: throw AppException(AppError.Failed("no_output", null))

            jobs.transition(row.id, JobState.SAVING, stage = "Saving")
            // Verify the TEMP output first; only then publish.
            jobs.transition(row.id, JobState.VERIFYING, stage = "Verifying")
            if (!outputs.verifyTemp(f.tempFile, expectedMs = f.durationMs)) throw AppException(AppError.CorruptedMedia)

            val finalName = "${spec.outputBaseName}.$ext"
            val uri = outputs.publish(f.tempFile, finalName, mimeFor(spec, ext), spec.destination).getOrThrow()
            val audioId = audioLibrary.insert(row, uri, finalName, f)
            jobs.complete(row.id, uri.toString())                         // COMPLETED only after publish + DB insert
            // Audio is now safe. Text tasks can fail without affecting it (Hard Rule 7):
            if (spec.transcribe) runCatching { text.transcribeAfterExtraction(audioId, spec) }
                .onFailure { jobs.recordSideNote(row.id, "transcription_failed") }
        } catch (e: CancellationException) {
            router.cancelCleanup(spec.jobId); throw e
        } catch (e: AppException) {
            if (e.error == AppError.Cancelled) jobs.transition(row.id, JobState.CANCELLED) else jobs.fail(row.id, e.error)
            router.cancelCleanup(spec.jobId)
        } catch (e: Throwable) {
            jobs.fail(row.id, AppError.Failed("unexpected", e.javaClass.simpleName))      // do NOT store e.message if it may contain file names
            router.cancelCleanup(spec.jobId)
        }
        onSnapshot(jobs.snapshot(batchId))
    }

    /** Called on app start: any job left in RUNNING/POST_PROCESSING/SAVING/VERIFYING becomes INTERRUPTED, temp files inspected,
     *  already-published outputs detected (by outputUri present) → COMPLETED; otherwise re-queue (restart, not "resume"). */
    suspend fun recoverInterrupted() = jobs.recoverInterrupted(outputs)

    suspend fun markInterruptedOrCancelled(batchId: String) = jobs.markRunningAs(batchId, JobState.INTERRUPTED)

    private fun estimateBytes(s: JobSpec, m: MediaProbe): Long {
        val ms = ((s.trim?.endMs ?: m.durationMs ?: 0L) - (s.trim?.startMs ?: 0L)).coerceAtLeast(0)
        val kbps = when {
            s.format == OutputFormat.WAV -> 1411
            s.format == OutputFormat.FLAC -> 900
            else -> s.bitrateKbps ?: 192
        }
        return ms / 1000 * kbps * 1000 / 8
    }
    private fun mimeFor(s: JobSpec, ext: String) = if (s.format == OutputFormat.ORIGINAL) when (ext) { "m4a" -> "audio/mp4"; "ogg", "opus" -> "audio/ogg"; else -> "audio/*" } else s.format.mime
}
```

Rotation/process-death safety: the ViewModel only *observes* `jobs.observeBatch(batchId): Flow<List<JobRow>>` from Room. The worker is the only writer of running state.

## D.10 Lyrics and transcript formats (pure Kotlin, unit-testable)

`text/LrcCodec.kt`

```kotlin
package com.studio.clip2audio.text

data class LyricLine(val startMs: Long?, val text: String, val section: String? = null)

object LrcCodec {
    private val tag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun format(lines: List<LyricLine>, title: String? = null, artist: String? = null): String = buildString {
        title?.let { append("[ti:$it]\n") }; artist?.let { append("[ar:$it]\n") }
        for (l in lines) {
            val t = l.startMs
            if (t == null) append(l.text).append('\n')              // unsynced line stays as plain text, never dropped
            else append('[').append(stamp(t)).append(']').append(l.text).append('\n')
        }
    }

    fun parse(src: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        for (raw in src.lines()) {
            val line = raw.trimEnd()
            if (line.isBlank()) continue
            if (Regex("""^\[[a-zA-Z]+:.*]$""").matches(line)) continue          // [ti:], [ar:], [al:], [offset:] metadata
            val stamps = tag.findAll(line).toList()
            if (stamps.isEmpty()) { out += LyricLine(null, line); continue }
            val text = line.substring(stamps.last().range.last + 1).trim()
            for (m in stamps) out += LyricLine(toMs(m), text)               // repeated chorus: [00:10.00][01:10.00]text
        }
        return out.sortedWith(compareBy(nullsLast()) { it.startMs })
    }

    private fun toMs(m: MatchResult): Long {
        val min = m.groupValues[1].toLong(); val sec = m.groupValues[2].toLong()
        val frac = m.groupValues[3]
        val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
        return (min * 60 + sec) * 1000 + ms
    }
    fun stamp(ms: Long): String { val cs = (ms % 1000) / 10; val s = ms / 1000; return "%02d:%02d.%02d".format(s / 60, s % 60, cs) }

    fun shift(lines: List<LyricLine>, deltaMs: Long) = lines.map { l -> l.startMs?.let { l.copy(startMs = (it + deltaMs).coerceAtLeast(0)) } ?: l }
}
```

`text/SrtCodec.kt`

```kotlin
package com.studio.clip2audio.text

data class Segment(val startMs: Long, val endMs: Long, val text: String, val speaker: String? = null)

object SrtCodec {
    fun format(segments: List<Segment>): String = buildString {
        segments.forEachIndexed { i, s ->
            append(i + 1).append('\n').append(ts(s.startMs)).append(" --> ").append(ts(s.endMs)).append('\n')
            append(if (s.speaker != null) "${s.speaker}: ${s.text}" else s.text).append("\n\n")
        }
    }
    fun parse(src: String): List<Segment> {
        val blocks = src.replace("\r\n", "\n").trim().split(Regex("\n{2,}"))
        val time = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")
        return blocks.mapNotNull { b ->
            val ls = b.lines(); val idx = ls.indexOfFirst { time.containsMatchIn(it) }
            if (idx < 0) return@mapNotNull null
            val m = time.find(ls[idx])!!.groupValues
            fun ms(h: String, mi: String, s: String, ms: String) = ((h.toLong() * 60 + mi.toLong()) * 60 + s.toLong()) * 1000 + ms.toLong()
            Segment(ms(m[1], m[2], m[3], m[4]), ms(m[5], m[6], m[7], m[8]), ls.drop(idx + 1).joinToString("\n").trim())
        }
    }
    private fun ts(ms: Long): String { val h = ms / 3_600_000; val m = ms / 60_000 % 60; val s = ms / 1000 % 60; return "%02d:%02d:%02d,%03d".format(h, m, s, ms % 1000) }
}
```

Tap-to-sync logic (ViewModel): keep `cursor: Int` = index of the next unsynced line. On **Sync** tap: `lines[cursor] = lines[cursor].copy(startMs = player.currentPosition)`; `cursor++`. Provide **Undo** (snapshot stack ≤ 50) and "Nudge −/+ 100 ms" on the active line. Active line at time *t* = last line whose `startMs ≤ t` (binary search over the synced lines).

## D.11 Transcription engine contract (local only)

```kotlin
package com.studio.clip2audio.text

interface TranscriptionEngine {
    fun isAvailable(): Boolean                     // model file present + native lib loaded
    fun supportedLanguages(): List<String>         // from the installed model; "auto" only if the model supports detection
    /** 16 kHz mono float PCM is prepared by the caller (FFmpeg/MediaCodec). Windows ≤ 30 s with 1–2 s overlap, de-duplicated. */
    fun transcribe(pcm16kMono: FloatArray, language: String?, onProgress: (Float?) -> Unit): List<Segment>
    fun cancel()
    fun close()
}
```

Implementation guidance: whisper.cpp built with CMake as a separate Gradle module `:whisper` (arm64-v8a first; 16 KB aligned), JNI `initContext(modelPath)`, `fullTranscribe(floats, lang)`, `getSegmentText/T0/T1`. Models are **downloaded only after explicit consent** into `filesDir/models/` (show name, size, license, languages; verify SHA-256 against a hash published next to the model). Recommend **tiny/base** quantized models by default (fast on phones), **small** as optional. Feed audio in chunks (`≤ 30 s`), offset each segment by the chunk start, drop duplicated text in the overlap, report `chunkIndex/total` as progress. Never claim speaker labels: no diarization → no speaker column.

Auto lyrics: **do not implement by reusing the speech engine.** Expose `LyricsRecognizer` as a separate interface with `isAvailable() = false` unless a singing-capable local model module exists. UI: if unavailable, the "Auto" lyrics option is hidden and replaced by "Manual" and "Import LRC/TXT"; a footnote explains why.

## D.12 App icon, favicon and brand assets — real files

`res/drawable/ic_launcher_foreground.xml` (108 dp canvas; safe zone = center 66 dp → shapes stay within 21…87)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <!-- Rounded play triangle (video) -->
    <path android:fillColor="#FFFFFF" android:strokeColor="#FFFFFF" android:strokeWidth="5" android:strokeLineJoin="round"
        android:pathData="M36,34 L36,74 L64,54 Z" />
    <!-- Three audio-wave bars (sound) -->
    <path android:strokeColor="#FFFFFF" android:strokeWidth="5" android:strokeLineCap="round" android:fillColor="#00000000"
        android:pathData="M72,48 L72,60 M79,42 L79,66 M86,47 L86,61" />
</vector>
```

`res/drawable/ic_launcher_background.xml`

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor" xmlns:aapt="http://schemas.android.com/aapt">
            <gradient android:type="linear" android:startX="54" android:startY="0" android:endX="54" android:endY="108"
                android:startColor="#2E9BFF" android:endColor="#0A62E0" />
        </aapt:attr>
    </path>
</vector>
```

`res/drawable/ic_launcher_monochrome.xml` — same two paths with `#000000` (system tints it for Android 13+ themed icons).

`res/mipmap-anydpi-v26/ic_launcher.xml` (and identical `ic_launcher_round.xml`)

```xml
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
```

`res/drawable/ic_stat_convert.xml` — notification small icon (24 dp, white only, no gradient)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:fillColor="#FFFFFF" android:pathData="M5,5 L5,19 L14,12 Z" />
    <path android:strokeColor="#FFFFFF" android:strokeWidth="1.8" android:strokeLineCap="round" android:fillColor="#00000000"
        android:pathData="M17,9.5 L17,14.5 M20,8 L20,16" />
</vector>
```

`res/values/themes.xml` + `values-night/themes.xml` (splash)

```xml
<style name="Theme.Clip2Audio.Splash" parent="Theme.SplashScreen">
    <item name="windowSplashScreenBackground">@color/splash_bg</item>          <!-- #FFFFFF; night: #000000 -->
    <item name="windowSplashScreenAnimatedIcon">@drawable/ic_splash_mark</item> <!-- foreground shapes tinted accent -->
    <item name="postSplashScreenTheme">@style/Theme.Clip2Audio</item>
</style>
```

Play Store 512×512 PNG and a 1024 source SVG: export from the same two shapes on the `#2E9BFF→#0A62E0` gradient (use Android Studio *Image Asset* with the vector, or `rsvg-convert`). Name the SVG `brand/clip2audio_icon.svg` and commit it. In-app mark (empty state) = the foreground vector tinted `labelTertiary`.

## D.13 Compose UI — core components and the main screen

`ui/components/Components.kt`

```kotlin
package com.studio.clip2audio.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studio.clip2audio.ui.theme.*

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Studio.colors; val haptic = LocalHapticFeedback.current
    Box(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(Studio.pill)
            .background(if (enabled) c.accent else c.labelTertiary)
            .clickable(enabled = enabled, role = Role.Button) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = StudioType.headline, color = Color.White) }
}

@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val c = Studio.colors
    Box(modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = StudioType.body, color = if (danger) c.danger else c.accent)
    }
}

@Composable
fun SettingsRow(title: String, value: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val c = Studio.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = StudioType.body, color = c.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (value != null) Text(value, style = StudioType.subhead, color = c.labelSecondary)
        if (onClick != null) Text("  ›", style = StudioType.body, color = c.labelTertiary)
    }
}

@Composable
fun GroupedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Studio.cardShape).background(Studio.colors.surface), content = content)
}

@Composable fun Hairline() = Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.5.dp).background(Studio.colors.separator))

/** Determinate when fraction != null, otherwise an honest indeterminate sweep. No fake progress. */
@Composable
fun StudioProgress(fraction: Float?, modifier: Modifier = Modifier) {
    val c = Studio.colors
    Box(modifier.fillMaxWidth().height(4.dp).clip(Studio.pill).background(c.separator)) {
        if (fraction != null) {
            val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(200), label = "p")
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(c.accent))
        } else {
            val t = rememberInfiniteTransition(label = "ind")
            val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "x")
            BoxWithConstraints(Modifier.fillMaxSize()) {
                Box(Modifier.offset(x = maxWidth * (x * 1.4f - 0.4f)).width(maxWidth * 0.4f).fillMaxHeight().background(c.accent))
            }
        }
    }
}
```

`ui/components/FloatingTabBar.kt`

```kotlin
package com.studio.clip2audio.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.studio.clip2audio.ui.theme.*

enum class Tab(val label: String) { CONVERT("Convert"), LIBRARY("Library"), SETTINGS("Settings") }

@Composable
fun FloatingTabBar(selected: Tab, onSelect: (Tab) -> Unit, reduceTransparency: Boolean, modifier: Modifier = Modifier) {
    val c = Studio.colors
    Row(
        modifier.navigationBarsPadding().padding(bottom = 12.dp).padding(horizontal = 24.dp)
            .glass(RoundedCornerShape(percent = 50), opaque = reduceTransparency)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Tab.entries.forEach { tab ->
            val active = tab == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .then(if (active) Modifier.glass(RoundedCornerShape(percent = 50), opaque = reduceTransparency) else Modifier)
                    .clickable(role = Role.Tab) { onSelect(tab) }
                    .semantics { this.selected = active; contentDescription = tab.label },
                contentAlignment = Alignment.Center,
            ) { Text(tab.label, style = StudioType.subhead, color = if (active) c.accent else c.labelSecondary) }
        }
    }
}
```

> Use real vector icons (outline inactive / filled active) above each label as described in §B.3. Keep the labels — icon-only tabs fail accessibility.

`ui/convert/ConvertViewModel.kt` + `ConvertScreen.kt` (state model and layout)

```kotlin
package com.studio.clip2audio.ui.convert

data class ItemUi(
    val id: String, val name: String, val durationMs: Long?, val summary: String,
    val state: com.studio.clip2audio.batch.JobState, val fraction: Float?, val stageLabel: String?,
    val error: String?, val hasCustomSettings: Boolean, val finalName: String, val nameConflict: Boolean,
)
data class ConvertUiState(
    val items: List<ItemUi> = emptyList(),
    val running: Boolean = false,
    val paused: Boolean = false,
    val overallFraction: Float? = null,
    val doneCount: Int = 0, val failedCount: Int = 0, val cancelledCount: Int = 0,
    val canConvert: Boolean = false,                  // ≥1 READY item and no running batch
    val presetLabel: String = "Music",
    val estimateBytes: Long? = null,                  // shown as "≈ 24 MB"
    val showReview: Boolean = false, val showOptions: Boolean = false, val editingItemId: String? = null,
    val message: com.studio.clip2audio.domain.AppError? = null,
)
sealed interface ConvertIntent {
    data class VideosPicked(val uris: List<android.net.Uri>) : ConvertIntent
    data class Remove(val ids: Set<String>) : ConvertIntent
    data class Reorder(val from: Int, val to: Int) : ConvertIntent
    data object OpenOptions : ConvertIntent
    data object OpenReview : ConvertIntent
    data object ConfirmConvert : ConvertIntent          // the ONLY intent that starts work
    data object Pause : ConvertIntent
    data object Resume : ConvertIntent
    data class Cancel(val id: String?) : ConvertIntent   // null = cancel all (after confirm dialog)
    data object RetryFailed : ConvertIntent
}
```

```kotlin
// ConvertScreen layout (Column, LazyColumn inside):
// 1. Large title "Convert" + [+] add button (re-opens the picker)
// 2. Empty: centered mark + title + subtitle + PrimaryButton("Choose Videos") + TextAction("Browse files")
// 3. Non-empty: summary line (count · total duration) → LazyColumn of ItemRow inside GroupedCard with Hairline separators
// 4. Options row (SettingsRow) → opens OptionsSheet
// 5. Sticky bottom: PrimaryButton("Convert N videos", enabled = state.canConvert) → OpenReview
// 6. While running: replace (4)+(5) with a ProgressHeader (overall StudioProgress + current stage text) and Pause / Cancel actions
// Picker wiring (no storage permission needed):
//   val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)) { vm.onIntent(VideosPicked(it)) }
//   photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
//   val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
//       uris.forEach { ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }   // persist for recovery
//       vm.onIntent(VideosPicked(uris)) }
//   files.launch(arrayOf("video/*"))
// PickMultipleVisualMedia(maxItems) must be ≥ 2 and ≤ MediaStore.getPickImagesMaxLimit(); read it at runtime.
// Photo Picker URIs are only temporarily readable: copy into the queue immediately by persisting a probe, and if recovery later loses access, show "Select again".
```

Waveform component (bounded memory): decode to peaks only — `peaks: FloatArray(≈ 1000)` computed by streaming the PCM through a max-abs accumulator per bucket, never storing full PCM. Draw with `Canvas`/`drawRect` bars; handles are 48 dp touch targets with a 2 dp visual line; snap to 10 ms; haptic tick every second boundary.

## D.14 Navigation shell (adaptive)

```kotlin
// MainActivity: installSplashScreen(); enableEdgeToEdge(); setContent { StudioTheme(mode) { AppRoot() } }
// AppRoot: val width = currentWindowAdaptiveInfo / BoxWithConstraints.
//   maxWidth < 600dp → Scaffold content + FloatingTabBar overlay (content gets bottom padding = bar height + inset)
//   maxWidth ≥ 600dp → NavigationRail (left) + content; Library uses list-detail two-pane
// NavHost routes: "convert", "library", "library/{audioId}", "settings", "settings/models", "settings/naming", "settings/storage", "settings/privacy", "settings/about"
// Sheets (Options, Item, Review) are ModalBottomSheet state inside ConvertScreen, NOT routes, so rotation/back is simple.
// Share intent: in MainActivity.onCreate/onNewIntent parse ACTION_SEND/SEND_MULTIPLE → Intent.getParcelableExtra(EXTRA_STREAM) (use the typed API on API 33+) → viewModel.import(uris) → navigate to "convert".
// Back: sheet open → close sheet; unsaved lyric/transcript edits → "Discard changes?" dialog; else default.
```

---

# PART E — ERROR HANDLING, RECOVERY, PRIVACY

## E.1 Error matrix (every row must be implemented and tested)

| Condition | `AppError` | What the user sees (where) | Recovery button |
|---|---|---|---|
| Container/codec not decodable | `UnsupportedFormat` | Row: "This video's audio format isn't supported on this device." | **Remove** / try another output format |
| No audio track | `MissingAudioStream` | Row: "This video has no audio." | **Remove** |
| File damaged / ends early | `CorruptedMedia` | Row: "This file looks damaged." | **Retry** / Remove |
| Permission to file lost (SAF/Photo Picker URI expired) | `PermissionDenied` | Row: "Access to this file expired." | **Select again** (opens picker) |
| Not enough space | `InsufficientStorage` | Sheet: "Needs about 48 MB, 12 MB free." | **Change location** / Free up space |
| Encoder missing (e.g. MP3 without FFmpeg) | `EncoderUnavailable` | Options sheet hides the format; if a saved preset needs it: "MP3 isn't available on this build." | **Use M4A** |
| Output could not be written / destination gone | `OutputWriteFailed` | Row + banner: "Couldn't save to the chosen folder." | **Choose folder** |
| Filename conflict | — (preflight) | Review sheet: "2 names already exist." | Auto-number · Replace (confirm) · Skip · Edit |
| Transcription failed | `ModelUnavailable` / `Failed` | Audio row stays ✓; small note "Transcript failed" | **Retry transcript** / Edit manually |
| Model not installed | `ModelUnavailable` | Text section: "Download a speech model (≈ 75 MB) to transcribe offline." | **Download** (consent dialog) |
| User cancelled | `Cancelled` | Row: "Cancelled" | **Retry** |
| Process killed / device rebooted | recovery | Banner next morning: "2 jobs were interrupted and restarted." | none needed |
| Thermal / battery saver | — | Banner: "Paused to cool down." | auto-resume when safe, or **Resume** |
| Native crash in FFmpeg/whisper | `Failed("native")` | Row: "Something went wrong converting this file." | **Retry**; "Copy diagnostics" in ⋯ |

Rules: error text is plain English; technical code only in the ⋯ → "Copy diagnostics" output; diagnostics never include file names, transcript text or URIs unless the user ticks "Include file names".

## E.2 Recovery algorithm (on app/worker start)

1. Load jobs in `RUNNING | POST_PROCESSING | SAVING | VERIFYING`.
2. For each: if `outputUri` is set and the file opens and probes OK → mark `COMPLETED` (it finished just before the kill).
3. Else delete `cacheDir/jobs/<id>/*.part`, set `INTERRUPTED`, then `QUEUED` (restart from the beginning — never claim to "resume").
4. Re-check `source.uri` readability; unreadable → `FAILED(PermissionDenied)` with "Select again".
5. Show a single summary banner. Never create a second output for a job that already published one.

## E.3 Privacy defaults

- Manifest has `INTERNET` **only** for model download; downloads are explicit user actions and carry no user data. Optional hardening: put downloading into a separate module/flavor.
- `allowBackup=false`; app-private temp is cleared after each job and on app start for abandoned folders older than 24 h (never active ones).
- History stores event type, timestamp, status, audio id — never names of sources or text content. "Clear history" is in Settings → Privacy.
- No analytics SDK, no ads SDK. Crash reports are local only unless the user shares them.
- Labels allowed: "On-device processing", "No uploads". Not allowed: "ISO certified", "bank-grade".

---

# PART F — BUILD PLAN, TESTS, ACCEPTANCE

## F.1 Staged build (do not skip a stage; build after each)

| Stage | Deliverable | Gate (must pass before moving on) |
|---|---|---|
| 1 Foundation | Project, Gradle (§C.1), Hilt, theme (§D.1), icon (§D.12), navigation shell, 3 empty tabs, DataStore appearance | `./gradlew assembleDebug` OK; light/dark switch works and persists |
| 2 Import | Photo Picker + file picker + share target, `MediaProber`, queue list UI, remove, validation messages | Import 3 files incl. one with no audio; invalid one doesn't block others |
| 3 First conversion | `EngineRouter`, `WavEngine`, `TransformerEngine` (M4A), `OutputRepository`, Review sheet, Start | One video → M4A and WAV saved to Music/Clip2Audio, plays, source unchanged |
| 4 Naming + options | `NamingEngine`, `ConflictResolver`, Options sheet, presets, live preview, rename | Unit tests green; duplicate names resolved in preview |
| 5 Batch | Room tables, `BatchCoordinator`, `ConvertWorker`, notification, pause/cancel/retry | 10-file batch; cancel one; others finish |
| 6 Recovery | `recoverInterrupted`, temp cleanup | Kill the process mid-batch → reopen → no duplicates |
| 7 FFmpeg (optional but recommended) | Verified runner (§C.3), MP3/FLAC/OGG, filters, Original mode | `selfTest()` gates formats; hidden when absent |
| 8 Library & player | Media3 service, library, details, favorites, share, delete | Background playback + lock-screen controls |
| 9 Edit | Waveform trim, effects, metadata | Trim saves as a new file |
| 10 Text | Model manager (consent), whisper module, transcript editor, SRT/TXT/JSON/VTT, manual lyrics, tap-to-sync, LRC | Transcribe a 2-min clip offline; export/import round-trip |
| 11 Extras | Merge, chapters split, batch report, delete-source (opt-in) | Merge 3 files plays correctly |
| 12 Hardening | Accessibility pass, tablet layout, stress tests, README, licenses | Checklist F.4 complete |

## F.2 Tests that must exist

Unit (JVM): `Sanitizer` (reserved names, unicode, 255-byte truncation, duplicated extension, empty), `NamingEngine` (every variable, padding, unknown variable preserved), `ConflictResolver` (case-insensitive, in-batch collisions), `JobTransitions` (illegal moves throw), `JobSpec.validate`, `FfmpegArgs` (trim before/after `-i`, fade-out with unknown duration, no shell concatenation), `LrcCodec` (multi-stamp lines, 1/2/3-digit fractions, round-trip), `SrtCodec` round-trip, estimate math.

Instrumented (device): MP4/AAC → M4A, → WAV; multi-audio-track selection; no-audio file; corrupted file; 10-file batch; kill-and-recover; MediaStore publish with `IS_PENDING`; SAF tree publish; revoked URI; low-storage path.

UI (Compose): import → review → convert; remove item; override one item; naming preview; resolve conflict; cancel; light↔dark; font scale 200 %; TalkBack labels present.

Use tiny, legally clean fixtures generated at test time (e.g., 1-second sine-wave video created with a local tool) — never real copyrighted media.

## F.3 Acceptance workflows (all must pass on a real device)

- **A Single:** import → pick M4A/192 → auto name → Convert → verify → play → share.
- **B Batch:** 10 videos → global preset → naming template with `{sequence}` → override one → preview all names → resolve a conflict → start → cancel one → rest finish → results list correct.
- **C Transcribe:** download a model with consent → convert → transcribe offline → edit a segment → export SRT/TXT/JSON.
- **D Lyrics:** open audio → paste lyrics → tap-to-sync while playing → preview highlight → export LRC → re-import LRC identical.
- **E Naming:** several videos → template preview → duplicates detected → auto-number → saved names match preview.
- **F Recovery:** kill process during batch → reopen → completed kept, unfinished restarted, no duplicates.
- **G Offline:** airplane mode → extract → play → edit text → save.
- **H Appearance:** every screen and sheet in light and dark; status/nav bar icons correct; waveform visible; preference survives restart.

## F.4 Definition of done

- [ ] `./gradlew assembleDebug`, `testDebugUnitTest`, and (if a device is available) `connectedDebugAndroidTest` actually run, results pasted in the README.
- [ ] Manifest permissions inspected: no storage-read, location, contacts.
- [ ] Native libs: ABI list and 16 KB alignment verified (`zipalign -c -P 16 -v 4 app.apk` or equivalent).
- [ ] About → Supported formats is generated from the live capability probe.
- [ ] Every visible control does something; no TODO stubs; no fake data.
- [ ] README lists known limitations honestly.

---

# PART H — EXTRA FEATURE IDEAS (backlog after v1, in priority order)

1. **Clipboard/Link-free sharing:** "Share audio" with the system sheet — included in v1.
2. **Ringtone helper:** one-tap "Set as ringtone/notification/alarm" (requires `WRITE_SETTINGS` — ask only when used).
3. **Voice-memo cleanup preset:** high-pass + denoise + loudness, labelled "may change voice quality".
4. **Speed/pitch change** (podcast speed-up) via Sonic/FFmpeg `atempo`.
5. **Auto-split by silence** for lectures; **chapters** from container metadata.
6. **Subtitle sidecar import** (SRT/VTT next to the video) as a transcript starting point.
7. **Cover art from video frame** (user picks a frame; saved into tags).
8. **Home-screen widget / Quick Settings tile** "Convert last shared video".
9. **App shortcuts** (long-press icon: Choose videos, Library).
10. **Per-app language** and RTL review (Urdu/Arabic layouts) — manifest already declares `localeConfig`.
11. **Output folder watcher** (opt-in): suggests converting new videos in a chosen folder — never automatic.
12. **Export queue/batch report** as CSV/JSON.

---

# PART I — GLOSSARY OF DECISIONS (so the agent does not second-guess)

- **Why 3 tabs?** Minimal; everything else is contextual.
- **Why Photo Picker first?** No permission prompt, familiar UI, multi-select.
- **Why not MediaCodec for MP3?** Android has no MP3 encoder; FFmpeg/LAME is required.
- **Why LGPL FFmpeg only?** Keeps the app free of GPL obligations.
- **Why restart instead of resume after a kill?** FFmpeg/MediaCodec can't resume mid-stream; restarting is honest and safe.
- **Why temp → verify → publish?** Prevents half-written files from ever appearing in the user's Music.
- **Why separate transcription and lyrics?** Speech models are unreliable on singing; mixing them would mislead users.
- **iOS 27 look:** this spec uses the current published iOS design language (large titles, concentric corners, floating glass bars, true black/white). Adjust the tokens in `Color.kt`/`Shape` if later iOS versions change the style — the code isolates them in one place.
