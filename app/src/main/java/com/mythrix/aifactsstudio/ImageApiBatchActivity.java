package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.content.SharedPreferences;
import java.io.File;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Sequential image generation queue.
 * One request is processed at a time to keep peak memory use low on Android phones.
 */
public class ImageApiBatchActivity extends Activity {
    private static final int MAX_BATCH = 480;
    private static final String PREFS = "mythrix_image_batch";
    private EditText prompts;
    private TextView status;
    private Button startButton;
    private Button resumeButton;
    private ProgressBar progress;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile boolean running = false;
    private SharedPreferences saved;

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        saved = getSharedPreferences(PREFS, MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(20),dp(18),dp(24));
        page.setBackgroundColor(Color.rgb(10,18,38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • SMART IMAGE BATCH");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null,1);
        page.addView(title);

        TextView info = new TextView(this);
        info.setText("প্রতি লাইনে একটি scene prompt দাও। এক batch-এ সর্বোচ্চ ৪৮০টি prompt রাখা যাবে। ফোনের RAM বাঁচাতে একবারে একটি image request চলবে; প্রতিটি ছবি তৈরি হলে সঙ্গে সঙ্গে storage-এ save হবে। API provider-এর quota, rate limit বা billing প্রযোজ্য হতে পারে—৪৮০টি request বিনামূল্যে হবে এমন নিশ্চয়তা নেই।");
        info.setTextColor(Color.LTGRAY);
        info.setPadding(0,dp(12),0,dp(12));
        page.addView(info);

        prompts = new EditText(this);
        prompts.setTextColor(Color.WHITE);
        prompts.setHintTextColor(Color.GRAY);
        prompts.setHint("Scene 1: ...\nScene 2: ...\nScene 3: ...");
        prompts.setGravity(Gravity.TOP);
        prompts.setMinLines(10);
        prompts.setPadding(dp(12),dp(12),dp(12),dp(12));
        page.addView(prompts,new LinearLayout.LayoutParams(-1,-2));

        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(MAX_BATCH);
        progress.setProgress(0);
        page.addView(progress,new LinearLayout.LayoutParams(-1,-2));

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setText("Ready. Add prompts or resume a saved batch.");
        status.setPadding(0,dp(12),0,dp(12));
        page.addView(status);

        startButton = new Button(this);
        startButton.setText("GENERATE IMAGE BATCH");
        startButton.setAllCaps(false);
        startButton.setOnClickListener(v -> startNewBatch());
        page.addView(startButton);

        resumeButton = new Button(this);
        resumeButton.setText("RESUME SAVED BATCH");
        resumeButton.setAllCaps(false);
        resumeButton.setOnClickListener(v -> resumeBatch());
        page.addView(resumeButton);

        Button gallery = new Button(this);
        gallery.setText("VIEW GENERATED 4-PANEL IMAGES");
        gallery.setAllCaps(false);
        gallery.setOnClickListener(v -> startActivity(new android.content.Intent(this, GeneratedPanelGalleryActivity.class)));
        page.addView(gallery);

        Button settings = new Button(this);
        settings.setText("OPEN IMAGE API SETTINGS");
        settings.setAllCaps(false);
        settings.setOnClickListener(v -> startActivity(new android.content.Intent(this,AiSettingsActivity.class)));
        page.addView(settings);

        Button back = new Button(this);
        back.setText("BACK");
        back.setAllCaps(false);
        back.setOnClickListener(v -> finish());
        page.addView(back);

        setContentView(scroll);
        String draft = saved.getString("prompts", "");
        if (!draft.isEmpty()) {
            prompts.setText(draft);
            int next = saved.getInt("next_index", 0);
            int total = countPrompts(draft);
            progress.setMax(Math.max(1,total));
            progress.setProgress(Math.min(next,total));
            status.setText("Saved batch found: " + total + " prompts; next item " + (next + 1) + ".");
        }
        resumeButton.setEnabled(!draft.trim().isEmpty() && saved.getInt("next_index",0) < countPrompts(draft));
    }

    private int countPrompts(String raw) {
        int count = 0;
        for (String line : raw.split("\\r?\\n")) if (!line.trim().isEmpty()) count++;
        return count;
    }

    private ArrayList<String> parsePrompts(String raw) {
        ArrayList<String> items = new ArrayList<>();
        for (String line : raw.split("\\r?\\n")) {
            if (!line.trim().isEmpty()) items.add(line.trim());
        }
        return items;
    }

    private void startNewBatch() {
        if (running) return;
        String raw = prompts.getText().toString().trim();
        if (raw.isEmpty()) {
            Toast.makeText(this,"প্রথমে Scene prompt দাও।",Toast.LENGTH_SHORT).show();
            return;
        }
        ArrayList<String> items = parsePrompts(raw);
        if (items.isEmpty()) return;
        if (items.size() > MAX_BATCH) {
            Toast.makeText(this,"এক batch-এ সর্বোচ্চ ৪৮০টি prompt দেওয়া যাবে।",Toast.LENGTH_LONG).show();
            return;
        }
        saved.edit().putString("prompts",raw).putInt("next_index",0)
            .putString("report","").apply();
        runBatch(items,0,"");
    }

    private void resumeBatch() {
        if (running) return;
        String raw = saved.getString("prompts","");
        ArrayList<String> items = parsePrompts(raw);
        if (items.isEmpty()) {
            status.setText("কোনো saved batch পাওয়া যায়নি।");
            return;
        }
        int next = Math.max(0,Math.min(saved.getInt("next_index",0),items.size()));
        if (next >= items.size()) {
            status.setText("এই batch-এর সব prompt ইতিমধ্যে process হয়েছে। নতুন batch শুরু করো।");
            return;
        }
        runBatch(items,next,saved.getString("report",""));
    }

    private void runBatch(ArrayList<String> items,int startAt,String previousReport) {
        running = true;
        cancelled.set(false);
        startButton.setText("CANCEL BATCH");
        startButton.setOnClickListener(v -> {
            cancelled.set(true);
            status.setText("Cancelling after the current image request...");
        });
        resumeButton.setEnabled(false);
        progress.setMax(items.size());
        progress.setProgress(startAt);
        status.setText("Starting at image " + (startAt + 1) + " of " + items.size() + "...");

        new Thread(() -> {
            int success = 0;
            boolean stoppedOnError = false;
            StringBuilder report = new StringBuilder(previousReport == null ? "" : previousReport);
            int next = startAt;
            for (int i=startAt;i<items.size();i++) {
                if (cancelled.get()) break;
                final int current=i+1;
                runOnUiThread(() -> status.setText("Generating image " + current + " of " + items.size()
                    + " • one request at a time"));
                try {
                    File file = ImageGenerationClient.generate(this,items.get(i));
                    success++;
                    report.append("\n").append(current).append(". COMPOSITE SAVED: ")
                        .append(file.getAbsolutePath());
                    try {
                        java.util.ArrayList<File> panels = ImagePanelCropper.cropFour(this, file);
                        for (int p = 0; p < panels.size(); p++) {
                            report.append("\n   PANEL ").append(p + 1).append(": ")
                                .append(panels.get(p).getAbsolutePath());
                        }
                    } catch(Exception cropError) {
                        report.append("\n   CROP FAILED (composite is still saved): ")
                            .append(cropError.getMessage());
                    }
                } catch(Exception e) {
                    report.append("\n").append(current).append(". GENERATION FAILED: ")
                        .append(e.getMessage())
                        .append(" • saved batch will retry this prompt on Resume.");
                    next = i;
                    stoppedOnError = true;
                    saved.edit().putInt("next_index",next).putString("report",report.toString()).apply();
                    break;
                }
                next = i + 1;
                final int done=next;
                final String snapshot=report.toString();
                saved.edit().putInt("next_index",done).putString("report",snapshot).apply();
                runOnUiThread(() -> progress.setProgress(done));
            }
            final int completed=success;
            final int nextIndex=next;
            final String details=report.toString();
            final boolean wasCancelled=cancelled.get();
            final boolean hadError=stoppedOnError;
            runOnUiThread(() -> {
                running=false;
                startButton.setText("GENERATE IMAGE BATCH");
                startButton.setOnClickListener(v -> startNewBatch());
                resumeButton.setEnabled(nextIndex < items.size());
                status.setText((wasCancelled ? "Batch paused/cancelled. " : hadError ? "Batch stopped on an error; Resume will retry that prompt. " : "Batch finished. ")
                    + completed + " images saved in this run; " + nextIndex + " of " + items.size()
                    + " prompts processed.\nOutput folder: " + getFilesDir() + "/generated_images\n"
                    + "Use RESUME SAVED BATCH to continue after a cancellation.\n" + details);
            });
        },"MythrixSequentialImageBatch").start();
    }

    @Override protected void onDestroy() {
        cancelled.set(true);
        super.onDestroy();
    }
}
