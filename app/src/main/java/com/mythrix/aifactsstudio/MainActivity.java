package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.net.Uri;

import java.net.URL;
import java.net.HttpURLConnection;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    LinearLayout root;
    EditText novelUrl, chapterText, narrationText;
    ExecutorService executor = Executors.newSingleThreadExecutor();
    SharedPreferences draftPrefs;
    boolean restoringDraft = false;

    int dp(int v) {
        return (int)(v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUI();
    }

    void buildUI() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(25), dp(20), dp(25));
        root.setBackgroundColor(Color.rgb(10, 18, 38));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("MYTHRIX MANHWA AI STUDIO");
        title.setTextColor(Color.WHITE);
        title.setTextSize(23);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Novel Reader • Hindi Narration • Offline TTS");
        subtitle.setTextColor(Color.LTGRAY);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(10), 0, dp(25));
        root.addView(subtitle);

        addLabel("NOVEL URL");
        novelUrl = new EditText(this);
        novelUrl.setSingleLine(true);
        novelUrl.setHint("Paste novel chapter URL");
        novelUrl.setTextColor(Color.WHITE);
        novelUrl.setHintTextColor(Color.GRAY);
        novelUrl.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(novelUrl, params());
        addButton("LOAD CHAPTER", v -> loadChapter());

        addLabel("CHAPTER TEXT");
        chapterText = new EditText(this);
        chapterText.setHint("Loaded chapter text will appear here...");
        chapterText.setTextColor(Color.WHITE);
        chapterText.setHintTextColor(Color.GRAY);
        chapterText.setGravity(Gravity.TOP);
        chapterText.setMinLines(7);
        chapterText.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.addView(chapterText, params());

        addLabel("HINDI NARRATION");
        narrationText = new EditText(this);
        narrationText.setHint("Enter Roman Hindi narration here...");
        narrationText.setTextColor(Color.WHITE);
        narrationText.setHintTextColor(Color.GRAY);
        narrationText.setGravity(Gravity.TOP);
        narrationText.setMinLines(7);
        narrationText.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.addView(narrationText, params());

        addButton("OPEN BACKGROUND OFFLINE TTS", v -> openOfflineTts());
        addButton("CREATE OFFLINE NARRATION WAV", v -> openOfflineTts());

        addButton("ADD NARRATION TO VIDEO • MP4 EXPORT", v -> {
            Intent render = new Intent(this, NarrationVideoExportActivity.class);
            startActivity(render);
        });
        addButton("STOP BACKGROUND TTS", v -> {
            Intent stop = new Intent(this, OfflineNarrationTtsService.class);
            stop.setAction(OfflineNarrationTtsService.ACTION_CANCEL);
            startService(stop);
            Toast.makeText(this, "TTS বন্ধ করার অনুরোধ পাঠানো হয়েছে", Toast.LENGTH_SHORT).show();
        });
        addButton("SAVE NARRATION", v -> saveFile());
        addButton("SAVE FULL PROJECT • JSON", v -> saveProjectFile());
        addButton("LOAD FULL PROJECT • JSON", v -> loadProjectFile());

        addLabel("OFFLINE AI WORKSPACE • TTS + VIDEO EDITING");
        addButton("🎙 OPEN OFFLINE TTS WORKSPACE", v -> openOfflineTts());

        addButton("🎬 OPEN OFFLINE VIDEO EDITING WORKSPACE", v -> {
            Intent workspace = new Intent(this, OfflineVideoWorkspaceActivity.class);
            startActivity(workspace);
        });

        addLabel("MULTI IMAGE GENERATION • API ENGINE");
        addButton("AUTO SCENE → IMAGE WORKFLOW", v -> {
            Intent auto = new Intent(this, SceneImageAutomationActivity.class);
            String source = narrationText.getText().toString().trim();
            if (source.isEmpty()) source = chapterText.getText().toString();
            auto.putExtra("mythrix_story", source);
            startActivity(auto);
        });
        addButton("GENERATE MANHWA IMAGES • BATCH", v -> {
            Intent images = new Intent(this, ImageApiBatchActivity.class);
            startActivity(images);
        });
        addButton("IMAGE API SETTINGS • GEMINI / HUGGING FACE", v -> {
            Intent settings = new Intent(this, AiSettingsActivity.class);
            startActivity(settings);
        });

        addLabel("PRODUCTION MANAGEMENT");
        addButton("PRODUCTION QUEUE • RESUME / RETRY", v -> {
            startActivity(new Intent(this, ProductionQueueActivity.class));
        });

        addLabel("MORE VIDEO TOOLS");
        addButton("CREATE IMAGE + NARRATION SLIDESHOW MP4", v -> {
            Intent slideshow = new Intent(this, ImageSlideshowActivity.class);
            startActivity(slideshow);
        });

        addButton("ADD NARRATION TO VIDEO • MP4 EXPORT", v -> {
            Intent render = new Intent(this, NarrationVideoExportActivity.class);
            startActivity(render);
        });

        addButton("OPEN VIDEO CUTTER / MERGE", v -> {
            Intent editor = new Intent(this, OfflineVideoEditorActivity.class);
            startActivity(editor);
        });

        addButton("STORY WORKSHOP • STORY BLUEPRINT", v -> {
            Intent story = new Intent(this, StoryCreatorActivity.class);
            startActivity(story);
        });

        addButton("MONETIZATION-FRIENDLY VIDEO AUDIT", v -> {\n            startActivity(new Intent(this, MonetizationAuditActivity.class));\n        });\n\n        addButton("ONE-COMMAND VIDEO CREATOR", v -> {
            Intent creator = new Intent(this, OneCommandVideoActivity.class);
            startActivity(creator);
        });

        addButton("DAILY CREATOR INTELLIGENCE • TRENDS + ANALYTICS", v -> {
            Intent intelligence = new Intent(this, DailyCreatorIntelligenceActivity.class);
            startActivity(intelligence);
        });

        addButton("PROJECT MANAGER • SAVE / LOAD", v -> {
            Intent projects = new Intent(this, ProjectLibraryActivity.class);
            projects.putExtra("novel_url", novelUrl.getText().toString());
            projects.putExtra("chapter_text", chapterText.getText().toString());
            projects.putExtra("narration_text", narrationText.getText().toString());
            startActivityForResult(projects, 202);
        });

        addButton("CLEAR ALL", v -> {
            chapterText.setText("");
            narrationText.setText("");
            novelUrl.setText("");
            if (draftPrefs != null) draftPrefs.edit().clear().apply();
            Toast.makeText(this, "Draft cleared", Toast.LENGTH_SHORT).show();
        });

        TextView footer = new TextView(this);
        footer.setText("MYTHRIX STUDIO • VERSION 2.1");
        footer.setTextColor(Color.GRAY);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(25), 0, dp(10));
        root.addView(footer);

        draftPrefs = getSharedPreferences("mythrix_project_draft", MODE_PRIVATE);
        restoreDraft();
        attachDraftAutosave(novelUrl);
        attachDraftAutosave(chapterText);
        attachDraftAutosave(narrationText);

        setContentView(scroll);
    }

    LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(5), 0, dp(12));
        return p;
    }

    void addLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(Color.rgb(255, 190, 70));
        label.setTextSize(13);
        label.setTypeface(null, 1);
        label.setPadding(0, dp(15), 0, dp(5));
        root.addView(label);
    }

    void addButton(String text, android.view.View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(listener);
        root.addView(b, params());
    }


    void restoreDraft() {
        restoringDraft = true;
        novelUrl.setText(draftPrefs.getString("novel_url", ""));
        chapterText.setText(draftPrefs.getString("chapter_text", ""));
        narrationText.setText(draftPrefs.getString("narration_text", ""));
        restoringDraft = false;
    }

    void attachDraftAutosave(EditText field) {
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (restoringDraft || draftPrefs == null) return;
                String key;
                if (field == novelUrl) key = "novel_url";
                else if (field == chapterText) key = "chapter_text";
                else key = "narration_text";
                draftPrefs.edit().putString(key, s.toString()).apply();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
    }

    @Override
    protected void onPause() {
        if (draftPrefs != null && novelUrl != null && chapterText != null && narrationText != null) {
            draftPrefs.edit()
                .putString("novel_url", novelUrl.getText().toString())
                .putString("chapter_text", chapterText.getText().toString())
                .putString("narration_text", narrationText.getText().toString())
                .apply();
        }
        super.onPause();
    }

    void loadChapter() {
        String address = novelUrl.getText().toString().trim();
        if (!address.startsWith("https://")) {
            Toast.makeText(this, "Enter a valid HTTPS URL", Toast.LENGTH_SHORT).show();
            return;
        }
        chapterText.setText("Loading chapter...");
        executor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(address);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setRequestProperty("User-Agent", "Mozilla/5.0");
                int response = connection.getResponseCode();
                if (response != 200) throw new Exception("HTTP error: " + response);

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), "UTF-8"));
                StringBuilder html = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    html.append(line).append("\n");
                    if (html.length() > 1500000) break;
                }
                reader.close();

                String clean = html.toString()
                    .replaceAll("(?is)<script.*?</script>", " ")
                    .replaceAll("(?is)<style.*?</style>", " ")
                    .replaceAll("(?i)<br\\s*/?>", "\n")
                    .replaceAll("(?i)</p>", "\n\n")
                    .replaceAll("(?s)<[^>]+>", " ")
                    .replace("&nbsp;", " ").replace("&amp;", "&")
                    .replace("&quot;", "\"").replace("&#39;", "'")
                    .replace("&lt;", "<").replace("&gt;", ">")
                    .replaceAll("\\s+", " ").trim();

                runOnUiThread(() -> {
                    chapterText.setText(clean);
                    Toast.makeText(this, "Chapter loaded. Check extracted text.",
                        Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    chapterText.setText("");
                    Toast.makeText(this, "Could not load chapter: " + e.getMessage(),
                        Toast.LENGTH_LONG).show();
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    void saveProjectFile() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("application/json");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Project.json");
        startActivityForResult(intent, 301);
    }

    void loadProjectFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, 302);
    }

    void writeProjectFile(Uri uri) {
        try {
            org.json.JSONObject project = new org.json.JSONObject();
            project.put("format", "mythrix-project");
            project.put("version", 1);
            project.put("novel_url", novelUrl.getText().toString());
            project.put("chapter_text", chapterText.getText().toString());
            project.put("narration_text", narrationText.getText().toString());
            try (OutputStream output = getContentResolver().openOutputStream(uri, "w")) {
                if (output == null) throw new IOException("Cannot open destination");
                output.write(project.toString(2).getBytes("UTF-8"));
            }
            Toast.makeText(this, "Full project exported successfully", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Project export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    void readProjectFile(Uri uri) {
        try (InputStream input = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("Cannot open selected file");
            byte[] bytes = new byte[8192];
            int count;
            while ((count = input.read(bytes)) != -1) {
                buffer.write(bytes, 0, count);
                if (buffer.size() > 5 * 1024 * 1024) throw new IOException("Project file is too large");
            }
            org.json.JSONObject project = new org.json.JSONObject(buffer.toString("UTF-8"));
            if (!"mythrix-project".equals(project.optString("format"))) {
                throw new IOException("This is not a Mythrix project file");
            }
            restoringDraft = true;
            novelUrl.setText(project.optString("novel_url", ""));
            chapterText.setText(project.optString("chapter_text", ""));
            narrationText.setText(project.optString("narration_text", ""));
            restoringDraft = false;
            if (draftPrefs != null) {
                draftPrefs.edit()
                    .putString("novel_url", novelUrl.getText().toString())
                    .putString("chapter_text", chapterText.getText().toString())
                    .putString("narration_text", narrationText.getText().toString())
                    .apply();
            }
            Toast.makeText(this, "Project loaded successfully", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            restoringDraft = false;
            Toast.makeText(this, "Project load failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    void openOfflineTts() {
        String text = narrationText.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "আগে Roman Hindi narration দাও", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent narrationExport = new Intent(this, OfflineNarrationExportActivity.class);
        narrationExport.putExtra("mythrix_narration", text);
        startActivity(narrationExport);
    }

    void saveFile() {
        String text = narrationText.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "Nothing to save", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("text/plain");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Narration.txt");
        startActivityForResult(intent, 101);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 202 && resultCode == RESULT_OK && data != null) {
            novelUrl.setText(data.getStringExtra("novel_url") == null ? "" : data.getStringExtra("novel_url"));
            chapterText.setText(data.getStringExtra("chapter_text") == null ? "" : data.getStringExtra("chapter_text"));
            narrationText.setText(data.getStringExtra("narration_text") == null ? "" : data.getStringExtra("narration_text"));
            Toast.makeText(this, "Project loaded into workspace", Toast.LENGTH_SHORT).show();
            return;
        }
        if ((requestCode == 301 || requestCode == 302) && resultCode == RESULT_OK && data != null && data.getData() != null) {
            if (requestCode == 301) writeProjectFile(data.getData());
            else readProjectFile(data.getData());
            return;
        }
        if (requestCode == 101 && resultCode == RESULT_OK && data != null) {
            try {
                Uri uri = data.getData();
                OutputStream output = getContentResolver().openOutputStream(uri);
                if (output == null) throw new IOException("Cannot open output file");
                output.write(narrationText.getText().toString().getBytes("UTF-8"));
                output.close();
                Toast.makeText(this, "Narration saved successfully", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
