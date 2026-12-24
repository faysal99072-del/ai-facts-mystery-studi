# Build #115 — Narration Audio Library Storage Summary

## Implemented
- The Audio Library now shows the count of WAV files and their combined storage size.
- It also displays currently usable space in the app's private files storage.
- The summary refreshes when the library list is filtered/refreshed.
- Existing search, sorting, multi-select export, merge, playback, rename, and delete actions remain unchanged.

## Notes
- The free-space figure is the usable space reported for the app's private files directory, not the device's entire shared-storage capacity.
- The library continues to retain WAV files until the user explicitly deletes them.
- No automatic deletion or destructive cleanup was introduced.
- No cloud TTS provider was added. ElevenLabs remains excluded.

## QA still required
- Android CI completion.
- Device verification with an empty library, several WAV files, and after deleting/renaming files.
- Confirm the displayed free-space value changes appropriately when app-private storage usage changes.
