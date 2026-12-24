package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Central offline video editing workspace that opens the existing on-device editors. */
public class OfflineVideoWorkspaceActivity extends Activity {
    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void addButton(LinearLayout page, String label, Class<?> target) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v -> startActivity(new Intent(this, target)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(6), 0, dp(8));
        page.addView(button, params);
    }

    private java.util.ArrayList<String> imagePaths;
    private String narrationText = "";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        imagePaths = getIntent().getStringArrayListExtra("mythrix_image_paths");
        if (imagePaths == null) imagePaths = new java.util.ArrayList<>();
        narrationText = getIntent().getStringExtra("mythrix_narration");
        if (narrationText == null) narrationText = "";
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(24), dp(18), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));

        TextView title = new TextView(this);
        title.setText("MYTHRIX • OFFLINE VIDEO WORKSPACE");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView note = new TextView(this);
        note.setText("ভিডিও এডিটিং ফোনেই হবে। নিচের টুলগুলো দিয়ে ছবি ও ভয়েস জুড়ে MP4 বানাও, ভিডিওতে narration বসাও, অথবা ক্লিপ কাটো ও merge করো। এই কাজগুলোর জন্য ইন্টারনেট লাগে না।");
        note.setTextColor(Color.LTGRAY);
        note.setPadding(0, dp(14), 0, dp(18));
        page.addView(note);

        TextView assets = new TextView(this);
        assets.setText("এই প্রজেক্টের স্ক্রিপ্ট: " + (narrationText.trim().isEmpty() ? "পাওয়া যায়নি" : narrationText.length() + " অক্ষর") + "\\nইমপোর্ট করা ছবি: " + imagePaths.size() + "টি");
        assets.setTextColor(Color.rgb(255, 190, 70));
        assets.setPadding(0, dp(4), 0, dp(12));
        page.addView(assets);

        Button tts = new Button(this);
        tts.setText("১) Saved Script → Offline TTS WAV");
        tts.setAllCaps(false);
        tts.setOnClickListener(v -> {
            if (narrationText.trim().isEmpty()) {
                android.widget.Toast.makeText(this, "এই প্রজেক্টে narration script নেই।", android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            Intent intent = new Intent(this, OfflineNarrationExportActivity.class);
            intent.putExtra("mythrix_narration", narrationText);
            intent.putExtra("mythrix_auto_slideshow_after_tts", true);
            intent.putStringArrayListExtra("mythrix_image_paths", imagePaths);
            startActivity(intent);
        });
        page.addView(tts, new LinearLayout.LayoutParams(-1, -2));

        Button slideshow = new Button(this);
        slideshow.setText("২) Imported Images + Offline WAV → MP4");
        slideshow.setAllCaps(false);
        slideshow.setOnClickListener(v -> {
            Intent intent = new Intent(this, ImageSlideshowActivity.class);
            intent.putStringArrayListExtra("mythrix_image_paths", imagePaths);
            startActivity(intent);
        });
        page.addView(slideshow, new LinearLayout.LayoutParams(-1, -2));

        addButton(page, "৩) Existing Video + Narration → MP4", NarrationVideoExportActivity.class);
        addButton(page, "৪) Video Cut / Multiple Clips Merge", OfflineVideoEditorActivity.class);

        TextView limits = new TextView(this);
        limits.setText("নোট: বর্তমান এডিটরগুলো স্থানীয়ভাবে ভিডিও তৈরি, অডিও যোগ, কাট ও merge করতে পারে। স্বয়ংক্রিয় scene selection, advanced effects এবং subtitle burn-in আরও উন্নত করার কাজ আলাদা ধাপে করতে হবে।");
        limits.setTextColor(Color.rgb(255, 190, 70));
        limits.setPadding(0, dp(16), 0, dp(10));
        page.addView(limits);

        Button back = new Button(this);
        back.setText("← Home");
        back.setAllCaps(false);
        back.setOnClickListener(v -> finish());
        page.addView(back);

        scroll.addView(page);
        setContentView(scroll);
    }
}
