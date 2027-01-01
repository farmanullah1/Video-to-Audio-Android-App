<div align="center">

# Video to Audio Tool

**Secure on-device video-to-audio converter with an iOS-inspired Liquid Glass design, stream-copy extraction, studio presets, tap-to-sync lyrics, and waveform trimming.**

Turn any video into audio locally — no upload, no cloud required. Extract, clean, tag, trim, split, transcribe, generate artwork, and share your audio, all on the phone.

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white" />
  <img alt="Language" src="https://img.shields.io/badge/language-Kotlin-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="UI" src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="Min SDK" src="https://img.shields.io/badge/min%20SDK-24-6C63FF" />
  <img alt="Target SDK" src="https://img.shields.io/badge/target%20SDK-36-007AFF" />
  <img alt="Version" src="https://img.shields.io/badge/version-1.0-blue" />
</p>

</div>

---

## Table of Contents

- [Overview](#overview)
- [Description](#description)
- [Topics](#topics)
- [Highlights](#highlights)
- [Screenshots](#screenshots)
- [Feature Set](#feature-set)
- [UI / UX](#ui--ux)
- [Tech Stack](#tech-stack)
- [Architecture](#architecture)
- [Data & State](#data--state)
- [Permissions & Privacy](#permissions--privacy)
- [Build & Run](#build--run)
- [Testing](#testing)
- [Deployment & Releases](#deployment--releases)
- [Known Limitations](#known-limitations)
- [Roadmap](#roadmap)
- [Contributing](#contributing)
- [License](#license)

---

## Overview

**Video to Audio Tool** is a native Android application for converting video files into audio, extracting embedded or attached audio tracks, recording voice memos, and producing clean, mastered, tagged, and shareable audio files. It is built entirely on-device: media is decoded, encoded, and processed locally on the phone.

The app targets creators, podcasters, students, and anyone who needs a fast, private way to turn a video into an audio file without paying for a cloud service or compromising their data. A built-in **sample clip** generator lets you try the full pipeline with synthetic media before adding your own files.

**Package:** `com.aistudio.auraextract.kxvqr`
**Version:** `1.0` (versionCode `1`)
**Minimum SDK:** 24 (Android 7.0)
**Target SDK:** 36 (Android 16)

---

## Description

**Video to Audio Tool** is a comprehensive, privacy-first Android media studio that turns video files into polished audio. It combines a fast, local extraction pipeline with a deep set of post-processing and creative tools, all wrapped in an iOS-inspired Liquid Glass interface.

At its core, the app lets you:

- **Extract audio from video** — pull the audio track out of any video file, or convert audio between formats, using the fastest safe engine the device supports (stream copy when lossless and possible, re-encode otherwise).
- **Clean and master audio** — trim, split into chapters, remove silence, normalize loudness, apply EQ and compression, remove vocals, bake effects, and produce a one-tap "Clean Podcast Master" aimed at −16 LUFS speech.
- **Record and mix** — capture voice memos live and duck them over background music beds with automatic envelope ducking.
- **Organize a library** — browse, search, filter, sort, favorite, deduplicate, and manage playlists, collections, and smart auto-playlists.
- **Play and inspect** — enjoy a full-featured player with interactive waveforms, a live spectrum, visual EQ, A–B looping, speed/pitch, bookmarks, chapters, a sleep timer, and lock-screen/widget controls.
- **Understand and enrich content** — generate transcripts, synced lyrics, AI summaries, smart tags, chapter markers, and custom album cover art using Gemini / Firebase AI Logic.
- **Share and back up** — export shareable files, ZIP bundles, ringtones, styled MP4 audiograms, Wi-Fi transfers (QR + PIN), and full studio backups/restores.

The app is designed around three principles:

1. **Privacy by default** — media never leaves the device unless you explicitly choose to sync metadata to Firebase.
2. **Control and craft** — professional-grade DSP and labeling tools are exposed through a clean, responsive UI.
3. **Accessibility and polish** — 48.dp touch targets, reduce-motion/transparency options, and a responsive layout from compact phones to expanded tablets.

### App Metadata

| Field | Value |
| :--- | :--- |
| Display name | Video to Audio Tool |
| Package name | `com.aistudio.auraextract.kxvqr` |
| Version | 1.0 (versionCode 1) |
| Minimum SDK | 24 (Android 7.0) |
| Target SDK | 36 (Android 16) |
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Storage | Room (SQLite) + DataStore |
| Optional backend | Firebase AI Logic, Firebase Auth, Firestore, App Check |

---

## Topics

Topics describe what the project is about and help discovery on GitHub. This repository is tagged with:

| Topic | Why it applies |
| :--- | :--- |
| `android` | Native Android application built with the Android SDK and Gradle. |
| `kotlin` | Primary programming language for all app code. |
| `jetpack-compose` | Declarative UI toolkit used for every screen and component. |
| `media` | Media extraction, encoding, playback, and processing. |
| `audio` | Audio recording, conversion, mastering, and playback. |
| `ffmpeg`-style processing | On-device media pipeline using platform `MediaCodec`/`MediaMuxer` APIs (and FFmpeg-oriented concepts). |
| `firebase` | Optional Firebase AI Logic, Auth, Firestore, and App Check integration. |
| `gemini` | Gemini models for transcription, lyrics, insights, and cover art. |
| `ai` | AI-powered media understanding and generation. |
| `audio-editor` | An audio editing and mastering toolkit inside a mobile app. |

> The `ffmpeg`-style topic reflects the app's media-processing scope; the implementation uses Android platform media APIs rather than a bundled FFmpeg binary.

---

## Highlights

- **100% on-device processing** — no audio ever leaves the phone for extraction, conversion, trimming, or tagging.
- **Optimal engine routing** — stream-copy when possible (fast, lossless), and transparent fallback to re-encode when the device lacks a native encoder or when effects are applied.
- **Batch work** — queue multiple files, convert in parallel with a foreground service, retry failures, cancel anytime.
- **AI powered** — Gemini-powered transcription, synced lyrics, smart insights/chapters, and AI cover art (Nano Banana), all via Firebase AI Logic.
- **Smart library** — playlists, collections, smart playlists, duplicates detection, favorites, and full-text search across transcripts/lyrics.
- **Studio features** — visual EQ, real-time compression, loudness normalization, vocal removal, speed/pitch, A–B looping, sleep timer, chapters, bookmarks, and cue/SRT/LRC export.
- **Rich sharing** — share files, ZIP bundles, ringtone assignment, LAN Wi-Fi HTTP transfer with a QR code + PIN, and full ZIP backup/restore.
- **Beautiful UI** — iOS-inspired Liquid Glass aesthetic with light/dark themes, 6 accent palettes, dynamic artwork tinting, and tablet-optimized two-pane layouts.
- **Built-in diagnostics** — local crash capture and non-fatal error logging with privacy redaction and redacted exports.

---

## Screenshots

> The images below are app previews included with this repository. Replace or regenerate them with real device/emulator captures if you want to reflect the exact current build.

### Convert / Studio

![Convert screen](screenshots/video-to-audio-1.jpg)

### Library & Player

![Library screen](screenshots/video-to-audio-2.jpg)

### App Artwork

These are the bundled illustration/artwork assets used by the app's empty states, placeholders, and cover fallbacks.

| Asset | Used for |
| :--- | :--- |
| `hero-studio-wave.jpg` | Hero banner in the Convert empty state. |
| `empty-library-vinyl.jpg` | Empty-state artwork in the Library. |
| `detail-placeholder-console.jpg` | Right-pane placeholder on expanded tablet layouts. |
| `studio-cover.jpg` | Default track/widget cover art. |
| `bright-gold-emblem.jpg` | Decorative brand emblem. |

![Hero artwork](screenshots/artwork/hero-studio-wave.jpg)
![Empty library artwork](screenshots/artwork/empty-library-vinyl.jpg)
![Detail placeholder artwork](screenshots/artwork/detail-placeholder-console.jpg)
![Studio cover artwork](screenshots/artwork/studio-cover.jpg)

### Adding Your Own Media

You can add media in several ways:

- **Gallery / Photo Picker** — choose one or more videos or audio files.
- **Files / SAF** — browse documents and pick `video/*` or `audio/*`.
- **Share sheet** — share a video/audio directly into the app.
- **Sample Clip** — generate an offline synthetic clip to try the pipeline instantly.

Once a file is queued, tap it to open the editor where you can choose an output format, preset, trim, track, and metadata before converting.

---

## Feature Set

### 1. Media Probing, Queueing & Sample Clip Generation

Validates user-selected videos/audio (Photo Picker, SAF Document Picker, or Android Share Sheet) and generates an offline synthetic test video for instant tryout.

- Add multiple files via gallery picker (`PickMultipleVisualMedia`), document browser (`OpenMultipleDocuments` for `video/*` & `audio/*`), external share sheets (`SEND` / `SEND_MULTIPLE`), or a 1-tap **Sample Clip**.
- Queue cards show extracted video frame art, duration, track count, codecs, estimated output size, and swipe-to-dismiss with Undo.
- Corrupt/no-audio files stay marked invalid (`probeError`) with a quick **Remove Invalid** action.
- Multi-track selection exposes audio track picking.

**Key files:** `ui/convert/ConvertScreen.kt`, `ui/convert/ItemSheet.kt`, `ui/convert/ItemSheetSections.kt`, `data/MediaProber.kt`, `util/SampleVideoGenerator.kt`, `domain/ConversionEstimator.kt`

### 2. On-Device Audio Extraction, Batch Conversion & Merging

Extracts audio tracks using optimal engine routing and merges multiple sources with gap/crossfade controls.

- Global presets: `MUSIC`, `VOICE`, `PODCAST`, `CLEAN_PODCAST`, `RINGTONE`, `ORIGINAL`, `LOSSLESS`.
- Quick format chips: `MP3`, `M4A`, `WAV`, `FLAC`, `OGG`, `Original`, plus a 1-tap **Clean Podcast** preset.
- Per-item trims, metadata, track overrides, review estimates, and foreground-service-backed parallel conversion with cancel/retry.
- Multi-track merge (`MergeSheet`, `AudioMergeEngine`) concatenates queue/library items with configurable silence gaps, crossfades, dynamics compression, and vocal removal.

**Engines:** `StreamCopyEngine`, `WavEngine`, `MuxedAudioEngine`, `AudioMergeEngine`, with `EngineRouter` and `CapabilityProber` choosing the best path.
**Key files:** `engine/EngineRouter.kt`, `engine/CapabilityProber.kt`, `service/AudioExtractionService.kt`, `ui/convert/OptionsSheet.kt`, `ui/convert/ReviewSheet.kt`, `ui/convert/MergeSheet.kt`

### 3. Live Voice Recorder & Auto-Ducking Voiceover Mixer

Records 44.1 kHz mono microphone voice memos with pause/resume/waveform and mixes voiceovers over background music beds with automatic envelope ducking.

- 32-bar live amplitude meter, pause/resume, naming, save to M4A or WAV.
- Follows `CaptureWorkflowMode` (`SAVE_TO_LIBRARY`, `OPEN_EDITOR`, `ASK_EACH_TIME`).
- `VoiceoverDuckSheet` selects a voiceover + music bed, configures duck depth (dB), bed base gain, threshold, and optional looping, and renders a ducked mix.

**Key files:** `dsp/AudioRecorderController.kt`, `ui/components/AudioRecorderSheet.kt`, `dsp/VoiceoverDuckingEngine.kt`, `ui/convert/VoiceoverDuckSheet.kt`

### 4. Audio Library, Smart Auto-Playlists, Collections, Playlists & Duplicate Cleaner

Searchable, sortable, multi-select library with smart auto-playlists, dynamic filters, playlists with track reordering, collections, and duplicate detection.

- Smart Collections: `AI Transcribed`, `Voice Memos`, `Favorites`, `Podcast Masters`, `Has Lyrics`, `Long Clips 10m+`.
- Filters: `All`, `Playlists`, `Voice Memos`, `Long 10m+`, `Recent 7d`, `Favorites`, `Lyrics & Text`, `Duplicates`, dynamic collections, formats; sort by Newest, Oldest, Title A–Z, Longest, Largest.
- Overflow actions: Play Next, Add to Queue, Share, Save to Music Folder, Delete with Undo.
- Multi-select batch: favorite, Music export, ZIP archive, merge, tag/collection edit, add-to-playlist, delete.
- Playlists support create, rename, delete, add/remove tracks, and reordering.

**Key files:** `ui/library/LibraryScreen.kt`, `ui/library/SmartPlaylistRules.kt`, `ui/library/LibraryPlaylistsSection.kt`, `data/AudioRepository.kt`, `data/DuplicateDetector.kt`, `data/Entities.kt`

### 5. Audio Detail Player, Waveform Scrubber, DSP & Playback Queue

Full-featured playback workspace with interactive waveform, real-time EQ/compression/FFT spectrum, speed/pitch, A–B looping, sleep timer, lock-screen media controls, and a home-screen widget.

- Scrub waveforms with `1×..8×` pinch-to-zoom, horizontal pan, zoom pills, opt-in live `scrubAudition` (~130 ms throttled `MediaPlayer` grains while dragging), haptic detents, and A–B loop/bookmark overlays.
- 28-band live spectrum (`SpectrumVisualizer` + `PlaybackSpectrumFeed`) and animated EQ bars on active cards/headers.
- Speed (`0.5x–2.0x`) & pitch, interactive 5-band Canvas frequency-response EQ curve + live compressor gain-reduction/peak meters, and real-time `DynamicsProcessing` soft-knee compression (API 28+).
- Ordered/shuffled playback queue with repeat (`OFF`/`ALL`/`ONE`) and auto-play next.
- Sleep timer and persistent wide `TabletTransportBar` with hardware keyboard shortcut legend (`Space`, `←/→`, `Shift+←/→`, `L`, `M`, `Ctrl+F`).
- Playback via `AudioPlaybackService` (`PlaybackActionReceiver`) notification controls or `StudioWidgetProvider`.

**Key files:** `ui/library/AudioDetailScreen.kt`, `ui/library/DetailPlayerSection.kt`, `ui/library/DetailPlayerControls.kt`, `ui/library/DetailBookmarksSection.kt`, `ui/components/WaveformScrubber.kt`, `ui/components/SpectrumVisualizer.kt`, `ui/components/EqualizerSheet.kt`, `service/AudioPlaybackService.kt`, `widget/StudioWidgetProvider.kt`

> Note: `Stereo Vocal Remover` cannot run live in `MediaPlayer`; it applies offline during *Render with Mastering & FX* or *One-Tap Clean Podcast Master* and is disabled for mono tracks. `Visualizer` live FFT requires `RECORD_AUDIO`; otherwise playback derives smooth multi-band bars from the stored waveform envelope.

### 6. Trimming, Chapter Detection, Timestamp Bookmarks & FX Baking

Non-destructive trim preview/save, silence-based & manual chapter splitting, timestamped bookmarks, and offline DSP rendering.

- Audition trim start/end loops, save trimmed copy, detect speech/silence pauses, or add manual split markers.
- Split a track into multiple chapter files; export chapters to `.cue` or `.srt`.
- Add/jump/delete timestamped bookmarks.
- Bake active speed/pitch/EQ/compressor/vocal-remover into a new library file (`bakePlaybackEffects`).

**Key files:** `ui/library/DetailTrimChaptersSection.kt`, `ui/library/DetailBookmarksSection.kt`, `dsp/SilenceDetector.kt`, `dsp/PcmDspProcessor.kt`, `data/AudioRecordDao.kt`

### 7. Lyrics & Transcript Editor + Karaoke View + Subtitle Import/Export

Synchronized `.lrc` lyrics and `.srt` transcript editor with karaoke tap-to-sync, active-line highlighting, and file import/export.

- Switch between `.srt` transcript and `.lrc` lyrics editors; tap-to-timestamp lines while playing.
- Import `.srt`/`.lrc`/`.txt` via SAF or export `.srt`/`.lrc` documents.

**Key files:** `ui/library/DetailTextAiSection.kt`, `ui/components/KaraokeLyricsView.kt`, `text/LrcCodec.kt`, `text/SrtCodec.kt`, `text/SubtitleExtractor.kt`

### 8. Gemini AI Audio Intelligence (Firebase AI Logic)

Generates streaming `.srt` transcripts, time-synced `.lrc` lyrics, and structured JSON track insights (summary, title/artist/genre suggestions, up to 8 smart tags, and chapter markers).

- Trigger **AI Transcribe (SRT)**, **AI Synced Lyrics (LRC)**, or **AI Smart Insights & Chapters** with live streaming preview, job cancellation, and 1-tap **Apply Insights**.
- Primary model `gemini-4-hydrogen` (`ThinkingLevel.LOW`, 25s timeout) with failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout).
- Structured JSON schema enforced via `Schema.obj(...)` with `maxOutputTokens = 8192`.
- Tracks `<= 12 min` and `<= 16 MB` in supported formats (`m4a`, `aac`, `mp3`, `wav`, `ogg`, `flac`) are sent inline; longer/oversized tracks are automatically transcoded into 10-minute 16 kHz mono 40 kbps AAC chunks (`MAX_CHUNKS = 18`, max 3 hours).
- Requires network, Firebase App Check, and active Gemini backend quota.

**Key files:** `ai/AiAudioAssistant.kt`, `ai/AudioAiPreparer.kt`, `firebase/AppCheckInit.kt`, `ui/library/DetailTextAiSection.kt`

### 9. Nano Banana Cover Studio (AI Cover Art Generation, Remixing & History Gallery)

Generates or remixes 1:1 album cover art from track metadata, style presets, and custom prompts using Gemini/Nano Banana image models, with a local per-track cover history gallery.

- Style presets: `Studio Vinyl`, `Liquid Glass`, `Neon Synth`, `Minimalist`, `Atmospheric`.
- Toggle **Pro · Gemini 3** vs **Fast · 2.1**; optional artwork direction.
- **Generate Cover Art** or **Remix Current Cover with AI** (uses existing cover bitmap as `ImagePart`).
- Browse a horizontal cover history gallery (`files/covers/history/<recordId>/`, up to 8 snapshots) to swap generations without re-spending quota or delete saved variations.
- Persist the active 768px JPEG directly into the audio file tags.

**Models:** `gemini-3-pro-image` (`IMAGE_PRO_MODEL_ID`) and fast/failover `gemini-nano-banana-2.1` (`IMAGE_FAST_MODEL_ID`), 60s timeout per attempt.
**Key files:** `ai/AiAudioAssistant.kt`, `data/CoverArtManager.kt`, `export/AudioTagger.kt`, `ui/library/DetailCoverStudioCard.kt`

> `QuotaExceededException` surfaces a message noting the Firebase Blaze plan requirement. History pruning removes the oldest entry past `MAX_HISTORY_PER_TRACK = 8`; deleting a track cleans up its `history/<recordId>/` directory.

### 10. Metadata Tagging, Audiogram Video Export, Sharing, Wi-Fi Transfer & Full ZIP Backup

Embeds native container tags/artwork and exports tracks as shareable files, styled MP4 audiograms, ringtones, ZIP bundles, LAN HTTP downloads, or full studio backups.

- **Tag Editor & Mastering:** edit Title, Artist, Album, Genre, Collection, and Cover Photo, written directly into the container via `AudioTagger` (RIFF `LIST INFO` for WAV, ID3v2.3 for MP3, iTunes `udta/meta/ilst` atoms for M4A/MP4/AAC, `VorbisComment + PICTURE` for FLAC, `OpusTags/VorbisComment` with Ogg CRC-32 for OGG/Opus).
- **One-Tap Clean Podcast Master:** −16 LUFS speech target via `LoudnessNormalizer.TARGET_LUFS_SPEECH` + mono mixdown + rumble cut + silence trim + vocal boost + compressor, plus custom FX baking.
- **Audiogram Export:** hardware H.264 + AAC `.mp4` (`1:1`, `9:16`, `16:9`) up to 3 minutes, with themes (`Midnight`, `Vinyl`, `Neon`, `Paper`), waveform styles (`Bars`, `Ribbon`, `Orbital Ring`), caption position/scale, typography (`SANS`, `DISPLAY`, `SERIF`, `MONO`), and optional watermark branding (max 36 chars). Cancelable foreground progress + completion share notification, with live Compose preview.
- **Share & Transfer:** system share sheet, `.zip` track+lyrics+transcript bundle (`ZipPackager`), Music folder copy (`Music/VideoToAudio/...`), `RingtoneAssigner` (checks `Settings.System.canWrite`), and `LocalWifiServer` HTTP server (`:8080–8090` on the active Wi-Fi/hotspot IPv4 interface) protected by a `SecureRandom` 4-digit PIN (in `WifiShareSession.qrUrl` as `?pin=XXXX`) required on `/`, `/download`, and `/bundle.zip` (`401` otherwise), with 5-minute idle auto-timeout and `network_security_config.xml` permitting HTTP only on RFC1918 LAN CIDRs + loopback.
- **Full Backup/Restore:** `StudioBackupManager` (via `BackupExportWorker`) exports/restores a version-2 ZIP (`studio_manifest.json` + audio files + cover JPEGs + playlists + bookmarks including per-track playback prefs + DataStore settings), validating manifest structure and entry integrity before mutating database records.

**Key files:** `export/AudioTagger.kt`, `export/AudiogramVideoExporter.kt`, `export/LocalWifiServer.kt`, `export/ZipPackager.kt`, `export/StudioBackupManager.kt`, `export/RingtoneAssigner.kt`, `util/QrCodeEncoder.kt`, `work/BackupExportWorker.kt`, `work/AudiogramExportWorker.kt`

### 11. Cloud Sync & Google Sign-In (Firebase Auth + Firestore)

Optional per-user cloud sync for studio preferences, track metadata, transcripts/lyrics/AI summaries, playlists, bookmarks, and compressed cover art thumbnails.

- In Settings → `CloudSyncCard`: **Sign in with Google** (Jetpack `CredentialManager` `GetSignInWithGoogleOption`), toggle **Sync Cover Art Thumbnails** (`syncCoverThumbnails`), observe real-time Firestore collection counts, tap **Sync Library Now** (bi-directional timestamp-resolved metadata sync + bounded parallel batches + SHA-256 deduplicated `256×256` WebP/JPEG cover thumbnails restored only when local cover is missing), or **Sign Out**.
- Audio binary files are intentionally **not** synced to Cloud Storage (metadata/text + compressed `<= 131072`-char Base64 cover thumbnails only).

**Named Firestore database:** `ai-studio-android-videotoa-bdae1988-924a-451a-83e8-36bee5d892c7`
**Key files:** `ui/settings/CloudSyncCard.kt`, `cloud/GoogleAuthHelper.kt`, `cloud/CloudSyncViewModel.kt`, `cloud/CloudSyncRepository.kt`, `firestore.rules`, `firebase-blueprint.json`

### 12. Local Crash & Error Diagnostics Suite

Captures uncaught crashes and non-fatal operational failures locally with privacy scrubbing, cause classification, status triage, and redacted exports.

- Toggle **Capture Non-Fatal Errors**, inspect a badge count, browse/filter/search captured errors, view redacted stack traces, environment snapshots, `BreadcrumbRecorder` steps, and add user notes; mark Open/Acknowledged/Resolved; copy trace or export/share redacted JSON, plain text, or diagnostic ZIP.
- `error_logs` Room table capped/pruned at 200 entries; uncaught exception JSONs are staged to `files/diagnostics/pending_crashes/` for ingestion on next launch.
- Strictly local; never auto-uploads telemetry.

**Key files:** `diagnostics/ErrorLogManager.kt`, `diagnostics/ErrorLogRepository.kt`, `diagnostics/PrivacyRedactor.kt`, `diagnostics/CauseClassifier.kt`, `diagnostics/BreadcrumbRecorder.kt`, `diagnostics/ErrorLogExporter.kt`, `ui/settings/DiagnosticsCard.kt`

---

## UI / UX

### Screen-by-Screen Inventory

| Screen / Composable | Purpose | Entry Point / Container | Key File(s) |
| :--- | :--- | :--- | :--- |
| **Convert / Studio** | Empty quick-start hero + 3-step onboarding + pre-queue quick format, OR active queue list with swipe-to-dismiss, estimates, and action buttons | Bottom Tab / Nav Rail (`Tab.CONVERT`) | `ui/convert/ConvertScreen.kt`, `ConvertEmptySection.kt`, `ConvertQueueSection.kt`, `ConvertQueueCards.kt` |
| **Library** | Searchable, filterable, sortable library of converted/recorded tracks + Playlists view + multi-select batch toolbar | Bottom Tab / Nav Rail (`Tab.LIBRARY`) | `ui/library/LibraryScreen.kt`, `LibraryToolbarSection.kt`, `LibraryPlaylistsSection.kt`, `LibraryTrackCard.kt`, `LibraryDialogs.kt`, `PlaylistSheets.kt` |
| **Audio Detail** | 4-tab track workspace (`Player`, `Trim & Chapters`, `Lyrics & Text`, `Export & Tags`) with scroll-aware frosted sticky header | Track tap (fullscreen on phone/medium; right 55% pane on >=840.dp expanded width) | `ui/library/AudioDetailScreen.kt`, `DetailPlayerSection.kt`, `DetailPlayerControls.kt`, `DetailTrimChaptersSection.kt`, `DetailTextAiSection.kt`, `DetailInfoExportSection.kt`, `DetailCoverStudioCard.kt`, `DetailMetadataTagCard.kt`, `DetailMasteringExportCard.kt`, `DetailBookmarksSection.kt` |
| **Settings** | Appearance/palette + live preview, defaults, naming template + token chips, capture/share workflows, storage & backup, accessibility toggles, Cloud Sync, Diagnostics, HW codecs, Privacy | Bottom Tab / Nav Rail (`Tab.SETTINGS`) | `ui/settings/SettingsScreen.kt`, `SettingsAppearanceSection.kt`, `SettingsDefaultsNamingSection.kt`, `SettingsWorkflowBackupSection.kt`, `SettingsSystemSection.kt`, `CloudSyncCard.kt`, `DiagnosticsCard.kt` |
| **Modal Sheets & Dialogs** | Item Editor, Global Options, Pre-Conversion Review, Merge, Audio Recorder, Equalizer (+ Visual EQ Curve & Live Compressor Meter), Playback Queue, Voiceover Duck, Audiogram Export, Error Log & Detail, Sleep Timer, Wi-Fi QR Share, Confirmations, Workflow Prompts | Hosted inside `StudioModalSheetsHost` & `StudioDialogsHost` | `ui/StudioAppModals.kt`, `ui/convert/ItemSheet.kt`, `ui/convert/*.kt`, `ui/components/*.kt`, `ui/library/AudiogramExportSheet.kt`, `ui/settings/ErrorLog*.kt` |

### Component Library & Design System

Defined in `ui/components/StudioComponents.kt`, `FloatingTabBar.kt`, `WaveformScrubber.kt`, `SpectrumVisualizer.kt`, `EqualizerVisuals.kt`, `KaraokeLyricsView.kt`, and `ui/theme/Glass.kt`:

- **Surfaces & Layout:** `GroupedCard` (glass or elevated solid `22.dp` card), `StudioAmbientBackground` (dual radial gradient glow behind a transparent `Scaffold`, flattened when `reduceTransparency` is enabled), `Modifier.glass(shape, opaque, accentTint, elevated)` (vertical translucency gradient + directional specular rim stroke), `Hairline`, `StudioScreenHeader`, `TabletTransportBar`, and scroll-aware frosted sticky headers in `LibraryScreen` & `AudioDetailScreen`.
- **Interactive Controls & Visuals:** `PrimaryButton` (gradient pill with press-scale spring + long-press haptic), `SecondaryButton`, `TextAction`, `StudioFilterChip` (with optional count pill), `StudioSwitch` (with haptic detent), `StudioProgress`, `AlbumCoverArt` (uses `R.drawable.img_studio_cover` fallback + Coil `AsyncImage`), `AnimatedPlayingEqualizerBars`, `VisualEqCurveEditor` (Canvas 5-band interactive EQ graph using `EqCurveMath` RBJ biquad magnitude response matching `PcmDspProcessor.BiquadEqFilterChain`), `LiveDynamicsMeter`, `SleepTimerChip`, `StudioErrorBanner`, `StudioConfirmDialog`, `SheetDragHandle`, `studioTextFieldColors()`.
- **Custom Artwork Drawables (`app/src/main/res/drawable/`):** `img_hero_studio_wave.jpg`, `img_empty_library_vinyl.jpg`, `img_detail_placeholder_console.jpg`, `img_studio_cover.jpg`, `ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml`, `ic_aura_logo_*.jpg`.

### Color Palette, Typography & Spacing (`Color.kt`, `Type.kt`, `Theme.kt`)

- **Light (`LightColors`):** `background = #F6F7FB`, `surface = #CCFFFFFF`, `surfaceElevated = #FFFFFFFF`, `label = #0B0B0F`, `accent = #007AFF` (Azure), `success = #28CD41`, `warning = #D97706`, `danger = #FF3B30`, `thirdParty = #9333EA`.
- **Dark (`DarkColors`):** `background = #050508` (near-OLED black), `surface = #CC121218`, `surfaceElevated = #E81B1B24`, `label = #FFFFFF`, `accent = #0A84FF` (Azure), `success = #30D158`, `warning = #FF9F0A`, `danger = #FF453A`, `thirdParty = #BF5AF2`.
- **Selectable Accent Palettes (`StudioAccentPalette`):** `AZURE` (`#007AFF` / `#0A84FF`), `CRIMSON` (`#E11D48` / `#FF375F`), `EMERALD` (`#059669` / `#30D158`), `AMBER` (`#D97706` / `#FF9F0A`), `VIOLET` (`#7C3AED` / `#BF5AF2`), or overridden dynamically by `ArtworkPaletteExtractor` when `dynamicArtworkTint = true` (animated 420ms transition).
- **Typography (`StudioType`, backed by `res/font/*.ttf`):** `StudioDisplayFamily` (`space_grotesk.ttf`), `StudioSansFamily` (`plus_jakarta_sans.ttf`), and `StudioMonoFamily` (`jetbrains_mono.ttf`, `fontFeatureSettings = "tnum"`).
- **Shapes & Spacing (`Studio` object):** `screenPadding = 20.dp`, `cardPadding = 16.dp`, `sectionSpacing = 16.dp`, `cardShape = 22.dp`, `sheetShape = 28.dp` top corners, `pill` / `chipShape = 50%`.

### Layout Patterns, Breakpoints & Navigation Model

- **Navigation Model:** 3 primary destinations (`Tab.CONVERT`, `Tab.LIBRARY`, `Tab.SETTINGS`) plus contextual `selectedDetailRecord` and stacked modal sheets/dialogs. Uses `BackHandler` on standalone detail screen and Library selection mode.
- **Responsive Breakpoints (`BoxWithConstraints` in `StudioApp.kt`):**
  - **Compact (`< 600.dp`):** Bottom `FloatingTabBar` + stacked `FloatingMiniPlayerPill`; full-screen detail; single-column Convert/Library.
  - **Medium (`600.dp <= maxWidth < 840.dp`):** Left glass `StudioNavigationRail` (`96.dp`) replaces bottom tab bar; content constrained to `720.dp`; bottom mini-player pill centered up to `760.dp`.
  - **Expanded (`>= 840.dp`):** Left `StudioNavigationRail` + `contentMaxWidth = 1280.dp`; `ConvertScreen` switches to two-column layout (`1.15f` queue list / `0.85f` format/options/actions); `Library` switches to canonical List-Detail (`0.45f` library pane / `0.55f` detail pane or `EmptyDetailPanePlaceholder`) anchored by the persistent `TabletTransportBar`.
- **Accessibility:** Minimum `48.dp` touch targets; semantic `Role.Tab` / `Role.Button` / `Role.Switch`, `contentDescription`, `ProgressBarRangeInfo`, and independent `"Reduce Transparency"` and `"Reduce Motion"` switches in Settings.
- **Animations & Haptics:** `AnimatedContent` tab/detail transitions, `AnimatedVisibility` mini-player slide/fade, spring press scales, and `LocalHapticFeedback` (`TextHandleMove` / `LongPress`) on switches, tabs, scrub detents, swipe dismissals, and primary buttons.
- **Overall Look & Feel:** High-craft **iOS-inspired Liquid Glass audio studio** — translucent frosted cards with specular top rim highlights over subtle radial ambient color washes in Pure White or deep OLED Black, paired with tabular monospace telemetry and clean visual hierarchy.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| Language | Kotlin (Java 11 source/target) |
| UI | Jetpack Compose (Material 3), Compose BOM |
| Async | Kotlin Coroutines, Flow, StateFlow |
| Storage | Room (SQLite) + DataStore Preferences + SharedPreferences |
| Media | MediaExtractor / MediaMuxer / MediaCodec / MediaPlayer / Visualizer / AudioRecord / Equalizer / BassBoost / DynamicsProcessing |
| Image / Art | Coil, Canvas, QR encoding |
| Backend (optional) | Firebase AI Logic (Gemini), Firebase Auth (Credential Manager), Firebase Firestore, Firebase App Check |
| Background | WorkManager, foreground services |
| Build | Gradle (Kotlin DSL), Kotlin Symbol Processing (KSP), R8, Gradle Wrapper |
| Testing | JUnit, Robolectric, AndroidX Test, Firebase Rules unit testing (Node) |

---

## Architecture

The app is organized into cohesive packages under `com.example.*`:

- **`ui`** — Compose screens, components, theme, and `ExtractionViewModel` facade backed by controller/delegate classes.
- **`ai`** — Gemini assistants for transcription, lyrics, insights, and cover art.
- **`cloud`** — Google sign-in, Firestore repository, models, and cover thumbnail codec.
- **`data`** — Room entities/DAOs/database, repositories, cover art, media probing, duplicate detection, and codecs.
- **`diagnostics`** — error logging, privacy redaction, cause classification, and export.
- **`domain`** — pure business models and engines (quality scoring, batch metadata, estimation, duplicates, studio customization, templates).
- **`dsp`** — audio signal processing (EQ, dynamics, loudness, silence detection, spectral analysis, voiceover ducking, multi-track mixing).
- **`engine`** — audio extraction/merge engines and device capability probing.
- **`export`** — native tagging, audiogram rendering/export, ZIP packaging, Wi-Fi server, ringtone assignment, and backup/restore.
- **`text`** — SRT/LRC/cue codecs, subtitle extraction, and show-notes building.
- **`service` / `work`** — foreground playback/extraction services and WorkManager background jobs.
- **`widget`** — home-screen widget provider.

A key architectural principle is a **facade ViewModel** (`ExtractionViewModel`) exposing a single `StateFlow<StudioUiState>` and supporting flows, while individual feature controllers and delegates handle concerns. This keeps screens thin and testable.

### Extraction Engine Selection

`EngineRouter.resolveExtension` / `CapabilityProber.probe` choose the best path per output:

- `StreamCopyEngine` — remux without re-encoding when possible (fast, lossless).
- `WavEngine` / `MuxedAudioEngine` — PCM/muxed paths for lossless and multi-track work.
- Any operation requiring trim, effects, or re-encoding bypasses stream copy and routes through the re-encode path.
- `MP3`, `FLAC`, and `OGG/Opus` (API 29+) are gated by device capability and transparently fall back to `M4A/AAC` when a native encoder is unavailable.

---

## Data & State

### Room Database (`AppDatabase` v9, `video_to_audio_db`, `exportSchema = true`)

1. **`audio_records` (`AudioEntity`):** `id`, `title`, `artist`, `album`, `genre`, `year`, `albumArtUri`, `originalFileName`, `outputFileName`, `filePath`, `uriString`, `format`, `bitrateKbps`, `sampleRateHz`, `channels`, `durationMs`, `fileSizeBytes`, `favorite`, `timestamp`, `waveformPoints` (comma-joined floats), `transcriptText`, `lyricsText`, `collectionName`, `smartTags`, `aiSummary`, `syncId`, `updatedAtMs`, `playbackSpeed` (default `1.0f`), `playbackPitch` (default `1.0f`), `loopStartMs`, `loopEndMs`.
2. **`audio_bookmarks` (`BookmarkEntity`):** `id`, `recordId` (FK `CASCADE`, indexed), `positionMs`, `label`, `createdAt`, `syncId`.
3. **`playlists` (`PlaylistEntity`):** `id`, `name`, `description`, `accentHex`, `syncId`, `createdAtMs`, `updatedAtMs`.
4. **`playlist_items` (`PlaylistTrackCrossRef`):** `id`, `playlistId` (FK `CASCADE`, indexed), `recordId` (FK `CASCADE`, indexed), `sortOrder`; unique index on `(playlistId, recordId)`.
5. **`error_logs` (`ErrorLogEntity`):** `id`, `timestampMs`, `appVersion`, `deviceModel`, `osVersion`, `severity`, `likelyCause`, `causeReason`, `status`, `operationTag`, `errorTitle`, `errorMessage`, `stackTrace`, `contextSummary`, `stepsToReproduce`, `userNote`.

Migrations implemented: `3->4`, `4->5`, `5->6`, `6->7`, `7->8`, `8->9`; versions `1..2` fall back to destructive migration.

### DataStore (`studio_settings` in `SettingsRepository.kt`)

Keys persisted include `appearance_mode`, `reduce_motion`, `reduce_transparency` (migrated lazily from legacy `reduce_motion`), `accent_palette`, `dynamic_artwork_tint`, `onboarding_dismissed`, `last_cloud_sync_ms`, `naming_template` (default `{source_name_clean}`), `default_preset` (`MUSIC`), `default_format` (`M4A`), EQ settings, playback shuffle/repeat/auto-next, `scrub_audition_enabled`, `sync_cover_thumbnails`, `capture_workflow_mode`, `share_workflow_mode`, `diagnostics_non_fatal_enabled`, and `last_played_track_id`.

### File & Cache Storage (`OutputRepository.kt`, `CoverArtManager.kt`, `ErrorLogManager.kt`)

- `files/audio/` — permanent extracted/recorded/merged/trimmed audio (also mirrored to `MediaStore.Audio.Media` under `Music/VideoToAudio/<Artist>/<Album>/`).
- `files/covers/` — extracted/picked frame JPEGs (512px), Nano Banana covers (768px), and per-track history under `files/covers/history/<recordId>/` (max 8 entries per track).
- `files/diagnostics/pending_crashes/` — crash JSON snapshots written synchronously on uncaught exceptions.
- `cacheDir/{jobs,samples,bundles,ai_prep,audiograms,error_exports}/` — temporary working files (cleared on demand).
- `SharedPreferences`: `studio_widget_prefs` (widget state) and the Firebase App Check debug secret.

### Cloud Firestore Schema (`firebase-blueprint.json`, `CloudModels.kt`, `firestore.rules`)

All paths under `/users/{userId}/...` on database `ai-studio-android-videotoa-bdae1988-924a-451a-83e8-36bee5d892c7`:

- `/users/{userId}` (`CloudUserProfile`): display name, accent theme, dynamic tint, defaults, timestamps.
- `/users/{userId}/tracks/{trackId}` (`CloudTrack`): metadata, format, bitrate, sample rate, channels, duration, size, favorite, up to 12 smart tags, up to 4000-char summary, up to 30000-char transcript/lyrics, output filename, timestamps.
- `/users/{userId}/playlists/{playlistId}` (`CloudPlaylist`): name, description, accent, up to 200 track sync IDs, timestamps.
- `/users/{userId}/bookmarks/{bookmarkId}` (`CloudBookmark`): track sync ID, position, label, timestamps.
- `/users/{userId}/covers/{trackId}` (`CloudCoverThumbnail`): MIME, `1..512` dimensions, up to 131072-char Base64 thumbnail, source hash, timestamps.

### State Holders & Services

- `ExtractionViewModel` exposes `StateFlow<StudioUiState>`, `libraryRecords`, `playlistsWithTracks`, `libraryStats` (computed on `Dispatchers.Default`), `errorLogs`, and `openErrorCount`.
- `CloudSyncViewModel` exposes `syncStatus` and a `cloudSnapshot` (`Loading` / `Success` / `Error`).
- **Gemini AI (`AiAudioAssistant`):** `Firebase.ai.generativeModel(...)` for `generateContentStream` (SRT), `generateContent` (LRC & JSON insights), and `ResponseModality.IMAGE` (cover art / remix).
- **Local HTTP (`LocalWifiServer`):** `GET /` (PIN gate or unlocked landing HTML), `GET /download?pin=XXXX`, `GET /bundle.zip?pin=XXXX` on port `8080..8090` (falls back to ephemeral `0`), with a 5-minute idle auto-timeout.

---

## Permissions & Privacy

### Authentication

Optional Google Sign-In via Jetpack `CredentialManager`. Anonymous sign-in is disabled; `firestore.rules` enforces `request.auth != null && request.auth.uid == userId`, immutable `userId`/`createdAt`, strict field whitelists, and server-time checks on every collection. Root `/users` listing is denied.

### Permissions

- **Install-time:** `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`, `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`.
- **Runtime-requested:** `RECORD_AUDIO` (voice recorder), `POST_NOTIFICATIONS` (before extraction on Android 13+ API 33+, graceful if denied).
- **Zero storage permissions** needed (`PickVisualMedia` / SAF / `MediaStore`).

### Privacy

Media processing, conversion, trimming, tagging, and recording are local. Cloud sync is optional and limited to metadata, text, and small cover thumbnails. Diagnostics are strictly local and redacted before export.

---

## Build & Run

### Prerequisites

- JDK 11+ (Gradle configured with `-Xmx4g` and `foojay-resolver-convention`).
- Android SDK Platform 36 (compileSdk 36.1) with `ANDROID_SDK_ROOT` configured (do **not** create `local.properties`).
- For Google Sign-In / Cloud Sync / live Gemini AI on device: `app/google-services.json` (already present for `gen-lang-client-0706414853`), network access, Google Play Services on device/emulator, and Firebase App Check configuration.
- For Firestore rules testing: Node.js + Firebase CLI / Firestore emulator (`npm run test:rules`).

### Setup

1. Open Android Studio and select the project directory.
2. Let Android Studio fix incompatibilities as it imports the project.
3. (Optional) Copy `.env.example` to `.env` if setting `FIREBASE_APPCHECK_DEBUG_TOKEN` locally. Note: `Secrets` plugin ignores `FIREBASE_APPCHECK_DEBUG_TOKEN` in `BuildConfig`; debug builds also accept it via launch `Intent` extra.
4. Do **not** modify `debug.keystore` / `debug.keystore.base64` or `signingConfigs` in `app/build.gradle.kts`.
5. Run on an emulator or physical device.

### Commands

```bash
# Build debug APK
./gradlew :app:assembleDebug

# Run all JVM unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Compile Android instrumentation tests
./gradlew :app:assembleAndroidTest

# Run Android Lint (static checks)
./gradlew :app:lintDebug

# Verify release R8 shrinking & resource optimization
./gradlew :app:minifyReleaseWithR8

# Run Firestore Security Rules tests (requires npm install + Firestore emulator)
npm run test:rules
```

### Deployment Target & Process

- **Debug APK** signed with `debugConfig` (`debug.keystore`).
- **Release** (`bundleRelease` or `assembleRelease`) has `isMinifyEnabled = true`, `isShrinkResources = true` (`app/proguard-rules.pro`), `isCrunchPngs = false`, and expects `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables.
- **Firebase Rules Deployment:** `firebase deploy --only firestore:rules` deploys `/firestore.rules` to the configured database (`firebase.json`).
- **GitHub Releases:** APK builds are attached to release tags (see [Deployment & Releases](#deployment--releases)).

---

## Testing

- **JVM / Robolectric unit tests:** DSP, audio tagging, Room migrations, AI chunking/streaming ZIP, custom smart rules, studio versions V3–V26, diagnostics, and playback behavior across 13+ test classes.
- **Instrumented tests:** media extraction workflow.
- **Firestore rules:** `firestore.test.js` (cover thumbnail ownership/mime/size/immutability) run against the emulator via `@firebase/rules-unit-testing`.
- There are currently no `TODO`/`FIXME`/`HACK` markers in the codebase.

```bash
./gradlew :app:testDebugUnitTest
npm run test:rules:local
```

---

## Deployment & Releases

APK builds can be published to GitHub Releases. A debug build is attached to release tags, for example:

```
https://github.com/farmanullah1/Video-to-Audio-Android-App/releases/tag/v1.0.0
```

To attach a new build:

```bash
gh release create v1.0.1 -R farmanullah1/Video-to-Audio-Android-App \
  --title "Video to Audio v1.0.1" --notes "Release notes" path/to/app-release.apk
```

> Note: the `v1.0.0` release currently includes the debug build (`app-debug.apk`). For distribution, produce a signed release APK/AAB and attach that instead.

---

## Known Limitations

1. **Hardware / live endpoint behavior:** Actual MediaCodec encoder support varies by OEM; on-device extraction tests, Nano Banana image generation latency/Blaze quota, and Google Credential Manager account picker require execution on a physical device or Play-store-enabled emulator.
2. **Cloud Sync Scope:** Firestore syncs metadata, tags, transcripts, lyrics, playlists, bookmarks, and compressed `256×256` cover thumbnails — extracted audio binary files remain device-local.
3. **Audio Session Limits:** Real-time `DynamicsProcessing` requires API 28+; on API 24–27 the compressor applies only offline. Live FFT via `Visualizer` degrades to waveform-envelope simulation unless `RECORD_AUDIO` was already granted.
4. **Audiogram Cap:** MP4 audiogram export is capped at 3 minutes (`180_000L` ms). Gemini chunking is capped at 18 × 10 min = 3 hours.
5. **No Cloud Audio Sync:** Audio binary files are not uploaded to Cloud Storage.
6. **No `TODO`/`FIXME`/`HACK` markers** — but legacy Room versions 1–2 use destructive migration.

---

## Roadmap

- **Cloud Audio Preview Sync:** optionally upload short compressed previews via Firebase Cloud Storage for cross-device listening.
- **True Parametric Q-Band DSP:** per-band Q-factor biquad filters to match user-editable parametric curves.
- **Batch Silence-Splitting Queues:** automated silence chapter detection across multi-selected tracks.
- **Live Hardware FFT Calibration:** per-device OEM magnitude calibration for the `Visualizer`.

---

## FAQ

**Does my audio get uploaded?**
No. Extraction, conversion, trimming, tagging, recording, and mastering run locally. Cloud sync is optional and limited to metadata, text, and small cover thumbnails.

**Do I need internet?**
No for core local features. Internet is required for Gemini AI transcription/insights/cover art, Google Sign-In, and Firestore cloud sync.

**Which formats are supported?**
Input: common video and audio containers (MP4, MKV, MOV, AVI, MP3, M4A/AAC, WAV, FLAC, OGG/Opus, and others the device can probe). Output presets include MP3, M4A/AAC, WAV, FLAC, OGG/Opus, Original, plus lossless and clean-podcast profiles. Actual support depends on the device's codecs.

**Is stream copy used?**
When possible, yes — `StreamCopyEngine` remuxes without re-encoding for speed and quality. Trim, effects, or re-encode requirements bypass stream copy and use the re-encode path.

**Can I convert multiple files at once?**
Yes. Queue multiple items and run a foreground-service-backed batch conversion with cancel/retry.

**Is there a free sample?**
Yes — use the **Sample Clip** generator to try the full pipeline with offline synthetic media.

**How do I transfer files to another device?**
Use the system share sheet, ZIP bundle, Music folder copy, ringtone assignment, or the PIN-protected LAN Wi-Fi server (QR code + 4-digit PIN).

**What happens to my data if I sign in with Google?**
Only opted-in metadata/text/cover thumbnails sync to your Firebase-protected Firestore. Audio files are not uploaded.

**Does the app work on older Android?**
It targets Android 7.0 (API 24)+, though some real-time features (e.g., `DynamicsProcessing`) require Android 9 (API 28)+ and degrade gracefully below that.

---

## Contributing

Contributions are welcome. Please:

1. Fork the repository and create a feature branch.
2. Follow the existing code style (PascalCase files/Composables, camelCase functions, UPPER_SNAKE_CASE constants, `snake_case` test tags).
3. Keep UI colors sourced from `Studio.colors`; never hardcode UI hex values in screen composables.
4. Never hardcode API keys or secrets; route Firebase calls through the Firebase SDK + App Check.
5. Add or update tests for behavioral changes and run `./gradlew :app:testDebugUnitTest`.
6. Open a pull request with a clear description.

---

## License

This project is provided for evaluation and development. Check the repository owner for the applicable license terms before commercial use.
