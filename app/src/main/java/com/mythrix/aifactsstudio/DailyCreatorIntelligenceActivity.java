package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Daily creator intelligence workspace. Uses Google Search grounding for trend research
 * and creator-entered video analytics for practical, privacy-conscious improvement.
 */
public class DailyCreatorIntelligenceActivity extends Activity {
    private EditText nicheField, videoField, metricsField, notesField;
    private TextView status, output, history;
    private SharedPreferences prefs;
    private boolean busy = false;

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mythrix_creator_intelligence", MODE_PRIVATE);
        build();
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(28));
        page.setBackgroundColor(Color.rgb(10, 18, 38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • DAILY CREATOR INTELLIGENCE");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setTypeface(null, 1);
        title.setGravity(Gravity.CENTER);
        page.addView(title);

        TextView intro = label("প্রতিদিনের ট্রেন্ড রিসার্চ ও নিজের ভিডিওর ফলাফল বিশ্লেষণ করে পরের স্ক্রিপ্টের জন্য শেখা সংরক্ষণ করো। Gemini Google Search ব্যবহার করে সাম্প্রতিক প্রকাশ্য তথ্য খুঁজবে।");
        intro.setTextColor(Color.LTGRAY);
        page.addView(intro);

        nicheField = field(page, "তোমার চ্যানেলের বিষয়", "Manhwa explanation / Mystery documentary / Facts", 1);
        nicheField.setText(prefs.getString("niche", "Manhwa explanation"));
        videoField = field(page, "সর্বশেষ ভিডিওর শিরোনাম", "ভিডিওর নাম লিখো", 2);
        metricsField = field(page, "ভিডিওর Analytics", "Views, impressions, CTR, average view duration, retention, comments — যেগুলো জানা আছে লিখো।", 4);
        notesField = field(page, "নিজের পর্যবেক্ষণ", "কোন অংশে দর্শক আগ্রহী ছিল? কোথায় ভিডিও দুর্বল মনে হয়েছে?", 3);

        Button research = button("আজকের ট্রেন্ড রিসার্চ চালাও");
        research.setOnClickListener(v -> runResearch());
        page.addView(research, params());

        Button analyze = button("আমার ভিডিও বিশ্লেষণ করো");
        analyze.setOnClickListener(v -> analyzePerformance());
        page.addView(analyze, params());

        Button clear = button("আজকের ইনপুট পরিষ্কার");
        clear.setOnClickListener(v -> {
            videoField.setText("");
            metricsField.setText("");
            notesField.setText("");
        });
        page.addView(clear, params());

        status = label("অবস্থা: প্রস্তুত");
        status.setTextColor(Color.rgb(255, 190, 70));
        page.addView(status);

        TextView outputTitle = label("সর্বশেষ Intelligence Report");
        page.addView(outputTitle);
        output = label(prefs.getString("latest_report", "এখনো কোনো রিপোর্ট তৈরি হয়নি।"));
        output.setTextColor(Color.WHITE);
        page.addView(output);

        Button copy = button("রিপোর্ট কপি করো");
        copy.setOnClickListener(v -> {
            String text = output.getText().toString();
            if (text.trim().isEmpty()) return;
            android.content.ClipboardManager cm = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Mythrix Intelligence", text));
            Toast.makeText(this, "রিপোর্ট কপি হয়েছে", Toast.LENGTH_SHORT).show();
        });
        page.addView(copy, params());

        page.addView(label("সংরক্ষিত শেখা"));
        history = label(prefs.getString("learning_log", "এখনো কোনো শেখা সংরক্ষিত হয়নি।"));
        history.setTextColor(Color.LTGRAY);
        page.addView(history);

        TextView note = label("গুরুত্বপূর্ণ: YouTube Analytics নিজে থেকে পড়া হচ্ছে না। তুমি যে পরিসংখ্যান দেবে, শুধু সেগুলো বিশ্লেষণ হবে। রিপোর্ট পরের বিশ্লেষণে ব্যবহার হবে; Gemini নিজে থেকে retrain হয় না। প্রতিদিন রিসার্চ চালাতে এই স্ক্রিনে এসে বোতাম চাপতে হবে।");
        note.setTextColor(Color.LTGRAY);
        page.addView(note);

        setContentView(scroll);
    }

    private EditText field(LinearLayout page, String title, String hint, int lines) {
        page.addView(label(title));
        EditText e = new EditText(this);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.GRAY);
        e.setHint(hint);
        e.setGravity(Gravity.TOP);
        e.setMinLines(lines);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        page.addView(e, params());
        return e;
    }

    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.rgb(255, 190, 70));
        t.setTextSize(14);
        t.setPadding(0, dp(10), 0, dp(6));
        return t;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        return b;
    }

    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(4), 0, dp(9));
        return p;
    }

    private String date() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private String savedLearning() {
        return prefs.getString("learning_log", "");
    }

    private void runResearch() {
        String niche = nicheField.getText().toString().trim();
        if (niche.isEmpty()) niche = "YouTube storytelling";
        final String selectedNiche = niche;
        prefs.edit().putString("niche", selectedNiche).apply();
        String prompt = "You are Mythrix's careful YouTube creator research analyst. Use Google Search grounding to research current, verifiable trends and creator best practices for this niche: " + selectedNiche + ". Date: " + date() + ". Focus on recent 30-90 day developments when available. Return: (1) 5 current topic/story angles with evidence and dates, (2) 5 audience-retention/storytelling techniques, (3) title and thumbnail principles without misleading clickbait, (4) copyright and monetization-safe cautions, (5) 3 practical experiments for the next upload, (6) source names and URLs where available. Clearly separate verified facts from suggestions. Do not invent trend data, view counts, or guarantees. Avoid recommending reused or copied content. Previous learning to build on: " + savedLearning();
        runAi("আজকের ট্রেন্ড রিসার্চ চলছে…", prompt, true, "TREND RESEARCH");
    }

    private void analyzePerformance() {
        String video = videoField.getText().toString().trim();
        String metrics = metricsField.getText().toString().trim();
        String notes = notesField.getText().toString().trim();
        if (metrics.isEmpty() && notes.isEmpty()) {
            Toast.makeText(this, "আগে ভিডিওর Analytics বা নিজের পর্যবেক্ষণ দাও।", Toast.LENGTH_LONG).show();
            return;
        }
        String prompt = "Act as Mythrix's YouTube performance analyst. Analyze only the creator-provided data; do not invent missing metrics or claim causation from small samples. Channel niche: " + nicheField.getText().toString() + ". Video: " + video + ". Metrics: " + metrics + ". Creator observations: " + notes + ". Previous learning: " + savedLearning() + ". Return: data summary, what may be working, what is uncertain, 3 specific next-video improvements, one improved opening hook, natural audience interaction moments, one specific ending question, and a short reusable learning note. Explain that CTR and retention depend on topic, audience and sample size. Use simple, practical language.";
        runAi("ভিডিওর Analytics বিশ্লেষণ চলছে…", prompt, false, "VIDEO ANALYSIS");
    }

    private void runAi(String runningText, String prompt, boolean search, String type) {
        if (busy) return;
        busy = true;
        status.setText(runningText);
        new Thread(() -> {
            try {
                String result = search
                        ? AiProviderClient.generateWithGoogleSearch(this, prompt)
                        : AiProviderClient.generate(this, prompt);
                String stamp = date() + " • " + type;
                String oldLog = prefs.getString("learning_log", "");
                String newLog = stamp + "\n" + result + "\n\n---\n" + oldLog;
                if (newLog.length() > 14000) newLog = newLog.substring(0, 14000);
                prefs.edit().putString("latest_report", result)
                        .putString("learning_log", newLog).putString("last_run", date()).apply();
                final String saved = newLog;
                runOnUiThread(() -> {
                    output.setText(result);
                    history.setText(saved);
                    status.setText("সম্পন্ন: " + stamp + " • শেখা সংরক্ষিত হয়েছে");
                    busy = false;
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    status.setText("ব্যর্থ: " + e.getMessage());
                    busy = false;
                });
            }
        }).start();
    }
}
