# Video to Audio Tool v1.0.0

Initial public release of **Video to Audio Tool** — a privacy-first, on-device Android media studio for extracting audio from video, converting formats, mastering, and sharing.

## Highlights

- Extract audio from any video using the fastest safe engine (stream copy when lossless, re-encode otherwise).
- Batch convert multiple files with a foreground service, cancel/retry support.
- Studio presets (MUSIC, VOICE, PODCAST, CLEAN_PODCAST, RINGTONE, ORIGINAL, LOSSLESS) and quick format chips (MP3, M4A, WAV, FLAC, OGG, Original).
- Merge multiple sources with gap/crossfade/dynamics.
- Live voice recorder and auto-ducking voiceover mixer.
- Smart library with playlists, collections, duplicates detection, and multi-select batch actions.
- Full player: waveform scrubber, visual EQ, real-time compression, speed/pitch, A–B loop, sleep timer, lock-screen + widget controls.
- Trimming, chapter detection, bookmarks, and FX baking.
- Lyrics/transcript editor with karaoke tap-to-sync and SRT/LRC import/export.
- Gemini AI transcription, synced lyrics, smart insights/chapters, and Nano Banana cover art.
- Metadata tagging (MP3/M4A/FLAC/OGG/WAV), one-tap Clean Podcast Master (−16 LUFS), styled MP4 audiograms.
- Sharing: ZIP bundles, ringtone assignment, Music folder export, PIN-protected LAN Wi-Fi transfer (QR + 4-digit PIN).
- Full studio backup/restore (v2 ZIP).
- Optional Google Sign-In + Firestore cloud sync (metadata/text/cover thumbnails only).
- Local crash & error diagnostics with privacy redaction.

## Build

- App: `app-debug.apk` (debug build, signed with the debug keystore)
- Min SDK 24, Target SDK 36, versionCode 1, versionName 1.0
- Application ID: `com.aistudio.auraextract.kxvqr`

## Notes

- This release ships the **debug** build. For distribution, produce a signed release APK/AAB (`./gradlew :app:bundleRelease` or `assembleRelease`) with `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` and attach that instead.
- Live Gemini/Firebase features require a valid Firebase project configuration (`app/google-services.json`) and App Check setup.
- Hardware codec behavior varies by OEM device.

## Links

- Repository: https://github.com/farmanullah1/Video-to-Audio-Android-App
- README: https://github.com/farmanullah1/Video-to-Audio-Android-App#readme
