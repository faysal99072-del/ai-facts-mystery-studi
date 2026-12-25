package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local multi-project library. Projects remain on this device. */
public class ProjectLibraryActivity extends Activity {
    private static final String PREFS = "mythrix_project_library";
    private static final String KEY = "projects";
    private SharedPreferences prefs;
    private EditText nameField;
    private LinearLayout page;
    private LinearLayout projectList;
    private String currentUrl = "", currentChapter = "", currentNarration = "";

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        currentUrl = safe(getIntent().getStringExtra("novel_url"));
        currentChapter = safe(getIntent().getStringExtra("chapter_text"));
        currentNarration = safe(getIntent().getStringExtra("narration_text"));
        build();
    }

    private String safe(String value) { return value == null ? "" : value; }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(28));
        page.setBackgroundColor(Color.rgb(10, 18, 38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • PROJECT LIBRARY");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setTypeface(null, 1);
        title.setGravity(Gravity.CENTER);
        page.addView(title);

        TextView note = new TextView(this);
        note.setText("একাধিক গল্প আলাদা নামে ফোনে সেভ করে পরে আবার খুলতে পারবে।");
        note.setTextColor(Color.LTGRAY);
        note.setPadding(0, dp(12), 0, dp(14));
        page.addView(note);

        nameField = new EditText(this);
        nameField.setSingleLine(true);
        nameField.setHint("Project name লিখো");
        nameField.setTextColor(Color.WHITE);
        nameField.setHintTextColor(Color.GRAY);
        page.addView(nameField, params());

        Button save = new Button(this);
        save.setText("SAVE CURRENT PROJECT");
        save.setAllCaps(false);
        save.setOnClickListener(v -> saveCurrent());
        page.addView(save, params());

        Button refresh = new Button(this);
        refresh.setText("REFRESH PROJECT LIST");
        refresh.setAllCaps(false);
        refresh.setOnClickListener(v -> showProjects());
        page.addView(refresh, params());

        TextView help = new TextView(this);
        help.setText("কোনো প্রজেক্টে চাপ দিলে সেটি খুলবে। মুছতে হলে প্রজেক্টের ওপর কিছুক্ষণ চেপে ধরো।");
        help.setTextColor(Color.LTGRAY);
        help.setPadding(0, dp(10), 0, dp(10));
        page.addView(help);

        projectList = new LinearLayout(this);
        projectList.setOrientation(LinearLayout.VERTICAL);
        page.addView(projectList, new LinearLayout.LayoutParams(-1, -2));

        showProjects();
        setContentView(scroll);
    }

    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(5), 0, dp(9));
        return p;
    }

    private JSONArray readProjects() {
        try { return new JSONArray(prefs.getString(KEY, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private void saveCurrent() {
        String name = nameField.getText().toString().trim();
        if (name.isEmpty()) {
            Toast.makeText(this, "আগে Project name লেখো।", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            JSONArray old = readProjects();
            JSONArray updated = new JSONArray();
            for (int i = 0; i < old.length(); i++) {
                JSONObject item = old.optJSONObject(i);
                if (item != null && !name.equalsIgnoreCase(item.optString("name"))) updated.put(item);
            }
            JSONObject project = new JSONObject();
            project.put("name", name);
            project.put("novel_url", currentUrl);
            project.put("chapter_text", currentChapter);
            project.put("narration_text", currentNarration);
            project.put("updated_at", System.currentTimeMillis());
            updated.put(project);
            prefs.edit().putString(KEY, updated.toString()).apply();
            nameField.setText("");
            Toast.makeText(this, "Project ফোনে সেভ হয়েছে।", Toast.LENGTH_SHORT).show();
            showProjects();
        } catch (Exception e) {
            Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showProjects() {
        projectList.removeAllViews();
        JSONArray projects = readProjects();
        if (projects.length() == 0) {
            TextView empty = new TextView(this);
            empty.setText("এখনো কোনো saved project নেই।");
            empty.setTextColor(Color.LTGRAY);
            empty.setPadding(0, dp(12), 0, dp(12));
            projectList.addView(empty);
            return;
        }
        for (int i = 0; i < projects.length(); i++) {
            JSONObject item = projects.optJSONObject(i);
            if (item == null) continue;
            final String projectName = item.optString("name", "Untitled");
            final String url = item.optString("novel_url", "");
            final String chapter = item.optString("chapter_text", "");
            final String narration = item.optString("narration_text", "");
            Button row = new Button(this);
            row.setAllCaps(false);
            row.setText(projectName + "  •  " + (narration.isEmpty() ? "Narration empty" : "Narration saved"));
            row.setOnClickListener(v -> loadProject(url, chapter, narration));
            row.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this)
                    .setTitle("প্রজেক্ট মুছবে?")
                    .setMessage(projectName + " মুছে যাবে।")
                    .setNegativeButton("না", null)
                    .setPositiveButton("মুছে ফেলো", (d, which) -> deleteProject(projectName))
                    .show();
                return true;
            });
            projectList.addView(row, params());
        }
    }

    private void loadProject(String url, String chapter, String narration) {
        Intent result = new Intent();
        result.putExtra("novel_url", url);
        result.putExtra("chapter_text", chapter);
        result.putExtra("narration_text", narration);
        setResult(RESULT_OK, result);
        finish();
    }

    private void deleteProject(String name) {
        JSONArray old = readProjects();
        JSONArray updated = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null && !name.equals(item.optString("name"))) updated.put(item);
        }
        prefs.edit().putString(KEY, updated.toString()).apply();
        Toast.makeText(this, "Project মুছে ফেলা হয়েছে।", Toast.LENGTH_SHORT).show();
        showProjects();
    }
}
