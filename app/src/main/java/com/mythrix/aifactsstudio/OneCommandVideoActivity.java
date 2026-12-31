package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.content.ClipboardManager;
import android.content.ClipData;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * First stage of Mythrix's one-command creator.
 * This screen collects a creator command and builds a portable production brief.
 * Actual AI generation and final multi-track rendering are separate pipeline stages.
 */
public class OneCommandVideoActivity extends Activity {
    private static final int SAVE_BRIEF = 501;
    private static final int IMPORT_SOURCE = 504;
    private static final int EXPORT_FLOW_PROMPTS = 505;
    private static final int EXPORT_SUBTITLE_DRAFT = 506;
    private static final int EXPORT_SUBTITLE_SRT = 507;
    private EditText commandField, sourceField, durationField, languageField, aiOutput;
    private String latestAiOutput = "";
    private TextView status;
    private String latestBrief = "";
    private String latestScenePlan = "";
    private String latestPromptPack = "";
    private String pendingSubtitleDraft = "";
    private SharedPreferences draftPrefs;
    private SharedPreferences projectsPrefs;
    private String currentProjectName = "";
    private boolean restoringDraft = false;
    private boolean aiGenerating = false;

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

        Button saveProject = new Button(this);
        saveProject.setText("বর্তমান প্রজেক্ট Save");
        saveProject.setAllCaps(false);
        saveProject.setOnClickListener(v -> promptSaveProject());
        page.addView(saveProject, params());

        Button loadProject = new Button(this);
        loadProject.setText("Saved Project Load");
        loadProject.setAllCaps(false);
        loadProject.setOnClickListener(v -> showSavedProjects());
        page.addView(loadProject, params());

        Button importSource = new Button(this);
        importSource.setText("ফোন থেকে Chapter TXT Import");
        importSource.setAllCaps(false);
        importSource.setOnClickListener(v -> importSourceFile());
        page.addView(importSource, params());

        addLabel(page, "ভিডিওর দৈর্ঘ্য (মিনিট)");
        durationField = addEdit(page, "6", 1);

        addLabel(page, "ভাষা");
        languageField = addEdit(page, "Roman Hindi", 1);

        Button aiSettings = new Button(this);
        aiSettings.setText("Gemini Free Settings");
        aiSettings.setAllCaps(false);
        aiSettings.setOnClickListener(v -> startActivity(new Intent(this, AiSettingsActivity.class)));
        page.addView(aiSettings, params());

        Button generateAi = new Button(this);
        generateAi.setText("AI দিয়ে Story + Production তৈরি");
        generateAi.setAllCaps(false);
        generateAi.setOnClickListener(v -> confirmAiSend());
        page.addView(generateAi, params());

        Button copyAi = new Button(this);
        copyAi.setText("AI Result Copy");
        copyAi.setAllCaps(false);
        copyAi.setOnClickListener(v -> copyAiResult());
        page.addView(copyAi, params());

        Button sendScriptToTts = new Button(this);
        sendScriptToTts.setText("AI Narration → Offline TTS");
        sendScriptToTts.setAllCaps(false);
        sendScriptToTts.setOnClickListener(v -> sendNarrationToOfflineTts());
        page.addView(sendScriptToTts, params());

        Button flowImageWorkflow = new Button(this);
        flowImageWorkflow.setText("GOOGLE FLOW • STILL IMAGE WORKFLOW");
        flowImageWorkflow.setAllCaps(false);
        flowImageWorkflow.setOnClickListener(v -> {
            String story = extractSection(aiOutput.getText().toString(), 2, 3);
            if (story.isEmpty()) story = sourceField.getText().toString();
            draftPrefs.edit().putString("last_stage", "FLOW_OPENED").apply();
            Intent flow = new Intent(this, GoogleFlowImageWorkflowActivity.class);
            flow.putExtra("story_text", story);
            try { flow.putExtra("duration_minutes", Integer.parseInt(durationField.getText().toString().trim())); }
            catch (Exception ignored) { flow.putExtra("duration_minutes", 1); }
            startActivity(flow);
        });
        page.addView(flowImageWorkflow, params());

        Button exportFlowPrompts = new Button(this);
        exportFlowPrompts.setText("Google Flow Scene Prompts Export");
        exportFlowPrompts.setAllCaps(false);
        exportFlowPrompts.setOnClickListener(v -> exportFlowPrompts());
        page.addView(exportFlowPrompts, params());

        Button exportSubtitles = new Button(this);
        exportSubtitles.setText("Subtitle Draft TXT Export");
        exportSubtitles.setAllCaps(false);
        exportSubtitles.setOnClickListener(v -> exportSubtitleDraft());
        page.addView(exportSubtitles, params());

        Button exportSrt = new Button(this);
        exportSrt.setText("Estimated Subtitle SRT Export");
        exportSrt.setAllCaps(false);
        exportSrt.setOnClickListener(v -> exportSubtitleSrt());
        page.addView(exportSrt, params());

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

        Button promptPack = new Button(this);
        promptPack.setText("AI PROMPT PACK তৈরি");
        promptPack.setAllCaps(false);
        promptPack.setOnClickListener(v -> createPromptPack());
        page.addView(promptPack, params());

        Button copyPromptPack = new Button(this);
        copyPromptPack.setText("AI PROMPT PACK Copy");
        copyPromptPack.setAllCaps(false);
        copyPromptPack.setOnClickListener(v -> copyPromptPack());
        page.addView(copyPromptPack, params());

        Button savePromptPack = new Button(this);
        savePromptPack.setText("AI PROMPT PACK Export");
        savePromptPack.setAllCaps(false);
        savePromptPack.setOnClickListener(v -> savePromptPack());
        page.addView(savePromptPack, params());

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

        addLabel(page, "AI GENERATED STORY + PRODUCTION");
        aiOutput = addEdit(page, "AI তৈরি করা narration, scene plan ও subtitle এখানে দেখা যাবে।", 14);

        draftPrefs = getSharedPreferences("mythrix_one_command_draft", MODE_PRIVATE);
        projectsPrefs = getSharedPreferences("mythrix_saved_projects", MODE_PRIVATE);
        restoreProjectDraft();
        attachProjectAutosave(commandField, "command");
        attachProjectAutosave(sourceField, "source");
        attachProjectAutosave(durationField, "duration");
        attachProjectAutosave(languageField, "language");
        attachProjectAutosave(aiOutput, "aiOutput");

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




    private JSONArray getProjectNames() {
        try { return new JSONArray(projectsPrefs.getString("names", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private void promptSaveProject() {
        EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setHint("প্রজেক্টের নাম");
        if (!currentProjectName.isEmpty()) nameInput.setText(currentProjectName);
        new AlertDialog.Builder(this)
            .setTitle("প্রজেক্ট Save")
            .setMessage("এই গল্প, কমান্ড, AI ফলাফল ও সেটিংস আলাদা প্রজেক্ট হিসেবে সেভ হবে।")
            .setView(nameInput)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("Save", (dialog, which) -> {
                String name = nameInput.getText().toString().trim();
                if (name.isEmpty()) {
                    Toast.makeText(this, "প্রজেক্টের নাম দাও।", Toast.LENGTH_SHORT).show();
                    return;
                }
                saveProjectData(name);
            }).show();
    }

    private void saveProjectData(String name) {
        try {
            JSONObject project = new JSONObject();
            project.put("command", commandField.getText().toString());
            project.put("source", sourceField.getText().toString());
            project.put("duration", durationField.getText().toString());
            project.put("language", languageField.getText().toString());
            project.put("aiOutput", aiOutput.getText().toString());
            project.put("brief", latestBrief);
            project.put("scenePlan", latestScenePlan);
            project.put("promptPack", latestPromptPack);
            projectsPrefs.edit().putString("project_" + name, project.toString()).apply();

            JSONArray names = getProjectNames();
            boolean exists = false;
            for (int i = 0; i < names.length(); i++) {
                if (name.equalsIgnoreCase(names.optString(i))) { exists = true; break; }
            }
            if (!exists) names.put(name);
            projectsPrefs.edit().putString("names", names.toString()).apply();
            currentProjectName = name;
            status.setText("প্রজেক্ট সেভ হয়েছে: " + name);
            Toast.makeText(this, "Project saved", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            status.setText("Project save failed: " + e.getMessage());
        }
    }

    private void showSavedProjects() {
        JSONArray names = getProjectNames();
        if (names.length() == 0) {
            status.setText("এখনো কোনো আলাদা প্রজেক্ট সেভ করা হয়নি।");
            return;
        }
        String[] options = new String[names.length()];
        for (int i = 0; i < names.length(); i++) options[i] = names.optString(i);
        new AlertDialog.Builder(this)
            .setTitle("যে প্রজেক্ট Load করতে চাও")
            .setItems(options, (dialog, which) -> loadProjectData(options[which]))
            .setNegativeButton("বন্ধ", null)
            .show();
    }

    private void loadProjectData(String name) {
        try {
            String raw = projectsPrefs.getString("project_" + name, null);
            if (raw == null) throw new Exception("Saved project পাওয়া যায়নি।");
            JSONObject project = new JSONObject(raw);
            restoringDraft = true;
            commandField.setText(project.optString("command", ""));
            sourceField.setText(project.optString("source", ""));
            durationField.setText(project.optString("duration", "6"));
            languageField.setText(project.optString("language", "Roman Hindi"));
            aiOutput.setText(project.optString("aiOutput", ""));
            restoringDraft = false;
            latestAiOutput = project.optString("aiOutput", "");
            latestBrief = project.optString("brief", "");
            latestScenePlan = project.optString("scenePlan", "");
            latestPromptPack = project.optString("promptPack", "");
            currentProjectName = name;
            status.setText("প্রজেক্ট Load হয়েছে: " + name);
            Toast.makeText(this, "Project loaded", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            restoringDraft = false;
            status.setText("Project load failed: " + e.getMessage());
        }
    }

    private void importSourceFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("text/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, IMPORT_SOURCE);
    }

    private void readSourceFile(Uri uri) {
        status.setText("Chapter file পড়া হচ্ছে...");
        new Thread(() -> {
            StringBuilder text = new StringBuilder();
            try (InputStream input = getContentResolver().openInputStream(uri);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"))) {
                if (reader == null) throw new Exception("ফাইল খোলা যায়নি।");
                String line;
                while ((line = reader.readLine()) != null) {
                    text.append(line).append("\n");
                    if (text.length() > 2_000_000) throw new Exception("ফাইলটি ২ MB-এর বেশি। ছোট TXT ফাইল ব্যবহার করো।");
                }
                runOnUiThread(() -> {
                    sourceField.setText(text.toString().trim());
                    status.setText("Chapter TXT import হয়েছে। এখন গল্প যাচাই করে প্ল্যান তৈরি করো।");
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Import ব্যর্থ: " + e.getMessage()));
            }
        }).start();
    }

    private void restoreProjectDraft() {
        restoringDraft = true;
        commandField.setText(draftPrefs.getString("command", ""));
        sourceField.setText(draftPrefs.getString("source", ""));
        durationField.setText(draftPrefs.getString("duration", "6"));
        languageField.setText(draftPrefs.getString("language", "Roman Hindi"));
        String savedAiOutput = draftPrefs.getString("aiOutput", "");
        aiOutput.setText(savedAiOutput);
        latestAiOutput = savedAiOutput;
        restoringDraft = false;
        if (!savedAiOutput.trim().isEmpty()) {
            status.setText("আগের AI ফলাফল ফিরে এসেছে। TTS বা Flow ধাপ থেকে কাজ চালানো যাবে।");
        } else if (!sourceField.getText().toString().trim().isEmpty()) {
            status.setText("আগের One-Command প্রজেক্ট ড্রাফট ফিরে এসেছে।");
        }
    }

    private void attachProjectAutosave(EditText field, String key) {
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!restoringDraft && draftPrefs != null) {
                    draftPrefs.edit().putString(key, s.toString()).apply();
                }
            }
            @Override public void afterTextChanged(Editable s) { }
        });
    }

    @Override protected void onPause() {
        if (draftPrefs != null && commandField != null) {
            draftPrefs.edit()
                .putString("command", commandField.getText().toString())
                .putString("source", sourceField.getText().toString())
                .putString("duration", durationField.getText().toString())
                .putString("language", languageField.getText().toString())
                .putString("aiOutput", aiOutput.getText().toString())
                .apply();
        }
        super.onPause();
    }

    private void confirmAiSend() {
        new AlertDialog.Builder(this)
            .setTitle("AI-তে গল্প পাঠানো হবে")
            .setMessage("তোমার দেওয়া গল্প/Chapter Text নির্বাচিত AI provider-এর server-এ পাঠানো হবে। API usage-এ খরচ বা quota লাগতে পারে। ব্যক্তিগত তথ্য পাঠিও না; account owner/adult-এর অনুমতি নিয়ে এগোও।")
            .setNegativeButton("এখন নয়", (dialog, which) -> dialog.dismiss())
            .setPositiveButton("সম্মতি দিয়ে চালাও", (dialog, which) -> generateWithAi())
            .show();
    }

    private void generateWithAi() {
        if (aiGenerating) {
            status.setText("আগের AI generation চলছে। একটু অপেক্ষা করো।");
            return;
        }
        String command = commandField.getText().toString().trim();
        String source = sourceField.getText().toString().trim();
        String language = languageField.getText().toString().trim();
        if (command.isEmpty() || source.isEmpty()) {
            status.setText("প্রথমে কমান্ড এবং গল্প/Chapter Text দাও।");
            return;
        }
        if (source.length() > 100000) {
            status.setText("এই ধাপে সর্বোচ্চ ১,০০,০০০ অক্ষরের source দেওয়া যাবে। ছোট অংশে ভাগ করো।");
            return;
        }
        int minutes;
        try {
            minutes = Integer.parseInt(durationField.getText().toString().trim());
            if (minutes < 1 || minutes > 30) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            status.setText("AI generation-এর জন্য দৈর্ঘ্য ১ থেকে ৩০ মিনিটের মধ্যে দাও।");
            return;
        }

        aiGenerating = true;
        String prompt =
            "You are the story analyst, original recap writer, continuity editor and video production planner for Mythrix. " +
            "Create a transformative, concise explanation of the supplied source; do not reproduce long passages, dialogue, or panel text. " +
            "ORIGINAL CONTRIBUTION IS REQUIRED: do not make the video a chapter-by-chapter paraphrase only. Integrate meaningful creator commentary throughout the narration: explain why important choices matter, interpret character motivations only when supported by the source, connect clues and consequences, compare plausible interpretations while clearly labeling uncertainty, explain unfamiliar story mechanics, and point out details viewers may have missed. Commentary must add a distinct insight or explanation, not merely repeat the plot, praise a character, or use generic reactions. Keep recap and analysis balanced; make the narrator's own reasoning clear in natural spoken language. Never invent facts, motives, lore, or author intent. " +
            "COPYRIGHT AND MONETIZATION REVIEW: use your own structure and wording, avoid extended or near-verbatim dialogue and distinctive source phrasing, and use only the amount of source detail needed for genuine review and explanation. A rewrite or added commentary does not automatically make copyrighted material lawful or guarantee YouTube monetization. Do not promise approval; flag permission/licensing and source-rights questions for human review. " +
            "Do not invent events or details. If source information is unclear, mark it for review. " +
            "Write narration like a skilled human storyteller speaking naturally to a viewer, not like an AI, textbook, machine translation, or formal essay. Use warm, conversational, emotionally appropriate language with varied short and medium-length sentences, natural pauses, smooth connections between ideas, and clear explanations. Avoid stiff phrases, repetitive sentence patterns, generic AI openings, excessive adjectives, unnatural dramatic wording, and filler. Keep the narration engaging but believable; let the source events create the emotion. Explain unfamiliar terms simply and make every line easy to speak aloud. Do not add fake reactions, unsupported details, or dialogue that is not in the source. Read the result mentally as spoken narration and rewrite any awkward sentence before returning it. Write natural, easy-to-understand creator-style narration in " + (language.isEmpty() || language.equalsIgnoreCase("Roman Hindi") ? "Roman Hindi (Hindi language written in Latin letters)" : language) +
            ". STRICT ROMAN HINDI RULE: when the selected language is Roman Hindi, write Hindi using readable Latin letters (for example, \"Aaj usne pehli baar sach dekha\"). Do not use Devanagari. Keep pronunciation clear, spelling consistent, and sentences natural for spoken narration. Avoid unnecessary English and confusing Hinglish; preserve character names and essential story terms. If another language is selected, use that language and its normal writing system. " +
            "For the narration, aim for approximately 110-125 spoken words per minute so the script reasonably matches the requested duration. Start with an accurate curiosity-building hook, explain events in clear chronological order, use smooth transitions, and end naturally with one relevant viewer question. " +
            "CONTINUOUS DAILY QUALITY IMPROVEMENT: For every generation, silently audit and improve the script for hook strength, clarity, pacing, natural spoken language, source accuracy, character continuity, originality and emotional flow. Rewrite weak or repetitive lines before returning the result. Apply proven storytelling and viewer-retention principles consistently. Do not claim to retrain yourself or to have checked live trends unless a research tool actually did so. " +
            "DIRECT HOST-TO-VIEWER CONVERSATION IS REQUIRED THROUGHOUT THE VIDEO: write as if the narrator is personally talking WITH viewers, not merely narrating AT them. OPENING: in the first 10-15 seconds, address viewers naturally, introduce the central mystery and ask one specific curiosity question. MIDDLE: across the full middle section, include a short natural conversational moment at least every 30-45 seconds of spoken narration, adjusted to pacing. Tie each moment to the exact scene, clue or decision; examples include asking what viewers would do, pointing out a clue they may have missed, inviting them to compare two explanations, or briefly reacting to what they might be thinking. Vary the form: not every interaction must be a question. Let the host pause conversationally, then smoothly continue the story. ENDING: ask one specific story-related question and invite viewers to share their theory in comments, followed by a warm closing. Keep these moments brief and believable, never interrupt key suspense, repeat stock phrases, or beg for likes/subscriptions. " +
            "Avoid robotic filler, repeated phrases, and overly complicated vocabulary. " +
            "VIDEO-BY-VIDEO ORIGINALITY: Treat this upload as a standalone editorial work, not a cloned episode in a fixed template. First identify this source's distinctive central question, conflict, turning points, and strongest evidence. Choose a structure that fits THIS story; vary the opening approach, order of explanation where clarity permits, transitions, pacing, examples, analysis angles, and ending. Do not reuse a generic hook, repeated catchphrases, identical scene sequence, stock commentary, or the same conclusion from prior episodes. Do not fabricate personal experiences or pretend the narrator witnessed events. Add specific, source-grounded interpretation and explain why details matter. If the source does not support meaningful original analysis, say so and recommend more research instead of padding. " +
            "HUMAN EDITORIAL REVIEW: Write natural spoken language, but do not claim the work was made without AI. Include a final creator checklist requiring the channel owner to fact-check, rewrite awkward lines in their own voice, add genuine independent analysis, verify image/source permissions, and review the final cut. AI wording alone cannot guarantee originality, copyright compliance, or monetization. " +
            "Target video duration: " + minutes + " minutes. Creator instruction: " + command +
            "\n\nSOURCE MATERIAL:\n" + source +
            "\n\nReturn these sections in order:\n" +
            "1. Short story summary and character/relationship list.\n" +
            "2. Complete original narration script suitable for the requested duration.\n" +
            "3. Scene-by-scene production plan. For EVERY scene include scene number, approximate duration, narration excerpt, visual direction, character continuity notes, transition, and a separate ready-to-paste GOOGLE FLOW STILL-IMAGE PROMPT. Google Flow is for still images only in this workflow: do not create video prompts, animation prompts, or camera-movement prompts. Keep prompts original, specific, cinematic, 16:9, and consistent with recurring character appearance.\n" +
            "4. Subtitle draft split into short readable caption lines.\n" +
            "5. Original contribution audit: list the specific creator insights added and where they appear; identify any section that is still mostly plot recap and suggest how to deepen its analysis.\n" +
            "6. Monetization and copyright risk review: flag repetitive/template-like passages, unsupported claims, excessive source dependence, long close paraphrases, and any rights/permission questions. Treat this as a risk checklist only, never a monetization or legal guarantee.\n" +
            "7. Editing checklist and uncertain details to verify. Do not insert ad breaks, ad-break markers, sponsor slots, or advertising transitions anywhere.\n" +
            "Use original visual descriptions rather than copying copyrighted panels. Do not claim that any video or image has already been rendered.";

        status.setText("AI-তে অনুরোধ পাঠানো হচ্ছে... ইন্টারনেট সংযোগ চালু রাখো।");
        aiOutput.setText("");
        new Thread(() -> {
            try {
                String result = AiProviderClient.generate(this, prompt);
                runOnUiThread(() -> {
                    aiGenerating = false;
                    latestAiOutput = result;
                    aiOutput.setText(result);
                    draftPrefs.edit()
                        .putString("aiOutput", result)
                        .putString("last_stage", "AI_READY")
                        .putString("last_error", "")
                        .apply();
                    status.setText("AI generation সম্পন্ন। ফলাফল স্বয়ংক্রিয়ভাবে সংরক্ষিত হয়েছে; এখনো MP4 render হয়নি।");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    aiGenerating = false;
                    draftPrefs.edit()
                        .putString("last_stage", "AI_FAILED")
                        .putString("last_error", String.valueOf(e.getMessage()))
                        .apply();
                    status.setText("AI generation ব্যর্থ: " + e.getMessage() + "। আগের সংরক্ষিত ফলাফল অক্ষত আছে।");
                });
            }
        }).start();
    }

    private String extractSection(String source, int startNumber, int endNumber) {
        if (source == null || source.trim().isEmpty()) return "";
        Pattern pattern = Pattern.compile("(?is)(?:^|\\n)\\s*" + startNumber
            + "[.)]([^\\n]*)\\n(.*?)(?=\\n\\s*" + endNumber + "[.)]\\s|$)");
        Matcher matcher = pattern.matcher(source);
        if (!matcher.find()) return "";
        return matcher.group(2).trim();
    }

    private void sendNarrationToOfflineTts() {
        String result = aiOutput.getText().toString().trim();
        String narration = extractSection(result, 2, 3);
        if (narration.isEmpty()) {
            status.setText("AI ফলাফলে 2 নম্বর Narration Script section পাওয়া যায়নি। AI output আবার তৈরি করো বা script আলাদা করে দাও।");
            return;
        }
        draftPrefs.edit().putString("last_stage", "TTS_OPENED").apply();
        Intent intent = new Intent(this, OfflineNarrationExportActivity.class);
        intent.putExtra("mythrix_narration", narration);
        startActivity(intent);
    }

    private void exportFlowPrompts() {
        String result = aiOutput.getText().toString().trim();
        String scenes = extractSection(result, 3, 4);
        if (scenes.isEmpty()) {
            status.setText("AI ফলাফলে 3 নম্বর Scene Plan section পাওয়া যায়নি। আগে AI Story + Production তৈরি করো।");
            return;
        }
        latestScenePlan = "MYTHRIX • GOOGLE FLOW SCENE PROMPTS\n\n" + scenes;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("text/plain");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Google_Flow_Scene_Prompts.txt");
        startActivityForResult(intent, EXPORT_FLOW_PROMPTS);
    }

    private void exportSubtitleDraft() {
        String result = aiOutput.getText().toString().trim();
        String subtitles = extractSection(result, 4, 5);
        if (subtitles.isEmpty()) {
            status.setText("AI ফলাফলে 4 নম্বর Subtitle Draft section পাওয়া যায়নি। আগে AI Story + Production তৈরি করো।");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("text/plain");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Subtitle_Draft.txt");
        startActivityForResult(intent, EXPORT_SUBTITLE_DRAFT);
        pendingSubtitleDraft = subtitles;
    }

    private void exportSubtitleSrt() {
        String result = aiOutput.getText().toString().trim();
        String subtitles = extractSection(result, 4, 5);
        if (subtitles.isEmpty()) {
            status.setText("AI ফলাফলে 4 নম্বর Subtitle Draft section পাওয়া যায়নি। আগে AI Story + Production তৈরি করো।");
            return;
        }
        int minutes;
        try {
            minutes = Integer.parseInt(durationField.getText().toString().trim());
            if (minutes < 1 || minutes > 60) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            status.setText("SRT timing estimate-এর জন্য ভিডিওর দৈর্ঘ্য ১ থেকে ৬০ মিনিটের মধ্যে দাও।");
            return;
        }
        java.util.ArrayList<String> captions = new java.util.ArrayList<>();
        String[] lines = subtitles.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw.replaceFirst("^\\s*(?:[-*•]+|\\d+[.)])\\s*", "").trim();
            if (line.isEmpty()) continue;
            StringBuilder chunk = new StringBuilder();
            for (String word : line.split("\\s+")) {
                if (chunk.length() > 0 && chunk.length() + word.length() + 1 > 42) {
                    captions.add(chunk.toString());
                    chunk.setLength(0);
                }
                if (chunk.length() > 0) chunk.append(' ');
                chunk.append(word);
            }
            if (chunk.length() > 0) captions.add(chunk.toString());
        }
        if (captions.isEmpty()) {
            status.setText("Subtitle Draft-এ কোনো caption line পাওয়া যায়নি।");
            return;
        }
        long totalMs = minutes * 60_000L;
        long totalWeight = 0;
        for (String caption : captions) totalWeight += Math.max(1, caption.length());
        long cumulativeWeight = 0;
        long cursor = 0;
        StringBuilder srt = new StringBuilder();
        for (int i = 0; i < captions.size(); i++) {
            cumulativeWeight += Math.max(1, captions.get(i).length());
            long end = (i == captions.size() - 1) ? totalMs
                : (totalMs * cumulativeWeight) / totalWeight;
            if (end <= cursor) end = Math.min(totalMs, cursor + 1L);
            srt.append(i + 1).append("\n")
                .append(formatSrtTime(cursor)).append(" --> ").append(formatSrtTime(end)).append("\n")
                .append(captions.get(i)).append("\n\n");
            cursor = end;
        }
        pendingSubtitleDraft = srt.toString().trim() + "\n";
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("application/x-subrip");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Subtitles_Estimated.srt");
        startActivityForResult(intent, EXPORT_SUBTITLE_SRT);
        status.setText("SRT তৈরি হয়েছে। সময়গুলো ভিডিওর নির্ধারিত দৈর্ঘ্য ধরে অনুমান করা; narration audio-এর সঙ্গে মিলিয়ে ঠিক করে নিও।");
    }

    private String formatSrtTime(long millis) {
        long hours = millis / 3_600_000L;
        long minutes = (millis % 3_600_000L) / 60_000L;
        long seconds = (millis % 60_000L) / 1_000L;
        long ms = millis % 1_000L;
        return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, ms);
    }

    private void copyAiResult() {
        String result = aiOutput == null ? "" : aiOutput.getText().toString().trim();
        if (result.isEmpty()) {
            status.setText("আগে AI দিয়ে Story + Production তৈরি করো।");
            return;
        }
        ClipboardManager clipboard = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Mythrix AI Result", result));
            latestAiOutput = result;
            status.setText("AI result কপি হয়েছে।");
        }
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
            "1. Analyze the source; identify characters, motivations supported by evidence, conflicts, clues and turning points.\n" +
            "2. Write a fresh original script in the creator's own structure and wording; never simply read or closely paraphrase the source.\n" +
            "3. Integrate substantial source-grounded commentary, character and event analysis, interpretation, critique and useful context throughout.\n" +
            "4. Add a natural host-style opening, occasional scene-specific viewer interaction, and a meaningful closing question.\n" +
            "5. Create original scene-by-scene visual storytelling with consistent AI-generated Manhwa characters and settings; do not copy source panels.\n" +
            "6. Plan subtle zoom, pan, scene changes and transitions only where they support the story; effects alone do not make content original.\n" +
            "7. Create narration, review pronunciation and emotion, and synchronize subtitles with the final voice track.\n" +
            "8. Run separate Reused Content and copyright/permission reviews; flag uncertain rights for human review.\n" +
            "9. Assemble and quality-check the video, then render and validate the final MP4.\n\n" +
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
            if (minutes < 1 || minutes > 30) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            status.setText("Scene Plan-এর দৈর্ঘ্য ১ থেকে ৩০ মিনিটের মধ্যে দাও।");
            return;
        }

        // Offline segmentation only; it does not invent story events.
        String[] sentences = source.split("(?<=[.!?।])\\s+|\n+");
        java.util.ArrayList<String> parts = new java.util.ArrayList<>();
        for (String sentence : sentences) {
            String item = sentence.trim();
            if (!item.isEmpty()) parts.add(item);
        }
        if (parts.isEmpty()) parts.add(source);

        int sceneCount = minutes * 8;
        int totalDurationSeconds = minutes * 60;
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
            int sceneStartSeconds = (i * totalDurationSeconds) / sceneCount;
            int sceneEndSeconds = ((i + 1) * totalDurationSeconds) / sceneCount;
            plan.append("SCENE ").append(i + 1).append(" (").append(sceneStartSeconds)
                .append("-").append(sceneEndSeconds).append(" sec)\n");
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

    private void createPromptPack() {
        String command = commandField.getText().toString().trim();
        String source = sourceField.getText().toString().trim();
        String language = languageField.getText().toString().trim();
        if (command.isEmpty() || source.isEmpty()) {
            status.setText("AI Prompt Pack বানাতে কমান্ড ও গল্প দুটোই দাও।");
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

        latestPromptPack =
            "MYTHRIX AI PRODUCTION PROMPT PACK\n" +
            "=================================\n\n" +
            "CREATOR COMMAND\n" + command + "\n\n" +
            "TARGET LENGTH\n" + minutes + " minutes\n\n" +
            "OUTPUT LANGUAGE\n" + (language.isEmpty() ? "Roman Hindi" : language) + "\n\n" +
            "ROLE\n" +
            "Act as a careful manhwa recap writer, story analyst, continuity editor and video production planner.\n\n" +
            "SOURCE MATERIAL\n" + source + "\n\n" +
            "REQUIRED WORKFLOW\n" +
            "1. Read the supplied source fully before writing.\n" +
            "2. Identify characters, relationships, locations and the chronological events.\n" +
            "3. Write an original, natural creator-style narration in the requested language. For Roman Hindi, use Hindi words written in Latin letters.\n" +
            "4. Preserve the source meaning and character names. Do not invent events, dialogue, powers or relationships. Mark uncertainty instead of guessing.\n" +
            "5. Start with a compelling, accurate hook; avoid robotic introductions and repetitive filler.\n" +
            "6. Add brief natural transitions and occasional viewer-engagement questions without begging for likes or subscriptions.\n" +
            "7. Create a scene-by-scene plan with narration excerpt, original visual direction, character continuity notes, approximate duration and a suitable subtle zoom/pan/transition.\n" +
            "8. Use original AI-generated Manhwa visuals for this workflow; do not use stock footage or copy source panels. Keep character designs and clothing consistent across scenes.\n" +
            "9. Add substantial, specific creator commentary and critical analysis throughout: explain character choices, consequences, clues, themes and strengths or weaknesses without inventing facts or motives.\n" +
            "10. Include a natural host opening, scene-specific audience interaction at suitable moments, and a story-related closing question; avoid repetitive engagement lines.\n" +
            "11. Add subtitle text aligned to narration and flag any timing that must be checked against the final voice track.\n" +
            "12. Run two separate reviews: YouTube Reused Content suitability (original contribution, meaningful transformation, repetitive/template-like output) and copyright/permission (source rights, panels, text, music and assets). Neither review guarantees monetization or legal clearance.\n" +
            "13. Finish with a creator quality checklist for names, continuity, accuracy, originality, rights, audio, subtitles and export.\n\n" +
            "OUTPUT ORDER\n" +
            "A. Story summary and character list\n" +
            "B. Final narration script\n" +
            "C. Scene-by-scene visual plan\n" +
            "D. Subtitle draft\n" +
            "E. Editing and quality checklist\n\n" +
            "IMPORTANT\n" +
            "This prompt pack is prepared offline. No AI provider has been contacted and no video has been rendered by this screen. Review the output before publishing.\n";

        status.setText("AI Prompt Pack তৈরি হয়েছে। এটি কপি করে সংযুক্ত AI সেবায় ব্যবহার বা TXT হিসেবে Export করতে পারো।");
        Toast.makeText(this, "Prompt pack ready", Toast.LENGTH_SHORT).show();
    }

    private void copyPromptPack() {
        if (latestPromptPack.isEmpty()) {
            createPromptPack();
            if (latestPromptPack.isEmpty()) return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Mythrix AI Prompt Pack", latestPromptPack));
            status.setText("AI Prompt Pack কপি হয়েছে। এখন AI সেবায় পেস্ট করতে পারো।");
        } else {
            status.setText("Clipboard ব্যবহার করা যাচ্ছে না। TXT Export ব্যবহার করো।");
        }
    }

    private void savePromptPack() {
        if (latestPromptPack.isEmpty()) {
            createPromptPack();
            if (latestPromptPack.isEmpty()) return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("text/plain");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_AI_Prompt_Pack.txt");
        startActivityForResult(intent, 503);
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
        if (requestCode == IMPORT_SOURCE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            readSourceFile(data.getData());
            return;
        }
        if ((requestCode == SAVE_BRIEF || requestCode == 502 || requestCode == 503 || requestCode == EXPORT_FLOW_PROMPTS || requestCode == EXPORT_SUBTITLE_DRAFT || requestCode == EXPORT_SUBTITLE_SRT) && resultCode == RESULT_OK && data != null) {
            try {
                Uri uri = data.getData();
                OutputStream out = getContentResolver().openOutputStream(uri);
                if (out == null) throw new Exception("ফাইল খোলা যায়নি");
                String content;
                if (requestCode == SAVE_BRIEF) content = latestBrief;
                else if (requestCode == EXPORT_SUBTITLE_DRAFT || requestCode == EXPORT_SUBTITLE_SRT) content = pendingSubtitleDraft;
                else if (requestCode == 502 || requestCode == EXPORT_FLOW_PROMPTS) content = latestScenePlan;
                else content = latestPromptPack;
                out.write(content.getBytes("UTF-8"));
                out.close();
                status.setText(requestCode == SAVE_BRIEF ? "প্রোডাকশন প্ল্যান সেভ হয়েছে।"
                    : (requestCode == EXPORT_SUBTITLE_SRT ? "Estimated Subtitle SRT export হয়েছে।"
                    : (requestCode == EXPORT_SUBTITLE_DRAFT ? "Subtitle Draft TXT export হয়েছে।"
                    : (requestCode == EXPORT_FLOW_PROMPTS ? "Google Flow scene prompt TXT export হয়েছে।"
                    : (requestCode == 502 ? "Scene Plan Export হয়েছে।" : "AI Prompt Pack Export হয়েছে.")))));
            } catch (Exception e) {
                status.setText("সেভ করা যায়নি: " + e.getMessage());
            }
        }
    }
}