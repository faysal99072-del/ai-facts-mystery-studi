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

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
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

        addButton(page, "১) ছবি + Offline TTS Audio → MP4 Slideshow", ImageSlideshowActivity.class);
        addButton(page, "২) Existing Video + Narration → MP4", NarrationVideoExportActivity.class);
        addButton(page, "৩) Video Cut / Multiple Clips Merge", OfflineVideoEditorActivity.class);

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
