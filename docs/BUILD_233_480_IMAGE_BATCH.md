# Build 233 — Sequential 480-Item Image Queue

## Scope
- Increase the manual image batch queue from 20 to a maximum of 480 prompts.
- Process exactly one image-generation request at a time to avoid loading a large batch of image data into RAM.
- Save each completed image immediately in the app's private generated_images folder.
- Persist the prompt list, next prompt index, and running report so the user can resume a paused/cancelled batch after reopening the screen.
- Keep the existing Gemini / Hugging Face provider and fallback settings.

## User experience
1. Enter one scene prompt per line (up to 480).
2. Start the batch. Progress shows the current item and total.
3. Cancel stops after the current network request finishes.
4. Resume Saved Batch continues from the next unprocessed prompt.
5. Each request reports success or failure and the saved file path when successful.

## Constraints and limitations
- Sequential processing is intentional for low peak RAM use on mid-range Android devices.
- This does not promise 480 free generations. Provider quotas, rate limits, model access, and billing may apply.
- Failed prompts are recorded in the report and counted as processed; this build does not automatically retry failed items.
- The Android CI build verifies compilation and packages an APK; it does not test live provider credentials or image generation.
- Existing source story and manhwa assets must be used with appropriate rights and meaningful original commentary/analysis. Passing the app's audit does not guarantee YouTube monetization.

## Validation
- Run Android CI after the source change.
- Verify the APK artifact exists.
- Device testing should confirm a small batch, cancellation, resume, and the 480 prompt limit before a full batch is attempted.
