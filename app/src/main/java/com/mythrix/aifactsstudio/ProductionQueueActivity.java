package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Queue dashboard for durable project checkpoints. Production stages are advanced by their tools. */
public class ProductionQueueActivity extends Activity {
    private LinearLayout list;
    private TextView status;
    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(20), dp(16), dp(24)); page.setBackgroundColor(Color.rgb(10,18,38));
        TextView title = new TextView(this); title.setText("MYTHRIX • PRODUCTION QUEUE");
        title.setTextColor(Color.WHITE); title.setTextSize(20); title.setGravity(Gravity.CENTER); page.addView(title);
        TextView note = new TextView(this);
        note.setText("প্রজেক্টের অগ্রগতি ফোনে সংরক্ষিত থাকবে। এখানে queue record ও checkpoint দেখা যাবে। Image/TTS/Export কাজ চালু করার জন্য সংশ্লিষ্ট production tool ব্যবহার করতে হবে।");
        note.setTextColor(Color.LTGRAY); note.setPadding(0, dp(12), 0, dp(12)); page.addView(note);
        Button add = new Button(this); add.setText("নতুন Production Project"); add.setOnClickListener(v -> createProject()); page.addView(add);
        Button refresh = new Button(this); refresh.setText("Refresh Queue"); refresh.setOnClickListener(v -> render()); page.addView(refresh);
        status = new TextView(this); status.setTextColor(Color.rgb(255,190,70)); page.addView(status);
        list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); page.addView(list);
        Button back = new Button(this); back.setText("Back"); back.setOnClickListener(v -> finish()); page.addView(back);
        scroll.addView(page); setContentView(scroll); render();
    }

    private void createProject() {
        EditText input = new EditText(this); input.setHint("Project name");
        new AlertDialog.Builder(this).setTitle("New project").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Create", (d,w) -> {
                try { String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = "Untitled Manhwa Project";
                    ProjectQueueStore.create(this, name); render();
                } catch (Exception e) { status.setText("Save failed: " + e.getMessage()); }
            }).show();
    }

    private void render() {
        list.removeAllViews();
        try {
            JSONArray projects = ProjectQueueStore.list(this);
            status.setText("Saved projects: " + projects.length());
            for (int i = projects.length() - 1; i >= 0; i--) {
                JSONObject p = projects.getJSONObject(i);
                String id = p.optString("id");
                TextView item = new TextView(this);
                item.setText(p.optString("title") + "\nState: " + p.optString("state") + " • Next stage: " + p.optString("stage")
                    + "\nImages: " + p.optString("imagesState") + " | TTS: " + p.optString("ttsState")
                    + " | Export: " + p.optString("exportState")
                    + (p.optString("lastError").isEmpty() ? "" : "\nLast error: " + p.optString("lastError")));
                item.setTextColor(Color.WHITE); item.setPadding(dp(10), dp(12), dp(10), dp(12));
                item.setBackgroundColor(Color.rgb(25,35,58));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(6), 0, dp(6)); list.addView(item, lp);
                LinearLayout actions = new LinearLayout(this); actions.setOrientation(LinearLayout.HORIZONTAL);
                Button resume = new Button(this); resume.setText("Resume checkpoint");
                resume.setOnClickListener(v -> advance(id)); actions.addView(resume, new LinearLayout.LayoutParams(0, -2, 1));
                Button retry = new Button(this); retry.setText("Retry failed");
                retry.setOnClickListener(v -> { try { ProjectQueueStore.retry(this, id); render(); } catch (Exception e) { status.setText(e.getMessage()); } });
                actions.addView(retry, new LinearLayout.LayoutParams(0, -2, 1)); list.addView(actions);
                Button openStage = new Button(this); openStage.setText("Open current production tool");
                openStage.setAllCaps(false); openStage.setOnClickListener(v -> openStageTool(id));
                list.addView(openStage, new LinearLayout.LayoutParams(-1, -2));
            }
        } catch (Exception e) { status.setText("Queue could not be loaded: " + e.getMessage()); }
    }

    private void advance(String id) {
        try {
            JSONArray projects = ProjectQueueStore.list(this);
            for (int i = 0; i < projects.length(); i++) {
                JSONObject p = projects.getJSONObject(i); if (!id.equals(p.optString("id"))) continue;
                String stage = p.optString("stage", "images");
                String state = p.optString("state", "queued");
                if ("succeeded".equals(state)) { status.setText("এই project-এর বর্তমান checkpoint সম্পন্ন। পরের production tool থেকে পরবর্তী stage চালাও।"); return; }
                ProjectQueueStore.update(this, id, "paused".equals(state) ? "queued" : "running", stage, "");
                status.setText("Checkpoint updated. এখন " + stage + " stage-এর সংশ্লিষ্ট tool চালাও।"); render(); return;
            }
        } catch (Exception e) { status.setText("Could not resume: " + e.getMessage()); }
    }

    /** Opens the existing production screen for the saved checkpoint; it does not fake-complete a stage. */
    private void openStageTool(String id) {
        try {
            JSONArray projects = ProjectQueueStore.list(this);
            for (int i = 0; i < projects.length(); i++) {
                JSONObject p = projects.getJSONObject(i);
                if (!id.equals(p.optString("id"))) continue;
                String stage = p.optString("stage", "images");
                Intent next;
                if ("images".equals(stage)) {
                    next = new Intent(this, SceneImageAutomationActivity.class);
                    String story = getSharedPreferences("mythrix_one_command_draft", MODE_PRIVATE).getString("source", "");
                    if (!story.trim().isEmpty()) next.putExtra("mythrix_story", story);
                } else if ("tts".equals(stage)) {
                    next = new Intent(this, OfflineNarrationExportActivity.class);
                } else {
                    next = new Intent(this, ImageSlideshowActivity.class);
                }
                next.putExtra("mythrix_queue_project_id", id);
                startActivity(next);
                status.setText("Project: " + p.optString("title") + " • " + stage + " tool খোলা হয়েছে। কাজ শেষে Queue-তে ফিরে checkpoint update করো।");
                return;
            }
            status.setText("Project পাওয়া যায়নি। Queue Refresh করো।");
        } catch (Exception e) { status.setText("Production tool খোলা যায়নি: " + e.getMessage()); }
    }

}
