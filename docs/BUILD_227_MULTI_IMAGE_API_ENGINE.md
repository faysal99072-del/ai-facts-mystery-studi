# BUILD 227 — Multi Image API Engine

## Included
- Gemini image generation through the Gemini generateContent REST API.
- Hugging Face Inference Providers text-to-image support.
- User-selectable primary provider.
- Optional automatic fallback; disabled by default so a failed request does not silently trigger another provider's possible billing.
- Provider keys stored using the existing Android Keystore-backed SecretStore.
- Generated images saved to the app-private generated_images directory.

## Important limits
- This is API integration, not a promise of free or unlimited generation.
- Hugging Face Inference Providers requires an eligible token and available credits/provider capacity.
- Gemini image model availability, pricing, quota and API-key eligibility depend on the Google project.
- Google Flow remains a separate user-operated workflow; this build does not automate Flow's website or bypass its limits.
- Reference-image upload/character consistency is not yet wired into these API requests.
- Calls must run on a background thread. Do not invoke ImageGenerationClient.generate() on the Android UI thread.

## Verification still required
- Build APK with GitHub Actions.
- Test each provider using the user's own API credentials.
- Confirm actual model access and provider routing.
- Add batch queue, cancellation, progress and duplicate-image detection in a later build.
