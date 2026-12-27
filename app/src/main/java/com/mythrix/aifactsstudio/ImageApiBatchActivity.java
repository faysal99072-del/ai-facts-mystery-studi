package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

public class ImageApiBatchActivity extends Activity {
    private EditText prompts;
    private TextView status;
    private Button startButton;
    private ProgressBar progress;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile boolean running = false;
    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(20),dp(18),dp(24));
        page.setBackgroundColor(Color.rgb(10,18,38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • MULTI IMAGE GENERATOR");
        title.setTextColor(Color.WHITE); title.setTextSize(20);
        title.setGravity(Gravity.CENTER); title.setTypeface(null,1);
        page.addView(title);

        TextView info = new TextView(this);
        info.setText("প্রতি লাইনে একটি Scene prompt লেখো। একবারে সর্বোচ্চ ২০টি ছবি ধারাবাহিকভাবে তৈরি হবে। API provider-এর quota বা billing প্রযোজ্য হতে পারে। Generate চাপলে request শুরু হবে।");
        info.setTextColor(Color.LTGRAY); info.setPadding(0,dp(12),0,dp(12));
        page.addView(info);

        prompts = new EditText(this);
        prompts.setTextColor(Color.WHITE); prompts.setHintTextColor(Color.GRAY);
        prompts.setHint("Scene 1: ...\nScene 2: ...\nScene 3: ...");
        prompts.setGravity(Gravity.TOP); prompts.setMinLines(9);
        prompts.setPadding(dp(12),dp(12),dp(12),dp(12));
        page.addView(prompts,new LinearLayout.LayoutParams(-1,-2));

        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(20); progress.setProgress(0);
        page.addView(progress,new LinearLayout.LayoutParams(-1,-2));

        status = new TextView(this);
        status.setTextColor(Color.WHITE); status.setText("Ready.");
        status.setPadding(0,dp(12),0,dp(12)); page.addView(status);

        startButton = new Button(this);
        startButton.setText("GENERATE IMAGE BATCH");
        startButton.setAllCaps(false);
        startButton.setOnClickListener(v -> startBatch());
        page.addView(startButton);

        Button settings = new Button(this);
        settings.setText("OPEN IMAGE API SETTINGS"); settings.setAllCaps(false);
        settings.setOnClickListener(v -> startActivity(new android.content.Intent(this,AiSettingsActivity.class)));
        page.addView(settings);

        Button back = new Button(this);
        back.setText("BACK"); back.setAllCaps(false); back.setOnClickListener(v -> finish());
        page.addView(back);

        setContentView(scroll);
    }

    private void startBatch() {
        if (running) return;
        String raw = prompts.getText().toString().trim();
        if (raw.isEmpty()) { Toast.makeText(this,"প্রথমে Scene prompt দাও।",Toast.LENGTH_SHORT).show(); return; }
        String[] lines = raw.split("\\r?\\n");
        java.util.ArrayList<String> items = new java.util.ArrayList<>();
        for (String line : lines) if (!line.trim().isEmpty()) items.add(line.trim());
        if (items.isEmpty()) return;
        if (items.size() > 20) {
            Toast.makeText(this,"এক batch-এ সর্বোচ্চ ২০টি prompt দেওয়া যাবে।",Toast.LENGTH_LONG).show(); return;
        }
        running = true; cancelled.set(false);
        startButton.setText("CANCEL BATCH");
        startButton.setOnClickListener(v -> { cancelled.set(true); status.setText("Cancelling after current request..."); });
        progress.setMax(items.size()); progress.setProgress(0);
        status.setText("Starting " + items.size() + " image requests...");
        new Thread(() -> {
            int success = 0; StringBuilder files = new StringBuilder();
            for (int i=0;i<items.size();i++) {
                if (cancelled.get()) break;
                final int current=i+1;
                runOnUiThread(() -> status.setText("Generating image " + current + " of " + items.size()));
                try {
                    File file = ImageGenerationClient.generate(this,items.get(i));
                    success++;
                    files.append("\n").append(current).append(". ").append(file.getAbsolutePath());
                } catch(Exception e) {
                    files.append("\n").append(current).append(". FAILED: ").append(e.getMessage());
                }
                final int done=i+1;
                runOnUiThread(() -> progress.setProgress(done));
            }
            final int completed=success;
            final String report=files.toString();
            final boolean wasCancelled=cancelled.get();
            runOnUiThread(() -> {
                running=false; startButton.setText("GENERATE IMAGE BATCH");
                startButton.setOnClickListener(v -> startBatch());
                status.setText((wasCancelled?"Batch cancelled. ":"Batch finished. ")
                    + completed + " of " + items.size() + " images saved.\n"
                    + "Output folder: " + getFilesDir() + "/generated_images\n" + report);
            });
        },"MythrixImageBatch").start();
    }

    @Override protected void onDestroy() {
        cancelled.set(true);
        super.onDestroy();
    }
}
