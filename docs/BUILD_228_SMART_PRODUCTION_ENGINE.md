# BUILD 228 — Smart Production Engine

## Goal
Define the production queue that connects the existing scene-prompt, image-generation, offline narration TTS and MP4 export screens into a recoverable workflow. This document is a specification checkpoint; it does not claim that the queue is implemented.

## Fixed creator workflow
- One generated 16:9 image is the source for six scene crops.
- Each crop is planned for approximately 10 seconds; six scenes make approximately one minute.
- Preserve the same character identity, face, hair and outfit across the six crops.
- Use original/generated Manhwa visuals; do not add stock footage.
- Offline narration languages: Hindi and English only. Do not add Bangla TTS.
- Google Flow remains user-operated. Do not automate its website or bypass service limits.

## Queue data model
Persist a versioned JSON queue in app-private storage. Each project record should include:
- stable project ID and creation/update timestamps;
- source-story fingerprint and selected narration language;
- scene index, prompt, image URI/path and image-generation status;
- TTS chunk index, output path and synthesis status;
- export status and final output path;
- retry count, last error and last successful checkpoint.

Allowed states: queued, running, paused, succeeded, failed, cancelled.
Write checkpoints atomically (temporary file then rename) after each completed image, TTS chunk and export stage. Never overwrite a completed output with a duplicate retry.

## Execution rules
1. Validate source text, language voice availability, image provider key/model and available storage before starting.
2. Run network image requests off the UI thread, one at a time by default; expose progress and cancellation.
3. Save every successful image immediately and record its exact path before moving to the next scene.
4. Retry only failed scenes, with a bounded retry count and a visible error; never silently switch to another provider or incur possible charges without the user's enabled fallback setting.
5. Use the existing foreground TTS service for Hindi/English offline synthesis. Resume only from verified completed WAV chunks; validate WAV headers before joining.
6. Generate six separate crop/scene records from the source image and keep their mapping to the source image. Do not treat a single image file as six separate generated images.
7. Run slideshow/MP4 export only after required images and narration audio are verified. Keep source assets until export is confirmed.
8. On app restart, show the last project and offer Resume, Retry Failed Tasks, or Cancel. Do not start network or TTS work automatically without an explicit user action.
9. Respect phone resources: sequential work, bounded memory, release bitmaps promptly, and avoid keeping the screen awake except while a foreground task requires it.

## Acceptance tests required before calling this build complete
- Kill/reopen the app during image generation; completed scenes remain recorded and no duplicate request is made on resume.
- Pause/cancel a batch; no new request starts after cancellation is acknowledged.
- Force one image request to fail; retry that scene only and preserve successful images.
- Reopen after TTS interruption; resume from verified WAV chunks and produce a playable joined WAV.
- Confirm Hindi and English offline voices; reject network-only voices.
- Confirm six scene crops map to one source image and total planned duration is approximately 60 seconds.
- Export MP4, verify it plays, and confirm temporary inputs are deleted only after successful export.
- Run Android CI and install/test the resulting APK on the target Android phone.

## Current implementation status
Build 227 contains Gemini and Hugging Face image API clients and scene/batch screens. The current code has sequential image generation, but the durable cross-stage production queue, verified app-restart recovery and end-to-end orchestration described above are not yet implemented or tested. This document records the next implementation target only.
