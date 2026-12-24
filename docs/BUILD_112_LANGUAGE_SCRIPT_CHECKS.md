# Build #112 — Language-aware narration script checks

## Implemented
- Added a dedicated “Narration Script যাচাই” action to the Offline TTS screen.
- Hindi mode warns when Latin-script text is detected without Devanagari.
- Bengali mode warns when Latin-script text is detected without Bengali script.
- English mode warns when Devanagari or Bengali characters appear in the script.
- Starting TTS uses the same check and offers the user a choice to edit the script or continue.
- Existing installed offline voice preview remains available and is not replaced.

## Scope and limitations
- This is a script/language compatibility check, not a translation or transliteration engine.
- Mixed-language narration can be intentional; the warning can be bypassed.
- A script that passes the check is not a guarantee of correct pronunciation. Results depend on the installed TTS engine, voice data, names, and language mixing.
- No cloud TTS dependency was added. ElevenLabs remains excluded.

## QA
- Android CI build and APK verification are required for this commit.
- Physical-device tests should cover Hindi Devanagari, Roman Hindi, Bengali script, Roman Bangla, English, and mixed-language scripts.
- Confirm the standalone script-check button and the TTS-start confirmation on Android.
