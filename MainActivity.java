package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.content.Intent;
import android.net.Uri;
import android.content.SharedPreferences;
import android.speech.tts.TextToSpeech;
import android.widget.*;
import android.text.InputType;
import java.util.Locale;

public class MainActivity extends Activity {

    private LinearLayout root;
    private EditText novelLink, chapterCount, scriptEditor, commentInput;
    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private SharedPreferences prefs;

    private int bg = Color.rgb(10, 18, 38);
    private int panel = Color.rgb(24, 35, 60);
    private int gold = Color.rgb(235, 190, 90);
    private int white = Color.WHITE;

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        prefs = getSharedPreferences("MythrixProjects", MODE_PRIVATE);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("hi", "IN"));
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });

        home();
    }

    private void setup(String heading) {
        root = new LinearLayout(this);
        root.setOrientation(1);
        root.setPadding(dp(18), dp(24), dp(18), dp(20));
        root.setBackgroundColor(bg);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(1);
        page.setPadding(0, 0, 0, dp(20));

        TextView title = new TextView(this);
        title.setText(heading);
        title.setTextColor(gold);
        title.setTextSize(23);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(20));
        page.addView(title);

        scroll.addView(page);
        root.addView(scroll);
        setContentView(root);

        root = page;
    }

    private TextView text(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(white);
        t.setTextSize(size);
        t.setPadding(0, dp(8), 0, dp(8));
        return t;
    }

    private EditText field(String hint, int minLines) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(Color.GRAY);
        e.setTextColor(white);
        e.setTextSize(15);
        e.setPadding(dp(12), dp(12), dp(12), dp(12));
        e.setMinLines(minLines);
        e.setGravity(Gravity.TOP);
        e.setBackgroundColor(panel);
        root.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    private void button(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.BLACK);
        b.setTextSize(15);
        b.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(gold));
        b.setOnClickListener(v -> action.run());

        LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(-1, dp(52));
        p.setMargins(0, dp(7), 0, dp(7));
        root.addView(b, p);
    }

    private void backButton() {
        button("← Home", this::home);
    }

    private void home() {
        setup("MYTHRIX AI STUDIO");

        TextView sub = text(
                "Natural Hindi Storytelling • Creator Workspace", 14);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        TextView status = text(
                "VERSION 2.0 • CREATOR EDITION", 12);
        status.setTextColor(gold);
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        button("📖 Novel Link Reader", this::novelScreen);
        button("✍ Hindi Story Editor", this::editorScreen);
        button("🎙 Natural Offline TTS", this::editorScreen);
        button("💬 Human Touch Comments", this::commentScreen);
        button("🔎 AI Video Research", this::researchScreen);
        button("🎬 Editing Assistant", this::editingScreen);
        button("💾 My Saved Project", this::loadProject);
        button("⚙ Settings", this::settingsScreen);

        TextView note = text(
                "Create original stories with your own creative touch.", 12);
        note.setGravity(Gravity.CENTER);
        root.addView(note);
    }

    private void novelScreen() {
        setup("NOVEL LINK READER");

        root.addView(text("Paste a publicly accessible novel or chapter URL:", 14));
        novelLink = field("https://example.com/novel/chapter-1", 1);
        novelLink.setInputType(InputType.TYPE_TEXT_VARIATION_URI);

        root.addView(text("Number of chapters (1–30):", 14));
        chapterCount = field("20", 1);
        chapterCount.setInputType(InputType.TYPE_CLASS_NUMBER);

        button("Open Novel Link", () -> {
            String url = novelLink.getText().toString().trim();
            if (!url.startsWith("https://") && !url.startsWith("http://")) {
                Toast.makeText(this, "Enter a valid web link", Toast.LENGTH_LONG).show();
                return;
            }
            openNovel(url);
        });

        button("Open Hindi Story Editor", this::editorScreen);
        backButton();
    }

    private void openNovel(String url) {
        setup("NOVEL READER");

        webView = new WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void receive(String content) {
                runOnUiThread(() -> {
                    if (scriptEditor != null) {
                        scriptEditor.setText(content);
                        Toast.makeText(MainActivity.this,
                                "Page text received. Review before use.",
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(
                    "(function(){AndroidBridge.receive(document.body.innerText);})()",
                    null);
            }
        });

        root.addView(webView, new LinearLayout.LayoutParams(
                -1, dp(350)));

        button("Load Page Text into Editor", () -> {
            Toast.makeText(this,
                    "Wait for the page to finish loading.", Toast.LENGTH_SHORT).show();
        });

        button("Go to Story Editor", this::editorScreen);
        button("Back", this::novelScreen);

        webView.loadUrl(url);
    }

    private void editorScreen() {
        setup("HINDI STORY WORKSPACE");

        root.addView(text(
                "Paste or edit your Hindi narration below. Roman Hindi is supported.",
                14));

        scriptEditor = field("Yahan apni Hindi story likhein...", 12);
        scriptEditor.setText(prefs.getString("script", ""));

        button("🎙 Speak Hindi Story", () -> {
            String story = scriptEditor.getText().toString().trim();

            if (story.isEmpty()) {
                toast("First enter a story.");
                return;
            }

            if (!ttsReady) {
                toast("Hindi voice is unavailable. Install a Hindi TTS voice in Android settings.");
                return;
            }

            tts.setSpeechRate(0.92f);
            tts.speak(story, TextToSpeech.QUEUE_FLUSH, null, "mythrix_story");
        });

        button("⏹ Stop Voice", () -> {
            if (tts != null) tts.stop();
        });

        button("💾 Save Script", () -> {
            prefs.edit().putString("script",
                    scriptEditor.getText().toString()).apply();
            toast("Script saved.");
        });

        button("Add Human Touch", this::commentScreen);
        backButton();
    }

    private void commentScreen() {
        setup("HUMAN TOUCH EDITOR");

        root.addView(text(
                "Add your own opinion, reaction or personal commentary.",
                14));

        commentInput = field("Apna personal comment yahan likhein...", 5);
        commentInput.setText(prefs.getString("comment", ""));

        button("Save My Comment", () -> {
            prefs.edit().putString("comment",
                    commentInput.getText().toString()).apply();
            toast("Comment saved.");
        });

        button("Insert into Story", () -> {
            String comment = commentInput.getText().toString().trim();
            if (comment.isEmpty()) {
                toast("Write a comment first.");
                return;
            }

            String old = prefs.getString("script", "");
            String updated = old + "\n\n[Creator's Comment]\n" + comment;
            prefs.edit().putString("script", updated).apply();
            toast("Comment added to saved script.");
        });

        backButton();
    }

    private void researchScreen() {
        setup("AI VIDEO RESEARCH");

        root.addView(text(
                "Research current AI video tools, editing techniques and creator trends using your browser.",
                15));

        button("Research AI Video Tools", () ->
                searchWeb("latest AI video creation tools"));

        button("Research Editing Techniques", () ->
                searchWeb("professional video editing techniques"));

        button("Research YouTube Monetization", () ->
                searchWeb("official YouTube monetization reused content policy"));

        button("Research Copyright Rules", () ->
                searchWeb("official YouTube copyright help"));

        root.addView(text(
                "Research opens your browser. Review sources and verify information before using it.",
                12));

        backButton();
    }

    private void editingScreen() {
        setup("VIDEO EDITING ASSISTANT");

        root.addView(text("Suggested editing workflow", 17));

        root.addView(text(
                "1. Divide narration into scenes.\n\n" +
                "2. Match visuals with each narration line.\n\n" +
                "3. Add natural transitions and subtitles.\n\n" +
                "4. Balance narration and background music.\n\n" +
                "5. Check copyright and originality.\n\n" +
                "6. Review the final video before publishing.",
                15));

        button("Research Professional Editing", () ->
                searchWeb("professional documentary video editing workflow"));

        button("Open Script Editor", this::editorScreen);
        backButton();
    }

    private void loadProject() {
        editorScreen();
        if (scriptEditor != null) {
            scriptEditor.setText(prefs.getString("script", ""));
        }
    }

    private void settingsScreen() {
        setup("SETTINGS");

        root.addView(text("Voice: Hindi (hi-IN)", 15));
        root.addView(text(
                "Voice availability depends on installed Android TTS voices.",
                13));

        button("Test Hindi Voice", () -> {
            if (ttsReady) {
                tts.speak("Namaste dosto, aaj ki kahani shuru karte hain.",
                        TextToSpeech.QUEUE_FLUSH, null, "test_voice");
            } else {
                toast("Hindi voice not installed or supported.");
            }
        });

        button("Clear Saved Project", () -> {
            prefs.edit().clear().apply();
            toast("Saved project data cleared.");
        });

        backButton();
    }

    private void searchWeb(String query) {
        try {
            String url = "https://www.google.com/search?q="
                    + Uri.encode(query);
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            toast("Browser could not be opened.");
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
