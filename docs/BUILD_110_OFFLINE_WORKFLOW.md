# Build 110 — Offline narration and production workflow

## Goal
Connect the existing online planning/image workflow to the on-device narration and editing workflow without claiming that cloud generation is already integrated.

## Existing implementation verified in source
- `OfflineNarrationTtsService`: foreground Android TextToSpeech service, chunked synthesis, WAV merge, pause/resume/cancel broadcasts, and offline-voice enforcement.
- `OfflineNarrationExportActivity`: language selection for Hindi, US English, and Bengali; installed offline voice selection; narration export and playback UI.
- `GoogleFlowImageWorkflowActivity`: Google Flow / Nano Banana image workflow guidance.
- `ImageSlideshowActivity` and `OfflineNarrationExportActivity`: handoff of image paths and generated narration audio to slideshow creation.
- `OfflineVideoEditorActivity`: offline editing workspace.
- Recent commits add 720p/1080p export, 30 FPS landscape output, SRT subtitle burn-in, export progress, and export cancellation handling.

## Build 110 acceptance checklist
1. Confirm TTS fails clearly when the selected offline voice data is not installed.
2. Confirm a long script is split into safe chunks and the merged WAV is playable.
3. Confirm pause, resume, cancel, and foreground notification state remain consistent.
4. Confirm the TTS-to-slideshow handoff preserves all selected image paths and narration audio.
5. Confirm slideshow scene durations sum exactly to narration duration.
6. Confirm export settings remain MP4, 16:9, 30 FPS, with 720p/1080p selection and optional burned-in SRT.
7. Confirm no ElevenLabs dependency or provider reference is introduced.

## Important capability boundaries
- Android TextToSpeech is an on-device engine only when a locally installed voice is selected. Voice quality and supported languages depend on the device's installed engine/data.
- Roman Hindi input is not guaranteed to be pronounced like native Hindi script by every Android voice. A reliable transliteration layer or Devanagari narration input is needed for consistent Hindi pronunciation.
- Google Flow / Nano Banana generation is an online external workflow. This Android app does not silently control or automate Google's private UI; generated images must be imported or handed off through supported user actions.
- A GitHub Actions debug APK build is not evidence of runtime testing on a physical Android phone. Device QA is still required.

## Export defaults requested for this project
- Resolution: 1080p (720p selectable)
- Frame rate: 30 FPS
- Container: MP4
- Aspect ratio: 16:9 landscape
- Subtitle: optional SRT burn-in; use burn-in for the requested default export
- ElevenLabs: excluded
