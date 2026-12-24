package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.OutputStream;

/**
 * First stage of Mythrix's one-command creator.
 * This screen collects a creator command and builds a portable production brief.
 * Actual AI generation and final multi-track rendering are separate pipeline stages.
 */
public class OneCommandVideoActivity extends Activity {
    private static final int SAVE_BRIEF = 501;
    private EditText commandField, sourceField, durationField, languageField;
    private TextView status;
    private String latestBrief = "";
    private String latestScenePlan = "";

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • ONE-COMMAND CREATOR");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView intro = new TextView(this);
        intro.setText("একটি নির্দেশে ভিডিও প্রজেক্টের কাজ শুরু করার জায়গা। প্রথমে নির্দেশ, গল্প ও ভিডিওর ধরন দাও।");
        intro.setTextColor(Color.LTGRAY);
        intro.setPadding(0, dp(12), 0, dp(16));
        page.addView(intro);

        addLabel(page, "তোমার কমান্ড");
        commandField = addEdit(page, "উদাহরণ: এই গল্প দিয়ে ৬ মিনিটের Roman Hindi manhwa explanation video তৈরি করো।", 4);

        addLabel(page, "গল্প / Chapter Text");
        sourceField = addEdit(page, "এখানে গল্পের লেখা পেস্ট করো।", 8);

        addLabel(page, "ভিডিওর দৈর্ঘ্য (মিনিট)");
        durationField = addEdit(page, "6", 1);

        addLabel(page, "ভাষা");
        languageField = addEdit(page, "Roman Hindi", 1);

        Button prepare = new Button(this);
        prepare.setText("প্রোডাকশন প্ল্যান তৈরি");
        prepare.setAllCaps(false);
        prepare.setOnClickListener(v -> prepareBrief());
        page.addView(prepare, params());

        Button save = new Button(this);
        save.setText("প্রোডাকশন প্ল্যান সেভ");
        save.setAllCaps(false);
        save.setOnClickListener(v -> saveBrief());
        page.addView(save, params());

        Button scenes = new Button(this);
        scenes.setText("দৃশ্যভিত্তিক Scene Plan তৈরি");
        scenes.setAllCaps(false);
        scenes.setOnClickListener(v -> createScenePlan());
        page.addView(scenes, params());

        Button saveScenes = new Button(this);
        saveScenes.setText("Scene Plan Export");
        saveScenes.setAllCaps(false);
        saveScenes.setOnClickListener(v -> saveScenePlan());
        page.addView(saveScenes, params());

        status = new TextView(this);
        status.setText("অবস্থা: এখনো কোনো প্রজেক্ট তৈরি হয়নি।");
        status.setTextColor(Color.WHITE);
        status.setPadding(0, dp(14), 0, dp(10));
        page.addView(status);
        setContentView(scroll);
    }

    private void addLabel(LinearLayout page, String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(Color.rgb(255, 190, 70));
        label.setTypeface(null, 1);
        label.setPadding(0, dp(14), 0, dp(5));
        page.addView(label);
    }

    private EditText addEdit(LinearLayout page, String hint, int lines) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setTextColor(Color.WHITE);
        field.setHintTextColor(Color.GRAY);
        field.setGravity(Gravity.TOP);
        field.setMinLines(lines);
        field.setPadding(dp(12), dp(10), dp(12), dp(10));
        page.addView(field, params());
        return field;
    }

    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(5), 0, dp(10));
        return p;
    }

    private void prepareBrief() {
        String command = commandField.getText().toString().trim();
        String source = sourceField.getText().toString().trim();
        String duration = durationField.getText().toString().trim();
        String language = languageField.getText().toString().trim();

        if (command.isEmpty()) {
            status.setText("প্রথমে তোমার ভিডিও তৈরির কমান্ড লিখো।");
            return;
        }
        if (source.isEmpty()) {
            status.setText("গল্প বা Chapter Text দাও।");
            return;
        }
        int minutes;
        try {
            minutes = Integer.parseInt(duration);
            if (minutes < 1 || minutes > 60) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            status.setText("ভিডিওর দৈর্ঘ্য ১ থেকে ৬০ মিনিটের মধ্যে দাও।");
            return;
        }

        latestBrief =
            "MYTHRIX ONE-COMMAND VIDEO PROJECT\n" +
            "================================\n\n" +
            "COMMAND\n" + command + "\n\n" +
            "TARGET DURATION\n" + minutes + " minutes\n\n" +
            "NARRATION LANGUAGE\n" + (language.isEmpty() ? "Not specified" : language) + "\n\n" +
            "SOURCE STORY\n" + source + "\n\n" +
            "PRODUCTION PIPELINE\n" +
            "1. Analyze source and create an original narration script.\n" +
            "2. Review names, continuity, facts and monetization risks.\n" +
            "3. Create a scene-by-scene visual plan.\n" +
            "4. Generate or select licensed visual assets.\n" +
            "5. Create narration and synchronized subtitles.\n" +
            "6. Assemble video, audio, transitions and captions.\n" +
            "7. Render and validate the final MP4.\n\n" +
            "CURRENT STATUS\n" +
            "Project brief prepared. AI service connection, asset sourcing and full MP4 rendering are not yet connected in this app.\n";

        status.setText("প্রজেক্টের নির্দেশ ও প্রোডাকশন প্ল্যান তৈরি হয়েছে। পরের ধাপে AI ও ভিডিও রেন্ডারিং সংযোগ করতে হবে।");
        Toast.makeText(this, "Production brief ready", Toast.LENGTH_SHORT).show();
    }

    private void createScenePlan() {
        String source = sourceField.getText().toString().trim();
        if (source.isEmpty()) {
            status.setText("আগে গল্প বা Chapter Text দাও।");
            return;
        }
        int minutes;
        try {
            minutes = Integer.parseInt(durationField.getText().toString().trim());
            if (minutes < 1 || minutes > 60) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            status.setText("ভিডিওর দৈর্ঘ্য ১ থেকে ৬০ মিনিটের মধ্যে দাও।");
            return;
        }

        // Offline segmentation only; it does not invent story events.
        String[] sentences = source.split("(?<=[.!?।])\\s+|\\n+");
        java.util.ArrayList<String> parts = new java.util.ArrayList<>();
        for (String sentence : sentences) {
            String item = sentence.trim();
            if (!item.isEmpty()) parts.add(item);
        }
        if (parts.isEmpty()) parts.add(source);

        int sceneCount = Math.max(1, Math.min(240, minutes * 4));
        StringBuilder plan = new StringBuilder();
        plan.append("MYTHRIX SCENE-BY-SCENE PLAN\n");
        plan.append("==========================\n");
        plan.append("Duration: ").append(minutes).append(" minutes\n");
        plan.append("Scenes: ").append(sceneCount).append("\n");
        plan.append("Narration language: ").append(languageField.getText().toString().trim()).append("\n");
        plan.append("Mode: Offline text organization; verify visuals and narration before export.\n\n");

        for (int i = 0; i < sceneCount; i++) {
            int from = (int)(((long)i * parts.size()) / sceneCount);
            int to = (int)(((long)(i + 1) * parts.size()) / sceneCount);
            if (to <= from && from < parts.size()) to = from + 1;
            plan.append("SCENE ").append(i + 1).append(" (").append(i * 15)
                .append("-").append((i + 1) * 15).append(" sec)\n");
            if (from >= parts.size()) {
                plan.append("Narration: [Add a short transition or pause after reviewing the story.]\n");
            } else {
                for (int j = from; j < Math.min(to, parts.size()); j++) {
                    plan.append("Narration: ").append(parts.get(j)).append("\n");
                }
            }
            plan.append("Visual direction: Choose a licensed or original visual that accurately represents this narration. Keep character appearance and scene continuity consistent.\n");
            plan.append("Editing: Use a clean cut or a subtle transition; keep subtitles synchronized with the final voice track.\n\n");
        }
        latestScenePlan = plan.toString();
        status.setText("অফলাইন Scene Plan তৈরি হয়েছে: " + sceneCount + "টি scene। এটি এখনো ভিডিও render করেনি।");
        Toast.makeText(this, "Scene plan ready", Toast.LENGTH_SHORT).show();
    }

    private void saveScenePlan() {
        if (latestScenePlan.isEmpty()) {
            createScenePlan();
            if (latestScenePlan.isEmpty()) return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("text/plain");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Scene_Plan.txt");
        startActivityForResult(intent, 502);
    }

    private void saveBrief() {
        if (latestBrief.isEmpty()) {
            prepareBrief();
            if (latestBrief.isEmpty()) return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("text/plain");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Video_Project.txt");
        startActivityForResult(intent, SAVE_BRIEF);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == SAVE_BRIEF || requestCode == 502) && resultCode == RESULT_OK && data != null) {
            try {
                Uri uri = data.getData();
                OutputStream out = getContentResolver().openOutputStream(uri);
                if (out == null) throw new Exception("ফাইল খোলা যায়নি");
                String content = requestCode == SAVE_BRIEF ? latestBrief : latestScenePlan;
                out.write(content.getBytes("UTF-8"));
                out.close();
                status.setText(requestCode == SAVE_BRIEF ? "প্রোডাকশন প্ল্যান সেভ হয়েছে।" : "Scene Plan Export হয়েছে।");
            } catch (Exception e) {
                status.setText("সেভ করা যায়নি: " + e.getMessage());
            }
        }
    }
}
