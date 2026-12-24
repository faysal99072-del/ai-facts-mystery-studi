# Build #114 — Offline TTS stability

## Implemented
- A duplicate Start request no longer overwrites the active job's persisted state as failed. The service keeps the current job running and updates its foreground notification with a non-disruptive warning.
- Very long tokens without whitespace are split into bounded chunks at Unicode code-point boundaries, avoiding surrogate-pair corruption and oversized TextToSpeech input.
- A shared cleanup helper removes temporary WAV parts after synthesis errors and cancellation.
- Existing chunk-boundary Pause/Resume behavior is retained: a pause requested during synthesis takes effect after the current chunk finishes.

## Limitations
- Pause/Resume is supported while the foreground service remains alive. If Android terminates the process, the partial synthesis cannot be resumed from its exact point; the app marks stale work and asks for a fresh run.
- This build does not change voice quality or introduce cloud TTS. ElevenLabs remains excluded.

## QA still required
- Android CI completion.
- Device tests: long uninterrupted token, multilingual script, pause during a chunk, resume, cancel, and duplicate Start while active.
- Confirm that no temporary chunk files remain after cancellation or a TTS engine error.
