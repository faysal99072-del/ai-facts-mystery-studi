# Build #111 — Roman Hindi script compatibility

## Implemented
- The offline narration screen checks Hindi-language narration before starting local TTS.
- If the script contains Latin letters and no Devanagari characters, the app displays a clear warning.
- The user can return to edit the script or explicitly continue with the existing Roman Hindi text.
- English (US) and Bengali (Bangladesh) narration are not affected by this Hindi-specific check.
- The check iterates Unicode code points, so supplementary characters are handled safely.

## Important limitation
This build does **not** transliterate Roman Hindi into Devanagari. Reliable Hindi transliteration depends on words, names, and context; a simplistic character substitution could change meaning or pronunciation. The warning recommends Devanagari input for better compatibility with installed Hindi voices while preserving an explicit continue option.

## QA still required
- Build the Android project with its configured Gradle/Android SDK environment.
- Test Hindi Devanagari input, Roman Hindi input, mixed-script input, English input, and Bengali input.
- Verify the dialog choices and resulting offline WAV playback on a physical Android device.
- Confirm behavior with multiple installed offline Hindi voices.

No cloud TTS provider was added. ElevenLabs remains excluded.
