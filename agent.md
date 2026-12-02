# Video to Audio Tool (`agent.md`)

Comprehensive technical reference for the **Video to Audio Tool** Android codebase (`com.aistudio.auraextract.kxvqr`), written for an AI agent or engineer onboarding with zero prior context.

---

## 1. Project Overview

### App Identity & Description
- **App Name**: `Video to Audio Tool` (`app/src/main/res/values/strings.xml`, `settings.gradle.kts`, `metadata.json`). `SettingsScreen.kt` renders `BuildConfig.VERSION_NAME` dynamically (`app/build.gradle.kts` sets `versionCode = 1`, `versionName = "1.0"`).
- **One-Line Description**: An Android Jetpack Compose studio for extracting, editing, enhancing, recording, organizing, and sharing audio from video and audio files, with optional Gemini AI analysis and Firebase cloud metadata sync.
- **Long Description**: Users import local videos or audio tracks via Android's Photo Picker, document picker, system Share intents (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`), or an in-app built-in sample generator (`SampleVideoGenerator`), or record directly with the microphone (`AudioRecorderController`). The app probes media tracks (`MediaProber`), estimates output sizes (`ConversionEstimator`), and runs hardware/software `MediaCodec`/`MediaExtractor`/`MediaMuxer` pipelines (`EngineRouter`) with a custom 16-bit PCM DSP chain (`PcmDspProcessor`, `LoudnessNormalizer`, `SilenceDetector`, `VoiceoverDuckingEngine`) to export `MP3`, `M4A`, `WAV`, `FLAC`, `OGG`, or lossless `ORIGINAL` stream-copied audio. Extracted tracks live in a local Room library (`audio_records`, `playlists`, `audio_bookmarks`) and Android `MediaStore`, complete with playback, EQ, A-B looping, bookmarking, chapter slicing, audiogram MP4 rendering, Wi-Fi HTTP/QR sharing, ZIP backup/restore, a home-screen widget, Firebase AI Logic (`gemini-3.8-flash`) transcription/lyrics/insights, and Google Sign-In + Firestore metadata sync.
- **Problem Solved & Target Users**: Eliminates multi-app workflows for podcasters, voiceover creators, musicians, students, and everyday mobile users who need batch video-to-audio extraction, ringtone/clip trimming, voice memo capture + background-music ducking, timed transcripts/lyrics, and local + cloud organization on Android without desktop software.
- **Current Stage**: **Feature-complete MVP / pre-release build** (`versionCode = 1`, `isMinifyEnabled = false`, signed with `debug.keystore` for debug; release signing relies on external `KEYSTORE_PATH` / `STORE_PASSWORD` / `KEY_PASSWORD` env vars; automated UI/instrumented coverage is minimal).

### Repo Layout at a Glance

```text
/
├── app/
│   ├── build.gradle.kts                  # App module Gradle config, dependencies, signing, Secrets plugin
│   ├── google-services.json              # Firebase Android client configuration
│   ├── proguard-rules.pro                # ProGuard/R8 rules (mostly template defaults)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml       # Permissions, Activities, Services, FileProvider, AppWidget
│       │   ├── java/com/example/
│       │   │   ├── ai/                   # Gemini AI assistant & audio pre-transcoding/chunking
│       │   │   ├── cloud/                # Firebase Auth (Credential Manager), Firestore sync, error mapping
│       │   │   ├── data/                 # Room DB/DAO/entities, DataStore settings, MediaProber, repositories
│       │   │   ├── diagnostics/          # Offline crash/error capture, PII redactor, cause classifier, ZIP/JSON/TXT exporter
│       │   │   ├── domain/               # Output formats, presets, JobSpec, MediaProbe, Effects, AppError
│       │   │   ├── dsp/                  # PCM DSP FX, EQ, loudness, silence detection, recorder, spectrum, ducking
│       │   │   ├── engine/               # EngineRouter, CapabilityProber, StreamCopy, Wav, Muxed, AudioMerge
│       │   │   ├── export/               # Audiogram MP4 exporter, ID3/MP4/FLAC/OGG tagger, Wi-Fi server, backup, ZIP, ringtone
│       │   │   ├── extractor/            # Low-level RIFF WAV file writer
│       │   │   ├── firebase/             # Firebase App Check initializer (Debug vs Play/reCAPTCHA)
│       │   │   ├── naming/               # Output filename token engine and sanitizer
│       │   │   ├── service/              # Foreground services for extraction and media playback + bridge
│       │   │   ├── text/                 # SRT/LRC subtitle codecs and embedded video subtitle track extractor
│       │   │   ├── ui/                   # Single-Activity Compose shell, ViewModel, screens, sheets, theme, widgets
│       │   │   ├── util/                 # QR bitmap encoder and synthetic sample MP4 video generator
│       │   │   ├── widget/               # Home screen AppWidgetProvider for playback & quick record
│       │   │   ├── MainActivity.kt       # Edge-to-edge Activity host handling intents and App Check init
│       │   │   └── StudioApplication.kt  # Application entry initializing ErrorLogManager on startup
│       │   └── res/                      # Drawables, bundled TTF fonts, widget XML, backup rules, strings, themes
│       ├── test/java/com/example/        # Local JVM & Robolectric unit tests (JUnit 4 + Kotlin Coroutines Test)
│       └── androidTest/java/com/example/ # Default Android instrumented test stub
├── gradle/
│   └── libs.versions.toml                # Centralized Gradle Version Catalog
├── build.gradle.kts                      # Root Gradle plugin declarations
├── settings.gradle.kts                   # Project name ("Video to Audio Tool") and Maven repos
├── gradle.properties                     # 4 GB JVM heap, parallel/config-cache, AndroidX flags
├── firebase.json                         # Firestore named DB config and local emulator port (8085)
├── firebase-blueprint.json               # Declarative Firestore schema/security blueprint
├── firestore.rules                       # Owner-scoped Firestore validation and access rules
├── firestore.test.js                     # Node.js Firestore rules unit tests against emulator
├── metadata.json                         # AI Studio platform identity and server capability metadata
├── .env.example                          # Template for optional Secrets Gradle Plugin properties
├── debug.keystore / .base64              # Debug signing keystore (must not be modified)
└── Secure_Video_to_Audio_Studio_v2_Blueprint.md  # Earlier v2 architecture blueprint (predates Cloud Sync & AI)
```

---

## 2. Tech Stack

| Category | Technology / Library | Version (from Manifests) | Notes |
|---|---|---|---|
| **Language** | Kotlin | `2.2.10` | Exclusive application language (`app/build.gradle.kts`, `gradle/libs.versions.toml`) |
| **Build System** | Gradle Kotlin DSL / AGP | AGP `9.1.1` | `compileSdk = 36` (minorApiLevel `1`), `minSdk = 24`, `targetSdk = 36`, Java 11 |
| **Compiler Processing** | KSP (`com.google.devtools.ksp`) | `2.3.5` | Used for Room (`androidx-room-compiler`); `moshi-kotlin-codegen` commented out |
| **UI Framework** | Jetpack Compose + Material 3 | Compose BOM `2024.09.00` | Custom `StudioTheme` ("Liquid Glass") layered over M3 `ColorScheme`/`Typography` |
| **Icons & Fonts** | Material Icons Core/Extended + Bundled TTFs | BOM `2024.09.00` | `res/font/plus_jakarta_sans.ttf`, `res/font/jetbrains_mono.ttf` |
| **Image Loading** | Coil Compose (`io.coil-kt:coil-compose`) | `2.7.0` | Album/video thumbnail loading (`AlbumCoverArt`) |
| **Concurrency** | Kotlin Coroutines (`core`, `android`) | `1.10.2` | Structured concurrency, `Flow`, `StateFlow`, `Semaphore(2)` batch execution |
| **State & Lifecycle** | Lifecycle Runtime/ViewModel Compose | `2.8.7` | `AndroidViewModel`, `ViewModel`, `collectAsStateWithLifecycle()` |
| **Navigation** | Custom `StudioUiState` state machine | N/A | `navigation-compose` (`2.8.9`) is commented out in `app/build.gradle.kts` |
| **Local Database** | AndroidX Room (`room-runtime`, `room-ktx`) | `2.7.0` | SQLite DB `"video_to_audio_db"` at schema `version = 7`, `exportSchema = false` |
| **Preferences** | Jetpack DataStore Preferences | `1.1.7` | Store name `"studio_settings"` (`SettingsRepository`) |
| **Media & Audio APIs** | Android SDK Platform APIs | SDK 24–36 | `MediaExtractor`, `MediaCodec`, `MediaMuxer`, `MediaMetadataRetriever`, `MediaPlayer`, `PlaybackParams`, `AudioRecord`, `AudioEffect`/`Equalizer`/`BassBoost`, `MediaStore` |
| **AI / LLM** | Firebase AI Logic (`firebase-ai`) | Firebase BOM `34.17.0` | Calls `Firebase.ai.generativeModel("gemini-3.8-flash")` (no manual API key required) |
| **Cloud Backend & Auth** | Firebase Firestore + Auth + App Check | Firebase BOM `34.17.0` | Named Firestore DB `ai-studio-android-videotoa-bdae1988-924a-451a-83e8-36bee5d892c7`; Google Sign-In via `androidx.credentials` (`1.5.0`) + `googleid` (`1.1.1`) |
| **Unused Deps (Commented)** | Retrofit / OkHttp / Moshi | Retrofit `2.12.0`, OkHttp `4.10.0`, Moshi `1.15.2` | Commented out in `app/build.gradle.kts` to shrink APK size and KSP overhead |
| **Secrets Plugin** | Maps Secrets Gradle Plugin | `2.0.1` | Reads `.env` / `.env.example`; ignores `FIREBASE_APPCHECK_DEBUG_TOKEN` |
| **Testing** | JUnit 4, Robolectric, Coroutines Test, Node Test | JUnit `4.13.2`, Robolectric `4.16.1`, Coroutines `1.10.2`, Espresso `3.7.0` | Node `@firebase/rules-unit-testing` in `firestore.test.js` (`⚠️ UNCLEAR — verify` package.json absent) |
| **Linting / Formatting** | Android Lint (via Gradle/IDE) | AGP `9.1.1` | No custom `ktlint`, `detekt`, `.editorconfig`, or Spotless config detected (`⚠️ UNCLEAR — verify`) |

---

## 3. Architecture

### Module & Data Flow Diagram

```text
+-----------------------------------------------------------------------------------+
|                                  UI Layer (Compose)                               |
|  MainActivity -> StudioApp -> ConvertScreen | LibraryScreen | SettingsScreen      |
|                           |-> AudioDetailScreen (or Split Pane >= 840dp)          |
|                           |-> Sheets/Dialogs (Options, Item, Review, Merge, EQ,   |
|                               Queue, Recorder, Ducking, Audiogram, Wi-Fi, Sleep)  |
+-----------------------------------------+-----------------------------------------+
                                          | StateFlow<StudioUiState> / Actions
                                          v
+-----------------------------------------------------------------------------------+
|                                 ViewModel Layer                                   |
|  ExtractionViewModel (core state, playback, DSP, batch jobs, AI, export, backups) |
|  CloudSyncViewModel  (Google Sign-In state, Firestore listeners, sync orchestration) |
+---------+-----------------+------------------+--------------------+---------------+
          |                 |                  |                    |
          v                 v                  v                    v
+----------------+ +-----------------+ +---------------+ +--------------------------+
|  Data Layer    | |  Engine & DSP   | |  Export & AI  | |   Cloud & Services       |
|                | |                 | |               | |                          |
| AudioRepository| | EngineRouter    | | AudioTagger   | | CloudSyncRepository      |
| OutputRepo     | |  - StreamCopy   | | ZipPackager   | | GoogleAuthHelper         |
| SettingsRepo   | |  - WavEngine    | | StudioBackup  | | AiAudioAssistant         |
| MediaProber    | |  - MuxedAudio   | | LocalWifiSrv  | | AudioAiPreparer          |
| CoverArtMgr    | | AudioMergeEng   | | AudiogramExp  | | AudioExtractionService   |
| DuplicateDet   | | PcmDspProcessor | | RingtoneAsgn  | | AudioPlaybackService     |
| AppDatabase    | | VoiceoverDuck   | | Srt/LrcCodec  | | StudioWidgetProvider     |
+----------------+ +-----------------+ +---------------+ +--------------------------+
          |                 |                  |                    |
          v                 v                  v                    v
   Room + DataStore   MediaCodec / Muxer   Cache / MediaStore   Firebase (Auth/FS/AI)
```

### Key Architectural Patterns
- **Single-Activity MVVM with Unidirectional StateFlow**: `MainActivity` hosts `StudioApp(viewModel)` and forwards `Intent.ACTION_SEND` / `ACTION_SEND_MULTIPLE` and widget intents (`EXTRA_OPEN_RECORDER`). `ExtractionViewModel` exposes `uiState: StateFlow<StudioUiState>`, `libraryRecords: StateFlow<List<AudioEntity>>`, and `playlistsWithTracks: StateFlow<List<PlaylistWithTracks>>`.
- **Manual Constructor / Singleton Dependency Wiring**: No Hilt/Dagger/Koin. `ExtractionViewModel` directly constructs `AppDatabase.getInstance(application)`, repositories, `EngineRouter`, `LocalWifiServer`, `AiAudioAssistant`, `AudioRecorderController`, and `PlaybackSpectrumFeed`. `CloudSyncCard` inside `SettingsScreen` instantiates `CloudSyncViewModel` via Compose `viewModel()`.
- **Routing Strategy Without `navigation-compose`**: Top-level tabs (`Tab.CONVERT`, `Tab.LIBRARY`, `Tab.SETTINGS`), full-screen/split-pane detail view (`selectedDetailRecord: AudioEntity?`), and 12 modal sheets/dialogs are driven purely by boolean/nullable fields on `StudioUiState`. `AudioDetailScreen` intercepts system back via `BackHandler`.
- **Pipeline Routing (`EngineRouter`)**: Automatically routes jobs by format and active FX:
  1. `OutputFormat.ORIGINAL` + no FX + no trim + stream-copyable codec (`aac`, `opus`, `vorbis`, `mp3`, `flac`) $\rightarrow$ `StreamCopyEngine` (demux/remux packets without decoding).
  2. `OutputFormat.WAV` $\rightarrow$ `WavEngine` (decode $\rightarrow$ resample/remix $\rightarrow$ `PcmDspProcessor` $\rightarrow$ `WavWriter`).
  3. `MP3` / `M4A` / `FLAC` / `OGG` (or `ORIGINAL` with active FX/trim) $\rightarrow$ `MuxedAudioEngine` (checks `CapabilityProber`; gracefully falls back `OGG` Opus $\rightarrow$ `M4A` AAC if no device encoder exists; runs two-pass `LoudnessNormalizer` when enabled; writes via `MediaMuxer` or codec output streams).
- **Service Bridge Pattern**: Background foreground services (`AudioExtractionService`, `AudioPlaybackService`) communicate with `ExtractionViewModel` through singleton callback holders (`ExtractionCancelBus`, `PlaybackBridge`) instead of bound AIDL/MediaSession binders.
- **Zero-Trust Cloud Isolation**: Cloud metadata sync is strictly opt-in behind Google Sign-In (`CredentialManager` + `FirebaseAuth`). Firestore security rules enforce `request.auth.uid == userId` and strict field-by-field type/length/timestamp checks on every document.

### Business Logic vs. UI vs. Data Boundaries
- **UI (`com.example.ui.*`)**: Pure Compose screens/sheets rendering `StudioUiState` and forwarding user callbacks. Contains minor UI-side filtering/sorting (e.g., `LibraryScreen`, `AudioDetailScreen`) and shares `CloudSyncCard` state via `CloudSyncViewModel`.
- **Domain & Engines (`com.example.domain`, `engine`, `dsp`, `ai`, `export`, `text`, `naming`)**: Pure Kotlin / Android media logic isolated from Compose. `NamingEngine`, `Sanitizer`, `ConversionEstimator`, `SrtCodec`, `LrcCodec`, `DuplicateDetector`, and parts of `SilenceDetector` are unit-testable on the JVM.
- **Data (`com.example.data`, `com.example.cloud`)**: `AudioRepository` (Room + local file cleanup), `OutputRepository` (staging in `cacheDir`, finalizing to `filesDir/audio` + `MediaStore.Audio.Media`), `SettingsRepository` (DataStore), `MediaProber` (extracts track info, thumbnails via `CoverArtManager`, and subtitle presence via `SubtitleExtractor`), and `CloudSyncRepository` (Firestore CRUD + bidirectional merge).

### Entry Points
- **Application Class**: `app/src/main/java/com/example/StudioApplication.kt` — invokes `ErrorLogManager.init(this)` on startup to register the `Thread.UncaughtExceptionHandler` and ingest any staged crash reports into Room.
- **App Entry**: `app/src/main/java/com/example/MainActivity.kt` (registered as `MAIN`/`LAUNCHER` and `SEND`/`SEND_MULTIPLE` receiver for `video/*` and `audio/*`). Initializes Firebase App Check via `configureAppCheck(this, intent)` before `setContent { StudioApp(...) }`.
- **Root Composable**: `StudioApp` in `app/src/main/java/com/example/ui/StudioApp.kt`.
- **Background Extraction Service**: `app/src/main/java/com/example/service/AudioExtractionService.kt` (`foregroundServiceType="dataSync"`).
- **Background Playback Service**: `app/src/main/java/com/example/service/AudioPlaybackService.kt` (`foregroundServiceType="mediaPlayback"`).
- **Home Widget Receiver**: `app/src/main/java/com/example/widget/StudioWidgetProvider.kt` (`APPWIDGET_UPDATE`, play/pause, next, open recorder).

---

## 4. Features (Current)

| # | Feature | Status | Primary Files |
|---|---|---|---|
| 1 | Media Import & Queue Probing | ✅ Working | `StudioApp.kt`, `ConvertScreen.kt`, `MediaProber.kt`, `SampleVideoGenerator.kt` |
| 2 | Multi-Format Batch Audio Extraction & Presets | ✅ Working | `ExtractionViewModel.kt`, `EngineRouter.kt`, `StreamCopyEngine.kt`, `WavEngine.kt`, `MuxedAudioEngine.kt`, `AudioExtractionService.kt` |
| 3 | Trim, Fade, Noise Gate, EQ, Speed/Pitch & Mastering DSP | ⚠️ Partial | `PcmDspProcessor.kt`, `LoudnessNormalizer.kt`, `AudioEqualizer.kt`, `ItemSheet.kt`, `EqualizerSheet.kt` |
| 4 | Silence Detection, Auto-Chapters & Split-to-Tracks | ✅ Working | `SilenceDetector.kt`, `AudioDetailScreen.kt`, `ExtractionViewModel.kt` |
| 5 | Audio Merge / Concatenation & Voiceover Ducking | ✅ Working | `AudioMergeEngine.kt`, `VoiceoverDuckingEngine.kt`, `MergeSheet.kt`, `VoiceoverDuckSheet.kt` |
| 6 | Live Microphone Voice Recorder & Workflow Prompts | ✅ Working | `AudioRecorderController.kt`, `AudioRecorderSheet.kt`, `StudioApp.kt` |
| 7 | Library Playback, EQ, A-B Loop, Queue, Bookmarks & Sleep Timer | ⚠️ Partial | `AudioDetailScreen.kt`, `PlaybackQueueSheet.kt`, `SleepTimerDialog.kt`, `AudioPlaybackService.kt`, `PlaybackSpectrumFeed.kt` |
| 8 | Playlists, Collections, Metadata Tagging & Cover Art | ✅ Working | `LibraryScreen.kt`, `PlaylistSheets.kt`, `AudioTagger.kt`, `CoverArtManager.kt` |
| 9 | Gemini AI Transcription (SRT), Lyrics (LRC) & Track Insights | ✅ Working | `AiAudioAssistant.kt`, `AudioAiPreparer.kt`, `AudioDetailScreen.kt`, `KaraokeLyricsView.kt` |
| 10 | Audiogram MP4 Video Export | ✅ Working | `AudiogramVideoExporter.kt`, `AudiogramExportSheet.kt` |
| 11 | Wi-Fi Local HTTP & QR Share + Batch ZIP Export | ✅ Working | `LocalWifiServer.kt`, `WifiShareDialog.kt`, `QrCodeEncoder.kt`, `ZipPackager.kt` |
| 12 | Full Backup & Restore (`.vta` ZIP) | ✅ Working | `StudioBackupManager.kt`, `SettingsScreen.kt` |
| 13 | Google Sign-In & Firestore Cloud Sync | ✅ Working | `GoogleAuthHelper.kt`, `CloudSyncRepository.kt`, `CloudSyncViewModel.kt`, `CloudSyncCard.kt`, `firestore.rules` |
| 14 | Ringtone / Alarm Assignment | ✅ Working | `RingtoneAssigner.kt`, `AudioDetailScreen.kt` |
| 15 | Home Screen Player & Quick-Record Widget | ✅ Working | `StudioWidgetProvider.kt`, `MainActivity.kt`, `ExtractionViewModel.kt`, `res/layout/widget_studio_player.xml` |
| 16 | Offline Error Log & Diagnostics | ✅ Working | `diagnostics/*`, `ErrorLogDao.kt`, `DiagnosticsCard.kt`, `ErrorLogSheet.kt`, `ErrorLogDetailSheet.kt` |

---

### Feature Details

#### 4.1 Media Import & Queue Probing
- **Summary**: Imports single or multiple video/audio files into the conversion queue with live codec, bitrate, duration, and thumbnail inspection.
- **User-Facing Behavior**: Users can tap **Pick Videos** (Android Photo Picker `PickMultipleVisualMedia`), **Browse Files** (`OpenMultipleDocuments` accepting `video/*` and `audio/*`), **Load Sample Video** (generates a synthetic 4.2-second 3-tone MP4 via `SampleVideoGenerator`), or share files directly from external apps via Android Share sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`). If external files are shared, `ShareWorkflowMode` lets users choose or auto-route between queueing for conversion vs. importing audio directly to the library.
- **Files / Components**: `MainActivity.kt`, `StudioApp.kt`, `ConvertScreen.kt`, `ExtractionViewModel.kt`, `MediaProber.kt`, `CoverArtManager.kt`, `SampleVideoGenerator.kt`, `SubtitleExtractor.kt`.
- **Data / APIs**: `ActivityResultContracts.PickMultipleVisualMedia`, `OpenMultipleDocuments`, `MediaMetadataRetriever`, `MediaExtractor`, `ContentResolver`.
- **Edge Cases & Limitations**: Re-adding the exact same `Uri` string is deduplicated silently. Photo Picker URIs lack persistent write permissions (`takePersistableUriPermission` is wrapped in `runCatching` and gracefully ignored if unsupported). Video files without audio streams mark `probeError = "This video has no audio track."` and cannot convert.
- **Status**: ✅ Working

#### 4.2 Multi-Format Batch Audio Extraction & Presets
- **Summary**: Converts queued items concurrently in a foreground service to `MP3`, `M4A`, `WAV`, `FLAC`, `OGG`, or stream-copied `ORIGINAL`.
- **User-Facing Behavior**: Users pick a global preset (`Music`, `Voice`, `Podcast`, `Ringtone`, `Original`, `Lossless`), global format/bitrate/sample rate/channels, naming template tokens (`{source_name_clean}`, `{date}`, `{preset}`, etc.), or customize individual queue items via `ItemSheet`. Conversion runs under `AudioExtractionService` with a system progress notification and supports per-item error isolation ("Retry Failed" via `ReviewSheet`).
- **Files / Components**: `ExtractionViewModel.kt`, `OptionsSheet.kt`, `ItemSheet.kt`, `ReviewSheet.kt`, `EngineRouter.kt`, `CapabilityProber.kt`, `StreamCopyEngine.kt`, `WavEngine.kt`, `MuxedAudioEngine.kt`, `OutputRepository.kt`, `NamingEngine.kt`, `AudioExtractionService.kt`, `ConversionEstimator.kt`.
- **Data / APIs**: `MediaCodec`, `MediaExtractor`, `MediaMuxer`, `MediaStore.Audio.Media`, `ForegroundService` (`dataSync`), `Semaphore(2)`.
- **Edge Cases & Limitations**:
  - `StreamCopyEngine` decodes sampled windows across the muxed file (`computeWaveformFromFile`) to extract genuine 64-bar amplitude waveforms, falling back to a flat baseline only if a codec fails to open.
  - Device hardware/software codec availability varies: `MP3` or `FLAC` encoding depends on `MediaCodecList`; `OGG` falls back to `M4A` AAC if no `audio/opus` encoder exists (`MuxedAudioEngine.kt`).
  - Batch toggles `transcribe` and `lyrics` in `OptionsSheet` / `ItemSheet` extract embedded video subtitles via `SubtitleExtractor` first and enqueue real Gemini AI enrichment (`enqueueBatchAiEnrichment`) when no embedded subtitle track is present.
- **Status**: ✅ Working

#### 4.3 Trim, Fade, Noise Gate, EQ, Speed/Pitch & Mastering DSP
- **Summary**: Applies offline PCM effects during extraction or non-destructive "Bake FX" re-rendering, plus real-time playback EQ/BassBoost.
- **User-Facing Behavior**: In `ItemSheet` (pre-conversion) and `AudioDetailScreen` / `EqualizerSheet` (post-conversion), users set trim handles (`startMs`/`endMs`), gain dB (`-12` to `+12` dB), fade-in/out durations, loudness normalization, noise gate/smoothing (`noiseReduction`), silence trimming (`trimSilence`), 5-band EQ + bass boost + vocal enhancer, playback speed (`0.5x–2.0x`) & pitch (`0.5x–2.0x`), dynamics compression, and vocal/center-channel attenuation (`vocalRemover`). On existing library tracks, tapping **Bake FX** renders a new edited file or overwrites via `ExtractionViewModel`.
- **Files / Components**: `PcmDspProcessor.kt`, `LoudnessNormalizer.kt`, `AudioEqualizer.kt`, `EqualizerSheet.kt`, `ItemSheet.kt`, `AudioDetailScreen.kt`, `Models.kt` (`Effects`).
- **Data / APIs**: 16-bit PCM DSP math (`PcmDspProcessor`), Android `android.media.audiofx.Equalizer` & `BassBoost`, `PlaybackParams`.
- **Edge Cases & Limitations**:
  - `AudioEqualizerHelper.attach()` only attaches `Equalizer` and `BassBoost` during live `MediaPlayer` playback; `vocalEnhancer`, `compressDynamics` (`masteringCompress`), and `vocalRemover` (`masteringVocalRemover`) are only processed offline during Bake/Convert/Merge in `PcmDspProcessor`, not heard in real-time preview.
  - `AudioEqualizerHelper` uses Android's hardware audio session `Equalizer` (up to 5 bands, clamped to device `bandLevelRange`), which can silently no-op on emulators or devices lacking audio effect support (`try { ... } catch (_: Exception) {}`).
- **Status**: ⚠️ Partial (live preview lacks vocal enhancer, compressor, and vocal remover)

#### 4.4 Silence Detection, Auto-Chapters & Split-to-Tracks
- **Summary**: Scans audio amplitude to detect silent gaps, proposes chapter markers, trims silence, or splits one track into multiple library files.
- **User-Facing Behavior**: From `AudioDetailScreen`, users can run **Auto-Chapters** (detects silence regions $\ge$ configurable threshold/duration via `SilenceDetector`), manually add/remove split markers at the current playhead, preview chapters, or tap **Split into Tracks** to export each segment into the library.
- **Files / Components**: `SilenceDetector.kt`, `AudioDetailScreen.kt`, `ExtractionViewModel.kt`, `MuxedAudioEngine.kt` / `WavEngine.kt`.
- **Data / APIs**: `MediaExtractor` + `MediaCodec` PCM decode scanning RMS/dBFS envelopes.
- **Edge Cases & Limitations**: Accuracy depends on choosing suitable dBFS silence threshold and minimum silence duration for noisy vs. studio recordings.
- **Status**: ✅ Working

#### 4.5 Audio Merge / Concatenation & Voiceover Ducking
- **Summary**: Joins multiple library tracks into one master file with crossfades, or mixes foreground voiceover over auto-ducked background music.
- **User-Facing Behavior**: From `ConvertScreen` or `LibraryScreen` (multi-select), users open `MergeSheet` to reorder tracks, set crossfade (`0–3000 ms`), normalize loudness, bake EQ/FX, and render a merged track. Separately, `VoiceoverDuckSheet` mixes a selected foreground voice track and background music track with configurable ducking attenuation (dB), attack/release times, and sensitivity threshold.
- **Files / Components**: `AudioMergeEngine.kt`, `VoiceoverDuckingEngine.kt`, `MergeSheet.kt`, `VoiceoverDuckSheet.kt`, `ExtractionViewModel.kt`.
- **Data / APIs**: Multi-input `MediaExtractor`/`MediaCodec` decode $\rightarrow$ linear PCM resampling/mixing $\rightarrow$ `PcmDspProcessor` $\rightarrow$ encoder/muxer.
- **Edge Cases & Limitations**: Long merges decode full PCM streams sequentially/interleaved, which can be CPU-intensive on lower-end devices.
- **Status**: ✅ Working

#### 4.6 Live Microphone Voice Recorder & Workflow Prompts
- **Summary**: Records live microphone audio with real-time RMS metering directly into the library or conversion queue.
- **User-Facing Behavior**: Accessible via the Studio record FAB/pill, widget quick-record shortcut, or `AudioRecorderSheet`. Requests `Manifest.permission.RECORD_AUDIO` at runtime, captures 44.1 kHz mono PCM via `AudioRecord`, encodes to `M4A` AAC (or `WAV` fallback), displays live timer and waveform meter, and applies `CaptureWorkflowMode` (`Save to Library`, `Open Editor`, or `Ask Each Time` prompt offering Save / Edit / Add to Queue).
- **Files / Components**: `AudioRecorderController.kt`, `AudioRecorderSheet.kt`, `StudioApp.kt`, `ExtractionViewModel.kt`, `SettingsRepository.kt`.
- **Data / APIs**: `android.media.AudioRecord`, `MediaCodec` AAC encoder, `MediaMuxer`, `MediaStore`.
- **Edge Cases & Limitations**: Uses `MediaRecorder.AudioSource.VOICE_RECOGNITION` fallback/standard mic capture; requires `RECORD_AUDIO` permission grant.
- **Status**: ✅ Working

#### 4.7 Library Playback, EQ, A-B Loop, Queue, Bookmarks & Sleep Timer
- **Summary**: Full-featured local audio player with waveform scrubbing, spectrum visualizer, queue reordering, A-B loop, bookmarks, and sleep timer.
- **User-Facing Behavior**: Tapping any track plays via `MediaPlayer` + `AudioPlaybackService` notification (`Play/Pause`, `Previous`, `Next`, `Stop`). Users can scrub `WaveformScrubber`, toggle shuffle (`isShuffleEnabled`), repeat (`OFF`/`ALL`/`ONE`), auto-play next, manage the queue (`PlaybackQueueSheet` with move up/down and jump), adjust speed/pitch (`0.5x–2.0x`), set A-B loop points, add timestamped bookmarks (`BookmarkEntity`), or start a countdown `SleepTimerDialog` (`5–90 min`).
- **Files / Components**: `ExtractionViewModel.kt`, `AudioDetailScreen.kt`, `WaveformScrubber.kt`, `SpectrumVisualizer.kt`, `PlaybackSpectrumFeed.kt`, `PlaybackQueueSheet.kt`, `SleepTimerDialog.kt`, `AudioPlaybackService.kt`, `StudioApp.kt` (mini-player bar).
- **Data / APIs**: `android.media.MediaPlayer`, `PlaybackParams`, `PlaybackSpectrumFeed` (deterministic amplitude/phase envelope derived from `waveformList` + playback progress when playing), `ForegroundService` (`mediaPlayback`).
- **Edge Cases & Limitations**:
  - `PlaybackSpectrumFeed` synthesizes animated 18-band visuals from stored waveform peaks rather than Android `Visualizer` FFT capture (avoids extra `RECORD_AUDIO` dependency for playback visualization).
  - Playback `Equalizer` does not apply `vocalEnhancer`, `compressDynamics`, or `vocalRemover` in real time.
- **Status**: ⚠️ Partial

#### 4.8 Playlists, Collections, Metadata Tagging & Cover Art
- **Summary**: Organizes tracks into custom playlists and collections, edits ID3/MP4 tags and cover artwork, and detects duplicate files.
- **User-Facing Behavior**: `LibraryScreen` offers search (matches title, filename, artist, album, collection, or smart tags), filter chips (Favorites, Format, Smart Tags, Playlists), batch selection (batch delete, batch tag edit, batch collection assignment, batch merge, batch ZIP share), playlist creation/renaming/deleting/reordering (`PlaylistSheets.kt`), duplicate scanning (`DuplicateDetector` by filename/size/duration similarity), and single-track metadata + custom cover-art picking via `AudioDetailScreen`.
- **Files / Components**: `LibraryScreen.kt`, `PlaylistSheets.kt`, `AudioDetailScreen.kt`, `AudioTagger.kt`, `CoverArtManager.kt`, `DuplicateDetector.kt`, `AudioRepository.kt`, `AudioRecordDao.kt`.
- **Data / APIs**: Room (`playlists`, `playlist_items`, `audio_records`), Android Photo Picker for cover images, `AudioTagger`.
- **Edge Cases & Limitations**:
  - `AudioTagger.writeTags()` writes embedded file metadata across `wav` (RIFF `LIST/INFO`), `mp3` (ID3v2.3 `TIT2`/`TPE1`/`TALB`/`TCON`/`TYER`/`APIC`), `m4a`/`mp4`/`aac` (MP4 `moov/udta/meta/ilst` atoms with `stco`/`co64` offset shifting), `flac` (`VORBIS_COMMENT` block 4 + `METADATA_BLOCK_PICTURE` block 6), and `ogg`/`opus` (`OpusTags` / `\x03vorbis` VorbisComment + base64 `METADATA_BLOCK_PICTURE` with Ogg page resequencing and Ogg CRC-32 calculation).
  - `AppDatabase.kt:13` registers `NamingPresetEntity` (`naming_presets`), which is an unused legacy table with no DAO queries.
- **Status**: ✅ Working

#### 4.9 Gemini AI Transcription (SRT), Lyrics (LRC) & Track Insights
- **Summary**: Uses Firebase AI Logic (`gemini-3.8-flash`) to generate streaming SRT transcripts, synced LRC lyrics, executive summaries, smart tags, and chapter markers.
- **User-Facing Behavior**: Inside `AudioDetailScreen`, users can trigger **AI Transcribe (SRT)** (streams live tokens into `aiStreamingTranscript`, then parses via `SrtCodec`), **AI Synced Lyrics (LRC)** (`LrcCodec`, rendered in interactive tap-to-seek `KaraokeLyricsView`), or **AI Insights** (populates `aiSummary`, `smartTags`, and `ChapterMarker`s). Users can also import/export `.srt`/`.lrc`/`.txt` files manually or tap-to-sync lyrics timestamps.
- **Files / Components**: `AiAudioAssistant.kt`, `AudioAiPreparer.kt`, `AudioDetailScreen.kt`, `KaraokeLyricsView.kt`, `SrtCodec.kt`, `LrcCodec.kt`, `ExtractionViewModel.kt`, `AppCheckInit.kt`.
- **Data / APIs**: `com.google.firebase.ai.Firebase.ai.generativeModel("gemini-3.8-flash")`, Firebase App Check (`DebugAppCheckProviderFactory` in debug builds; `RecaptchaAppCheckProviderFactory` using `R.string.recaptcha_site_key` in release builds via `AppCheckInit.kt`). Inline `audio/*` bytes uploaded after `AudioAiPreparer`.
- **Edge Cases & Limitations**:
  - `AudioAiPreparer` enforces a hard **16 MB** inline payload cap (`MAX_INLINE_BYTES`) and caps transcoded previews at **12 minutes** (`PREVIEW_TARGET_DURATION_US`, 16 kHz mono 40 kbps AAC). Longer recordings or huge WAVs only get their first ~12 minutes analyzed/transcribed.
  - `AiAudioAssistant` applies a `60_000L` ms timeout per request; requires network access and valid Firebase AI Logic + App Check provisioning.
  - **Runtime Verification**: Live Gemini API execution has not been verified on a real device/emulator in this environment (`⚠️ UNCLEAR — verify`).
- **Status**: ✅ Working

#### 4.10 Audiogram MP4 Video Export
- **Summary**: Renders shareable 1080p vertical (`9:16`), square (`1:1`), or landscape (`16:9`) MP4 videos with cover art, animated waveform bars, and timed caption/lyric overlays.
- **User-Facing Behavior**: Opened from `AudioDetailScreen` (`AudiogramExportSheet`), users choose aspect ratio (`SQUARE_1_1`, `PORTRAIT_9_16`, `LANDSCAPE_16_9`), accent color, subtitle overlay toggle (`includeCaptions`), and export an `.mp4` saved to `cacheDir/audiograms/` with direct system share intent support.
- **Files / Components**: `AudiogramVideoExporter.kt`, `AudiogramExportSheet.kt`, `ExtractionViewModel.kt`.
- **Data / APIs**: `MediaCodec` (`video/avc` H.264 @ 30 fps via `Canvas` surface input) + `MediaMuxer` muxing original/transcoded audio track.
- **Edge Cases & Limitations**: Hard-capped at **3 minutes** (`MAX_DURATION_MS = 180_000L`) to avoid excessive render times and memory pressure. Exports go to `cacheDir/audiograms/` rather than automatically publishing to `MediaStore.Video` unless shared/saved by the user.
- **Status**: ✅ Working

#### 4.11 Wi-Fi Local HTTP & QR Share + Batch ZIP Export
- **Summary**: Serves a single track or full library ZIP bundle over local Wi-Fi HTTP with a scannable QR code.
- **User-Facing Behavior**: Tapping **Wi-Fi Share** on a track or library opens `WifiShareDialog` displaying the LAN URL (`http://<ip>:8080/...`) and a generated QR code (`QrCodeEncoder`). Opening the URL in any browser on the same network streams/downloads the track (`/` HTML landing page + `/audio` download) or `/bundle.zip` (`ZipPackager`).
- **Files / Components**: `LocalWifiServer.kt`, `WifiShareDialog.kt`, `QrCodeEncoder.kt`, `ZipPackager.kt`, `ExtractionViewModel.kt`.
- **Data / APIs**: `java.net.ServerSocket`, `WifiManager` / `NetworkInterface` IP resolution, `java.util.zip.ZipOutputStream`.
- **Edge Cases & Limitations**: Tries ports `8080..8090` with ephemeral `0` fallback (`bindAvailableSocket`), serving unencrypted HTTP on the local LAN subnet via suspend coroutine client handlers.
- **Status**: ✅ Working

#### 4.12 Full Backup & Restore (`.vta` ZIP)
- **Summary**: Exports and restores local audio files, Room records, bookmarks, playlists, cover art (`file://` & `content://`), and all `SettingsRepository` preferences in a single `.vta` archive.
- **User-Facing Behavior**: In `SettingsScreen`, users tap **Export Studio Backup** (writes `.vta` archive via `CreateDocument`) or **Restore Backup** (reads `.vta` archive via `OpenDocument`, deduplicating or restoring tracks, playlists, bookmarks, cover files, and DataStore settings).
- **Files / Components**: `StudioBackupManager.kt`, `SettingsScreen.kt`, `ExtractionViewModel.kt`.
- **Data / APIs**: `ZipOutputStream` / `ZipInputStream`, `org.json` / string serialization, `ContentResolver`, Room DAO, `SettingsRepository`.
- **Edge Cases & Limitations**: Version 2 manifests include EQ, playback shuffle/repeat/auto-next, `reduceMotion`, and workflow modes while remaining backwards-compatible when restoring older v1 archives.
- **Status**: ✅ Working

#### 4.13 Google Sign-In & Firestore Cloud Sync
- **Summary**: Authenticates users with Google (`CredentialManager`) and syncs user profile, track metadata, transcripts/insights, playlists, and bookmarks with Firestore.
- **User-Facing Behavior**: In `SettingsScreen` (`CloudSyncCard`), users sign in with Google, view live sync status, trigger manual **Sync Now** (pushes all local records/playlists/bookmarks/profile and pulls remote changes), or sign out / switch accounts.
- **Files / Components**: `CloudSyncCard.kt`, `CloudSyncViewModel.kt`, `CloudSyncRepository.kt`, `CloudModels.kt`, `GoogleAuthHelper.kt`, `FirestoreErrorHandler.kt`, `firestore.rules`, `firebase-blueprint.json`.
- **Data / APIs**: Jetpack `CredentialManager` (`GetSignInWithGoogleOption` using `default_web_client_id`), `FirebaseAuth`, `FirebaseFirestore` (database `"ai-studio-android-videotoa-bdae1988-924a-451a-83e8-36bee5d892c7"`).
- **Edge Cases & Limitations**: Syncs **metadata, AI text, playlists, and bookmarks only**—raw audio/cover binary files remain local (no Firebase Storage bucket). Uses last-write-wins timestamp comparison (`updatedAtMs`). Firestore rules enforce strict length limits (e.g., `transcriptText` & `lyricsText` $\le 30,000$ chars, `smartTags` $\le 12$ items, `trackSyncIds` $\le 200$ items). Live Google Sign-In/Firestore sync has not been tested on a physical emulator here (`⚠️ UNCLEAR — verify`).
- **Status**: ✅ Working

#### 4.14 Ringtone / Alarm Assignment
- **Summary**: Exports a track to `MediaStore` ringtones/notifications/alarms and launches Android's `RingtoneManager` / system settings picker.
- **User-Facing Behavior**: Inside `AudioDetailScreen`, users can tap **Set as Ringtone / Alarm / Notification** (`RingtoneAssigner`).
- **Files / Components**: `RingtoneAssigner.kt`, `AudioDetailScreen.kt`, `ExtractionViewModel.kt`.
- **Data / APIs**: `MediaStore.Audio.Media` (`IS_RINGTONE`, `IS_NOTIFICATION`, `IS_ALARM`), `RingtoneManager`, `Settings.System.canWrite` / `ACTION_MANAGE_WRITE_SETTINGS`.
- **Edge Cases & Limitations**: Android 6+ requires `WRITE_SETTINGS` permission or user confirmation through Android's system ringtone/settings UI depending on OEM behavior.
- **Status**: ✅ Working

#### 4.15 Home Screen Player & Quick-Record Widget
- **Summary**: Android `AppWidgetProvider` showing current or last-played track info with Play/Pause, Next, and Quick Record controls.
- **User-Facing Behavior**: Placed on the Android home screen (`4x2` min size `250dp x 110dp`, resizable), displays the active or last-played track title/subtitle, play/pause toggle, skip next button, and a **Record** pill that opens the app into `AudioRecorderSheet`.
- **Files / Components**: `StudioWidgetProvider.kt`, `MainActivity.kt`, `ExtractionViewModel.kt`, `SettingsRepository.kt`, `res/layout/widget_studio_player.xml`, `res/xml/studio_widget_info.xml`, `res/drawable/widget_*.xml`.
- **Data / APIs**: `AppWidgetProvider`, `RemoteViews`, `PendingIntent`, `PlaybackBridge`, `SettingsRepository.lastPlayedTrackId`.
- **Edge Cases & Limitations**: `ACTION_PLAY_PAUSE` and `ACTION_NEXT` invoke `PlaybackBridge.onPlayPause` / `onNext` when active (even if idle, resuming `last_played_track_id`). If the app process was killed, tapping Play/Next launches `MainActivity` with `EXTRA_WIDGET_ACTION` (`play_pause` / `next`), and `ExtractionViewModel.requestWidgetPlaybackAction()` waits for Room + `last_played_track_id` to load before resuming or advancing playback automatically.
- **Status**: ✅ Working

#### 4.16 Offline Error Log & Diagnostics
- **Summary**: Automatically captures uncaught crashes and non-fatal operational errors locally with PII scrubbing, cause classification, reproduction breadcrumbs, triage statuses, and redacted exports.
- **User-Facing Behavior**: Accessed under **Settings $\rightarrow$ Diagnostics (`DiagnosticsCard`)**, users toggle **Capture Non-Fatal Errors** (default `true`) or tap **Open Error Log** (`ErrorLogSheet`). Users can search, filter by status (`Open`, `Acknowledged`, `Resolved`), severity (`Fatal`, `Error`, `Warning`, `Info`), or likely cause (`App`, `Device`, `Network`, `Third-Party`, `Unknown`), inspect full metadata/cause rationale/breadcrumbs/stack trace (`ErrorLogDetailSheet`), attach reproduction notes, update statuses, clear resolved or all logs, and export or share via Android `FileProvider` or SAF (`CreateDocument`) in redacted `.json`, `.txt`, or `.zip` bundle formats (`ErrorLogExporter`).
- **Files / Components**: `StudioApplication.kt`, `ErrorLogManager.kt`, `ErrorLogRepository.kt`, `PrivacyRedactor.kt`, `CauseClassifier.kt`, `BreadcrumbRecorder.kt`, `ErrorLogExporter.kt`, `ErrorLogDao.kt`, `DiagnosticsCard.kt`, `ErrorLogSheet.kt`, `ErrorLogDetailSheet.kt`, `ErrorLogBadges.kt`.
- **Data / APIs**: `Thread.UncaughtExceptionHandler` staging synchronous JSON files in `filesDir/diagnostics/pending_crashes/`, Room `error_logs` table (rolling retention cap of 200 entries), `FileProvider`, `ActivityResultContracts.CreateDocument`, `Intent.ACTION_SEND`.
- **Edge Cases & Limitations**: Strictly local and offline—never synced to Firestore, never uploaded to Gemini AI, and excluded from `.vta` studio backups.
- **Status**: ✅ Working

---

## 5. UI / UX

### Screen-by-Screen Inventory

| Screen / Sheet / Dialog | File Path | Purpose & Key Elements |
|---|---|---|
| **Root Shell (`StudioApp`)** | `ui/StudioApp.kt` | Responsive `Scaffold`, background gradient, `FloatingTabBar` / `StudioNavigationRail`, sticky `MiniPlayerBar`, `SnackbarHost` (Undo), global workflow & confirmation dialogs |
| **Convert Tab (`ConvertScreen`)** | `ui/convert/ConvertScreen.kt` | Onboarding hero banner (`img_studio_cover.jpg`), Pick Videos / Browse Files / Sample / Record triggers, queued media cards with format/FX/preset summary, batch conversion progress & cancel |
| **Global Options Sheet (`OptionsSheet`)** | `ui/convert/OptionsSheet.kt` | Batch preset selector, output format, bitrate/sample rate/channels, naming template builder + live preview, fade/normalize/silence/noise/transcribe/lyrics toggles |
| **Per-Item Sheet (`ItemSheet`)** | `ui/convert/ItemSheet.kt` | Single-item format/track/trim/fade/gain/EQ/speed/pitch/mastering overrides + size estimator |
| **Conversion Review Sheet (`ReviewSheet`)** | `ui/convert/ReviewSheet.kt` | Post-batch summary of completed vs. failed items with per-error details and "Retry Failed" action |
| **Merge Sheet (`MergeSheet`)** | `ui/convert/MergeSheet.kt` | Multi-track queue reordering, crossfade duration slider, normalize/bake FX switches, render merged file |
| **Voiceover Ducking Sheet (`VoiceoverDuckSheet`)** | `ui/convert/VoiceoverDuckSheet.kt` | Pick foreground voice + background music tracks, duck level (dB), threshold, attack/release sliders |
| **Library Tab (`LibraryScreen`)** | `ui/library/LibraryScreen.kt` | Search bar, smart-tag / format / favorites / playlists filters, batch multi-select toolbar, track cards, storage header, Wi-Fi & ZIP export actions |
| **Playlist Sheets (`PlaylistSheets`)** | `ui/library/PlaylistSheets.kt` | Create/edit playlist dialog, playlist detail/reorder sheet, add-tracks-to-playlist picker |
| **Track Detail & Player (`AudioDetailScreen`)** | `ui/library/AudioDetailScreen.kt` | Cover art (`AlbumCoverArt`), `WaveformScrubber`, `SpectrumVisualizer`, transport + speed/pitch + A-B loop, Bookmarks, Auto-Chapters/Split, Bake FX, `KaraokeLyricsView` + AI Transcribe/Lyrics/Insights, ID3 tag editor, Export/Ringtone/Share/Audiogram |
| **Audiogram Export Sheet (`AudiogramExportSheet`)** | `ui/library/AudiogramExportSheet.kt` | Aspect ratio picker (`1:1`, `9:16`, `16:9`), caption toggle, accent swatch, live render progress, share button |
| **Settings Tab (`SettingsScreen`)** | `ui/settings/SettingsScreen.kt` | Appearance mode (`System`/`Light`/`Dark`), `StudioAccentPalette` selector, Dynamic Artwork Tint toggle, Reduce Motion/Transparency toggle, default preset/format/naming, Capture & Share workflow modes, `CloudSyncCard`, `DiagnosticsCard`, Backup/Restore `.vta`, Cache cleaner, `StorageStats` |
| **Diagnostics Card (`DiagnosticsCard`)** | `ui/settings/DiagnosticsCard.kt` | Open-issue badge (`All Clear` / `N Open`), rolling cap indicator (`N / 200`), non-fatal capture toggle, and **Open Error Log** trigger |
| **Error Log Sheet (`ErrorLogSheet`)** | `ui/settings/ErrorLogSheet.kt`, `ErrorLogDetailSheet.kt`, `ErrorLogBadges.kt` | Search, status/severity/cause filter chips, log cards, Ack All, Clear Resolved/All, detail inspector with status switcher & breadcrumbs, and JSON/TXT/ZIP export/share dialog |
| **Cloud Sync Card (`CloudSyncCard`)** | `ui/settings/CloudSyncCard.kt` | Google Sign-In button (`CredentialManager`), user email/UID status, Sync Now button, last sync timestamp, Sign Out |
| **Equalizer Sheet (`EqualizerSheet`)** | `ui/components/EqualizerSheet.kt` | 5-band vertical EQ sliders (`-12..+12 dB`), EQ presets (`Flat`, `Bass Boost`, `Vocal`, `Acoustic`, `Club`, `Rock`), Bass Boost slider, Vocal Enhancer toggle |
| **Playback Queue Sheet (`PlaybackQueueSheet`)** | `ui/components/PlaybackQueueSheet.kt` | Active queue list, reorder up/down buttons, remove/jump to track, shuffle/repeat status |
| **Voice Recorder Sheet (`AudioRecorderSheet`)** | `ui/components/AudioRecorderSheet.kt` | Live recording timer, pulsing dB meter, Record / Stop / Cancel controls, `RECORD_AUDIO` permission handling |
| **Wi-Fi Share Dialog (`WifiShareDialog`)** | `ui/components/WifiShareDialog.kt` | Local HTTP URL display, copy button, QR code graphic (`QrCodeEncoder`), server lifecycle indicator |
| **Sleep Timer Dialog (`SleepTimerDialog`)** | `ui/components/SleepTimerDialog.kt` | Preset durations (`5`, `15`, `30`, `45`, `60`, `90` min) and cancel timer button |

### Design System, Tokens & Visual Style
- **Overall Look & Feel**: Clean, minimalist, tactile audio-studio aesthetic ("Liquid Glass") with OLED true-black dark mode, generous spacing (`20.dp` screen margin, `16.dp` section/card padding), pill buttons, hairline `0.75.dp` borders (`Modifier.glass`), and subtle glowing accent tints (`StudioTheme`).
- **Component Library (`StudioComponents.kt`, `Glass.kt`, `FloatingTabBar.kt`)**: Custom M3-backed primitives: `GroupedCard`, `StudioListRow`, `StudioButton`, `StudioTintedButton`, `StudioTextField`, `StudioPillChip`, `StudioSwitch`, `StudioSlider`, `StudioProgress`, `StudioConfirmDialog`, `AlbumCoverArt`, `FloatingTabBar`, `StudioNavigationRail`.
- **Color Palette (`ui/theme/Color.kt`)**:
  - **Light Mode**: Background `#FFFFFF`, Surface `#F5F5F7`, Elevated `#FFFFFF`, Highlight `#E6E6EC`, Glass `#EEFFFFFF`, Glass Stroke `#22000000`, Label `#0B0B0F`, Secondary `#52525B`, Tertiary `#767680`, Separator `#E2E2E8`, Success `#28CD41`, Warning `#D97706`, Danger `#FF3B30`.
  - **Dark Mode**: Background `#000000`, Surface `#111114`, Elevated `#1A1A1F`, Highlight `#26262E`, Glass `#E8141418`, Glass Stroke `#33FFFFFF`, Label `#FFFFFF`, Secondary `#B8B8C2`, Tertiary `#8E8E98`, Separator `#2C2C35`, Success `#30D158`, Warning `#FF9F0A`, Danger `#FF453A`.
  - **Accent Palettes (`StudioAccentPalette`)**:
    - `AZURE` (`#007AFF` / `#0A84FF`)
    - `CRIMSON` (`#E11D48` / `#FF375F`)
    - `EMERALD` (`#059669` / `#30D158`)
    - `AMBER` (`#D97706` / `#FF9F0A`)
    - `VIOLET` (`#7C3AED` / `#BF5AF2`)
    - Optional dynamic override extracted from current playing track's album art via `ArtworkPaletteExtractor` (animated over `420 ms`, or `0 ms` when `reduceTransparency` / reduce-motion is enabled).
- **Typography (`ui/theme/Type.kt`)**:
  - Sans (`plus_jakarta_sans.ttf`): `largeTitle` (`31sp` Bold), `title` (`21sp` SemiBold), `headline` (`16sp` SemiBold), `body` (`15sp` Normal), `subhead` (`14sp` Medium), `footnote` (`13sp` Normal), `caption` (`12sp` Medium), `sectionLabel` (`11sp` SemiBold, `+0.85sp` tracking).
  - Monospace (`jetbrains_mono.ttf`): `mono` (`12sp`, `fontFeatureSettings = "tnum"` for tabular timestamps/bitrates).
- **Shapes (`ui/theme/Theme.kt`)**: `cardShape = 20.dp`, `sheetShape = top 28.dp`, `chipShape`/`pill = 50%`.

### Layout, Responsiveness, Navigation & Accessibility
- **Adaptive Breakpoints (`StudioApp.kt` via `BoxWithConstraints`)**:
  - `< 600.dp` (Compact): Bottom `FloatingTabBar` + full-screen `AudioDetailScreen` overlay when a track is selected.
  - `>= 600.dp` (Medium+): Left `StudioNavigationRail` replaces `FloatingTabBar`.
  - `>= 840.dp` (Expanded on `LIBRARY` tab): Two-pane split layout — `45%` `LibraryScreen` list alongside `55%` `AudioDetailScreen` inspector.
- **Navigation**: `StudioUiState.activeTab` (`CONVERT`, `LIBRARY`, `SETTINGS`), `selectedDetailRecord` (for detail view), and `ModalBottomSheet` / `AlertDialog` states. `AudioDetailScreen` registers `BackHandler` to close back to `LibraryScreen`.
- **Accessibility**: Interactive elements expose `Modifier.testTag(...)` across screens (`convert_pick_videos_button`, `tab_convert`, `tab_library`, `tab_settings`, `library_search_field`, etc.) and `contentDescription` on icon controls. `reduceTransparency` setting disables glass alpha (switches `Modifier.glass(opaque = true)`) and zeroes accent animation durations.
- **Animations**: `AnimatedVisibility` (fade + vertical slide for mini-player bar), `animateColorAsState` for dynamic accent shifts, live `SpectrumVisualizer` bars, and `KaraokeLyricsView` auto-scroll on active line changes.

---

## 6. Data & State

### Local Database (Room — `AppDatabase`, DB `"video_to_audio_db"`, Version 7)

Migrations exist from `3 -> 4 -> 5 -> 6 -> 7`; versions `1` and `2` fall back to destructive drop-and-recreate. `exportSchema = false`.

| Table / Entity | Fields & Types | Purpose |
|---|---|---|
| **`audio_records`** (`AudioEntity`) | `id: Long` (PK), `title: String`, `artist: String`, `album: String`, `genre: String`, `year: String`, `albumArtUri: String?`, `originalFileName: String`, `outputFileName: String`, `filePath: String`, `uriString: String`, `format: String`, `bitrateKbps: Int`, `sampleRateHz: Int`, `channels: Int`, `durationMs: Long`, `fileSizeBytes: Long`, `favorite: Boolean`, `timestamp: Long`, `waveformPoints: String`, `transcriptText: String`, `lyricsText: String`, `collectionName: String`, `smartTags: String`, `aiSummary: String`, `syncId: String`, `updatedAtMs: Long` | Primary extracted/imported audio library catalog |
| **`audio_bookmarks`** (`BookmarkEntity`) | `id: Long` (PK), `recordId: Long` (FK $\rightarrow$ `audio_records.id` CASCADE, indexed), `positionMs: Long`, `label: String`, `createdAt: Long`, `syncId: String` | Timestamped markers per track |
| **`playlists`** (`PlaylistEntity`) | `id: Long` (PK), `name: String`, `description: String`, `accentHex: String`, `syncId: String`, `createdAtMs: Long`, `updatedAtMs: Long` | User playlists |
| **`playlist_items`** (`PlaylistTrackCrossRef`) | `id: Long` (PK), `playlistId: Long` (FK $\rightarrow$ `playlists.id` CASCADE), `recordId: Long` (FK $\rightarrow$ `audio_records.id` CASCADE), `sortOrder: Int`; unique index `(playlistId, recordId)` | Ordered many-to-many playlist membership |
| **`naming_presets`** (`NamingPresetEntity`) | `id: Long` (PK), `name: String`, `template: String`, `isDefault: Boolean` | **Unused** legacy table registered in `AppDatabase` with no DAO queries |
| **`error_logs`** (`ErrorLogEntity`) | `id: Long` (PK), `timestampMs: Long` (indexed), `appVersion: String`, `deviceModel: String`, `osVersion: String`, `severity: String` (indexed), `likelyCause: String` (indexed), `causeReason: String`, `status: String` (indexed), `operationTag: String`, `errorTitle: String`, `errorMessage: String`, `stackTrace: String`, `contextSummary: String`, `stepsToReproduce: String`, `userNote: String` | Offline redacted crash & non-fatal diagnostic records (capped at 200) |

### Preferences Storage (DataStore — `"studio_settings"`, `SettingsRepository.kt`)

| Preference Key | Type | Default | Used For |
|---|---|---|---|
| `appearance_mode` | `String` (`AppearanceMode`) | `"SYSTEM"` | Light / Dark / System theme |
| `reduce_motion` | `Boolean` | `false` | Disables glass transparency & accent animations |
| `accent_palette` | `String` (`StudioAccentPalette`) | `"AZURE"` | Base UI accent color |
| `dynamic_artwork_tint` | `Boolean` | `true` | Override accent from active track cover art |
| `onboarding_dismissed` | `Boolean` | `false` | Hides onboarding hero banner after dismissal |
| `last_cloud_sync_ms` | `Long` | `0L` | Timestamp displayed in `CloudSyncCard` |
| `naming_template` | `String` | `"{source_name_clean}"` | Default filename template |
| `default_preset` | `String` | `"MUSIC"` | Default `Preset` on launch |
| `default_format` | `String` | `"M4A"` | Default `OutputFormat` on launch |
| `eq_enabled`, `eq_preset`, `eq_bands`, `eq_bass_boost`, `eq_vocal_enhancer` | `Boolean`/`String`/`Int` | `false`, `"Flat"`, `"0,0,0,0,0"`, `0`, `false` | Persisted 5-band EQ & DSP settings |
| `playback_shuffle`, `playback_repeat`, `playback_auto_next` | `Boolean`/`String` | `false`, `"OFF"`, `true` | Playback queue behavior |
| `capture_workflow_mode` | `String` (`CaptureWorkflowMode`) | `"ASK_EACH_TIME"` | Post-recording behavior |
| `share_workflow_mode` | `String` (`ShareWorkflowMode`) | `"ASK_EACH_TIME"` | External `ACTION_SEND` media behavior |
| `diagnostics_non_fatal_enabled` | `Boolean` | `true` | Automatic non-fatal diagnostic error capture toggle |
| `last_played_track_id` | `Long` | `-1L` | Persisted last-played `AudioEntity.id` for widget idle display & resume |

### File Storage (`OutputRepository` & `CoverArtManager`)
- **Temp Conversion Staging**: `context.cacheDir/extractions/` (`temp_*`), verified non-empty before publishing.
- **Cover Art Cache**: `context.cacheDir/covers/` and app files (`CoverArtManager`).
- **Audiogram Renders**: `context.cacheDir/audiograms/`.
- **App Library Copy**: `context.filesDir/audio/` (durable internal app path referenced by `AudioEntity.filePath`).
- **Public Device Audio**: Published via `MediaStore.Audio.Media` to `Music/VideoToAudioTool` (Android Q+ scoped storage `RELATIVE_PATH`).

### Cloud Schema (Firestore Named DB & Security Rules)
Database ID: `ai-studio-android-videotoa-bdae1988-924a-451a-83e8-36bee5d892c7` (configured in `firebase.json`, `res/values/firebase_applet_config.xml`, and `CloudSyncRepository.kt`).

| Firestore Path | Model (`CloudModels.kt`) | Key Fields & Constraints (`firestore.rules`) |
|---|---|---|
| `/users/{userId}` | `CloudUserProfile` | `userId`, `displayName` ($\le 100$), `accentTheme` ($\le 32$), `dynamicArtworkTint`, `defaultFormat`, `defaultPreset`, `createdAt`, `updatedAt` |
| `/users/{userId}/tracks/{trackId}` | `CloudTrack` | `userId`, `title` ($\le 160$), `artist`, `album`, `genre`, `collectionName`, `format`, `bitrateKbps` (`0..10000`), `sampleRateHz` (`0..384000`), `channels` (`0..16`), `durationMs`, `fileSizeBytes`, `favorite`, `smartTags` (`list`, $\le 12$), `aiSummary` ($\le 4000$), `transcriptText` ($\le 30000$), `lyricsText` ($\le 30000$), `outputFileName`, `createdAt`, `updatedAt` |
| `/users/{userId}/playlists/{playlistId}` | `CloudPlaylist` | `userId`, `name` ($\le 100$), `description` ($\le 400$), `accentHex`, `trackSyncIds` (`list`, $\le 200$), `createdAt`, `updatedAt` |
| `/users/{userId}/bookmarks/{bookmarkId}` | `CloudBookmark` | `userId`, `trackSyncId`, `positionMs`, `label` ($\le 160$), `createdAt`, `updatedAt` |

### Service & External API Calls

| Service | File | Method / Call | Input $\rightarrow$ Output |
|---|---|---|---|
| **Gemini via Firebase AI Logic** | `AiAudioAssistant.kt` | `transcribeSrtStream(audioFile)` | `audio/*` inline bytes $\rightarrow$ `Flow<AiStreamEvent>` (`Chunk` / `Completed(srt)` / `Error`) |
| **Gemini via Firebase AI Logic** | `AiAudioAssistant.kt` | `generateSyncedLrc(audioFile)` | `audio/*` inline bytes $\rightarrow$ `[mm:ss.xx]` LRC `String` |
| **Gemini via Firebase AI Logic** | `AiAudioAssistant.kt` | `analyzeTrackInsights(audioFile, title)` | `audio/*` inline bytes $\rightarrow$ `AiTrackInsights(summary, smartTags, chapters)` parsed from JSON |
| **Firestore Cloud Sync** | `CloudSyncRepository.kt` | `syncAll(...)`, `pushTrack(...)`, `deleteTrack(...)`, `observe*` | `users/{uid}/...` documents $\leftrightarrow$ Room `AudioEntity` / `PlaylistEntity` / `BookmarkEntity` |
| **Local HTTP Server** | `LocalWifiServer.kt` | `GET /`, `GET /audio`, `GET /bundle.zip` | LAN HTTP response streaming single file or ZIP bundle over TCP `:8080` |

### State Management & Auth/Permissions
- **State Holders**:
  - `ExtractionViewModel.uiState: StateFlow<StudioUiState>` (~60+ fields covering tabs, queue probes, item overrides, conversion progress, playback transport, EQ/DSP, AI streaming, ducking, audiogram, Wi-Fi server, sleep timer, and undo toasts).
  - `CloudSyncViewModel.uiState: StateFlow<CloudSyncUiState>` (auth user, `isBusy`, `statusMessage`, `errorMessage`, `cloudTrackCount`, `cloudPlaylistCount`, `cloudBookmarkCount`, `lastSyncedMs`, `syncingNow`).
- **Auth Model**: Google Sign-In via `CredentialManager` (`GetSignInWithGoogleOption` using `R.string.default_web_client_id`) exchanged into `FirebaseAuth.signInWithCredential(...)`. Anonymous auth is not used; Firestore rules require `request.auth != null && request.auth.uid == userId` for all reads/writes.
- **Permissions (`AndroidManifest.xml`)**:
  - Install-time: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`, `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`.
  - Runtime-requested: `POST_NOTIFICATIONS` (Android 13+ before conversion service launch), `RECORD_AUDIO` (before opening mic capture in `AudioRecorderSheet`). Note: uses zero-permission `PickMultipleVisualMedia` / `OpenMultipleDocuments` instead of `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE`.

---

## 7. How to Run / Build / Test / Deploy

### Prerequisites
- **JDK 11+** (or JDK 17/21 compatible with AGP `9.1.1`)
- **Android SDK** with `compileSdk = 36` (`minorApiLevel = 1`) and `ANDROID_SDK_ROOT` configured (do **not** create `local.properties` in this cloud environment)
- **Gradle CLI** (`gradle` installed on PATH; `./gradlew` is not present/supported in this workspace)
- **Firebase Config**: `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` (already present in repo)
- **Optional for Firestore Rules Tests**: Node.js + Firebase CLI (`firebase-tools`) + `@firebase/rules-unit-testing`

### Install & Setup Steps
1. Verify `.env` if custom secrets are needed (see `.env.example`; Secrets Gradle Plugin reads `.env` automatically and ignores `FIREBASE_APPCHECK_DEBUG_TOKEN`). Leave `debug.keystore` untouched.
2. Ensure `ANDROID_SDK_ROOT` is exported; do **not** add `local.properties`.
3. Resolve dependencies automatically on first Gradle build (`settings.gradle.kts` pulls from `google()` and `mavenCentral()`).

### Build & Run Commands
- **Debug APK build**:
  ```bash
  gradle assembleDebug
  ```
- **Release APK / AAB build** (requires signing env vars `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` for `upload` alias):
  ```bash
  KEYSTORE_PATH=/path/to/my-upload-key.jks STORE_PASSWORD=... KEY_PASSWORD=... gradle assembleRelease
  ```
  *(Note: there is no web dev server; this is a native Android app launched on an Android device/emulator via Android Studio or APK install.)*

### Test & Verification Commands
- **Local JVM Unit Tests** (includes Robolectric-enabled test options in `app/build.gradle.kts`):
  ```bash
  gradle :app:testDebugUnitTest
  ```
- **Android Lint**:
  ```bash
  gradle :app:lintDebug
  ```
- **Firestore Security Rules Tests** (runs against local Firestore emulator on port `8085` defined in `firebase.json`):
  ```bash
  firebase emulators:exec --only firestore "node --test firestore.test.js"
  ```
- **Instrumented Android Tests** (requires connected device/emulator; unavailable in cloud container):
  ```bash
  gradle :app:connectedDebugAndroidTest
  ```

### Deployment Target & Rules Deployment
- **Target**: Android APK / Android App Bundle (`com.aistudio.auraextract.kxvqr`, `minSdk = 24`, `targetSdk = 36`). `dependenciesInfo.includeInApk = false`, `includeInBundle = true`.
- **Firebase Rules Deployment**:
  ```bash
  firebase deploy --only firestore:rules
  ```
  (Deploys `firestore.rules` to the named database specified in `firebase.json`.)

---

## 8. Conventions & Code Style

- **Package-by-Layer Organization**: Source files under `app/src/main/java/com/example/` are split by technical role:
  - `ai/` (Gemini integration)
  - `cloud/` (Auth, Firestore sync, cloud DTOs)
  - `data/` (Room entities/DAO/DB, repositories, prober)
  - `domain/` (Pure enums/models/errors/estimators)
  - `dsp/` (Audio signal processing & recording)
  - `engine/` (MediaCodec/Muxer conversion & merge engines)
  - `export/` (Taggers, Wi-Fi server, audiogram, backup, ringtone, ZIP)
  - `extractor/`, `firebase/`, `naming/`, `service/`, `text/`, `util/`, `widget/`
  - `ui/` divided into `convert/`, `library/`, `settings/`, `components/`, `theme/`
- **Naming Conventions**:
  - Screens end in `*Screen.kt`; bottom sheets end in `*Sheet.kt`; dialogs end in `*Dialog.kt`.
  - Compose test identifiers use `snake_case` via `Modifier.testTag("...")` (e.g., `library_search_field`, `tab_convert`).
  - Room entities end in `*Entity` (or `*CrossRef`), tables use `snake_case`, and sync IDs use prefixes (`trk_...`, `pl_...`, `bm_...`).
- **UI Styling Rules**: Screens read tokens from `Studio.colors` and `StudioType` rather than raw `MaterialTheme.colorScheme` or hardcoded hex values (with rare exceptions like playlist accent hex strings).
- **Resource Rules**: Strings live in `res/values/strings.xml`, fonts in `res/font/`, custom adaptive icon in `res/mipmap-*` + `res/drawable/ic_launcher_*.xml`.
- **Formatting / Import Ordering**: Standard Kotlin / Jetpack Compose style (4-space indentation in Kotlin sources; alphabetical/Android-standard imports). No enforced formatter config file is present (`⚠️ UNCLEAR — verify`).
- **Commit / Branch Conventions**: `⚠️ UNCLEAR — verify` (no `.git` directory exists in the workspace).

---

## 9. Known Issues, TODOs & Tech Debt

### Explicit TODO / FIXME / HACK Comments Found
| Marker | File & Line | Content |
|---|---|---|
| `TODO` | `app/src/main/res/xml/data_extraction_rules.xml:8` | `<!-- TODO: Use <include> and <exclude> to control what is backed up. -->` |

*(Grep across all source/config files for `TODO|FIXME|HACK|XXX` returned only that single XML comment.)*

### Known Bugs & Rough Edges
1. **Real-Time Playback vs. Offline DSP Mismatch (`AudioEqualizer.kt` vs. `PcmDspProcessor.kt`)**: Live playback (`AudioEqualizerHelper`) only applies 5-band EQ + BassBoost. `vocalEnhancer`, `compressDynamics`, and `vocalRemover` only take effect when rendered offline (Convert, Merge, or Bake FX)—subtitles in `EqualizerSheet.kt` and `AudioDetailScreen.kt` clarify this distinction.
2. **AI Duration & Size Ceiling (`AudioAiPreparer.kt`)**: Gemini inline audio requests cap payloads at `16 MB` and transcode previews up to `12 minutes` (`PREVIEW_TARGET_DURATION_US`); tracks longer than 12 minutes silently truncate after 12 minutes during AI transcription/analysis.
3. **Local HTTP LAN Transport (`LocalWifiServer.kt`)**: Uses port fallback (`8080..8090` then ephemeral), serving unencrypted HTTP on the local subnet (`LocalWifiServer`).
4. **Widget Cold-Start Launches Foreground UI (`StudioWidgetProvider.kt`)**: While cold-start widget taps automatically resume or advance `last_played_track_id` via `EXTRA_WIDGET_ACTION`, starting playback when the process was killed launches `MainActivity` first rather than starting `AudioPlaybackService` completely headlessly without opening an Activity.
5. **Template Remnants**: `res/values/colors.xml`, `res/values/themes.xml` (`Theme.MyApplication`), and `res/xml/backup_rules.xml` still contain default template placeholders.

### Tech Debt & Maintenance Concerns
- **Monolithic Files**: `ExtractionViewModel.kt` (~4,300 lines) concentrates batch queue management, MediaPlayer playback, DSP baking, recording, AI orchestration, Wi-Fi sharing, backup/restore, audiogram export, and playlist/bookmark CRUD in one class. `AudioDetailScreen.kt` (~2,345 lines), `StudioApp.kt` (~1,420 lines), `ConvertScreen.kt` (~1,285 lines), and `LibraryScreen.kt` (~1,135 lines) are similarly oversized.
- **Dead Room Entity (`Entities.kt:125-132`, `AppDatabase.kt:13`)**: `NamingPresetEntity` (`naming_presets` table) is compiled into Room with no DAO methods or UI consumers.
- **Destructive Legacy Migration & Disabled Schema Export (`AppDatabase.kt:19, 101`)**: `exportSchema = false` prevents automated schema diffs, and `fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2)` wipes DB v1–v2 data.
- **Engine & Codec Test Gaps**: `AudioTaggerUnitTest.kt` covers WAV, MP3, FLAC, and OGG/Opus binary writes, `ErrorLogDiagnosticsTest.kt` covers diagnostics/redaction/export/UI, and `ExampleRobolectricTest.kt` covers backup/restore and `ConvertScreen`, while `MediaCodec` conversion engines and Room migrations still lack dedicated JVM/Robolectric tests (`ExampleInstrumentedTest.kt` remains a template stub).
- **Stale Root Design Doc**: `Secure_Video_to_Audio_Studio_v2_Blueprint.md` describes an older 100%-offline architecture without Firebase Auth/Firestore/AI.

---

## 10. Open Areas for Improvement

### 🚀 New Feature Ideas
1. **True Multi-Chunk AI Transcription for Long Audio (>12 min)**: Extend `AudioAiPreparer` and `AiAudioAssistant` to split tracks over 12 minutes into overlapping AAC segments, run sequential/offset-adjusted Gemini SRT/LRC passes, and merge timestamps seamlessly.
2. **Encrypted / Binary Cloud Sync (Optional Firebase Storage or Delta Sync)**: Allow users who enable cloud sync to optionally back up `.vta` metadata + cover images or small voice recordings across devices, rather than metadata-only Firestore sync.

### ✨ Existing-Feature Enhancements
3. **Real-Time Playback Preview for Compressor, Vocal Enhancer & Vocal Remover**: Route live playback through an `AudioTrack` + `PcmDspProcessor` ring buffer (or `DynamicsProcessing` API on API 28+) so users hear `vocalEnhancer`, `compressDynamics`, and `vocalRemover` before tapping Bake FX.
4. **Streaming ZIP Assembly (`ZipPackager.kt` / `LocalWifiServer.kt`)**: Stream `/bundle.zip` directly onto the socket `OutputStream` instead of writing a temporary archive file before transfer.

### 🎨 UI Polish Opportunities
5. **Modularize `AudioDetailScreen.kt` & `ConvertScreen.kt`**: Split `AudioDetailScreen` into focused sub-composables (`PlayerTransportCard`, `WaveformBookmarkSection`, `AiTranscriptSection`, `TagEditorCard`, `ExportActionsGrid`) to improve readability, previewability, and recomposition scope.
6. **Clean Template XML Resources**: Clean up `res/values/colors.xml`, `Theme.MyApplication`, and configure `data_extraction_rules.xml` / `backup_rules.xml` for Room/DataStore backup policy.

### 🧭 UX Flow Improvements
7. **Zero-UI Headless Widget Playback Service**: Extract `MediaPlayer` + `PlaybackBridge` ownership into `AudioPlaybackService` reading `SettingsRepository.lastPlayedTrackId` so home-widget Play/Next works headlessly without launching `MainActivity` when killed.
8. **Inline AI Enrichment Progress Chips**: Display per-track Gemini transcription/lyric badges in `LibraryScreen` while `enqueueBatchAiEnrichment` processes a freshly converted batch.

### 🐛 Likely Bug Fixes
9. **Fix Dead Room Table & Enable Schema Export**: Remove unused `NamingPresetEntity` (or build preset CRUD) in `AppDatabase.kt`, and set `exportSchema = true` with checked-in schema JSONs + migration tests (`5 -> 6 -> 7`).
10. **Synchronize `AudioPlaybackService` & Notification Media Controls**: Verify `AudioPlaybackService` properly tears down or updates foreground notification state when sleep timer expires or A-B loop pauses playback.

### ⚡ Performance / Code-Quality Wins
11. **Decompose `ExtractionViewModel.kt`**: Extract focused coordinators/use-cases (`PlaybackCoordinator`, `AiWorkflowController`, `ConversionQueueManager`, `LibraryExportCoordinator`) injected into `ExtractionViewModel` to eliminate state-sprawl and ease unit testing.
12. **Expand MediaCodec, MP4 Tagger & Migration Tests**: Add dedicated unit/Robolectric coverage for Room migrations, `AudioTagger` MP4 `stco`/`co64` offset shifting, and `AudioDetailScreen` Compose UI states.

---

## 11. Quick-Reference Cheat Sheet

| If you want to change… | Look at… |
|---|---|
| App name, package ID, SDK versions, dependencies | `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/res/values/strings.xml`, `metadata.json` |
| Manifest permissions, Share intents, Services, Widget | `app/src/main/AndroidManifest.xml` |
| Theme colors, accent palettes, OLED dark mode | `app/src/main/java/com/example/ui/theme/Color.kt`, `Theme.kt`, `Glass.kt`, `ArtworkPaletteExtractor.kt` |
| Typography & bundled fonts | `app/src/main/java/com/example/ui/theme/Type.kt`, `app/src/main/res/font/` |
| Top-level tabs, adaptive tablet split, mini-player, dialogs | `app/src/main/java/com/example/ui/StudioApp.kt` |
| Core UI state & action orchestration | `app/src/main/java/com/example/ui/ExtractionViewModel.kt` (`StudioUiState`) |
| Import / conversion queue screen & option sheets | `app/src/main/java/com/example/ui/convert/` (`ConvertScreen.kt`, `OptionsSheet.kt`, `ItemSheet.kt`, `ReviewSheet.kt`) |
| Audio conversion routing & codec engines | `app/src/main/java/com/example/engine/` (`EngineRouter.kt`, `CapabilityProber.kt`, `StreamCopyEngine.kt`, `WavEngine.kt`, `MuxedAudioEngine.kt`) |
| PCM effects, loudness, silence detection, recorder, EQ | `app/src/main/java/com/example/dsp/` (`PcmDspProcessor.kt`, `LoudnessNormalizer.kt`, `SilenceDetector.kt`, `AudioEqualizer.kt`, `AudioRecorderController.kt`, `VoiceoverDuckingEngine.kt`) |
| Audio merging & voiceover ducking UI | `app/src/main/java/com/example/ui/convert/MergeSheet.kt`, `VoiceoverDuckSheet.kt`, `engine/AudioMergeEngine.kt` |
| Library search, filters, batch actions, playlists | `app/src/main/java/com/example/ui/library/LibraryScreen.kt`, `PlaylistSheets.kt` |
| Track player, chapters, tags, lyrics, bake FX | `app/src/main/java/com/example/ui/library/AudioDetailScreen.kt`, `ui/components/WaveformScrubber.kt`, `KaraokeLyricsView.kt` |
| Gemini AI transcription, LRC lyrics, smart tags/chapters | `app/src/main/java/com/example/ai/AiAudioAssistant.kt`, `AudioAiPreparer.kt`, `firebase/AppCheckInit.kt` |
| Audiogram MP4 export | `app/src/main/java/com/example/export/AudiogramVideoExporter.kt`, `ui/library/AudiogramExportSheet.kt` |
| ID3/MP4/WAV/FLAC/OGG file tagging & cover artwork | `app/src/main/java/com/example/export/AudioTagger.kt`, `data/CoverArtManager.kt` |
| Wi-Fi HTTP share, QR code, ZIP export, `.vta` backup | `app/src/main/java/com/example/export/LocalWifiServer.kt`, `util/QrCodeEncoder.kt`, `export/ZipPackager.kt`, `export/StudioBackupManager.kt` |
| Local Room schema & queries | `app/src/main/java/com/example/data/Entities.kt`, `AppDatabase.kt`, `AudioRecordDao.kt`, `ErrorLogDao.kt`, `AudioRepository.kt` |
| Preferences & workflow settings | `app/src/main/java/com/example/data/SettingsRepository.kt`, `ui/settings/SettingsScreen.kt` |
| Offline Error Log, crash capture & export | `app/src/main/java/com/example/diagnostics/`, `StudioApplication.kt`, `ui/settings/DiagnosticsCard.kt`, `ErrorLogSheet.kt`, `ErrorLogDetailSheet.kt` |
| Google Sign-In & Firestore cloud sync | `app/src/main/java/com/example/cloud/` (`GoogleAuthHelper.kt`, `CloudModels.kt`, `CloudSyncRepository.kt`, `CloudSyncViewModel.kt`), `firestore.rules` |
| Foreground services & home-screen widget | `app/src/main/java/com/example/service/`, `widget/StudioWidgetProvider.kt`, `res/layout/widget_studio_player.xml` |
| Filename naming tokens & sanitization | `app/src/main/java/com/example/naming/NamingEngine.kt`, `Sanitizer.kt` |

---

## How to Use This Document

Read sections **1–6** for full product, stack, architecture, UI, and data context, then jump to **Section 10** (and **Section 9** for known tech debt) to pick an improvement area, referencing **Section 11** to locate the exact files to edit and **Section 7** to build and test your changes.
