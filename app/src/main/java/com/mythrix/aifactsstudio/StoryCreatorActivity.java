package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.OutputStream;

/**
 * Offline story-planning workspace. Produces a structured story blueprint,
 * not an AI-written full story; an AI provider can use the exported prompt later.
 */
public class StoryCreatorActivity extends Activity {
    private static final int SAVE_BLUEPRINT = 901;
    private EditText titleField, genreField, premiseField, heroField, conflictField, languageField;
    private TextView output, status;
    private SharedPreferences prefs;
    private boolean restoring;
    private String latest = "";

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        build();
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(26));
        page.setBackgroundColor(Color.rgb(10, 18, 38));
        scroll.addView(page);

        TextView heading = new TextView(this);
        heading.setText("MYTHRIX • STORY WORKSHOP");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(22);
        heading.setTypeface(null, 1);
        heading.setGravity(Gravity.CENTER);
        page.addView(heading);

        TextView intro = new TextView(this);
        intro.setText("গল্পের ধারণা সাজিয়ে ৩-অ্যাক্ট Story Blueprint এবং AI writing prompt তৈরি করো। এই অফলাইন ধাপটি নিজে পূর্ণ গল্প লেখে না।");
        intro.setTextColor(Color.LTGRAY);
        intro.setPadding(0, dp(12), 0, dp(14));
        page.addView(intro);

        titleField = field(page, "গল্পের নাম", "যেমন: The Last Signal", 1);
        genreField = field(page, "ধরন", "Mystery / Fantasy / Sci-Fi", 1);
        premiseField = field(page, "মূল ধারণা", "এক বা দুই বাক্যে গল্পের ধারণা লেখো...", 4);
        heroField = field(page, "প্রধান চরিত্র", "নাম, পরিচয় ও প্রধান বৈশিষ্ট্য", 3);
        conflictField = field(page, "মূল সমস্যা / বাধা", "নায়ককে কী সমস্যার মুখোমুখি হতে হবে?", 3);
        languageField = field(page, "লেখার ভাষা", "Bangla", 1);

        Button make = new Button(this);
        make.setText("STORY BLUEPRINT তৈরি");
        make.setAllCaps(false);
        make.setOnClickListener(v -> generateBlueprint());
        page.addView(make, params());

        Button aiWrite = new Button(this);
        aiWrite.setText("AI দিয়ে পূর্ণ গল্প তৈরি");
        aiWrite.setAllCaps(false);
        aiWrite.setOnClickListener(v -> confirmAiStory());
        page.addView(aiWrite, params());

        Button copy = new Button(this);
        copy.setText("BLUEPRINT COPY");
        copy.setAllCaps(false);
        copy.setOnClickListener(v -> copyBlueprint());
        page.addView(copy, params());

        Button export = new Button(this);
        export.setText("BLUEPRINT TXT EXPORT");
        export.setAllCaps(false);
        export.setOnClickListener(v -> exportBlueprint());
        page.addView(export, params());

        status = new TextView(this);
        status.setTextColor(Color.rgb(255, 190, 70));
        status.setPadding(0, dp(12), 0, dp(8));
        page.addView(status);

        output = new TextView(this);
        output.setTextColor(Color.WHITE);
        output.setTextSize(14);
        output.setPadding(dp(12), dp(12), dp(12), dp(12));
        output.setBackgroundColor(Color.rgb(20, 31, 55));
        page.addView(output, params());

        prefs = getSharedPreferences("mythrix_story_workshop", MODE_PRIVATE);
        restore();
        attach(titleField, "title");
        attach(genreField, "genre");
        attach(premiseField, "premise");
        attach(heroField, "hero");
        attach(conflictField, "conflict");
        attach(languageField, "language");
        setContentView(scroll);
    }

    private EditText field(LinearLayout page, String label, String hint, int lines) {
        TextView caption = new TextView(this);
        caption.setText(label);
        caption.setTextColor(Color.rgb(255, 190, 70));
        caption.setTypeface(null, 1);
        caption.setPadding(0, dp(12), 0, dp(4));
        page.addView(caption);
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setTextColor(Color.WHITE);
        edit.setHintTextColor(Color.GRAY);
        edit.setGravity(Gravity.TOP);
        edit.setMinLines(lines);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        page.addView(edit, params());
        return edit;
    }

    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(5), 0, dp(10));
        return p;
    }

    private void restore() {
        restoring = true;
        titleField.setText(prefs.getString("title", ""));
        genreField.setText(prefs.getString("genre", "Mystery / Fantasy"));
        premiseField.setText(prefs.getString("premise", ""));
        heroField.setText(prefs.getString("hero", ""));
        conflictField.setText(prefs.getString("conflict", ""));
        languageField.setText(prefs.getString("language", "Bangla"));
        restoring = false;
    }

    private void attach(EditText edit, String key) {
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!restoring && prefs != null) prefs.edit().putString(key, s.toString()).apply();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void generateBlueprint() {
        String title = titleField.getText().toString().trim();
        String genre = genreField.getText().toString().trim();
        String premise = premiseField.getText().toString().trim();
        String hero = heroField.getText().toString().trim();
        String conflict = conflictField.getText().toString().trim();
        String language = languageField.getText().toString().trim();
        if (premise.isEmpty() || hero.isEmpty() || conflict.isEmpty()) {
            status.setText("মূল ধারণা, প্রধান চরিত্র এবং মূল সমস্যা পূরণ করো।");
            return;
        }

        String safeTitle = title.isEmpty() ? "Untitled Story" : title;
        latest = "MYTHRIX STORY BLUEPRINT\n"
            + "======================\n\n"
            + "TITLE: " + safeTitle + "\n"
            + "GENRE: " + genre + "\n"
            + "LANGUAGE: " + language + "\n\n"
            + "CORE PREMISE\n" + premise + "\n\n"
            + "PROTAGONIST\n" + hero + "\n\n"
            + "CENTRAL CONFLICT\n" + conflict + "\n\n"
            + "THREE-ACT STRUCTURE\n"
            + "ACT 1 — SETUP\n"
            + "1. Opening image: show the protagonist's ordinary world and a defining trait.\n"
            + "2. Inciting incident: introduce an event that disrupts that world.\n"
            + "3. First turning point: the protagonist makes a choice that commits them to the central problem.\n\n"
            + "ACT 2 — CONFRONTATION\n"
            + "4. First obstacle: test the protagonist's skills, beliefs, or relationships.\n"
            + "5. Midpoint revelation: reveal new information that changes the meaning of the conflict.\n"
            + "6. Rising stakes: make the consequences of failure more personal and difficult.\n"
            + "7. Lowest point: force the protagonist to reconsider their plan.\n\n"
            + "ACT 3 — RESOLUTION\n"
            + "8. Final decision: the protagonist applies what they have learned.\n"
            + "9. Climax: resolve the central conflict through a meaningful choice.\n"
            + "10. Aftermath: show what changed and leave a clear final impression.\n\n"
            + "AI WRITING PROMPT\n"
            + "Write an original, engaging " + (genre.isEmpty() ? "fiction" : genre)
            + " story in " + (language.isEmpty() ? "Bangla" : language) + ". Use this premise: "
            + premise + " Protagonist: " + hero + " Central conflict: " + conflict
            + ". Build a coherent beginning, escalating middle, satisfying climax and earned ending. "
            + "Write like a thoughtful human novelist, not like an AI or a translated template. Use natural, vivid but simple prose, believable dialogue only when supported by the user-created premise, varied sentence lengths, clear character emotions shown through actions and choices, and smooth scene transitions. Avoid robotic phrasing, repetitive descriptions, generic moral lessons, excessive exposition, and unnatural vocabulary. Make every paragraph feel connected and readable. Preserve the supplied premise and character details; do not invent major facts that contradict them. Keep character motivations consistent, avoid filler and do not copy existing copyrighted stories. "
            + "If any detail is missing, ask for clarification instead of inventing facts.\n\n"
            + "NOTE\nThis is an offline planning blueprint and AI prompt. It is not a completed story or AI-generated chapter.\n";
        output.setText(latest);
        status.setText("Blueprint তৈরি হয়েছে। চাইলে Copy বা TXT Export করো।");
    }


    private void confirmAiStory() {
        if (latest.isEmpty()) generateBlueprint();
        if (latest.isEmpty()) return;
        new android.app.AlertDialog.Builder(this)
            .setTitle("AI গল্প তৈরি")
            .setMessage("গল্পের ধারণা ও চরিত্রের তথ্য Gemini-তে পাঠানো হবে। ব্যক্তিগত তথ্য দিও না। API key/account-এর মালিক অভিভাবক হলে তাঁর অনুমতি নিয়ে চালাও।")
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("সম্মতি দিয়ে চালাও", (dialog, which) -> generateAiStory())
            .show();
    }

    private void generateAiStory() {
        String prompt = "You are an original fiction writer for Mythrix. Write a complete, engaging and coherent original story using the following user-created blueprint. Preserve the supplied character names and premise. Do not copy existing books, comics, manhwa, films or copyrighted characters. Build a clear opening, escalating conflict, meaningful climax and satisfying ending. Use natural prose in the requested language. Do not claim factual events.\n\n"
            + latest + "\n\nReturn only the finished original story with a title and clear chapter/scene breaks.";
        status.setText("AI-তে গল্পের অনুরোধ পাঠানো হচ্ছে... ইন্টারনেট চালু রাখো।");
        new Thread(() -> {
            try {
                String result = AiProviderClient.generate(this, prompt);
                runOnUiThread(() -> {
                    latest = "MYTHRIX • AI GENERATED ORIGINAL STORY\n\n" + result;
                    output.setText(latest);
                    status.setText("AI গল্প তৈরি হয়েছে। পড়ে যাচাই করো; TXT Export দিয়ে সেভ করতে পারো।");
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("AI গল্প তৈরি হয়নি: " + e.getMessage()
                    + " — Gemini Settings, internet, model name ও quota পরীক্ষা করো।"));
            }
        }).start();
    }

    private void copyBlueprint() {
        if (latest.isEmpty()) generateBlueprint();
        if (latest.isEmpty()) return;
        android.content.ClipboardManager clipboard =
            (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Mythrix Story Blueprint", latest));
            status.setText("Blueprint কপি হয়েছে।");
        }
    }

    private void exportBlueprint() {
        if (latest.isEmpty()) generateBlueprint();
        if (latest.isEmpty()) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("text/plain");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Story_Blueprint.txt");
        startActivityForResult(intent, SAVE_BLUEPRINT);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != SAVE_BLUEPRINT || result != RESULT_OK || data == null) return;
        try {
            Uri uri = data.getData();
            OutputStream out = getContentResolver().openOutputStream(uri);
            if (out == null) throw new Exception("ফাইল খোলা যায়নি");
            out.write(latest.getBytes("UTF-8"));
            out.close();
            status.setText("Story Blueprint TXT সেভ হয়েছে।");
        } catch (Exception e) {
            status.setText("Export ব্যর্থ: " + e.getMessage());
        }
    }
}
