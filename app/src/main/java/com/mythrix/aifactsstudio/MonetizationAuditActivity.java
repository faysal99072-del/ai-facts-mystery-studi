package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.content.SharedPreferences;
import android.text.TextWatcher;
import android.text.Editable;
import java.util.HashSet;
import java.util.Locale;

/**
 * A local pre-publish checklist. Scores are editorial guidance only;
 * they do not predict or guarantee platform monetization decisions.
 */
public class MonetizationAuditActivity extends Activity {
    private EditText script, analysis, visualNotes;
    private CheckBox rights, attribution, originalCommentary, usefulContext,
        audienceEngagement, narrationReviewed, humanIntroOutro, uniqueVisuals, contextReview;
    private TextView result;
    private SharedPreferences prefs;

    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mythrix_monetization_audit", MODE_PRIVATE);
        build();
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(20), dp(16), dp(28));
        page.setBackgroundColor(Color.rgb(10,18,38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • MONETIZATION AUDIT");
        title.setTextColor(Color.WHITE); title.setTextSize(20);
        title.setGravity(Gravity.CENTER); title.setTypeface(null, 1);
        page.addView(title);

        TextView intro = label("ভিডিও প্রকাশের আগে নিজের কাজ যাচাই করো। এটি কোনো YouTube approval checker নয়; স্কোর শুধু editorial checklist.");
        page.addView(intro);

        addLabel(page, "SCRIPT / NARRATION");
        script = edit(page, "এখানে সম্পূর্ণ narration/script পেস্ট করো...", 8);
        addLabel(page, "নিজস্ব বিশ্লেষণ / দর্শককে নতুন কী দিচ্ছ?");
        analysis = edit(page, "নিজের ব্যাখ্যা, তুলনা, কারণ, প্রেক্ষাপট ও takeaway লিখো...", 4);
        addLabel(page, "VISUAL PLAN / SOURCES");
        visualNotes = edit(page, "কোন visuals নিজে তৈরি, কোন source ব্যবহার, permission বা license কোথায় আছে লিখো...", 4);

        addLabel(page, "ORIGINALITY • 25 POINTS");
        originalCommentary = check(page, "নিজস্ব বিশ্লেষণ ও ব্যাখ্যা যোগ করেছি (15)");
        usefulContext = check(page, "গল্পের সারাংশের বাইরে নতুন context / takeaway দিয়েছি (10)");

        addLabel(page, "HUMAN VALUE • 20 POINTS");
        audienceEngagement = check(page, "শুরু / মাঝখান / শেষে স্বাভাবিক দর্শক-প্রশ্ন বা engagement রেখেছি (10)");
        contextReview = check(page, "তথ্য বা দাবির প্রেক্ষাপট যাচাই করেছি (10)");

        addLabel(page, "COPYRIGHT WORKFLOW • 20 POINTS");
        rights = check(page, "ব্যবহৃত গল্প, ছবি, সংগীত ও assets-এর প্রয়োজনীয় permission / license যাচাই করেছি (12)");
        attribution = check(page, "প্রয়োজনীয় source / attribution নোট করেছি (8)");
        TextView warning = label("সতর্কতা: এই checkbox আইনগত অধিকার প্রমাণ করে না। অনুমতি না থাকলে শুধু credit দিলেই copyrighted কাজ ব্যবহারের অধিকার তৈরি হয় না।");
        warning.setTextColor(Color.rgb(255,190,90)); page.addView(warning);

        addLabel(page, "NARRATION QUALITY • 15 POINTS");
        humanIntroOutro = check(page, "নিজস্ব intro / outro এবং স্বাভাবিক কথার flow আছে (8)");
        narrationReviewed = check(page, "উচ্চারণ, pause, emotion ও script নিজে review করেছি (7)");

        addLabel(page, "VISUAL QUALITY • 10 POINTS");
        uniqueVisuals = check(page, "Visuals scene অনুযায়ী বদলায়; শুধু একই ছবি বারবার নয় (10)");

        Button load = new Button(this); load.setText("One-Command Draft থেকে Script Load");
        load.setAllCaps(false); load.setOnClickListener(v -> loadDraft()); page.addView(load, params());
        Button score = new Button(this); score.setText("CHECK VIDEO • SCORE");
        score.setAllCaps(false); score.setOnClickListener(v -> calculate()); page.addView(score, params());

        result = label("এখনো audit করা হয়নি।");
        result.setTextColor(Color.WHITE); result.setTextSize(16);
        result.setPadding(0, dp(14), 0, dp(14)); page.addView(result);

        Button save = new Button(this); save.setText("Audit Draft Save");
        save.setAllCaps(false); save.setOnClickListener(v -> { saveDraft(); Toast.makeText(this, "Audit draft saved on this phone", Toast.LENGTH_SHORT).show(); });
        page.addView(save, params());
        Button back = new Button(this); back.setText("Back"); back.setOnClickListener(v -> finish()); page.addView(back, params());

        restore();
        setContentView(scroll);
    }

    private TextView label(String text) {
        TextView t = new TextView(this); t.setText(text); t.setTextColor(Color.LTGRAY);
        t.setPadding(0, dp(8), 0, dp(8)); return t;
    }
    private void addLabel(LinearLayout page, String text) {
        TextView t = label(text); t.setTextColor(Color.rgb(255,190,70)); t.setTypeface(null, 1);
        t.setPadding(0, dp(15), 0, dp(5)); page.addView(t);
    }
    private EditText edit(LinearLayout page, String hint, int lines) {
        EditText e = new EditText(this); e.setTextColor(Color.WHITE); e.setHintTextColor(Color.GRAY);
        e.setHint(hint); e.setGravity(Gravity.TOP); e.setMinLines(lines);
        e.setPadding(dp(10), dp(9), dp(10), dp(9)); page.addView(e, params()); return e;
    }
    private CheckBox check(LinearLayout page, String text) {
        CheckBox c = new CheckBox(this); c.setText(text); c.setTextColor(Color.WHITE);
        page.addView(c, params()); return c;
    }
    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(4), 0, dp(7)); return p;
    }
    private void loadDraft() {
        SharedPreferences d = getSharedPreferences("mythrix_one_command_draft", MODE_PRIVATE);
        String out = d.getString("aiOutput", "");
        String source = d.getString("source", "");
        script.setText(out.isEmpty() ? source : out);
        Toast.makeText(this, out.isEmpty() && source.isEmpty()
            ? "One-Command draft পাওয়া যায়নি" : "Draft loaded; review before scoring", Toast.LENGTH_LONG).show();
    }
    private int repeatedSentenceCount(String text) {
        String[] parts = text.toLowerCase(Locale.ROOT).split("[.!?\\n]+");
        HashSet<String> seen = new HashSet<>();
        int repeated = 0;
        for (String part : parts) {
            String s = part.trim().replaceAll("\\s+", " ");
            if (s.length() < 35) continue;
            if (!seen.add(s)) repeated++;
        }
        return repeated;
    }
    private void calculate() {
        String text = script.getText().toString().trim();
        int originality = (originalCommentary.isChecked() ? 15 : 0) + (usefulContext.isChecked() ? 10 : 0);
        int human = (audienceEngagement.isChecked() ? 10 : 0) + (contextReview.isChecked() ? 10 : 0);
        int copyright = (rights.isChecked() ? 12 : 0) + (attribution.isChecked() ? 8 : 0);
        int narration = (humanIntroOutro.isChecked() ? 8 : 0) + (narrationReviewed.isChecked() ? 7 : 0);
        int visuals = uniqueVisuals.isChecked() ? 10 : 0;
        int repeats = repeatedSentenceCount(text);
        int repetition = repeats == 0 ? 10 : Math.max(0, 10 - repeats * 2);
        int total = originality + human + copyright + narration + visuals + repetition;

        StringBuilder report = new StringBuilder();
        report.append("EDITORIAL CHECK SCORE: ").append(total).append(" / 100\n\n")
            .append("Originality: ").append(originality).append("/25\n")
            .append("Human value: ").append(human).append("/20\n")
            .append("Copyright workflow: ").append(copyright).append("/20\n")
            .append("Narration: ").append(narration).append("/15\n")
            .append("Visual quality: ").append(visuals).append("/10\n")
            .append("Repetition: ").append(repetition).append("/10\n\n");
        if (text.length() < 500) report.append("• Script খুব ছোট বা এখনো যোগ করা হয়নি—সম্পূর্ণ script দিয়ে আবার audit করো.\n");
        if (repeats > 0) report.append("• সম্ভাব্য repeated sentence পাওয়া গেছে: ").append(repeats).append(". নিজে review করো.\n");
        if (!rights.isChecked()) report.append("• Rights / permission যাচাই অসম্পূর্ণ—প্রকাশের আগে নিশ্চিত হও.\n");
        if (!originalCommentary.isChecked()) report.append("• শুধু summary নয়, meaningful original analysis যোগ করো.\n");
        if (total >= 80) report.append("\nChecklist অনুযায়ী প্রস্তুতি ভালো; তবুও manual review দরকার.");
        else if (total >= 55) report.append("\nকিছু গুরুত্বপূর্ণ অংশ অসম্পূর্ণ—সংশোধন করে আবার check করো.");
        else report.append("\nএখনো বেশ কিছু গুরুত্বপূর্ণ কাজ বাকি.");
        report.append("\n\nমনে রেখো: এই স্কোর YouTube monetization, copyright clearance বা approval নিশ্চিত করে না.");
        result.setText(report.toString());
        saveDraft();
    }
    private void restore() {
        script.setText(prefs.getString("script", ""));
        analysis.setText(prefs.getString("analysis", ""));
        visualNotes.setText(prefs.getString("visualNotes", ""));
        originalCommentary.setChecked(prefs.getBoolean("original", false));
        usefulContext.setChecked(prefs.getBoolean("useful", false));
        audienceEngagement.setChecked(prefs.getBoolean("engagement", false));
        rights.setChecked(prefs.getBoolean("rights", false));
        attribution.setChecked(prefs.getBoolean("attribution", false));
        narrationReviewed.setChecked(prefs.getBoolean("narration", false));
        humanIntroOutro.setChecked(prefs.getBoolean("intro", false));
        uniqueVisuals.setChecked(prefs.getBoolean("visuals", false));
        contextReview.setChecked(prefs.getBoolean("context", false));
    }
    private void saveDraft() {
        if (script == null) return;
        prefs.edit().putString("script", script.getText().toString())
            .putString("analysis", analysis.getText().toString())
            .putString("visualNotes", visualNotes.getText().toString())
            .putBoolean("original", originalCommentary.isChecked())
            .putBoolean("useful", usefulContext.isChecked())
            .putBoolean("engagement", audienceEngagement.isChecked())
            .putBoolean("rights", rights.isChecked())
            .putBoolean("attribution", attribution.isChecked())
            .putBoolean("narration", narrationReviewed.isChecked())
            .putBoolean("intro", humanIntroOutro.isChecked())
            .putBoolean("visuals", uniqueVisuals.isChecked())
            .putBoolean("context", contextReview.isChecked()).apply();
    }
    @Override protected void onPause() { super.onPause(); saveDraft(); }
}
