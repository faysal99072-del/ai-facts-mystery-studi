package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.Locale;

/** Creates a local Hindi narration audio file using the phone's installed TTS engine. */
public class OfflineNarrationExportActivity extends Activity {
    private static final int EXPORT_AUDIO = 701;
    private static final int EXPORT_SRT = 702;
    private TextToSpeech tts;
    private EditText script;
    private TextView status;
    private boolean ready = false;
    private File audioFile;

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(24), dp(18), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));

        TextView title = new TextView(this);
        title.setText("OFFLINE HINDI NARRATION");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView hint = new TextView(this);
        hint.setText("Roman Hindi narration পেস্ট করো। ফোনের ইনস্টল করা Hindi TTS voice দিয়ে অডিও তৈরি হবে।");
        hint.setTextColor(Color.LTGRAY);
        hint.setPadding(0, dp(14), 0, dp(10));
        page.addView(hint);

        script = new EditText(this);
        script.setHint("Yahan apna final Hindi narration paste karein...");
        script.setTextColor(Color.WHITE);
        script.setHintTextColor(Color.GRAY);
        script.setGravity(Gravity.TOP);
        script.setMinLines(8);
        script.setText(getIntent().getStringExtra("mythrix_narration") == null
            ? "" : getIntent().getStringExtra("mythrix_narration"));
        page.addView(script, new LinearLayout.LayoutParams(-1, dp(240)));

        Button create = new Button(this);
        create.setText("VOICE তৈরি করে WAV EXPORT");
        create.setAllCaps(false);
        create.setOnClickListener(v -> createAudio());
        page.addView(create);

        Button subtitles = new Button(this);
        subtitles.setText("ESTIMATED SUBTITLE SRT EXPORT");
        subtitles.setAllCaps(false);
        subtitles.setOnClickListener(v -> exportSubtitles());
        page.addView(subtitles);

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setText("Hindi voice প্রস্তুত হচ্ছে...");
        status.setPadding(0, dp(16), 0, 0);
        page.addView(status);
        scroll.addView(page);
        setContentView(scroll);

        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                int language = tts.setLanguage(Locale.forLanguageTag("hi-IN"));
                ready = language != TextToSpeech.LANG_MISSING_DATA
                    && language != TextToSpeech.LANG_NOT_SUPPORTED;
                runOnUiThread(() -> status.setText(ready
                    ? "Ready — narration লিখে বাটনে চাপ দাও।"
                    : "Hindi voice data নেই। ফোনের Text-to-Speech settings থেকে Hindi voice install করো।"));
            } else {
                runOnUiThread(() -> status.setText("ফোনের TTS engine চালু হয়নি।"));
            }
        });
        if (tts != null) {
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {
                    runOnUiThread(() -> status.setText("অফলাইন ভয়েস তৈরি হচ্ছে..."));
                }
                @Override public void onDone(String id) {
                    runOnUiThread(() -> {
                        if (audioFile != null && audioFile.exists() && audioFile.length() > 0)
                            askExport();
                        else status.setText("অডিও ফাইল তৈরি হয়নি। আবার চেষ্টা করো।");
                    });
                }
                @Override public void onError(String id) {
                    runOnUiThread(() -> status.setText("TTS অডিও তৈরি করতে পারেনি।"));
                }
            });
        }
    }

    private void createAudio() {
        String text = script.getText().toString().trim();
        if (text.isEmpty()) {
            status.setText("আগে narration script দাও।");
            return;
        }
        if (!ready || tts == null) {
            status.setText("Hindi TTS voice এখনো প্রস্তুত নয়।");
            return;
        }
        try {
            audioFile = File.createTempFile("mythrix_voice_", ".wav", getCacheDir());
            tts.setSpeechRate(0.92f);
            int result = tts.synthesizeToFile(text, null, audioFile, "MYTHRIX_EXPORT");
            if (result == TextToSpeech.ERROR) status.setText("অডিও তৈরি শুরু করা যায়নি।");
        } catch (Exception e) {
            status.setText("সমস্যা: " + e.getMessage());
        }
    }

    private void exportSubtitles() {
        String text = script.getText().toString().trim();
        if (text.isEmpty()) {
            status.setText("আগে narration script দাও।");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("application/x-subrip");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Subtitles.srt");
        startActivityForResult(intent, EXPORT_SRT);
    }

    private String buildEstimatedSrt(String text) {
        java.util.ArrayList<String> cues = new java.util.ArrayList<>();
        String[] sentences = text.replace("\\r", "").split("(?<=[.!?।])\\s+|\\n+");
        for (String sentence : sentences) {
            String trimmed = sentence.trim();
            if (trimmed.isEmpty()) continue;
            StringBuilder line = new StringBuilder();
            for (String word : trimmed.split("\\s+")) {
                if (line.length() > 0 && line.length() + word.length() + 1 > 42) {
                    cues.add(line.toString());
                    line.setLength(0);
                }
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
            if (line.length() > 0) cues.add(line.toString());
        }
        StringBuilder srt = new StringBuilder();
        long elapsedMs = 0;
        for (int i = 0; i < cues.size(); i++) {
            String cue = cues.get(i);
            int words = cue.split("\\s+").length;
            long durationMs = Math.max(1500L, (long)(words * 430.0));
            srt.append(i + 1).append("\n")
                .append(formatSrtTime(elapsedMs)).append(" --> ")
                .append(formatSrtTime(elapsedMs + durationMs)).append("\n")
                .append(cue).append("\n\n");
            elapsedMs += durationMs + 120L;
        }
        return srt.toString();
    }

    private String formatSrtTime(long ms) {
        long hours = ms / 3600000L;
        long minutes = (ms % 3600000L) / 60000L;
        long seconds = (ms % 60000L) / 1000L;
        long millis = ms % 1000L;
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis);
    }

    private void askExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("audio/wav");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Narration.wav");
        startActivityForResult(intent, EXPORT_AUDIO);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null
                || (request != EXPORT_AUDIO && request != EXPORT_SRT)) return;
        try {
            Uri uri = data.getData();
            OutputStream out = getContentResolver().openOutputStream(uri);
            if (out == null) throw new Exception("ফাইল খোলা যায়নি");
            if (request == EXPORT_AUDIO) {
                if (audioFile == null || !audioFile.exists()) throw new Exception("অডিও ফাইল পাওয়া যায়নি");
                FileInputStream in = new FileInputStream(audioFile);
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                in.close();
            } else {
                out.write(buildEstimatedSrt(script.getText().toString().trim()).getBytes("UTF-8"));
            }
            out.close();
            status.setText(request == EXPORT_AUDIO
                ? "WAV narration export সম্পন্ন হয়েছে।"
                : "Estimated SRT export হয়েছে। ভিডিওর ভয়েসের সঙ্গে timing মিলিয়ে নিও।");
        } catch (Exception e) {
            status.setText("Export ব্যর্থ: " + e.getMessage());
        }
    }

    @Override protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
