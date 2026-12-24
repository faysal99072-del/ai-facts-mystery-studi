# Build 116 — Audio Library Integrity and Duplicate Checks

## Changes
- Added a manual Refresh action to reload readable WAV files from the app's narration folder while the Audio Library dialog is open.
- Added a background SHA-256 duplicate scan. Files are grouped only when both byte length and SHA-256 digest match.
- Duplicate reporting is advisory: no audio file is deleted, renamed, or modified automatically.
- Added WAV export preflight checks for readable/non-empty files, RIFF/WAVE structure, format chunk, data chunk bounds, block alignment, and declared RIFF size.
- Single-file and batch WAV export now stop before opening the document picker if the selected source fails validation.

## Safety and limitations
- Duplicate scanning reads every candidate WAV and may take time for a large library; it runs on a worker thread.
- The scan identifies byte-for-byte duplicates, not merely similar recordings.
- Refresh reloads the app-private narration folder. It does not recover files already deleted or inaccessible outside that folder.
- Export preflight validates the WAV container structure; it does not guarantee that every audio decoder or external player will accept every codec variant.
- Existing WAV files are never automatically removed.
- Physical-device testing is still required. CI status is tracked separately from on-device playback/export validation.
- No cloud TTS provider was added; ElevenLabs remains excluded.
