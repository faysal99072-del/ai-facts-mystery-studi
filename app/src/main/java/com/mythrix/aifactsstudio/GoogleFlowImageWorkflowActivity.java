package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.os.Handler;
import android.os.Looper;

/**
 * Google Flow image handoff: Gemini writes still-image prompts; the creator
 * generates images in Flow and imports them locally. No unsupported Flow API
 * or automatic browser scraping is assumed.
 */
public class GoogleFlowImageWorkflowActivity extends Activity {
    private static final int PICK_IMAGES = 8101;
    private static final int PICK_CHARACTER_REFERENCES = 8102;
    private static final int EXPORT_CHARACTER_REFERENCE = 8103;
    private EditText storyField, promptsField, sceneNumberField, characterBibleField, referenceNumberField, referenceAssetNameField, characterNameField, characterDescriptionField, sceneCharactersField, referenceSheetPromptField;
    private TextView characterProfilesStatus;
    private File pendingReferenceExport;
    private TextView status;
    private final ArrayList<String> scenePrompts = new ArrayList<>();
    private final ArrayList<String> importedPaths = new ArrayList<>();
    private final ArrayList<String> characterReferencePaths = new ArrayList<>();
    private final org.json.JSONArray characterProfiles = new org.json.JSONArray();
    private File characterReferenceFolder;
    private File imageFolder;
    private android.content.SharedPreferences prefs;
    private int targetDurationMinutes = 1;
    private boolean generatingPrompts = false;
    private final ExecutorService imageImportExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean imageImportRunning = false;

    private int dp(int n) {
        return (int) (n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mythrix_flow_image_workflow", MODE_PRIVATE);
        targetDurationMinutes = Math.max(1, Math.min(30, getIntent().getIntExtra("duration_minutes", 1)));
        imageFolder = new File(getFilesDir(), "flow_scene_images");
        if (!imageFolder.exists()) imageFolder.mkdirs();
        characterReferenceFolder = new File(getFilesDir(), "flow_character_references");
        if (!characterReferenceFolder.exists()) characterReferenceFolder.mkdirs();
        buildUi();
        restoreState();
    }

    private void buildUi() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(26));
        page.setBackgroundColor(Color.rgb(10, 18, 38));

        TextView title = new TextView(this);
        title.setText("MYTHRIX • GOOGLE FLOW IMAGE WORKFLOW");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView note = new TextView(this);
        note.setText("ভিডিওর দৈর্ঘ্য: " + targetDurationMinutes + " মিনিট। প্রতি মিনিটে ঠিক ৬টি Scene Image তৈরি হবে—প্রতিটি Scene প্রায় ১০ সেকেন্ড। Google Flow-তে Image mode নির্বাচন করে ছবি তৈরি করো। একই চরিত্র ধরে রাখতে Reference Image attach করো, তারপর Scene 1 থেকে ক্রমানুসারে ছবি Import করো। অ্যাপ Flow-তে নিজে থেকে ছবি বা Reference attach করে না।");
        note.setTextColor(Color.LTGRAY);
        note.setPadding(0, dp(12), 0, dp(14));
        page.addView(note);

        addLabel(page, "গল্প / narration / scene brief");
        storyField = addEdit(page, "গল্প বা narration এখানে দাও…", 7);

        addLabel(page, "CHARACTER BIBLE • স্থায়ী চরিত্রের চেহারা ও পোশাক");
        characterBibleField = addEdit(page, "উদাহরণ: Arin — ২০ বছর, oval face, black shoulder-length hair, left eyebrow scar, dark blue coat, silver pendant...", 5);
        addLabel(page, "আলাদা Character Profile তৈরি");
        characterNameField = addEdit(page, "চরিত্রের নাম (যেমন Arin)", 1);
        characterDescriptionField = addEdit(page, "চেহারা, চুল, চোখ, পোশাক, রং, accessories—বিস্তারিত লিখো", 3);
        Button saveCharacter = button("এই Character Profile Save করো");
        saveCharacter.setOnClickListener(v -> saveCharacterProfile());
        page.addView(saveCharacter, params());
        Button makeReferencePrompt = button("AI দিয়ে Character Reference Sheet Prompt তৈরি");
        makeReferencePrompt.setOnClickListener(v -> generateCharacterReferenceSheetPrompt());
        page.addView(makeReferencePrompt, params());
        addLabel(page, "AI CHARACTER REFERENCE SHEET PROMPT");
        referenceSheetPromptField = addEdit(page, "AI-generated character reference sheet prompt এখানে আসবে।", 6);
        Button copyReferencePrompt = button("Reference Sheet Prompt Copy");
        copyReferencePrompt.setOnClickListener(v -> {
            String value = referenceSheetPromptField.getText().toString().trim();
            if (value.isEmpty()) status.setText("আগে Reference Sheet Prompt তৈরি করো।");
            else {
                copyText("Mythrix Character Reference Sheet", value);
                status.setText("Character Reference Sheet prompt কপি হয়েছে। Flow-তে একবার image তৈরি করো।");
            }
        });
        page.addView(copyReferencePrompt, params());
        characterProfilesStatus = new TextView(this);
        characterProfilesStatus.setTextColor(Color.LTGRAY);
        page.addView(characterProfilesStatus);
        addLabel(page, "এই Scene-এ কোন চরিত্র থাকবে? (কমা দিয়ে নাম)");
        sceneCharactersField = addEdit(page, "যেমন: Arin, Mira", 1);

        Button referenceButton = button("চরিত্রের Reference Image Import (একাধিক)");
        referenceButton.setOnClickListener(v -> chooseCharacterReferences());
        page.addView(referenceButton, params());
        TextView flowReferenceTip = new TextView(this);
        flowReferenceTip.setText("একবারের setup: প্রতিটি চরিত্রের Reference Image Google Flow project-এ Add Image > Upload দিয়ে একবার upload করো। নাম দাও যেমন Arin_Reference। এরপর Prompt-এ @Arin_Reference লিখলেই একই project asset আবার ব্যবহার করা যাবে—প্রতি Scene-এ নতুন করে upload করতে হবে না।");
        flowReferenceTip.setTextColor(Color.LTGRAY);
        flowReferenceTip.setPadding(0, dp(4), 0, dp(8));
        page.addView(flowReferenceTip);
        addLabel(page, "যে Character Reference Export করবে তার নম্বর");
        referenceNumberField = addEdit(page, "1", 1);
        addLabel(page, "Flow-তে Reference Image-এর Asset Name");
        referenceAssetNameField = addEdit(page, "যেমন: Arin_Reference (ফাঁকা রাখলে নির্বাচিত চরিত্রের নাম থেকে তৈরি হবে)", 1);
        Button exportReference = button("নির্বাচিত Reference সঠিক নামে Downloads-এ Export");
        exportReference.setOnClickListener(v -> exportCharacterReference());
        page.addView(exportReference, params());

        Button generate = button("Gemini দিয়ে Scene Image Prompts তৈরি");
        generate.setOnClickListener(v -> generatePrompts());
        page.addView(generate, params());

        addLabel(page, "তৈরি হওয়া Image Prompts");
        promptsField = addEdit(page, "Gemini তৈরি করা scene prompts এখানে আসবে।", 12);

        addLabel(page, "যে Scene-এর prompt কপি করবে");
        sceneNumberField = addEdit(page, "1", 1);

        Button copyOne = button("নির্বাচিত Scene Prompt Copy");
        copyOne.setOnClickListener(v -> copySelectedPrompt());
        page.addView(copyOne, params());

        Button copyAll = button("সব Scene Prompt Copy");
        copyAll.setOnClickListener(v -> copyAllPrompts());
        page.addView(copyAll, params());

        Button openFlow = button("Google Flow খুলুন • Browser বেছে নিন");
        openFlow.setOnClickListener(v -> {
            try {
                Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse("https://labs.google/fx/tools/flow"));
                Intent chooser = Intent.createChooser(open, "Google Flow কোন Browser-এ খুলবে?");
                startActivity(chooser);
                status.setText("Browser বেছে নাও—Mises থাকলে Mises, না হলে Chrome বা অন্য সমর্থিত browser। Flow-তে sign in করে Image mode খোলো। Prompt কপি করে paste করো; তৈরি ছবি একাধিক নির্বাচন করে Import করতে পারবে।");
            } catch (Exception e) {
                status.setText("Google Flow খোলা যায়নি: " + e.getMessage());
            }
        });
        page.addView(openFlow, params());

        TextView browserHelperTip = new TextView(this);
        browserHelperTip.setText("BROWSER HELPER: Mises Browser-এ extension চালানো সম্ভব হলেও Flow-এর সব কাজ extension দিয়ে স্বয়ংক্রিয় হবে—এমন নিশ্চয়তা নেই। তাই Mythrix সরাসরি Flow-এর private page নিয়ন্ত্রণ করবে না। Browser chooser দিয়ে Mises/Chrome খুলবে, prompt copy করবে, আর একাধিক ছবি একসঙ্গে Import করবে।");
        browserHelperTip.setTextColor(Color.LTGRAY);
        browserHelperTip.setPadding(0, dp(4), 0, dp(10));
        page.addView(browserHelperTip);

        Button importImages = button("Flow থেকে তৈরি ছবি Import (একাধিক)");
        importImages.setOnClickListener(v -> chooseImages());
        page.addView(importImages, params());

        Button startProduction = button("TTS তৈরি + ছবি দিয়ে MP4 বানানো শুরু");
        startProduction.setOnClickListener(v -> startTtsAndAutoEdit());
        page.addView(startProduction, params());

        Button editor = button("Advanced Offline Video Workspace");
        editor.setOnClickListener(v -> openEditor());
        page.addView(editor, params());

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setPadding(0, dp(16), 0, dp(8));
        page.addView(status);

        TextView privacy = new TextView(this);
        privacy.setText("Import করা ছবি অ্যাপের private storage-এ রাখা হবে। Scene অনুযায়ী ছবির ক্রম বজায় রাখতে প্রথমে Scene 1 থেকে ধারাবাহিকভাবে ছবি import করো। সর্বোচ্চ ১৮০টি ছবি (৩০ মিনিট × ৬ Scene)।");
        privacy.setTextColor(Color.GRAY);
        privacy.setPadding(0, dp(8), 0, 0);
        page.addView(privacy);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
    }

    private void addLabel(LinearLayout page, String value) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextColor(Color.rgb(255, 190, 70));
        label.setTypeface(null, 1);
        label.setPadding(0, dp(13), 0, dp(4));
        page.addView(label);
    }

    private EditText addEdit(LinearLayout page, String hint, int lines) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setTextColor(Color.WHITE);
        edit.setHintTextColor(Color.GRAY);
        edit.setGravity(Gravity.TOP);
        edit.setMinLines(lines);
        page.addView(edit, params());
        return edit;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value);
        b.setAllCaps(false);
        return b;
    }

    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(5), 0, dp(9));
        return p;
    }

    private void restoreState() {
        storyField.setText(getIntent().getStringExtra("story_text") == null
                ? prefs.getString("story", "") : getIntent().getStringExtra("story_text"));
        promptsField.setText(prefs.getString("prompts", ""));
        if (referenceSheetPromptField != null) referenceSheetPromptField.setText(prefs.getString("reference_sheet_prompt", ""));
        characterBibleField.setText(prefs.getString("character_bible", ""));
        if (sceneCharactersField != null) sceneCharactersField.setText(prefs.getString("scene_characters", ""));
        if (referenceAssetNameField != null) referenceAssetNameField.setText(prefs.getString("reference_asset_name", ""));
        loadCharacterProfiles();
        loadCharacterReferencePaths();
        loadImportedPaths();
        parsePrompts();
        updateStatus();
    }

    private void generateCharacterReferenceSheetPrompt() {
        String story = storyField.getText().toString().trim();
        String bible = characterBibleField.getText().toString().trim();
        if (story.isEmpty() && characterProfiles.length() == 0 && bible.isEmpty()) {
            status.setText("আগে Novel/story অথবা Character Profile দাও।");
            return;
        }
        StringBuilder profiles = new StringBuilder();
        for (int i = 0; i < characterProfiles.length(); i++) {
            org.json.JSONObject item = characterProfiles.optJSONObject(i);
            if (item == null) continue;
            profiles.append("\n").append(item.optString("name")).append(": ")
                    .append(item.optString("description"));
        }
        status.setText("AI স্থায়ী Character Reference Sheet-এর prompt তৈরি করছে…");
        new Thread(() -> {
            try {
                String prompt = "Create a production-ready GOOGLE FLOW / NANO BANANA STILL-IMAGE PROMPT for a reusable MANHWA CHARACTER MODEL SHEET. " +
                    "Use a clean neutral light background and one single 16:9 landscape image. Show the SAME character consistently in a large front full-body view, a three-quarter view, a side profile, and three clear face expressions. " +
                    "Keep all views of the same character identical: face shape, eyes, hairstyle, hair color, skin tone, age presentation, proportions, outfit, accessories and palette. " +
                    "No panels from an existing comic, no text, no labels, no watermark, no speech bubbles, no extra people, no alternate costumes. " +
                    "The output must be suitable as a persistent visual reference for later scenes. Do not create a scene or action; create a neutral model/reference sheet. " +
                    "CHARACTER BIBLE:\n" + bible + "\nCHARACTER PROFILES:\n" + profiles +
                    "\nSOURCE STORY (use only details supported by this text):\n" + story;
                String result = AiProviderClient.generate(this, prompt);
                runOnUiThread(() -> {
                    referenceSheetPromptField.setText(result);
                    prefs.edit().putString("reference_sheet_prompt", result).apply();
                    status.setText("Reference Sheet prompt তৈরি ও ফোনে save হয়েছে। এখন Flow-তে একবার image generate করে Character Reference Import করো।");
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Reference prompt তৈরি হয়নি: " + e.getMessage()));
            }
        }).start();
    }

    private void saveCharacterProfile() {
        String name = characterNameField.getText().toString().trim();
        String description = characterDescriptionField.getText().toString().trim();
        if (name.isEmpty() || description.isEmpty()) {
            status.setText("Character name এবং appearance description—দুটিই লিখো।");
            return;
        }
        try {
            org.json.JSONArray updated = new org.json.JSONArray();
            boolean replaced = false;
            for (int i = 0; i < characterProfiles.length(); i++) {
                org.json.JSONObject old = characterProfiles.optJSONObject(i);
                if (old == null) continue;
                if (old.optString("name").equalsIgnoreCase(name)) {
                    updated.put(new org.json.JSONObject().put("name", name).put("description", description));
                    replaced = true;
                } else updated.put(old);
            }
            if (!replaced) updated.put(new org.json.JSONObject().put("name", name).put("description", description));
            prefs.edit().putString("character_profiles", updated.toString()).apply();
            loadCharacterProfiles();
            characterNameField.setText("");
            characterDescriptionField.setText("");
            status.setText("Character Profile সংরক্ষণ হয়েছে: " + name);
        } catch (Exception e) {
            status.setText("Character Profile save হয়নি: " + e.getMessage());
        }
    }

    private void loadCharacterProfiles() {
        characterProfilesStatus.setText("");
        try {
            org.json.JSONArray saved = new org.json.JSONArray(prefs.getString("character_profiles", "[]"));
            while (characterProfiles.length() > 0) characterProfiles.remove(0);
            StringBuilder summary = new StringBuilder("Saved Character Profiles:");
            for (int i = 0; i < saved.length(); i++) {
                org.json.JSONObject item = saved.optJSONObject(i);
                if (item == null) continue;
                characterProfiles.put(item);
                summary.append("\n• ").append(item.optString("name")).append(": ").append(item.optString("description"));
            }
            if (characterProfiles.length() == 0) summary.append("\nএখনও কোনো profile নেই।");
            characterProfilesStatus.setText(summary.toString());
        } catch (Exception ignored) {
            characterProfilesStatus.setText("Character profile load করা যায়নি।");
        }
    }

    private String selectedCharacterProfiles() {
        if (sceneCharactersField == null) return "";
        String requested = sceneCharactersField.getText().toString().trim();
        prefs.edit().putString("scene_characters", requested).apply();
        if (requested.isEmpty()) return "";
        StringBuilder result = new StringBuilder();
        for (String rawName : requested.split(",")) {
            String name = rawName.trim();
            if (name.isEmpty()) continue;
            for (int i = 0; i < characterProfiles.length(); i++) {
                org.json.JSONObject profile = characterProfiles.optJSONObject(i);
                if (profile != null && profile.optString("name").equalsIgnoreCase(name)) {
                    String profileName = profile.optString("name");
                    String assetTag = profileName.trim().replaceAll("[^A-Za-z0-9_]", "_") + "_Reference";
                    result.append("\n").append(profileName).append(" — ")
                            .append(profile.optString("description"))
                            .append(" | Google Flow project asset: @").append(assetTag);
                    break;
                }
            }
        }
        return result.toString();
    }

    private void generatePrompts() {
        if (generatingPrompts) {
            status.setText("Gemini আগের Scene Prompt তৈরি করছে। একটু অপেক্ষা করো।");
            return;
        }
        String story = storyField.getText().toString().trim();
        if (story.isEmpty()) {
            status.setText("আগে গল্প বা narration দাও।");
            return;
        }
        if (story.length() > 90000) {
            status.setText("এই screen-এ সর্বোচ্চ ৯০,০০০ অক্ষর দেওয়া যাবে। প্রয়োজন হলে ছোট অংশে ভাগ করো।");
            return;
        }
        String characterBible = characterBibleField.getText().toString().trim();
        String selectedProfiles = selectedCharacterProfiles();
        prefs.edit().putString("story", story).putString("character_bible", characterBible).apply();
        generatingPrompts = true;
        status.setText("Gemini scene অনুযায়ী image prompt তৈরি করছে…");
        new Thread(() -> {
            try {
                String prompt =
                    "You are a professional storyboard artist creating ORIGINAL STILL IMAGE prompts for a manhwa recap video. " +
                    "Target video duration is " + targetDurationMinutes + " minutes. Create EXACTLY " + (targetDurationMinutes * 6) + " distinct still-image scenes: exactly 6 scenes per minute, each scene planned for 10 seconds. Number every scene sequentially from SCENE 1 to SCENE " + (targetDurationMinutes * 6) + ". Distribute the scenes evenly across the full narration and preserve chronological story order. Do not add extra scenes or omit any minute. " +
                    "Return ONLY plain text in this exact repeated format: SCENE 1: [one detailed image prompt] then a new line SCENE 2: [prompt]. " +
                    "Each prompt must describe one single static frame, not a video, animation, camera movement, or sequence. " +
                    "Use 16:9 landscape composition, cinematic manhwa illustration, clear subject and background, expressive but non-graphic visuals. " +
                    "CHARACTER CONSISTENCY IS CRITICAL. Use this exact CHARACTER BIBLE as the canonical design reference across every scene. Never redesign, beautify, age up/down, change hairstyle, face shape, eye color, skin tone, body proportions, signature accessories or outfit unless the story explicitly changes clothing. Repeat the same concise identity description in every scene where that character appears. Keep secondary characters equally consistent. " +
                    "CHARACTER BIBLE (user-provided canonical descriptions):\n" + (characterBible.isEmpty() ? "Create a concise character bible from source details first, then keep it fixed across all scenes." : characterBible) + "\n" +
                    "SAVED CHARACTER PROFILES AND GOOGLE FLOW ASSET TAGS (include the matching @asset tag in every relevant scene prompt):\n" + (selectedProfiles.isEmpty() ? "No saved profile selected. Use the general character bible." : selectedProfiles) + "\n" +
                    "NANO BANANA 3 FOR GOOGLE FLOW: Write prompts specifically for a single high-quality still image. Prioritize stable character identity, clear readable composition, detailed facial features, consistent clothing materials and color palette. " +
                    "REFERENCE IMAGE WORKFLOW: The creator may attach character reference image(s) in Google Flow (Nano Banana 3 supports up to 14 reference images). Treat attached references as the highest-priority visual identity source. Match face, hair, outfit, colors and accessories closely; change only pose, expression, lighting and scene environment as required. Do not claim the app automatically attaches images to Flow. " +
                    "Do not include text, captions, logos, watermarks, or speech bubbles in the image. " +
                    "Do not invent events; represent only details supported by the source. Avoid copying existing panels or imitating a living artist. " +
                    "SOURCE:\n" + story;
                String result = AiProviderClient.generate(this, prompt);
                runOnUiThread(() -> {
                    promptsField.setText(result);
                    generatingPrompts = false;
                    parsePrompts();
                    prefs.edit().putString("prompts", result).apply();
                    updateStatus();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    generatingPrompts = false;
                    status.setText("Gemini prompt generation ব্যর্থ: " + e.getMessage());
                });
            }
        }).start();
    }

    private void parsePrompts() {
        scenePrompts.clear();
        String raw = promptsField == null ? "" : promptsField.getText().toString().trim();
        Pattern p = Pattern.compile("(?is)SCENE\\s*\\d+\\s*[:.)-]\\s*(.*?)(?=\n\\s*SCENE\\s*\\d+\\s*[:.)-]|$)");
        Matcher m = p.matcher(raw);
        while (m.find()) {
            String value = m.group(1).trim();
            if (!value.isEmpty()) scenePrompts.add(value);
        }
    }

    private void copySelectedPrompt() {
        parsePrompts();
        int number;
        try { number = Integer.parseInt(sceneNumberField.getText().toString().trim()); }
        catch (Exception e) { number = 1; }
        if (number < 1 || number > scenePrompts.size()) {
            status.setText("Scene number 1 থেকে " + scenePrompts.size() + " এর মধ্যে দাও।");
            return;
        }
        copyText("Mythrix Scene " + number, buildConsistencyPrompt(scenePrompts.get(number - 1)));
        status.setText("Scene " + number + " image prompt কপি হয়েছে।");
    }

    private void copyAllPrompts() {
        String value = promptsField.getText().toString().trim();
        if (value.isEmpty()) {
            status.setText("আগে Gemini দিয়ে image prompts তৈরি করো।");
            return;
        }
        copyText("Mythrix Flow Image Prompts", buildConsistencyPrompt(value));
        status.setText("সব scene image prompts কপি হয়েছে।");
    }

    private void copyText(String label, String value) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
    }

    private void chooseCharacterReferences() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.setType("image/*");
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(pick, PICK_CHARACTER_REFERENCES);
    }

    private void importCharacterReferences(ArrayList<Uri> selected) {
        int copied = 0;
        try {
            for (Uri uri : selected) {
                if (characterReferencePaths.size() >= 20) break;
                String mime = getContentResolver().getType(uri);
                String extension = mime != null && mime.toLowerCase(Locale.US).contains("png") ? ".png"
                        : mime != null && mime.toLowerCase(Locale.US).contains("webp") ? ".webp" : ".jpg";
                String name = "character_ref_" + System.currentTimeMillis() + "_" + copied + extension;
                File target = new File(characterReferenceFolder, name);
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(target)) {
                    if (in == null) throw new Exception("Reference image পড়া যায়নি");
                    byte[] buffer = new byte[32 * 1024];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.flush();
                }
                characterReferencePaths.add(target.getAbsolutePath());
                copied++;
            }
            saveCharacterReferencePaths();
            updateStatus();
            Toast.makeText(this, copied + "টি character reference image import হয়েছে।", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            updateStatus();
            status.setText("Reference image import হয়নি: " + e.getMessage());
        }
    }

    private void saveCharacterReferencePaths() {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (String path : characterReferencePaths) arr.put(path);
        prefs.edit().putString("character_reference_paths", arr.toString()).apply();
        loadCharacterReferencePaths();
    }

    private void loadCharacterReferencePaths() {
        characterReferencePaths.clear();
        try {
            org.json.JSONArray arr = new org.json.JSONArray(prefs.getString("character_reference_paths", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String path = arr.optString(i, "");
                if (!path.isEmpty() && new File(path).exists()) characterReferencePaths.add(path);
            }
        } catch (Exception ignored) {}
    }

    private String buildConsistencyPrompt(String prompt) {
        String bible = characterBibleField.getText().toString().trim();
        String profiles = selectedCharacterProfiles();
        StringBuilder out = new StringBuilder();
        out.append("CHARACTER CONSISTENCY INSTRUCTION: Preserve exact identity from each named Flow project asset. Do not change face, eyes, hairstyle, hair color, skin tone, age presentation, proportions, signature accessories, outfit or palette. Only vary pose, expression, lighting and environment.\n");
        if (!bible.isEmpty()) out.append("GENERAL CHARACTER BIBLE:\n").append(bible).append("\n");
        if (!profiles.isEmpty()) out.append("SELECTED CHARACTER PROFILES FOR THIS SCENE:\n").append(profiles).append("\n");
        out.append("GOOGLE FLOW REFERENCE SETUP: Upload each character reference image ONCE to the same Flow project using Add Image > Upload. Name each uploaded asset exactly as the asset tag shown above (without the @). For every later scene, reuse the saved project asset by typing its @asset name; do not re-upload it each time. If the asset is not yet in the Flow project, upload it once first.\n");
        out.append("SCENE PROMPT:\n").append(prompt);
        return out.toString();
    }

    private void exportCharacterReference() {
        loadCharacterReferencePaths();
        int index;
        try { index = Integer.parseInt(referenceNumberField.getText().toString().trim()); }
        catch (Exception e) { index = 1; }
        if (index < 1 || index > characterReferencePaths.size()) {
            status.setText("Reference number 1 থেকে " + characterReferencePaths.size() + " এর মধ্যে দাও।");
            return;
        }
        pendingReferenceExport = new File(characterReferencePaths.get(index - 1));
        String assetName = referenceAssetNameField.getText().toString().trim();
        if (assetName.isEmpty()) assetName = suggestedReferenceAssetName();
        assetName = assetName.replaceAll("[^A-Za-z0-9_-]", "_").replaceAll("_+", "_");
        if (assetName.isEmpty()) assetName = "Mythrix_Character_Reference_" + index;
        referenceAssetNameField.setText(assetName);
        prefs.edit().putString("reference_asset_name", assetName).apply();
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.setType("image/*");
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.putExtra(Intent.EXTRA_TITLE, assetName + getExtension(pendingReferenceExport.getName()));
        startActivityForResult(create, EXPORT_CHARACTER_REFERENCE);
    }

    private String suggestedReferenceAssetName() {
        String selected = sceneCharactersField == null ? "" : sceneCharactersField.getText().toString().trim();
        if (!selected.isEmpty()) {
            String first = selected.split(",")[0].trim();
            if (!first.isEmpty()) return first.replaceAll("[^A-Za-z0-9_]", "_") + "_Reference";
        }
        return "Mythrix_Character_Reference";
    }

    private String getExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot) : ".jpg";
    }

    private void exportReferenceTo(Uri destination) {
        if (pendingReferenceExport == null || !pendingReferenceExport.exists()) {
            status.setText("Export করার reference image পাওয়া যায়নি।");
            return;
        }
        try (InputStream in = new java.io.FileInputStream(pendingReferenceExport);
             java.io.OutputStream out = getContentResolver().openOutputStream(destination)) {
            if (out == null) throw new Exception("Downloads location খোলা যায়নি");
            byte[] buffer = new byte[32 * 1024];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            out.flush();
            status.setText("Reference image সঠিক asset name-এ export হয়েছে। Flow project-এ একবার upload করো; asset-এর নাম একই রাখো, তারপর prompt-এ @" + prefs.getString("reference_asset_name", "Mythrix_Character_Reference") + " ব্যবহার করো।");
        } catch (Exception e) {
            status.setText("Reference export ব্যর্থ: " + e.getMessage());
        } finally {
            pendingReferenceExport = null;
        }
    }

    private void chooseImages() {
        parsePrompts();
        if (scenePrompts.isEmpty()) {
            status.setText("আগে Gemini দিয়ে scene image prompts তৈরি করো।");
            return;
        }
        if (scenePrompts.size() > 180) {
            status.setText("এই workflow সর্বোচ্চ ১৮০টি scene সমর্থন করে (৩০ মিনিট × ৬ Scene)।");
            return;
        }
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.setType("image/*");
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(pick, PICK_IMAGES);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == EXPORT_CHARACTER_REFERENCE) {
            if (result == RESULT_OK && data != null && data.getData() != null) exportReferenceTo(data.getData());
            else pendingReferenceExport = null;
            return;
        }
        if ((request != PICK_IMAGES && request != PICK_CHARACTER_REFERENCES) || result != RESULT_OK || data == null) return;
        ArrayList<Uri> selected = new ArrayList<>();
        if (data.getClipData() != null) {
            android.content.ClipData clip = data.getClipData();
            for (int i = 0; i < clip.getItemCount(); i++) selected.add(clip.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            selected.add(data.getData());
        }
        if (request == PICK_CHARACTER_REFERENCES) {
            importCharacterReferences(selected);
            return;
        }
        startImageImport(selected);
    }

    /** Copy selected Flow images off the UI thread so narration can continue in background. */
    private void startImageImport(ArrayList<Uri> selected) {
        if (imageImportRunning) {
            status.setText("আগের Image Import কাজটি এখনো চলছে।");
            return;
        }
        final ArrayList<Uri> work = new ArrayList<>(selected);
        final int firstScene = firstMissingScene();
        final int available = Math.max(0, Math.min(180 - importedPaths.size(), scenePrompts.size() - importedPaths.size()));
        if (firstScene < 1 || available == 0) {
            status.setText("সব Scene Image ইতিমধ্যে Import করা হয়েছে।");
            return;
        }
        imageImportRunning = true;
        status.setText("Image Import শুরু হয়েছে। তুমি চাইলে এই সময় Offline TTS কাজও চালাতে পারবে।");
        imageImportExecutor.execute(() -> {
            int copied = 0;
            String error = "";
            for (Uri uri : work) {
                if (copied >= available) break;
                int scene = firstScene + copied;
                File target = new File(imageFolder, String.format(Locale.US, "scene_%03d.jpg", scene));
                File temporary = new File(imageFolder, target.getName() + ".pending");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(temporary)) {
                    if (in == null) throw new Exception("ছবি পড়া যায়নি");
                    byte[] buffer = new byte[16 * 1024];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.flush();
                    if (target.exists() && !target.delete()) throw new Exception("পুরোনো Scene Image বদলানো যায়নি");
                    if (!temporary.renameTo(target)) throw new Exception("Import করা ছবি Save করা যায়নি");
                    copied++;
                } catch (Exception e) {
                    if (temporary.exists()) temporary.delete();
                    error = e.getMessage() == null ? "অজানা সমস্যা" : e.getMessage();
                    break;
                }
            }
            final int completed = copied;
            final String failure = error;
            mainHandler.post(() -> {
                imageImportRunning = false;
                saveImportedPaths();
                updateStatus();
                if (failure.isEmpty()) {
                    status.setText(completed + "টি ছবি Import সম্পন্ন। Offline TTS-ও আলাদাভাবে চলতে পারে।");
                    Toast.makeText(this, completed + "টি ছবি app storage-এ import হয়েছে।", Toast.LENGTH_LONG).show();
                } else {
                    status.setText(completed + "টি ছবি Import হয়েছে; পরের ছবিতে সমস্যা: " + failure);
                }
            });
        });
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        // Let an already-running copy finish; do not interrupt a partially copied file.
        imageImportExecutor.shutdown();
    }

    private int firstMissingScene() {
        for (int i = 1; i <= scenePrompts.size(); i++) {
            File f = new File(imageFolder, String.format(Locale.US, "scene_%03d.jpg", i));
            if (!f.exists()) return i;
        }
        return -1;
    }

    private void saveImportedPaths() {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (int i = 1; i <= scenePrompts.size(); i++) {
            File f = new File(imageFolder, String.format(Locale.US, "scene_%03d.jpg", i));
            if (f.exists()) arr.put(f.getAbsolutePath());
        }
        prefs.edit().putString("image_paths", arr.toString()).apply();
        loadImportedPaths();
    }

    private void loadImportedPaths() {
        importedPaths.clear();
        try {
            org.json.JSONArray arr = new org.json.JSONArray(prefs.getString("image_paths", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String path = arr.optString(i, "");
                if (!path.isEmpty() && new File(path).exists()) importedPaths.add(path);
            }
        } catch (Exception ignored) {}
    }

    private void updateStatus() {
        parsePrompts();
        loadImportedPaths();
        loadCharacterReferencePaths();
        status.setText("Character reference images: " + characterReferencePaths.size() + "\nScene prompts: " + scenePrompts.size() + "\nImported images: " +
                importedPaths.size() + "\nMissing images: " +
                Math.max(0, scenePrompts.size() - importedPaths.size()) +
                "\nঅবস্থা: Prompt Ready / Image Imported আলাদা করে গণনা করা হচ্ছে।");
    }

    private void startTtsAndAutoEdit() {
        loadImportedPaths();
        String narration = storyField.getText().toString().trim();
        if (narration.isEmpty()) {
            status.setText("Narration script পাওয়া যায়নি। One-Command থেকে সম্পূর্ণ narration পাঠাও।");
            return;
        }
        if (importedPaths.isEmpty()) {
            status.setText("আগে Google Flow থেকে তৈরি scene images import করো।");
            return;
        }
        if (importedPaths.size() < scenePrompts.size()) {
            status.setText("সতর্কতা: " + importedPaths.size() + "/" + scenePrompts.size()
                    + "টি scene image আছে। বাকি ছবি ছাড়া এগোলে কিছু দৃশ্য বাদ পড়বে।");
        }
        Intent tts = new Intent(this, OfflineNarrationExportActivity.class);
        tts.putExtra("mythrix_narration", narration);
        tts.putExtra("mythrix_auto_slideshow_after_tts", true);
        tts.putStringArrayListExtra("mythrix_image_paths", new ArrayList<>(importedPaths));
        startActivity(tts);
    }

    private void openEditor() {
        loadImportedPaths();
        if (importedPaths.isEmpty()) {
            status.setText("আগে Google Flow থেকে তৈরি ছবি import করো।");
            return;
        }
        Intent editor = new Intent(this, OfflineVideoWorkspaceActivity.class);
        editor.putStringArrayListExtra("mythrix_image_paths", importedPaths);
        editor.putExtra("mythrix_narration", storyField.getText().toString().trim());
        startActivity(editor);
    }
}
