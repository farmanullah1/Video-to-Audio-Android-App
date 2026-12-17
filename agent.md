# agent.md — Technical Codebase Guide

> **Document Purpose:** Complete, self-contained architectural and implementation reference for **Video to Audio Tool** (internal studio brand: **AuraExtract Studio**). Intended for an engineer or AI agent onboarding with zero prior repository context.

---

## 1. Project Overview

- **App Name:** `Video to Audio Tool` (`app/src/main/res/values/strings.xml`, `settings.gradle.kts`, `metadata.json`); package `com.example`, Android `applicationId = "com.aistudio.auraextract.kxvqr"`.
- **One-Line Description:** On-device Android video-to-audio extractor, DSP studio, waveform editor, recorder, and library manager with optional Gemini AI transcription/artwork and Firestore cloud sync.
- **Long Description:** Video to Audio Tool is a Jetpack Compose Android application (`minSdk = 24`, `targetSdk = 36`) that extracts, converts, trims, normalizes, merges, and tags audio entirely on-device using Android's native `MediaExtractor`, `MediaCodec`, `MediaMuxer`, `AudioRecord`, and pure-Kotlin PCM/container engines. Beyond batch extraction (`Original` stream-copy, `M4A/AAC`, `WAV`, `MP3`, `FLAC`, `OGG/Opus`), it includes a full multi-tab track player and editor (5-band EQ + bass boost + realtime `DynamicsProcessing` + speed/pitch + A–B loop + silence chapter detection + karaoke LRC/SRT display + DSP baking), voice recording, voiceover auto-ducking, H.264 MP4 audiogram video export, Wi-Fi LAN HTTP transfer with QR code, full ZIP backup/restore, optional Google Sign-In + Cloud Firestore metadata sync, and optional Firebase AI Logic features (Gemini audio transcription, LRC lyric sync, structured JSON insights/chapters, and Nano Banana AI cover art generation/remixing).
- **Problem It Solves / Target Users:** Eliminates server-upload privacy risks, watermarks, and network latency for creators, podcasters, musicians, students, and editors who need to extract audio from videos, clean or remix recordings, sync transcripts/lyrics, and export shareable bundles directly on their phone or tablet.
- **Current Stage:** **MVP / Feature-Rich Prototype** — core extraction, library, DSP, export, diagnostics, and 75 JVM/Robolectric unit tests are implemented, while live hardware codec behavior, physical playback/recording, Firebase Blaze image generation quota, and end-to-end Google Sign-In require real Android device/emulator verification (`⚠️ UNCLEAR — verify` on hardware).

### Repository Layout at a Glance

```text
/
├── agent.md                                      # This technical onboarding document
├── build.gradle.kts                              # Root Gradle plugin declarations (AGP, Compose, KSP, Secrets, Google Services)
├── settings.gradle.kts                           # Project name ("Video to Audio Tool"), repositories, includes :app
├── gradle.properties                             # JVM args (-Xmx4g), configuration cache, in-process Kotlin compiler
├── gradle/libs.versions.toml                     # Centralized version catalog (AGP 9.1.1, Kotlin 2.2.10, Compose BOM 2024.09.00, etc.)
├── gradlew                                       # Gradle wrapper script
├── metadata.json                                 # AI Studio platform identity & server-side capability flags
├── .env.example                                  # Secrets Gradle Plugin template (no hardcoded API keys required)
├── .gitignore                                    # Standard Android/Gradle ignores
├── debug.keystore / debug.keystore.base64        # Debug signing keystore (do not modify)
├── firebase.json                                 # Firestore database ID mapping & local emulator host/port (127.0.0.1:8085)
├── firebase-blueprint.json                       # Canonical Firestore schema blueprint (4 entity schemas)
├── firestore.rules                               # Zero-trust Firestore security rules scoped to request.auth.uid
├── firestore.test.js                             # Node.js (@firebase/rules-unit-testing) security rules test suite
└── app/
    ├── build.gradle.kts                          # App module config, dependencies, signing, KSP Room schema args
    ├── google-services.json                      # Firebase project configuration (project_id: gen-lang-client-0706414853)
    ├── proguard-rules.pro                        # R8/ProGuard rules (minification currently disabled)
    ├── schemas/com.example.data.AppDatabase/     # Exported Room schema snapshots (8.json)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml               # Permissions, MainActivity (+ SEND/SEND_MULTIPLE), FGS, FileProvider, Widget
        │   ├── java/com/example/
        │   │   ├── StudioApplication.kt          # Application subclass initializing ErrorLogManager
        │   │   ├── MainActivity.kt               # Single-activity edge-to-edge host + App Check + share/widget intents
        │   │   ├── ai/                           # Firebase AI Logic Gemini audio analysis, chunking, Nano Banana cover studio
        │   │   ├── cloud/                        # Credential Manager Google Sign-In & Cloud Firestore sync layer
        │   │   ├── data/                         # Room DB (v8), DAOs, repositories, DataStore settings, MediaProber, CoverArtManager
        │   │   ├── diagnostics/                  # Crash handler, non-fatal logger, privacy redactor, cause classifier, ZIP/JSON exporter
        │   │   ├── domain/                       # Format/preset enums, MediaProbe, JobSpec, Effects, AppError, ConversionEstimator
        │   │   ├── dsp/                          # PCM DSP effects, 5-band EQ + DynamicsProcessing, FFT Visualizer, recorder, silence detector, voiceover ducking
        │   │   ├── engine/                       # CapabilityProber, EngineRouter, StreamCopyEngine, WavEngine, MuxedAudioEngine, AudioMergeEngine
        │   │   ├── export/                       # Pure-Kotlin AudioTagger, AudiogramVideoExporter, LocalWifiServer, ZipPackager, StudioBackupManager, RingtoneAssigner
        │   │   ├── extractor/                    # RIFF WAV header/PCM writer (WavWriter)
        │   │   ├── firebase/                     # App Check initialization (Debug / reCAPTCHA Enterprise)
        │   │   ├── naming/                       # Template naming engine & filename sanitizer
        │   │   ├── service/                      # Foreground services (AudioExtractionService, AudioPlaybackService) + PlaybackBridge
        │   │   ├── text/                         # LrcCodec, SrtCodec, SubtitleExtractor
        │   │   ├── ui/                           # ExtractionViewModel, StudioApp shell, components/, convert/, library/, settings/, theme/
        │   │   ├── util/                         # QrCodeEncoder, SampleVideoGenerator
        │   │   └── widget/                       # Home-screen RemoteViews AppWidgetProvider (StudioWidgetProvider)
        │   └── res/                              # Drawables (custom hero/empty artwork, adaptive icon), fonts (.ttf), widget XML, values/
        ├── test/java/com/example/                # 10 unit & Robolectric test files (75 @Test methods)
        └── androidTest/java/com/example/         # Template ExampleInstrumentedTest (unused; no emulator/ADB in build container)
```

---

## 2. Tech Stack

| Category | Technology / Library | Version (from `gradle/libs.versions.toml` / manifests) | Purpose |
| :--- | :--- | :--- | :--- |
| **Language** | Kotlin | `2.2.10` | Application, engines, DSP, tests (`JavaVersion.VERSION_11` bytecode target) |
| **Build System** | Android Gradle Plugin (`agp`) + Kotlin DSL | `9.1.1` | Android compilation (`compileSdk = 36` minor 1, `minSdk = 24`, `targetSdk = 36`) |
| **UI Framework** | Jetpack Compose BOM (`androidx-compose-bom`) + Material 3 + Material Icons Extended | `2024.09.00` | Declarative UI, adaptive layouts, Canvas waveforms/visualizers |
| **Activity / Lifecycle** | `activity-compose`, `lifecycle-runtime-ktx`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose`, `core-ktx` | `1.10.1`, `2.8.7`, `2.8.7`, `2.8.7`, `1.18.0` | Edge-to-edge hosting, lifecycle-aware `StateFlow` collection |
| **Image Loading** | Coil Compose (`coil-compose`) | `2.7.0` | Async cover-art loading in `StudioComponents.kt` (`AlbumCoverArt`) |
| **Local Database** | Room (`room-runtime`, `room-ktx`, `room-compiler` via KSP `2.3.5`) | `2.7.0` | Persistent local library, bookmarks, playlists, diagnostics error logs |
| **Preferences** | Jetpack DataStore (`datastore-preferences`) | `1.1.7` | User theme, EQ, playback, workflow, and default format preferences |
| **Async / Concurrency** | `kotlinx-coroutines-core`, `kotlinx-coroutines-android` | `1.10.2` | Structured coroutines, `Flow`, `StateFlow`, `Semaphore`-bounded batch jobs |
| **Cloud AI** | Firebase BOM (`firebase-bom`) → `firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug` | BOM `34.17.0` | Gemini audio transcription/LRC/insights & Nano Banana cover image generation |
| **Cloud Auth & DB** | `firebase-auth`, `firebase-firestore`, `androidx.credentials`, `credentials-play-services-auth`, `googleid` | BOM `34.17.0`, Credentials `1.5.0`, GoogleID `1.1.1` | Optional Google Sign-In via Credential Manager & Firestore metadata sync |
| **Build Plugins** | KSP (`2.3.5`), Secrets Gradle Plugin (`2.0.1`), Google Services (`4.5.0`) | See `gradle/libs.versions.toml` | Annotation processing, `.env` injection, `google-services.json` parsing |
| **Media & Audio APIs** | Android SDK `MediaExtractor`, `MediaCodec`, `MediaMuxer`, `MediaMetadataRetriever`, `MediaPlayer`, `PlaybackParams`, `AudioRecord`, `AudioEffect`/`Equalizer`/`BassBoost`/`DynamicsProcessing`/`Visualizer` | Android SDK 24–36 | Hardware/SW extraction, transcoding, recording, EQ, live spectrum FFT, MP4 audiograms |
| **Testing** | JUnit (`4.13.2`), Robolectric (`4.16.1`), `kotlinx-coroutines-test` (`1.10.2`), `androidx.compose.ui:ui-test-junit4`, `androidx.test:core` (`1.6.1`), `androidx.test.ext:junit` (`1.3.0`) | See `gradle/libs.versions.toml` | JVM unit tests, Room migration tests, Compose UI tests under Robolectric |
| **Rules Testing** | Node.js `node:test` + `@firebase/rules-unit-testing` | See `firestore.test.js` (`package.json` absent — `⚠️ UNCLEAR — verify`) | Validates `firestore.rules` against local Firestore emulator (`127.0.0.1:8085`) |

- **Styling Approach:** Custom **Liquid Glass** design system (`StudioTheme`, `Studio.colors`, `StudioType`, `Modifier.glass`, `StudioAmbientBackground`) layered onto Material 3 `ColorScheme`/`Typography`/`Shapes` in `app/src/main/java/com/example/ui/theme/`. Uses bundled `.ttf` fonts (`space_grotesk.ttf`, `plus_jakarta_sans.ttf`, `jetbrains_mono.ttf`).
- **State Management & Routing:** Unidirectional `StateFlow<StudioUiState>` in `ExtractionViewModel` + reactive Room `Flow` streams; custom state-driven tab/detail navigation (`Tab` enum + `selectedDetailRecord` + `AnimatedContent` + `BackHandler`). `androidx.navigation.compose` is declared in `libs.versions.toml` but commented out in `app/build.gradle.kts`.
- **Linting / Formatting:** `kotlin.code.style=official` in `gradle.properties`; Android Lint available via Gradle (`./gradlew lint`), though no standalone ktlint/detekt/spotless plugin is configured.

---

## 3. Architecture

```text
+-----------------------------------------------------------------------------------+
|                               Android System / OS                                 |
|  MainActivity (Share Intents / Widget Actions) | StudioWidgetProvider | Services  |
+-----------------------------------------+-----------------------------------------+
                                          |
                                          v
+-----------------------------------------------------------------------------------+
|                        UI Layer (Jetpack Compose + Material 3)                    |
|  StudioApp -> StudioAppContent (ConvertScreen / LibraryScreen / AudioDetailScreen |
|               / SettingsScreen) + StudioAppModals (Options/Item/Merge/Review/EQ/  |
|               Recorder/Queue/VoiceoverDuck/Audiogram/WifiShare/ErrorLog sheets)   |
+-----------------------------------------+-----------------------------------------+
                                          | StateFlow<StudioUiState> & callbacks
                                          v
+-----------------------------------------------------------------------------------+
|                     Orchestration & ViewModels (MVVM / Unidirectional)            |
|  ExtractionViewModel (primary orchestrator)  |  CloudSyncViewModel (Firestore)    |
+----+--------------------+----------------------+--------------------+-------------+
     |                    |                      |                    |
     v                    v                      v                    v
+-----------+   +-------------------+   +------------------+   +--------------------+
|  Engines  |   |   DSP & Services  |   |   AI & Cloud     |   | Data & Persistence |
|Capability-|   |PcmDspProcessor    |   |AiAudioAssistant  |   |AudioRepository     |
|Prober     |   |AudioEqualizerHelp.|   |AudioAiPreparer   |   |OutputRepository    |
|EngineRtr  |   |PlaybackSpectrumFd.|   |AppCheckInit      |   |SettingsRepository  |
|StreamCopy |   |AudioRecorderCtrl. |   |GoogleAuthHelper  |   |CoverArtManager     |
|WavEngine  |   |SilenceDetector    |   |CloudSyncRepo     |   |AppDatabase (Room)  |
|MuxedAudio |   |VoiceoverDucking   |   +------------------+   |ErrorLogManager/Repo|
|AudioMerge |   |AudioPlaybackSvc   |                          +--------------------+
+-----+-----+   |AudioExtractionSvc |
      |         +-------------------+
      v
+-----------------------------------------------------------------------------------+
|                           Export, Packaging & Utilities                           |
| AudioTagger (ID3/MP4/FLAC/OGG/WAV) | AudiogramVideoExporter (H.264 MP4) | ZipPkgr |
| LocalWifiServer (HTTP :8080-8090)  | StudioBackupManager | RingtoneAssigner | QR  |
+-----------------------------------------------------------------------------------+
```

### Key Architectural Patterns & Boundaries

- **Pattern:** Pragmatic MVVM + Repository + Strategy (`AudioEngine` interface selected by `EngineRouter`).
- **UI Layer (`app/src/main/java/com/example/ui/`):** Stateless/semi-stateful composables receiving state and lambda callbacks from `ExtractionViewModel` (and `CloudSyncViewModel` inside `CloudSyncCard.kt`). Local ephemeral UI state (active detail sub-tab, filter chips, text draft fields, modal dropdowns) stays inside composables.
- **ViewModel / Orchestration Layer (`ExtractionViewModel.kt`, `CloudSyncViewModel.kt`):** Owns `MediaPlayer` playback lifecycle, job cancellation/concurrency (`Semaphore`), undo snapshots, toast emission, confirmation dialogs, and coordination across repositories, services, DSP, and AI.
- **Domain & Engine Layer (`domain/`, `engine/`, `dsp/`, `extractor/`, `naming/`, `text/`):** Pure-Kotlin models (`JobSpec`, `Effects`, `MediaProbe`, `OutputFormat`), hardware probing (`CapabilityProber`), audio demux/decode/encode pipelines, PCM DSP transformations, and `.srt`/`.lrc` codecs.
- **Data & Diagnostics Layer (`data/`, `diagnostics/`, `cloud/`):** Room DB (`AppDatabase` v8), `SettingsRepository` (DataStore), `OutputRepository` (private `files/audio/` + `MediaStore` mirroring), `CoverArtManager` (`files/covers/` + 8 MiB `LruCache`), `CloudSyncRepository`, and `ErrorLogManager` (global `UncaughtExceptionHandler` + privacy-redacted crash ingestion).
- **Entry Points:**
  - `app/src/main/java/com/example/StudioApplication.kt` — `Application.onCreate()` calls `ErrorLogManager.init(this)` (note: `android:name=".StudioApplication"` in `AndroidManifest.xml`).
  - `app/src/main/java/com/example/MainActivity.kt` — `ComponentActivity.onCreate()` calls `configureAppCheck(this, intent)`, `enableEdgeToEdge()`, handles incoming `ACTION_SEND`/`ACTION_SEND_MULTIPLE` share intents and `StudioWidgetProvider` action extras, and hosts `StudioApp(viewModel)`.
  - `app/src/main/java/com/example/widget/StudioWidgetProvider.kt` — Home-screen `AppWidgetProvider` bridging play/pause/next/record taps.

---

## 4. Features (Current)

### 4.1 Media Probing, Queueing & Sample Clip Generation
- **Summary:** Validates user-selected videos/audio files (from Photo Picker, SAF Document Picker, or Android Share Sheet) and generates an offline synthetic test video clip for instant tryout.
- **User-Facing Behavior:** Add multiple files via gallery picker (`PickMultipleVisualMedia`), document browser (`OpenMultipleDocuments` for `video/*` & `audio/*`), external share sheets (`SEND` / `SEND_MULTIPLE`), or 1-tap `Sample Clip`. Queue cards display extracted video frame art, duration, track count, codecs, estimated output size, and swipe-to-dismiss with Undo.
- **Files Involved:** `ui/convert/ConvertScreen.kt`, `ui/convert/ItemSheet.kt`, `data/MediaProber.kt`, `util/SampleVideoGenerator.kt`, `domain/ConversionEstimator.kt`, `MainActivity.kt`, `ui/ExtractionViewModel.kt`.
- **Data / APIs:** `MediaExtractor`, `MediaMetadataRetriever`, `ContentResolver`, `CoverArtManager.extractVideoThumbnail`.
- **Edge Cases & Limitations:** Multi-track selection exposes audio track picking in `ItemSheet.kt`. Corrupt/no-audio files stay marked invalid (`probeError`) with a quick "Remove Invalid" button. `ShareWorkflowMode` defaults to `ASK_EACH_TIME` when shared audio arrives.
- **Status:** ✅ Working (on-device probing/sample generation verified via unit/Robolectric tests; gallery/SAF pickers require runtime device/emulator verification).

### 4.2 On-Device Audio Extraction, Batch Conversion & Merging
- **Summary:** Extracts audio tracks using optimal engine routing (`StreamCopyEngine`, `WavEngine`, `MuxedAudioEngine`) and merges multiple sources with gap/crossfade controls.
- **User-Facing Behavior:** Choose global presets (`MUSIC`, `VOICE`, `PODCAST`, `RINGTONE`, `ORIGINAL`, `LOSSLESS`), quick format chips (`MP3`, `M4A`, `WAV`, `FLAC`, `OGG`, `Original`), per-item trims/metadata/track overrides (`ItemSheet`), review estimates (`ReviewSheet`), and run foreground-service-backed parallel conversion (`AudioExtractionService`) with cancel/retry failed support. Multi-track merge (`MergeSheet`, `AudioMergeEngine`) concatenates queue or library items with configurable silence gaps, crossfades, dynamics compression, and vocal removal.
- **Files Involved:** `engine/EngineRouter.kt`, `engine/CapabilityProber.kt`, `engine/StreamCopyEngine.kt`, `engine/WavEngine.kt`, `engine/MuxedAudioEngine.kt`, `engine/AudioMergeEngine.kt`, `service/AudioExtractionService.kt`, `dsp/PcmDspProcessor.kt`, `naming/NamingEngine.kt`, `data/OutputRepository.kt`, `ui/convert/OptionsSheet.kt`, `ui/convert/ReviewSheet.kt`, `ui/convert/MergeSheet.kt`.
- **Data / APIs:** `MediaCodec`, `MediaExtractor`, `MediaMuxer`, `StatFs`, `MediaStore.Audio.Media`, `POST_NOTIFICATIONS` / `FOREGROUND_SERVICE_DATA_SYNC`.
- **Edge Cases & Limitations:** `MP3`, `FLAC`, and `OGG/Opus` (API 29+) are gated by `CapabilityProber.probe()` and transparently fall back to `M4A/AAC` if the device lacks a native encoder (`EngineRouter.resolveExtension`). `StreamCopyEngine` is bypassed whenever trim, effects, or re-encoding are enabled. Embedded subtitles/timed text are probed via `SubtitleExtractor` when available.
- **Status:** ✅ Working (conversion pipeline & fallbacks implemented; hardware codec behavior varies by OEM device — `⚠️ UNCLEAR — verify` on hardware).

### 4.3 Live Voice Recorder & Auto-Ducking Voiceover Mixer
- **Summary:** Records 44.1 kHz mono microphone voice memos with pause/resume/waveform and mixes voiceovers over background music beds with automatic envelope ducking.
- **User-Facing Behavior:** Request `RECORD_AUDIO` runtime permission, view 32-bar live amplitude meter, pause/resume, name recording, save directly to M4A or WAV, and follow configured `CaptureWorkflowMode` (`SAVE_TO_LIBRARY`, `OPEN_EDITOR`, `ASK_EACH_TIME`). `VoiceoverDuckSheet` selects a voiceover track + music bed track from the library, configures duck depth (dB), bed base gain, threshold, and optional bed looping, and renders a ducked mix.
- **Files Involved:** `dsp/AudioRecorderController.kt`, `ui/components/AudioRecorderSheet.kt`, `dsp/VoiceoverDuckingEngine.kt`, `ui/convert/VoiceoverDuckSheet.kt`, `ui/StudioAppModals.kt`.
- **Data / APIs:** `AudioRecord` (`MediaRecorder.AudioSource.MIC`), `MediaCodec` AAC encoder, `WavWriter`.
- **Edge Cases & Limitations:** Hardware microphone availability & runtime permission flow cannot be tested in headless JVM tests (`⚠️ UNCLEAR — verify` on device).
- **Status:** ✅ Working.

### 4.4 Audio Library, Collections, Playlists & Duplicate Cleaner
- **Summary:** Searchable, sortable, multi-select library with smart filters, playlists with track reordering, collections, and duplicate detection.
- **User-Facing Behavior:** Filter by `All`, `Playlists`, `Voice Memos`, `Long 10m+`, `Recent 7d`, `Favorites`, `Lyrics & Text`, `Duplicates`, dynamic collections, or formats; sort by Newest, Oldest, Title A–Z, Longest, or Largest; tap overflow menu (`Play Next`, `Add to Queue`, `Share`, `Save to Music Folder`, `Delete` with Undo). Multi-select mode enables batch favorite, batch Music export, batch ZIP archive, batch merge, batch tag/collection edit, add-to-playlist, and batch delete.
- **Files Involved:** `ui/library/LibraryScreen.kt`, `ui/library/PlaylistSheets.kt`, `data/AudioRepository.kt`, `data/DuplicateDetector.kt`, `data/Entities.kt`.
- **Data / APIs:** Room (`audio_records`, `playlists`, `playlist_items`).
- **Edge Cases & Limitations:** Playlists support create, rename, delete, add tracks, remove track, and track reordering. Swipe/search + filter chips include an inline `"Reset Filters"` / `"Reset All Filters"` recovery bar when a combination yields zero results.
- **Status:** ✅ Working.

### 4.5 Audio Detail Player, Waveform Scrubber, DSP & Playback Queue
- **Summary:** Full-featured playback workspace with interactive waveform, real-time EQ/compression/FFT spectrum, speed/pitch, A–B looping, sleep timer, lock-screen media controls, and home-screen widget.
- **User-Facing Behavior:** Scrub waveforms with haptic detents and A–B loop/bookmark overlays (`WaveformScrubber`), view 28-band live spectrum (`SpectrumVisualizer` + `PlaybackSpectrumFeed`), control speed (`0.5x–2.0x`) & pitch, toggle 5-band EQ + Bass Boost + Vocal Enhancer (`EqualizerSheet`), enable real-time `DynamicsProcessing` soft-knee compression (API 28+), manage ordered/shuffled playback queue (`PlaybackQueueSheet`) with repeat (`OFF`/`ALL`/`ONE`) and auto-play next, set sleep timer (`SleepTimerDialog`), and control playback via `AudioPlaybackService` (`PlaybackActionReceiver`) notification controls or `StudioWidgetProvider`.
- **Files Involved:** `ui/library/AudioDetailScreen.kt`, `ui/library/DetailPlayerSection.kt`, `ui/library/DetailBookmarksSection.kt`, `ui/components/WaveformScrubber.kt`, `ui/components/SpectrumVisualizer.kt`, `ui/components/EqualizerSheet.kt`, `ui/components/PlaybackQueueSheet.kt`, `ui/components/SleepTimerDialog.kt`, `dsp/AudioEqualizer.kt`, `dsp/PlaybackSpectrumFeed.kt`, `service/AudioPlaybackService.kt`, `widget/StudioWidgetProvider.kt`.
- **Data / APIs:** `MediaPlayer`, `PlaybackParams`, `Equalizer`, `BassBoost`, `DynamicsProcessing` (API 28+), `Visualizer` (if `RECORD_AUDIO` granted; falls back cleanly to `sampleWaveformBands`), `MediaSession`, `AppWidgetManager`.
- **Edge Cases & Limitations:** `Stereo Vocal Remover` cannot run live in `MediaPlayer`; it applies offline during `"Render with Mastering & FX"` (`DetailInfoExportSection.kt`) and is disabled for mono tracks. `Visualizer` live FFT requires `RECORD_AUDIO` already granted; otherwise playback derives smooth multi-band bars from the stored waveform envelope.
- **Status:** ✅ Working (`PlaybackParams` / hardware audioFX exact behavior varies across devices — `⚠️ UNCLEAR — verify` on device).

### 4.6 Trimming, Chapter Detection, Timestamp Bookmarks & FX Baking
- **Summary:** Non-destructive trim preview/save, silence-based & manual chapter splitting, timestamped bookmarks, and offline DSP rendering.
- **User-Facing Behavior:** Audition trim start/end loops (`toggleTrimPreview`), save trimmed copy, detect speech/silence pauses (`SilenceDetector`) or add manual split markers, split track into multiple chapter files, export chapters to `.cue` or `.srt`, add/jump/delete timestamped bookmarks (`DetailBookmarksSection`), or bake active speed/pitch/EQ/compressor/vocal-remover into a new library file (`bakePlaybackEffects`).
- **Files Involved:** `ui/library/DetailTrimChaptersSection.kt`, `ui/library/DetailBookmarksSection.kt`, `dsp/SilenceDetector.kt`, `dsp/PcmDspProcessor.kt`, `data/AudioRecordDao.kt`, `ui/ExtractionViewModel.kt`.
- **Data / APIs:** `PcmDspProcessor`, Room (`audio_bookmarks`).
- **Edge Cases & Limitations:** Trim UI enforces valid ranges; silence thresholds are heuristic in `SilenceDetector`.
- **Status:** ✅ Working.

### 4.7 Lyrics & Transcript Editor + Karaoke View + Subtitle Import/Export
- **Summary:** Synchronized `.lrc` lyrics and `.srt` transcript editor with karaoke tap-to-sync, active-line highlighting, and file import/export.
- **User-Facing Behavior:** Switch between `.srt` transcript and `.lrc` lyrics editors, tap-to-timestamp lines while playing (`KaraokeLyricsView`), tap speech cues, import `.srt`/`.lrc`/`.txt` via SAF, or export `.srt`/`.lrc` documents.
- **Files Involved:** `ui/library/DetailTextAiSection.kt`, `ui/components/KaraokeLyricsView.kt`, `text/LrcCodec.kt`, `text/SrtCodec.kt`, `text/SubtitleExtractor.kt`.
- **Data / APIs:** Storage Access Framework (`OpenDocument` / `CreateDocument`).
- **Edge Cases & Limitations:** Malformed timestamps in imported files rely on best-effort regex parsing in `SrtCodec` / `LrcCodec`.
- **Status:** ✅ Working.

### 4.8 Gemini AI Audio Intelligence (Firebase AI Logic)
- **Summary:** Generates streaming `.srt` transcripts, time-synced `.lrc` lyrics, and structured JSON track insights (summary, title/artist/genre suggestions, up to 8 smart tags, and chapter markers).
- **User-Facing Behavior:** From `DetailTextAiSection` (or batch queued in library), trigger `"AI Transcribe (SRT)"`, `"AI Synced Lyrics (LRC)"`, or `"AI Smart Insights & Chapters"` with live streaming preview, job cancellation, and 1-tap `"Apply Insights"` to update track metadata and split markers.
- **Files Involved:** `ai/AiAudioAssistant.kt`, `ai/AudioAiPreparer.kt`, `firebase/AppCheckInit.kt`, `ui/library/DetailTextAiSection.kt`, `ui/ExtractionViewModel.kt`.
- **Data / APIs:** `com.google.firebase:firebase-ai` (`Firebase.ai.generativeModel`), primary model `gemini-4-hydrogen` (`ThinkingLevel.LOW`, 25s timeout) with failover on transient errors/timeouts to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout). Structured JSON schema enforced via `Schema.obj(...)` with `maxOutputTokens = 8192`.
- **Edge Cases & Limitations:** Tracks `<= 12 min` and `<= 16 MB` in supported formats (`m4a`, `aac`, `mp3`, `wav`, `ogg`, `flac`) are sent inline; longer or oversized tracks are automatically transcoded into 10-minute 16 kHz mono 40 kbps AAC chunks (`MAX_CHUNKS = 18`, max 3 hours). Requires network, Firebase App Check configuration, and active Gemini backend quota (`⚠️ UNCLEAR — verify` live API responses on device).
- **Status:** ✅ Working (requires live device + Firebase project quota to execute end-to-end).

### 4.9 Nano Banana Cover Studio (AI Cover Art Generation & Remixing)
- **Summary:** Generates or remixes 1:1 album cover art from track metadata, style presets, and custom prompts using Gemini/Nano Banana image models.
- **User-Facing Behavior:** Inside `DetailInfoExportSection`, pick a style (`Studio Vinyl`, `Liquid Glass`, `Neon Synth`, `Minimalist`, `Atmospheric`), toggle `"Pro · Gemini 3"` vs `"Fast · 2.1"`, enter optional artwork direction, tap `"Generate Cover Art"` or `"Remix Current Cover with AI"` (uses existing cover bitmap as `ImagePart`), cancel mid-flight if needed, and automatically persist the resulting 768px JPEG and embed it into the audio file tags.
- **Files Involved:** `ai/AiAudioAssistant.kt` (`generateAlbumCoverArt`, `CoverArtStyle`), `data/CoverArtManager.kt` (`persistGeneratedCover`), `export/AudioTagger.kt`, `ui/library/DetailInfoExportSection.kt`, `ui/ExtractionViewModel.kt`.
- **Data / APIs:** `Firebase.ai` with `ResponseModality.IMAGE`, `IMAGE_PRO_MODEL_ID = "gemini-3-pro-image"` and fast/failover model `IMAGE_FAST_MODEL_ID = "gemini-nano-banana-2.1"`, `60_000L` ms timeout per attempt.
- **Edge Cases & Limitations:** `QuotaExceededException` surfaces a message noting Firebase Blaze plan requirement. Requires network + App Check + Blaze/image model quota (`⚠️ UNCLEAR — verify` live image endpoint on device).
- **Status:** ✅ Working (wired end-to-end in UI/ViewModel/Repository; live generation depends on remote Firebase AI Logic quota).

### 4.10 Metadata Tagging, Audiogram Video Export, Sharing, Wi-Fi Transfer & Full ZIP Backup
- **Summary:** Embeds native container tags/artwork and exports tracks as shareable files, MP4 audiograms, ringtones, ZIP bundles, LAN HTTP downloads, or full studio backups.
- **User-Facing Behavior:**
  - **Tag Editor:** Edits Title, Artist, Album, Genre, Collection, and Cover Photo (persisted + written directly into container via `AudioTagger`: RIFF `LIST INFO` for WAV, ID3v2.3 for MP3, iTunes `udta/meta/ilst` atoms for M4A/MP4/AAC, `VorbisComment + PICTURE` for FLAC, `OpusTags/VorbisComment` with Ogg CRC-32 for OGG/Opus).
  - **Audiogram Export:** Hardware H.264 + AAC `.mp4` (`1:1`, `9:16`, `16:9`) up to 3 minutes with artwork, waveform bars, and optional SRT captions (`AudiogramExportSheet`, `AudiogramVideoExporter`).
  - **Share & Transfer:** System share sheet, `.zip` track+lyrics+transcript bundle (`ZipPackager`), Music folder copy (`Music/VideoToAudio/...`), `RingtoneAssigner` (checks `Settings.System.canWrite`), and `LocalWifiServer` HTTP server (`:8080–8090` serving `/`, `/download`, `/bundle.zip` with scannable `QrCodeEncoder` bitmap in `WifiShareDialog`).
  - **Full Backup/Restore:** `StudioBackupManager` exports/restores version-2 ZIP (`studio_manifest.json` + audio files + cover JPEGs + playlists + bookmarks + DataStore settings).
- **Files Involved:** `export/AudioTagger.kt`, `export/AudiogramVideoExporter.kt`, `ui/library/AudiogramExportSheet.kt`, `export/LocalWifiServer.kt`, `ui/components/WifiShareDialog.kt`, `util/QrCodeEncoder.kt`, `export/ZipPackager.kt`, `export/StudioBackupManager.kt`, `export/RingtoneAssigner.kt`.
- **Data / APIs:** `MediaCodec` + `MediaMuxer` + Surface Canvas rendering, `ServerSocket`, `ZipInputStream`/`ZipOutputStream`, `FileProvider`.
- **Edge Cases & Limitations:** `AudiogramVideoExporter` caps length at `180_000L` ms (3 min). `LocalWifiServer` serves plain HTTP on local Wi-Fi without auth/TLS while dialog is open.
- **Status:** ✅ Working.

### 4.11 Cloud Sync & Google Sign-In (Firebase Auth + Firestore)
- **Summary:** Optional per-user cloud sync for studio preferences, track metadata, transcripts/lyrics/AI summaries, playlists, and bookmarks.
- **User-Facing Behavior:** In Settings → `CloudSyncCard`, tap `"Sign in with Google"` (uses Jetpack `CredentialManager` `GetSignInWithGoogleOption`), observe real-time Firestore collection counts, tap `"Sync Library Now"` (bi-directional timestamp-resolved metadata sync + bounded 8-item parallel batches), or `"Sign Out"` (`ClearCredentialStateRequest` + `Firebase.auth.signOut()`).
- **Files Involved:** `ui/settings/CloudSyncCard.kt`, `cloud/GoogleAuthHelper.kt`, `cloud/CloudSyncViewModel.kt`, `cloud/CloudSyncRepository.kt`, `cloud/CloudModels.kt`, `cloud/FirestoreErrorHandler.kt`, `firestore.rules`, `firebase-blueprint.json`.
- **Data / APIs:** Named Firestore database `ai-studio-android-videotoa-bdae1988-924a-451a-83e8-36bee5d892c7` (`firebase_applet_config.xml`), `Firebase.auth`, Credential Manager.
- **Edge Cases & Limitations:** Audio binary files and cover images are intentionally NOT synced to Firebase Storage (metadata/text only). Local sign-in requires valid SHA fingerprint / `default_web_client_id` + Google account on device (`⚠️ UNCLEAR — verify` live OAuth flow on device).
- **Status:** ✅ Working (rules & models verified; live Google Sign-In/Firestore round-trip depends on runtime Google Play Services & SHA config).

### 4.12 Local Crash & Error Diagnostics Suite
- **Summary:** Captures uncaught crashes and non-fatal operational failures locally with privacy scrubbing, cause classification, status triage, and redacted exports.
- **User-Facing Behavior:** Toggle `"Capture Non-Fatal Errors"`, inspect badge count (`DiagnosticsCard`), browse/filter/search captured errors (`ErrorLogSheet`), view redacted stack trace, environment snapshot, `BreadcrumbRecorder` steps, and add user notes (`ErrorLogDetailSheet`), mark Open/Acknowledged/Resolved, copy trace, or export/share redacted JSON, plain text, or diagnostic ZIP.
- **Files Involved:** `diagnostics/ErrorLogManager.kt`, `diagnostics/ErrorLogRepository.kt`, `diagnostics/PrivacyRedactor.kt`, `diagnostics/CauseClassifier.kt`, `diagnostics/BreadcrumbRecorder.kt`, `diagnostics/ErrorLogExporter.kt`, `diagnostics/ErrorLogModels.kt`, `ui/settings/DiagnosticsCard.kt`, `ui/settings/ErrorLogSheet.kt`, `ui/settings/ErrorLogDetailSheet.kt`, `ui/settings/ErrorLogBadges.kt`.
- **Data / APIs:** Room (`error_logs`, capped/pruned at 200 entries), `Thread.setDefaultUncaughtExceptionHandler` staging crash JSONs to `files/diagnostics/pending_crashes/` for ingestion on next launch.
- **Edge Cases & Limitations:** Strictly local; never auto-uploads telemetry.
- **Status:** ✅ Working.

---

## 5. UI / UX

### Screen-by-Screen Inventory

| Screen / Composable | Purpose | Entry Point / Container | Key File(s) |
| :--- | :--- | :--- | :--- |
| **Convert / Studio** | Empty quick-start hero + 3-step onboarding + pre-queue quick format, OR active queue list with swipe-to-dismiss, estimates, and action buttons | Bottom Tab / Nav Rail (`Tab.CONVERT`) | `ui/convert/ConvertScreen.kt` |
| **Library** | Searchable, filterable, sortable library of converted/recorded audio tracks + Playlists view + multi-select batch toolbar | Bottom Tab / Nav Rail (`Tab.LIBRARY`) | `ui/library/LibraryScreen.kt`, `ui/library/PlaylistSheets.kt` |
| **Audio Detail** | 4-tab track workspace: `Player`, `Trim & Chapters`, `Lyrics & Text` (AI/LRC/SRT), `Export & Tags` (Nano Banana Cover Studio, tags, DSP bake, exports) | Track tap (fullscreen on phone/medium; right 55% pane on >=840.dp expanded width) | `ui/library/AudioDetailScreen.kt`, `DetailPlayerSection.kt`, `DetailTrimChaptersSection.kt`, `DetailTextAiSection.kt`, `DetailInfoExportSection.kt`, `DetailBookmarksSection.kt` |
| **Settings** | Appearance/palette + live preview, defaults, cursor-aware naming template + token chips, capture/share workflows, storage & backup, Cloud Sync, Diagnostics, HW codecs, Privacy | Bottom Tab / Nav Rail (`Tab.SETTINGS`) | `ui/settings/SettingsScreen.kt`, `CloudSyncCard.kt`, `DiagnosticsCard.kt` |
| **Modal Bottom Sheets & Dialogs** | Item Editor, Global Options, Pre-Conversion Review, Merge, Audio Recorder, Equalizer, Playback Queue, Voiceover Duck, Audiogram Export, Error Log & Detail, Sleep Timer, Wi-Fi QR Share, Confirmations, Workflow Prompts | Hosted inside `StudioModalSheetsHost` & `StudioDialogsHost` | `ui/StudioAppModals.kt`, `ui/convert/*.kt`, `ui/components/*.kt`, `ui/library/AudiogramExportSheet.kt`, `ui/settings/ErrorLog*.kt` |

### Component Library & Design System

Defined in `ui/components/StudioComponents.kt`, `FloatingTabBar.kt`, `WaveformScrubber.kt`, `SpectrumVisualizer.kt`, `KaraokeLyricsView.kt`, and `ui/theme/Glass.kt`:
- **Surfaces & Layout:** `GroupedCard` (glass or elevated solid `22.dp` card), `StudioAmbientBackground` (dual radial gradient glow behind transparent `Scaffold`, flattened when `reduceTransparency` is enabled), `Modifier.glass(shape, opaque, accentTint, elevated)` (vertical translucency gradient + directional specular rim stroke), `Hairline`, `StudioScreenHeader`.
- **Interactive Controls:** `PrimaryButton` (gradient pill with press-scale spring + long-press haptic), `SecondaryButton`, `TextAction`, `StudioFilterChip` (with optional count pill), `StudioSwitch` (with haptic detent), `StudioProgress`, `AlbumCoverArt` (uses `R.drawable.img_studio_cover` fallback + Coil `AsyncImage`), `SleepTimerChip`, `StudioErrorBanner`, `StudioConfirmDialog`, `SheetDragHandle`, `studioTextFieldColors()`.
- **Custom Artwork Drawables (`app/src/main/res/drawable/`):**
  - `img_hero_studio_wave.jpg` — Hero banner in `ConvertScreen` empty state.
  - `img_empty_library_vinyl.jpg` — Empty state artwork in `LibraryScreen`.
  - `img_detail_placeholder_console.jpg` — Right-pane placeholder in `EmptyDetailPanePlaceholder` on tablets.
  - `img_studio_cover.jpg` — Default track/widget cover art.
  - `ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml`, `ic_aura_logo_1793981655731.jpg` — Adaptive launcher icon assets.

### Color Palette, Typography & Spacing (`Color.kt`, `Type.kt`, `Theme.kt`)

- **Color Palettes (`StudioColors`):**
  - **Light (`LightColors`):** `background = #F6F7FB`, `surface = #CCFFFFFF`, `surfaceElevated = #FFFFFFFF`, `surfaceHighlight = #E9ECF4`, `glass = #DDFDFEFF`, `glassHighlight = #F5FFFFFF`, `glassStroke = #1E0B1220`, `glassSpecularStroke = #E6FFFFFF`, `label = #0B0B0F`, `labelSecondary = #52525B`, `labelTertiary = #71717A`, `separator = #E0E2EC`, `accent = #007AFF` (default Azure), `success = #28CD41`, `warning = #D97706`, `danger = #FF3B30`, `thirdParty = #9333EA`.
  - **Dark (`DarkColors`):** `background = #050508` (near-OLED black), `surface = #CC121218`, `surfaceElevated = #E81B1B24`, `surfaceHighlight = #252530`, `glass = #D814141D`, `glassHighlight = #EE22222E`, `glassStroke = #2BFFFFFF`, `glassSpecularStroke = #58FFFFFF`, `label = #FFFFFF`, `labelSecondary = #B8B8C4`, `labelTertiary = #8C8C9A`, `separator = #2A2A35`, `accent = #0A84FF` (default Azure), `success = #30D158`, `warning = #FF9F0A`, `danger = #FF453A`, `thirdParty = #BF5AF2`.
  - **Selectable Accent Palettes (`StudioAccentPalette`):** `AZURE` (`#007AFF` / `#0A84FF`), `CRIMSON` (`#E11D48` / `#FF375F`), `EMERALD` (`#059669` / `#30D158`), `AMBER` (`#D97706` / `#FF9F0A`), `VIOLET` (`#7C3AED` / `#BF5AF2`), or overridden dynamically by `ArtworkPaletteExtractor` when `dynamicArtworkTint = true` (animated 420ms transition).
- **Typography (`StudioType`, backed by `res/font/*.ttf`):**
  - `StudioDisplayFamily` (`space_grotesk.ttf`): `largeTitle` (31sp Bold, -0.75sp tracking), `title` (21sp SemiBold, -0.4sp tracking).
  - `StudioSansFamily` (`plus_jakarta_sans.ttf`): `headline` (16sp SemiBold), `body` (15sp Normal), `subhead` (14sp Medium), `footnote` (13sp Normal), `caption` (12sp Medium), `sectionLabel` (11sp SemiBold, +0.85sp tracking).
  - `StudioMonoFamily` (`jetbrains_mono.ttf`, `fontFeatureSettings = "tnum"`): `mono` (12sp Normal tabular figures).
- **Shapes & Spacing (`Studio` object):** `screenPadding = 20.dp`, `cardPadding = 16.dp`, `sectionSpacing = 16.dp`, `topHeaderSpacing = 12.dp`, `cardShape = 22.dp`, `sheetShape = 28.dp` top corners, `pill` / `chipShape = 50%`.

### Layout Patterns, Breakpoints & Navigation Model

- **Navigation Model:** 3 primary destinations (`Tab.CONVERT`, `Tab.LIBRARY`, `Tab.SETTINGS`) plus contextual `selectedDetailRecord` and stacked modal sheets/dialogs. Uses `BackHandler` on standalone detail screen and Library selection mode.
- **Responsive Breakpoints (`BoxWithConstraints` in `StudioApp.kt`):**
  - **Compact (`< 600.dp`):** Bottom `FloatingTabBar` + stacked `FloatingMiniPlayerPill` (queue/skip buttons compactly adapt under `< 380.dp`); full-screen detail view; single-column Convert/Library.
  - **Medium (`600.dp <= maxWidth < 840.dp`):** Left glass `StudioNavigationRail` (`96.dp`) replaces bottom tab bar; content constrained to `720.dp`; bottom mini-player pill centered up to `760.dp`.
  - **Expanded (`>= 840.dp`):** Left `StudioNavigationRail` + `contentMaxWidth = 1280.dp`; `ConvertScreen` switches to two-column layout (`1.15f` queue list / `0.85f` format, options, actions); `Library` switches to canonical **List-Detail** (`0.45f` `StudioLibraryPane` / `0.55f` `StudioAudioDetailPane` or `EmptyDetailPanePlaceholder`).
- **Accessibility:** Minimum `48.dp` touch targets (`heightIn(min = 48.dp)`, `.size(48.dp)` on `IconButton`s, `minimumInteractiveComponentSize()`); semantic `Role.Tab` / `Role.Button`, `contentDescription`, `stateDescription` on `WaveformScrubber`; `"Reduce Transparency"` accessibility toggle that also disables motion (`LocalReduceMotion`).
- **Animations & Haptics:** `AnimatedContent` tab/detail fade+vertical slide transitions, `AnimatedVisibility` mini-player slide/fade, `animateColorAsState` / `animateFloatAsState` spring press scales & accent morphing, and `LocalHapticFeedback` (`TextHandleMove` / `LongPress`) on switches, tabs, scrub detents, swipe dismissals, and primary buttons. Respects `LocalReduceMotion`.
- **Overall Look & Feel:** High-craft **iOS-inspired Liquid Glass audio studio** — translucent frosted cards with specular top rim highlights over subtle radial ambient color washes in Pure White or deep OLED Black, paired with tabular monospace telemetry and clean visual hierarchy.

---

## 6. Data & State

### Room Database (`AppDatabase` v8, `video_to_audio_db`, `exportSchema = true`)

1. **`audio_records` (`AudioEntity`):**
   - `id: Long` (PK), `title: String`, `artist: String`, `album: String`, `genre: String`, `year: String`, `albumArtUri: String?`, `originalFileName: String`, `outputFileName: String`, `filePath: String`, `uriString: String`, `format: String`, `bitrateKbps: Int`, `sampleRateHz: Int`, `channels: Int`, `durationMs: Long`, `fileSizeBytes: Long`, `favorite: Boolean`, `timestamp: Long`, `waveformPoints: String` (comma-joined floats), `transcriptText: String`, `lyricsText: String`, `collectionName: String`, `smartTags: String`, `aiSummary: String`, `syncId: String`, `updatedAtMs: Long`.
2. **`audio_bookmarks` (`BookmarkEntity`):**
   - `id: Long` (PK), `recordId: Long` (FK `audio_records.id` `CASCADE`, indexed), `positionMs: Long`, `label: String`, `createdAt: Long`, `syncId: String`.
3. **`playlists` (`PlaylistEntity`):**
   - `id: Long` (PK), `name: String`, `description: String`, `accentHex: String`, `syncId: String`, `createdAtMs: Long`, `updatedAtMs: Long`.
4. **`playlist_items` (`PlaylistTrackCrossRef`):**
   - `id: Long` (PK), `playlistId: Long` (FK `CASCADE`, indexed), `recordId: Long` (FK `CASCADE`, indexed), `sortOrder: Int`; unique index on `(playlistId, recordId)`.
5. **`error_logs` (`ErrorLogEntity`):**
   - `id: Long` (PK), `timestampMs: Long` (idx), `appVersion: String`, `deviceModel: String`, `osVersion: String`, `severity: String` (idx), `likelyCause: String` (idx), `causeReason: String`, `status: String` (idx), `operationTag: String`, `errorTitle: String`, `errorMessage: String`, `stackTrace: String`, `contextSummary: String`, `stepsToReproduce: String`, `userNote: String`.
- Migrations implemented: `3->4`, `4->5`, `5->6`, `6->7`, `7->8`; versions `1..2` fall back to destructive migration.

### DataStore (`studio_settings` in `SettingsRepository.kt`)

Keys persisted: `appearance_mode` (`SYSTEM`/`LIGHT`/`DARK`), `reduce_motion` (Boolean — surfaced in UI as "Reduce Transparency"), `accent_palette` (`StudioAccentPalette`), `dynamic_artwork_tint` (Boolean), `onboarding_dismissed` (Boolean), `last_cloud_sync_ms` (Long), `naming_template` (String, default `{source_name_clean}`), `default_preset` (`MUSIC`), `default_format` (`M4A`), `eq_enabled`, `eq_preset`, `eq_bands` (`"0,0,0,0,0"`), `eq_bass_boost` (`0..1000`), `eq_vocal_enhancer`, `playback_shuffle`, `playback_repeat`, `playback_auto_next`, `capture_workflow_mode` (`CaptureWorkflowMode`), `share_workflow_mode` (`ShareWorkflowMode`), `diagnostics_non_fatal_enabled` (Boolean, default `true`), `last_played_track_id` (Long).

### File & Cache Storage (`OutputRepository.kt`, `CoverArtManager.kt`, `ErrorLogManager.kt`)

- `files/audio/` — Permanent extracted/recorded/merged/trimmed audio files (also mirrored to `MediaStore.Audio.Media` under `Music/VideoToAudio/<Artist>/<Album>/`).
- `files/covers/` — Extracted video frame JPEGs (512px), picked cover JPEGs (512px), and Nano Banana AI covers (768px).
- `files/diagnostics/pending_crashes/` — Crash JSON snapshots written synchronously on uncaught exceptions.
- `cacheDir/{jobs,samples,bundles,ai_prep,audiograms,error_exports}/` — Temporary working files (cleared on demand via "Clear Temporary Cache" for `jobs`/`samples`/`bundles`).
- `SharedPreferences`: `studio_widget_prefs` (widget state) and `com.google.firebase.appcheck.debug.store.<persistenceKey>` (App Check debug secret).

### Cloud Firestore Schema (`firebase-blueprint.json`, `CloudModels.kt`, `firestore.rules`)

All paths under `/users/{userId}/...` on database `ai-studio-android-videotoa-bdae1988-924a-451a-83e8-36bee5d892c7`:
- `/users/{userId}` (`CloudUserProfile`): `userId`, `displayName`, `accentTheme`, `dynamicArtworkTint`, `defaultFormat`, `defaultPreset`, `createdAt`, `updatedAt`.
- `/users/{userId}/tracks/{trackId}` (`CloudTrack`): `userId`, `title`, `artist`, `album`, `genre`, `collectionName`, `format`, `bitrateKbps`, `sampleRateHz`, `channels`, `durationMs`, `fileSizeBytes`, `favorite`, `smartTags` (`<=12`), `aiSummary` (`<=4000`), `transcriptText` (`<=30000`), `lyricsText` (`<=30000`), `outputFileName`, `createdAt`, `updatedAt`.
- `/users/{userId}/playlists/{playlistId}` (`CloudPlaylist`): `userId`, `name`, `description`, `accentHex`, `trackSyncIds` (`<=200`), `createdAt`, `updatedAt`.
- `/users/{userId}/bookmarks/{bookmarkId}` (`CloudBookmark`): `userId`, `trackSyncId`, `positionMs`, `label`, `createdAt`, `updatedAt`.

### Service Calls & State Management

- **Gemini AI (`AiAudioAssistant`):** `Firebase.ai.generativeModel(...)` for `generateContentStream` (SRT), `generateContent` (LRC & JSON insights), and `ResponseModality.IMAGE` (cover art / remix).
- **Local HTTP (`LocalWifiServer`):** `GET /` (landing HTML), `GET /download` (raw audio file), `GET /bundle.zip` (ZIP stream) on port `8080..8090` (falls back to ephemeral `0`).
- **State Holders:**
  - `ExtractionViewModel` exposes `StateFlow<StudioUiState>`, `libraryRecords`, `playlistsWithTracks`, `errorLogs`, `openErrorCount`.
  - `CloudSyncViewModel` exposes `syncStatus: StateFlow<CloudSyncStatus>` and `cloudSnapshot: StateFlow<CloudStreamState<CloudSyncSnapshot>>` (`Loading` / `Success` / `Error`).

### Auth & Permissions (`AndroidManifest.xml`, `GoogleAuthHelper.kt`, `firestore.rules`)

- **Authentication:** Optional Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption` / `GetGoogleIdOption`). Anonymous sign-in is disabled; `firestore.rules` enforces `request.auth != null && request.auth.uid == userId`, immutable `userId`/`createdAt`, strict `hasOnly`/`hasAll` field whitelists, and server-time checks on every collection. Root `/users` listing is denied.
- **Permissions:**
  - Install-time: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`, `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`.
  - Runtime-requested: `RECORD_AUDIO` (voice recorder dialog), `POST_NOTIFICATIONS` (requested before starting extraction on Android 13+ API 33+, continues gracefully if denied). Zero storage permissions needed (`PickVisualMedia` / SAF / `MediaStore`).

---

## 7. How to Run / Build / Test / Deploy

### Prerequisites
- JDK 11+ (Gradle configured with `-Xmx4g` and `org.gradle.toolchains.foojay-resolver-convention` `1.0.0`).
- Android SDK Platform 36 (`compileSdk = 36` minor 1) with `ANDROID_SDK_ROOT` configured in environment (do **not** create `local.properties`).
- For Google Sign-In / Cloud Sync / live Gemini AI on device: `app/google-services.json` (already present for `gen-lang-client-0706414853`), network access, Google Play Services on device/emulator, and Firebase App Check debug token (or release reCAPTCHA key in `res/values/firebase_applet_config.xml`).
- For Firestore rules testing: Node.js + Firebase CLI / Firestore emulator (`⚠️ UNCLEAR — verify`: no `package.json` exists in repo root, so `@firebase/rules-unit-testing` must be available in environment or installed separately).

### Setup & Configuration
1. **Do NOT create `local.properties`** — rely on `ANDROID_SDK_ROOT`.
2. **Do NOT modify `debug.keystore` or `debug.keystore.base64`** or `signingConfigs` in `app/build.gradle.kts`.
3. Optional secrets file: copy `.env.example` to `.env` if setting `FIREBASE_APPCHECK_DEBUG_TOKEN` locally (note: `Secrets` plugin ignores `FIREBASE_APPCHECK_DEBUG_TOKEN` in `BuildConfig`; debug builds also accept it via launch `Intent` extra). No Gemini API key is needed in `.env` because Firebase AI Logic uses project auth + App Check.

### Commands

```bash
# Dev server: N/A (Native Android app; launches in Android Studio or Streaming Emulator via MainActivity)

# Build debug APK (compiles Kotlin with zero warnings)
./gradlew :app:assembleDebug

# Run all JVM unit & Robolectric tests (75 tests across 10 test classes)
./gradlew :app:testDebugUnitTest

# Run Android Lint (static checks)
./gradlew :app:lintDebug

# Run Firestore Security Rules tests (requires Firestore emulator & @firebase/rules-unit-testing)
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

### Deployment Target & Process
- **APK/AAB Build Output:** Debug APK signed with `debugConfig` (`debug.keystore`); release build (`./gradlew :app:bundleRelease` or `assembleRelease`) expects environment variables `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` (`app/build.gradle.kts` lines 28–34). `isMinifyEnabled = false` and `isCrunchPngs = false` in release currently.
- **Firebase Rules Deployment:** `firebase deploy --only firestore:rules` deploys `/firestore.rules` to database `ai-studio-android-videotoa-bdae1988-924a-451a-83e8-36bee5d892c7` configured in `firebase.json`.

---

## 8. Conventions & Code Style

- **File & Package Naming:** Feature-grouped packages under `com.example.*` (`ai`, `cloud`, `data`, `diagnostics`, `domain`, `dsp`, `engine`, `export`, `extractor`, `firebase`, `naming`, `service`, `text`, `ui`, `util`, `widget`). PascalCase Kotlin files; large detail/app screens split into `*Section.kt`, `*Content.kt`, `*Modals.kt`.
- **Variables, Enums & Composables:** `camelCase` properties/functions, `UPPER_SNAKE_CASE` constants/enum entries, `PascalCase` Composables and `data class`/`sealed interface` state models.
- **Compose TestTags:** `snake_case` applied via `Modifier.testTag("...")` on primary buttons, inputs, tabs, chips, switches, and error banners (e.g., `choose_videos_button`, `tab_library`, `generate_ai_cover_button`).
- **Resources (`res/`):** Descriptive `snake_case` IDs in `strings.xml`; `ic_*` for icons, `img_*` for static artwork drawables, `widget_*` for widget layouts/drawables.
- **Accessibility & Touch Targets:** Minimum `48.dp` hit targets on interactive elements; non-null `contentDescription` on meaningful `Image`/`IconButton`.
- **Theming Rule:** Read colors exclusively from `Studio.colors` (never hardcode UI hex colors directly inside screen composables).
- **Secrets Rule:** Never hardcode API keys or secrets; route Firebase calls through `Firebase.ai` / `Firebase.firestore` / `Firebase.auth` + App Check.
- **Git / Branch Conventions:** `⚠️ UNCLEAR — verify` (workspace contains no `.git` directory or `.github` workflows).

---

## 9. Known Issues, TODOs & Tech Debt

### TODO / FIXME / HACK Scan
- `grep -rnIE "TODO|FIXME|HACK|XXX"` across `app/`, `build.gradle.kts`, `settings.gradle.kts`, and `firestore.rules` returned **0 matches**.

### Known Bugs & Rough Edges
1. **`reduceMotion` vs. `reduceTransparency` Conflation (`StudioApp.kt`):** Line 328 passes `reduceMotion = uiState.reduceTransparency` into `StudioTheme`. Even though `SettingsRepository` stores the key as `"reduce_motion"`, Settings only exposes a `"Reduce Transparency"` toggle, so users cannot enable reduced motion without disabling glass translucency (or vice versa).
2. **`AudioRecord` & `Visualizer` Audio Session Limitations (`AudioEqualizer.kt`, `PlaybackSpectrumFeed.kt`):** Real-time `DynamicsProcessing` requires API 28+ (`Build.VERSION_CODES.P`), while `minSdk` is `24`; on API 24–27 devices, the compressor only applies offline during `"Render with Mastering & FX"`. Live FFT capture via `Visualizer` silently degrades to waveform-envelope simulation unless `RECORD_AUDIO` was already granted by opening the recorder.
3. **Plaintext Local Wi-Fi Transfer (`LocalWifiServer.kt`):** Serves HTTP on port `8080–8090` over local Wi-Fi without TLS or PIN authentication while `WifiShareDialog` is open.
4. **Release Minification Disabled (`app/build.gradle.kts`):** `release` buildType has `isMinifyEnabled = false`, inflating APK/AAB size.
5. **Cloud Sync Scope:** Firestore syncs metadata, tags, transcripts, lyrics, playlists, and bookmarks only — extracted audio files and AI/picked cover images remain device-local and do not transfer across devices.
6. **Runtime Hardware / Live Endpoint Behavior (`⚠️ UNCLEAR — verify`):** Actual MediaCodec encoder support across OEMs, Nano Banana image generation latency/Blaze quota behavior (`gemini-3-pro-image` / `gemini-nano-banana-2.1`), and Google Credential Manager account picker require execution on a physical Android device or Play-store-enabled emulator (no ADB/emulator access in build container).
7. **Node.js Rules Test Packaging (`firestore.test.js`):** References `@firebase/rules-unit-testing`, but no root `package.json` is checked into the repository (`⚠️ UNCLEAR — verify` whether installed globally or absent).

### Performance & Code-Quality Tech Debt
- **Oversized ViewModel & Screen Files:**
  - `app/src/main/java/com/example/ui/ExtractionViewModel.kt` is **4,590 lines** (handles conversion orchestration, media playback, EQ, recording, AI jobs, Nano Banana cover art, Wi-Fi server, audiograms, backups, playlists, bookmarks, undo, and widget updates in one class).
  - `app/src/main/java/com/example/ui/convert/ConvertScreen.kt` (**1,472 lines**), `app/src/main/java/com/example/ui/library/LibraryScreen.kt` (**1,443 lines**), and `app/src/main/java/com/example/ui/settings/SettingsScreen.kt` (**1,061 lines**) exceed the ~500-line modularity target.
- **Audiogram Duration Cap & Single-Pass AI Limits:** `AudiogramVideoExporter` caps MP4 export at 3 minutes (`180_000L` ms); `AudioAiPreparer` caps chunked Gemini analysis at 18 × 10 min = 3 hours.
- **Uncached Full-Resolution Bitmap Decode Risk in `ArtworkPaletteExtractor.kt`:** Uses `inSampleSize` downsampling (`<= 96px`), which is fast, though `ExtractionViewModel.refreshDynamicArtworkAccent` launches a coroutine on every track/theme change without debouncing rapid skips.

---

## 10. Open Areas for Improvement

### 🚀 New Feature Ideas
1. **Batch AI Queueing & Background Progress Notification:** Queue multiple library tracks for overnight/sequential Gemini transcription & insights via `WorkManager` rather than `viewModelScope` in `ExtractionViewModel.kt`.
2. **Cloud Media / Cover Backup Option:** Optionally sync generated Nano Banana covers or compressed audio previews via Cloud Storage (paired with updated `firestore.rules`) so synced tracks retain artwork across devices.
3. **Interactive Parametric / 10-Band Visual EQ Curve:** Add a Canvas frequency-response curve editor inside `ui/components/EqualizerSheet.kt` alongside the 5 hardware bands and `DynamicsProcessing` threshold/ratio sliders.
4. **Silence-Aware Auto-Podcast Mastering Preset:** Combine `SilenceDetector` + `VoiceoverDuckingEngine` + `LoudnessNormalizer` into a 1-tap "Clean Podcast" pipeline in `ConvertScreen.kt` / `LibraryScreen.kt`.

### ✨ Existing-Feature Enhancements
5. **Independent `Reduce Transparency` and `Reduce Motion` Settings:** Split `Keys.REDUCE_MOTION` into distinct `reduce_motion` and `reduce_transparency` DataStore keys in `SettingsRepository.kt` and wire both cleanly in `StudioApp.kt` line 328.
6. **PIN Protection & Auto-Expiry for `LocalWifiServer`:** Add an optional 4-digit session PIN query parameter and automatic idle timeout in `export/LocalWifiServer.kt` + `WifiShareDialog.kt`.
7. **AI Cover Gallery History:** Store multiple generated Nano Banana cover variations in `files/covers/` per track so users can A/B compare or revert without re-spending image generation quota.
8. **Configurable Audiogram Theme & Watermark/Caption Styling:** Let users choose gradient presets, bar density, and font size in `AudiogramExportSheet.kt` and `AudiogramVideoExporter.kt`.

### 🎨 UI Polish Opportunities
9. **Modularize Oversized Screens & ViewModel:** Split `ExtractionViewModel.kt` (4,590 lines) into focused controllers/ViewModels (`ConversionController`, `PlaybackController`, `AiCoverAndTextController`, `BackupExportController`) and split `ConvertScreen.kt` / `LibraryScreen.kt` / `SettingsScreen.kt` into sub-composables under `ui/*/`.
10. **Animated Playing Equalizer & Scroll-Aware Header Polish:** Add smooth collapsed mini-header shadow/blur separation in `LibraryScreen` and `AudioDetailScreen` `LazyColumn`s when scrolled.

### 🧭 UX Flow Improvements
11. **Persistent Bottom Playback Bar on Tablet Detail Views:** Surface quick queue/sleep-timer/EQ toggles cleanly in `StudioApp.kt` two-pane `LIBRARY_WIDE` mode without duplicating controls.
12. **In-App Playback Speed & A–B Loop Presets Persistence:** Save per-track or global speed/pitch and A–B loop regions in Room (`AudioEntity` / `BookmarkEntity`) rather than losing them when switching tracks.

### 🐛 Likely Bug Fixes
13. **Debouncing Dynamic Artwork Palette Extraction:** Cancel/debounce rapid consecutive calls to `ArtworkPaletteExtractor.extractAccent` in `ExtractionViewModel.kt` during fast next/previous track skipping.
14. **Pre-Validation of `default_web_client_id` & Firebase App Check Status UI:** Surface clear setup diagnostics inside `CloudSyncCard.kt` and `DetailTextAiSection.kt` when App Check token or Blaze plan quota fails, rather than generic failures.

### ⚡ Performance / Code-Quality Wins
15. **Enable R8 Code Shrinking & Resource Optimization for Release:** Flip `isMinifyEnabled = true` and `isShrinkResources = true` in `app/build.gradle.kts` (adding Keep rules for Room, Firebase models `@Keep`, and `AudiogramVideoExporter` reflection if any), reducing APK/AAB size.
16. **Extract `AudioRepository` Queries for Filtered Library Counts:** Move heavy in-memory list scans in `LibraryScreen.kt` (`filterCounts`, `DuplicateDetector`) onto a `Dispatchers.Default` / `derivedStateOf` pipeline in `ExtractionViewModel` so large libraries (1,000+ tracks) never stutter UI frames.

---

## 11. Quick-Reference Cheat Sheet

| If you want to change... | Look at... |
| :--- | :--- |
| App display name & widget strings | `app/src/main/res/values/strings.xml`, `settings.gradle.kts`, `metadata.json` |
| App icon & custom static illustrations | `app/src/main/res/drawable/ic_launcher_*`, `app/src/main/res/drawable/img_*.jpg`, `app/src/main/res/mipmap-*/` |
| Theme colors, OLED black, glass tint, accent palettes | `app/src/main/java/com/example/ui/theme/Color.kt`, `Theme.kt`, `Glass.kt` |
| Bundled fonts & text styles (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`) | `app/src/main/java/com/example/ui/theme/Type.kt`, `app/src/main/res/font/*.ttf` |
| Adaptive breakpoints, bottom pill bar, nav rail, mini-player | `app/src/main/java/com/example/ui/StudioApp.kt`, `ui/StudioAppContent.kt`, `ui/components/FloatingTabBar.kt` |
| Queue onboarding, quick formats, conversion actions | `app/src/main/java/com/example/ui/convert/ConvertScreen.kt`, `OptionsSheet.kt`, `ItemSheet.kt`, `ReviewSheet.kt` |
| Library filters, search, sorting, playlists, multi-select | `app/src/main/java/com/example/ui/library/LibraryScreen.kt`, `ui/library/PlaylistSheets.kt` |
| Track player, waveform scrubber, A–B loop, chapters, bookmarks | `app/src/main/java/com/example/ui/library/DetailPlayerSection.kt`, `DetailTrimChaptersSection.kt`, `DetailBookmarksSection.kt`, `ui/components/WaveformScrubber.kt` |
| Gemini transcription, LRC lyrics, insights & Nano Banana cover studio | `app/src/main/java/com/example/ai/AiAudioAssistant.kt`, `AudioAiPreparer.kt`, `DetailTextAiSection.kt`, `DetailInfoExportSection.kt` |
| Audio extraction engines & device codec probing | `app/src/main/java/com/example/engine/EngineRouter.kt`, `CapabilityProber.kt`, `StreamCopyEngine.kt`, `WavEngine.kt`, `MuxedAudioEngine.kt`, `AudioMergeEngine.kt` |
| Real-time EQ, DynamicsProcessing, PCM DSP, voice recorder, ducking | `app/src/main/java/com/example/dsp/AudioEqualizer.kt`, `PcmDspProcessor.kt`, `PlaybackSpectrumFeed.kt`, `AudioRecorderController.kt`, `VoiceoverDuckingEngine.kt` |
| Native container metadata tagging (MP3/M4A/FLAC/OGG/WAV) | `app/src/main/java/com/example/export/AudioTagger.kt` |
| Audiogram MP4 export, Wi-Fi HTTP share, ZIP backup/restore | `app/src/main/java/com/example/export/AudiogramVideoExporter.kt`, `LocalWifiServer.kt`, `ZipPackager.kt`, `StudioBackupManager.kt` |
| Room database entities, DAOs, and migrations (currently v8) | `app/src/main/java/com/example/data/Entities.kt`, `AudioRecordDao.kt`, `ErrorLogDao.kt`, `AppDatabase.kt` |
| DataStore preferences & workflow modes | `app/src/main/java/com/example/data/SettingsRepository.kt` |
| Filename templates & sanitization tokens | `app/src/main/java/com/example/naming/NamingEngine.kt`, `Sanitizer.kt` |
| Google Sign-In, Firestore Cloud Sync & security rules | `app/src/main/java/com/example/cloud/*`, `ui/settings/CloudSyncCard.kt`, `firestore.rules`, `firebase-blueprint.json` |
| Crash capture, non-fatal diagnostics, redaction & logs UI | `app/src/main/java/com/example/diagnostics/*`, `ui/settings/DiagnosticsCard.kt`, `ErrorLogSheet.kt` |
| Background services & home-screen widget | `app/src/main/java/com/example/service/AudioPlaybackService.kt`, `AudioExtractionService.kt`, `widget/StudioWidgetProvider.kt` |
| Dependencies, SDK versions & Gradle configuration | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml` |
| Unit & Compose Robolectric tests (75 tests) | `app/src/test/java/com/example/*.kt`, `firestore.test.js` |

---

## How to Use This Document

Read sections 1–6 for context, then jump to section 10 to pick an improvement area.
