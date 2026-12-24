# Mythrix Manhwa AI Studio

Android app for a creator workflow that combines online story/image preparation with on-device narration and video editing.

## Build
- GitHub Actions builds a debug APK on cloud-hosted runners.
- No Gradle Wrapper is included; the workflow uses the installed Gradle distribution.
- A successful CI build does not replace testing on a physical Android device.

## Implemented workflow areas
- Novel/chapter text workspace with draft autosave and project JSON import/export.
- AI provider configuration and Google Flow / Nano Banana image workflow guidance.
- Foreground Android TextToSpeech service for chunked offline narration, WAV merging, pause/resume/cancel, and progress reporting.
- Offline video workspace, image slideshow, narration-to-video export, and video editing tools.
- MP4 landscape export with 720p/1080p options, 30 FPS configuration, optional SRT subtitle burn-in, and progress reporting.

## Online and offline boundary
- Script research/generation and image generation use online services or external workflows configured by the user.
- Narration and video editing/export are designed to run on the Android device.
- Offline TTS requires an installed local voice for the selected language. Voice availability and pronunciation quality vary by Android TTS engine.
- Roman Hindi pronunciation is not guaranteed by every Hindi TTS voice; Devanagari input or a tested transliteration stage may be needed.
- Google Flow / Nano Banana remain external online services; the app does not claim unattended automation of Google's private interface.

## Provider exclusions
- ElevenLabs is intentionally excluded from this project.

## Current QA focus
See [Build 110 offline workflow and QA criteria](docs/BUILD_110_OFFLINE_WORKFLOW.md).
