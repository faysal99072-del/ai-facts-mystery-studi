# Build #113 — WAV merge and output integrity

## Implemented
- Validate RIFF/WAVE signatures before consuming each synthesized audio part.
- Reject very small, missing, or empty WAV chunks.
- Validate that the data chunk size fits within the source file and aligns to the WAV sample block size.
- Add the required RIFF word padding to the completed merged data chunk when its byte count is odd.
- Reject inconsistent WAV format chunks before concatenating audio.
- Guard against 32-bit RIFF/data-size overflow when merging long narrations.
- Validate the final RIFF/WAVE container and expected file length after updating its header.
- Remove a failed partial output rather than leaving it as a usable narration file.

## Scope
This improves container integrity and prevents known malformed/truncated chunks from being silently merged. It does not denoise, normalize, or otherwise alter voice audio. Audible quality still depends on the installed offline TTS engine and voice data.

No cloud TTS provider was added. ElevenLabs remains excluded.

## QA still required
- Android CI build for this commit.
- Physical-device tests with a short narration and a long narration split across multiple WAV chunks.
- Test interruption/cancellation and confirm incomplete parts are cleaned up.
- Play the resulting WAV in more than one Android audio player and verify duration and playback.
