# Build 230 — Production Stage Bridge

## Implemented
- Production Queue now exposes an `Open current production tool` action for each saved project.
- The action routes the current checkpoint to the existing image scene tool, offline narration tool, or local MP4 slideshow exporter.
- When the checkpoint is the image stage, the bridge reuses the saved One-Command source text if it exists.
- The queue project ID is passed to the opened activity for future checkpoint callbacks.
- The bridge does not mark a stage complete merely because a screen was opened.
- Offline narration language choices are restricted to Hindi (India) and English (US); Bengali is removed from the UI and locale selection.

## Current limitations
- The queue still stores project metadata; the existing activities do not yet report verified image/TTS/export completion back to the queue.
- The user still needs to review/paste narration where needed, choose/import generated images, and confirm MP4 export.
- Google Flow reference-image attachment remains a manual Flow-side action.
- This build is a navigation/integration step, not the final automatic end-to-end pipeline.

## Validation
- GitHub Actions Android CI must pass after these commits.
- Install and test on a real Android phone before calling the APK device-tested.
