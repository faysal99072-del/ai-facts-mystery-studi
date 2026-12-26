package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.net.Uri;
import android.media.MediaPlayer;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.SeekBar;
import android.widget.ListView;
import android.text.Editable;
import android.text.TextWatcher;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;
import java.util.Arrays;
import java.util.ArrayList;
import java.io.OutputStream;
import java.util.Locale;

/** UI for foreground-service based, chunked offline Hindi narration. */
public class OfflineNarrationExportActivity extends Activity {
    private static final int EXPORT_AUDIO = 701;
    private static final int EXPORT_SRT = 702;
    private EditText script;
    private TextView status;
    private TextView timing;
    private ProgressBar progress;
    private CheckBox fastMode;
    private Spinner languageChoice;
    private SeekBar pitchControl;
    private TextView pitchValue;
    private TextToSpeech previewTts;
    private TextToSpeech voiceListTts;
    private Spinner offlineVoiceChoice;
    private final java.util.ArrayList<Voice> installedOfflineVoices = new java.util.ArrayList<>();
    private Button exportAudioButton;
    private File audioFile;
    private final java.util.ArrayList<File> batchExportQueue = new java.util.ArrayList<>();
    private int batchExportIndex = 0;
    private MediaPlayer libraryPlayer;
    private SeekBar librarySeekBar;
    private TextView libraryPlaybackTime;
    private final Handler playbackHandler = new Handler(Looper.getMainLooper());
    private boolean userSeekingPlayback = false;
    private final Runnable playbackTick = new Runnable() {
        @Override public void run() {
            if (libraryPlayer != null && librarySeekBar != null && libraryPlaybackTime != null) {
                try {
                    if (libraryPlayer.isPlaying() && !userSeekingPlayback) {
                        int position = libraryPlayer.getCurrentPosition();
                        librarySeekBar.setMax(Math.max(1, libraryPlayer.getDuration()));
                        librarySeekBar.setProgress(position);
                        libraryPlaybackTime.setText(formatClock(position) + " / " +
                            formatClock(libraryPlayer.getDuration()));
                    }
                    playbackHandler.postDelayed(this, 500L);
                } catch (IllegalStateException ignored) { }
            }
        }
    };
    private boolean receiverRegistered = false;
    private long startedAt = 0L;
    private int lastPercent = 0;
    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (startedAt > 0L && lastPercent < 100) updateTiming(lastPercent);
            clockHandler.postDelayed(this, 1000L);
        }
    };

    private final BroadcastReceiver ttsReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (OfflineNarrationTtsService.ACTION_PROGRESS.equals(action)) {
                int percent = intent.getIntExtra("percent", 0);
                int done = intent.getIntExtra("done", 0);
                int total = intent.getIntExtra("total", 0);
                lastPercent = percent;
                clockHandler.removeCallbacks(clockTick);
                clockHandler.post(clockTick);
                progress.setProgress(percent);
                status.setText("TTS তৈরি হচ্ছে... " + percent + "%  (" + done + "/" + total + " অংশ)");
                updateTiming(percent);
            } else if (OfflineNarrationTtsService.ACTION_DONE.equals(action)) {
                clockHandler.removeCallbacks(clockTick);
                lastPercent = 100;
                String path = intent.getStringExtra("file");
                audioFile = path == null ? null : new File(path);
                progress.setProgress(100);
                status.setText("TTS তৈরি সম্পন্ন! এখন WAV ফাইল Export করতে পারো।");
                timing.setText("সময়: " + formatDuration(System.currentTimeMillis() - startedAt) + " • সম্পন্ন");
                if (audioFile == null || !audioFile.exists() || audioFile.length() == 0) {
                    status.setText("অডিও ফাইল পাওয়া যায়নি। আবার চেষ্টা করো।");
                } else {
                    exportAudioButton.setEnabled(true);
                    if (getIntent().getBooleanExtra("mythrix_auto_slideshow_after_tts", false)) {
                        ArrayList<String> images = getIntent().getStringArrayListExtra("mythrix_image_paths");
                        if (images == null || images.isEmpty()) {
                            status.setText("TTS তৈরি হয়েছে, কিন্তু কোনো ছবি পাওয়া যায়নি। WAV Export করতে পারো।");
                            askExport();
                        } else {
                            Intent editor = new Intent(OfflineNarrationExportActivity.this, ImageSlideshowActivity.class);
                            editor.putStringArrayListExtra("mythrix_image_paths", images);
                            editor.putExtra("mythrix_audio_path", audioFile.getAbsolutePath());
                            editor.putExtra("mythrix_auto_audio", true);
                            editor.putExtra("mythrix_auto_choose_output", true);
                            startActivity(editor);
                            finish();
                        }
                    } else {
                        askExport();
                    }
                }
            } else if (OfflineNarrationTtsService.ACTION_ERROR.equals(action)) {
                clockHandler.removeCallbacks(clockTick);
                long elapsed = startedAt > 0L ? System.currentTimeMillis() - startedAt : 0L;
                status.setText("TTS সমস্যা: " + intent.getStringExtra("message"));
                timing.setText("সময়: " + formatDuration(elapsed) + " • তৈরি বন্ধ হয়েছে");
            } else if (OfflineNarrationTtsService.ACTION_STATE.equals(action)) {
                String currentState = intent.getStringExtra("state");
                int percent = intent.getIntExtra("percent", lastPercent);
                lastPercent = percent;
                progress.setProgress(percent);
                status.setText(intent.getStringExtra("message"));
                if ("paused".equals(currentState)) {
                    clockHandler.removeCallbacks(clockTick);
                    timing.setText("সময়: " + formatDuration(System.currentTimeMillis() - startedAt) + " • বিরতিতে");
                } else if ("running".equals(currentState)) {
                    clockHandler.removeCallbacks(clockTick);
                    clockHandler.post(clockTick);
                    updateTiming(percent);
                }
            } else if (OfflineNarrationTtsService.ACTION_CANCELLED.equals(action)) {
                clockHandler.removeCallbacks(clockTick);
                long elapsed = startedAt > 0L ? System.currentTimeMillis() - startedAt : 0L;
                status.setText(intent.getStringExtra("message"));
                timing.setText("সময়: " + formatDuration(elapsed) + " • TTS বন্ধ করা হয়েছে");
            }
        }
    };

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(24), dp(18), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));

        TextView title = new TextView(this);
        title.setText("OFFLINE MULTI-LANGUAGE NARRATION");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView hint = new TextView(this);
        hint.setText("স্ক্রিপ্ট পেস্ট করে Offline voice language বেছে নাও। বড় স্ক্রিপ্ট ছোট অংশে তৈরি হবে; cloud voice ব্যবহার হবে না।");
        hint.setTextColor(Color.LTGRAY);
        hint.setPadding(0, dp(14), 0, dp(10));
        page.addView(hint);

        script = new EditText(this);
        script.setHint("यहाँ साफ़ हिन्दी (देवनागरी) narration paste करें...");
        script.setTextColor(Color.WHITE);
        script.setHintTextColor(Color.GRAY);
        script.setGravity(Gravity.TOP);
        script.setMinLines(8);
        String initial = getIntent().getStringExtra("mythrix_narration");
        script.setText(initial == null ? "" : initial);
        page.addView(script, new LinearLayout.LayoutParams(-1, dp(240)));

        TextView languageLabel = new TextView(this);
        languageLabel.setText("Offline Voice Language");
        languageLabel.setTextColor(Color.rgb(255, 190, 70));
        languageLabel.setPadding(0, dp(10), 0, dp(5));
        page.addView(languageLabel);

        languageChoice = new Spinner(this);
        String[] languages = {"Hindi (India)", "English (US)", "Bengali (Bangladesh)"};
        ArrayAdapter<String> languageAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, languages);
        languageAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        languageChoice.setAdapter(languageAdapter);
        android.content.SharedPreferences voicePrefs = getSharedPreferences("mythrix_tts_voice", MODE_PRIVATE);
        languageChoice.setSelection(Math.max(0, Math.min(2, voicePrefs.getInt("languageIndex", 0))));
        languageChoice.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                voicePrefs.edit().putInt("languageIndex", position).apply();
                loadInstalledOfflineVoices();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        page.addView(languageChoice);

        TextView installedVoiceLabel = new TextView(this);
        installedVoiceLabel.setText("এই ফোনে ইনস্টল করা Offline Voice");
        installedVoiceLabel.setTextColor(Color.rgb(255, 190, 70));
        installedVoiceLabel.setPadding(0, dp(10), 0, dp(5));
        page.addView(installedVoiceLabel);
        offlineVoiceChoice = new Spinner(this);
        ArrayAdapter<String> initialVoiceAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, new String[] {"Offline voice খোঁজা হচ্ছে..."});
        initialVoiceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        offlineVoiceChoice.setAdapter(initialVoiceAdapter);
        page.addView(offlineVoiceChoice);
        loadInstalledOfflineVoices();

        TextView offlineNote = new TextView(this);
        offlineNote.setText("শুধু ফোনে ইনস্টল করা Offline voice ব্যবহার হবে। নির্বাচিত ভাষার Offline voice না থাকলে কাজ বন্ধ হবে; কোনো cloud voice চালু হবে না।");
        offlineNote.setTextColor(Color.LTGRAY);
        offlineNote.setPadding(0, dp(6), 0, dp(8));
        page.addView(offlineNote);

        fastMode = new CheckBox(this);
        fastMode.setText("সামান্য দ্রুত ভয়েস (1.05x) — ডিফল্টে স্বাভাবিক গতি");
        fastMode.setTextColor(Color.WHITE);
        fastMode.setChecked(false);
        page.addView(fastMode);

        TextView pitchLabel = new TextView(this);
        pitchLabel.setText("Voice Pitch");
        pitchLabel.setTextColor(Color.rgb(255, 190, 70));
        pitchLabel.setPadding(0, dp(12), 0, dp(4));
        page.addView(pitchLabel);

        pitchValue = new TextView(this);
        pitchValue.setText("Pitch: 1.00x");
        pitchValue.setTextColor(Color.LTGRAY);
        page.addView(pitchValue);

        pitchControl = new SeekBar(this);
        pitchControl.setMax(60);
        pitchControl.setProgress(30);
        pitchControl.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                pitchValue.setText(String.format(Locale.US, "Pitch: %.2fx", 0.70f + value / 100.0f));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        page.addView(pitchControl);

        Button preview = new Button(this);
        preview.setText("নমুনা Voice Preview");
        preview.setAllCaps(false);
        preview.setOnClickListener(v -> previewVoice());
        page.addView(preview);

        Button scriptCheck = new Button(this);
        scriptCheck.setText("Narration Script যাচাই");
        scriptCheck.setAllCaps(false);
        scriptCheck.setOnClickListener(v -> checkScriptCompatibility());
        page.addView(scriptCheck);

        Button voiceCheck = new Button(this);
        voiceCheck.setText("ফোনের Installed Offline Voice দেখো");
        voiceCheck.setAllCaps(false);
        voiceCheck.setOnClickListener(v -> inspectOfflineVoices());
        page.addView(voiceCheck);

        Button voiceSettings = new Button(this);
        voiceSettings.setText("Android Voice Data Settings খোলো");
        voiceSettings.setAllCaps(false);
        voiceSettings.setOnClickListener(v -> {
            try {
                // Use the platform settings action string; ACTION_TTS_SETTINGS is not in the public SDK.
                startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
            } catch (Exception e) {
                status.setText("TTS settings খোলা যায়নি: " + e.getMessage());
            }
        });
        page.addView(voiceSettings);

        Button create = new Button(this);
        create.setText("TTS তৈরি শুরু করো");
        create.setAllCaps(false);
        create.setOnClickListener(v -> createAudio());
        page.addView(create);

        Button cancel = new Button(this);
        cancel.setText("TTS বন্ধ করো");
        cancel.setAllCaps(false);
        cancel.setOnClickListener(v -> {
            Intent stop = new Intent(this, OfflineNarrationTtsService.class);
            stop.setAction(OfflineNarrationTtsService.ACTION_CANCEL);
            startService(stop);
            status.setText("TTS বন্ধ করার অনুরোধ পাঠানো হয়েছে।");
        });
        page.addView(cancel);

        Button pause = new Button(this);
        pause.setText("TTS Pause");
        pause.setAllCaps(false);
        pause.setOnClickListener(v -> {
            Intent command = new Intent(this, OfflineNarrationTtsService.class);
            command.setAction(OfflineNarrationTtsService.ACTION_PAUSE);
            startService(command);
            status.setText("Pause অনুরোধ পাঠানো হয়েছে। বর্তমান audio অংশ শেষ হলে বিরতি নেবে।");
        });
        page.addView(pause);

        Button resume = new Button(this);
        resume.setText("TTS Resume");
        resume.setAllCaps(false);
        resume.setOnClickListener(v -> {
            Intent command = new Intent(this, OfflineNarrationTtsService.class);
            command.setAction(OfflineNarrationTtsService.ACTION_RESUME);
            startService(command);
            status.setText("TTS আবার শুরু করার অনুরোধ পাঠানো হয়েছে।");
        });
        page.addView(resume);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress(0);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(-1, dp(12));
        progressParams.topMargin = dp(14);
        page.addView(progress, progressParams);

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setText("প্রস্তুত — স্ক্রিপ্ট দিয়ে TTS শুরু করো।");
        status.setPadding(0, dp(12), 0, 0);
        page.addView(status);

        timing = new TextView(this);
        timing.setTextColor(Color.LTGRAY);
        timing.setText("সময়: এখনো শুরু হয়নি");
        timing.setPadding(0, dp(6), 0, dp(12));
        page.addView(timing);

        exportAudioButton = new Button(this);
        exportAudioButton.setText("তৈরি WAV ফাইল Export করো");
        exportAudioButton.setAllCaps(false);
        exportAudioButton.setEnabled(false);
        exportAudioButton.setOnClickListener(v -> {
            if (audioFile != null && audioFile.exists()) askExport();
            else status.setText("এখনো কোনো সম্পন্ন WAV ফাইল পাওয়া যায়নি।");
        });
        page.addView(exportAudioButton);

        Button subtitles = new Button(this);
        subtitles.setText("ESTIMATED SUBTITLE SRT EXPORT");
        subtitles.setAllCaps(false);
        subtitles.setOnClickListener(v -> exportSubtitles());
        page.addView(subtitles);

        Button library = new Button(this);
        library.setText("আমার Audio Library");
        library.setAllCaps(false);
        library.setOnClickListener(v -> showAudioLibrary());
        page.addView(library);

        libraryPlaybackTime = new TextView(this);
        libraryPlaybackTime.setTextColor(Color.LTGRAY);
        libraryPlaybackTime.setText("00:00 / 00:00");
        libraryPlaybackTime.setPadding(0, dp(8), 0, 0);
        page.addView(libraryPlaybackTime);

        librarySeekBar = new SeekBar(this);
        librarySeekBar.setMax(1);
        librarySeekBar.setProgress(0);
        librarySeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser && libraryPlayer != null) {
                    libraryPlaybackTime.setText(formatClock(value) + " / " +
                        formatClock(safePlayerDuration()));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {
                userSeekingPlayback = true;
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (libraryPlayer != null) {
                    try { libraryPlayer.seekTo(bar.getProgress()); } catch (IllegalStateException ignored) { }
                }
                userSeekingPlayback = false;
            }
        });
        page.addView(librarySeekBar);

        Button stopPlayback = new Button(this);
        stopPlayback.setText("Audio Playback বন্ধ করো");
        stopPlayback.setAllCaps(false);
        stopPlayback.setOnClickListener(v -> stopLibraryPlayback());
        page.addView(stopPlayback);

        scroll.addView(page);
        setContentView(scroll);
    }

    @Override protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter();
        filter.addAction(OfflineNarrationTtsService.ACTION_PROGRESS);
        filter.addAction(OfflineNarrationTtsService.ACTION_DONE);
        filter.addAction(OfflineNarrationTtsService.ACTION_ERROR);
        filter.addAction(OfflineNarrationTtsService.ACTION_CANCELLED);
        filter.addAction(OfflineNarrationTtsService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(ttsReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(ttsReceiver, filter);
        }
        receiverRegistered = true;
        restoreTtsState();
    }

    @Override protected void onStop() {
        clockHandler.removeCallbacks(clockTick);
        if (receiverRegistered) {
            unregisterReceiver(ttsReceiver);
            receiverRegistered = false;
        }
        super.onStop();
    }

    private void recoverStaleRunningState() {
        android.content.SharedPreferences prefs =
            getSharedPreferences(OfflineNarrationTtsService.PREFS, MODE_PRIVATE);
        String savedState = prefs.getString("state", "idle");
        if ("running".equals(savedState) || "paused".equals(savedState)) {
            int previousPid = prefs.getInt("processId", -1);
            if (previousPid != android.os.Process.myPid()) {
                prefs.edit().putString("state", "failed")
                    .putString("message", "আগের TTS service-এর process বন্ধ হয়ে গেছে। অসম্পূর্ণ কাজটি Resume করা যাবে না; নতুন করে TTS শুরু করো।")
                    .putInt("percent", 0).putInt("done", 0).putInt("total", 0)
                    .putString("outputFile", "").apply();
            }
        }
    }

    private void restoreTtsState() {
        recoverStaleRunningState();
        android.content.SharedPreferences prefs = getSharedPreferences(OfflineNarrationTtsService.PREFS, MODE_PRIVATE);
        String state = prefs.getString("state", "idle");
        startedAt = prefs.getLong("startedAt", 0L);
        lastPercent = prefs.getInt("percent", 0);
        progress.setProgress(lastPercent);
        String path = prefs.getString("outputFile", "");
        audioFile = path.isEmpty() ? null : new File(path);
        if (audioFile != null && audioFile.exists() && audioFile.length() > 0) exportAudioButton.setEnabled(true);
        if ("running".equals(state)) {
            clockHandler.removeCallbacks(clockTick);
            clockHandler.post(clockTick);
            status.setText("ব্যাকগ্রাউন্ডে TTS চলছে... " + lastPercent + "%");
            updateTiming(lastPercent);
        } else if ("paused".equals(state)) {
            clockHandler.removeCallbacks(clockTick);
            status.setText("আগের TTS কাজ বিরতিতে আছে। Resume চাপলে আবার চলবে।");
            timing.setText("সময়: " + formatDuration(System.currentTimeMillis() - startedAt) + " • বিরতিতে");
        } else if ("completed".equals(state) && audioFile != null && audioFile.exists()) {
            lastPercent = 100;
            progress.setProgress(100);
            status.setText("আগের TTS সম্পন্ন হয়েছে। WAV ফাইল Export করতে পারো।");
            timing.setText("সময়: " + formatDuration(System.currentTimeMillis() - startedAt) + " • সম্পন্ন");
        } else if ("failed".equals(state) || "cancelled".equals(state)) {
            clockHandler.removeCallbacks(clockTick);
            status.setText(prefs.getString("message", "আগের TTS কাজ শেষ হয়নি।"));
            timing.setText("আগের TTS কাজ বন্ধ হয়েছে।");
        }
    }

    private void createAudio() {
        android.content.SharedPreferences statePrefs =
            getSharedPreferences(OfflineNarrationTtsService.PREFS, MODE_PRIVATE);
        recoverStaleRunningState();
        String currentState = statePrefs.getString("state", "idle");
        if ("running".equals(currentState)) {
            int percent = statePrefs.getInt("percent", 0);
            int done = statePrefs.getInt("done", 0);
            int total = statePrefs.getInt("total", 0);
            startedAt = statePrefs.getLong("startedAt", startedAt);
            lastPercent = percent;
            progress.setProgress(percent);
            status.setText("আগের TTS কাজটি ব্যাকগ্রাউন্ডে চলছে... " +
                percent + "% (" + done + "/" + total + " অংশ)। নতুন কাজ শুরু করার আগে এটি শেষ বা বন্ধ করো।");
            updateTiming(percent);
            return;
        }
        String text = script.getText().toString().trim();
        if (text.isEmpty()) {
            status.setText("আগে narration script দাও।");
            return;
        }
        String warning = getScriptCompatibilityWarning(text);
        if (warning != null) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("স্ক্রিপ্ট যাচাই")
                .setMessage(warning + "\n\nচাইলে স্ক্রিপ্ট সম্পাদনা করো, অথবা বর্তমান লেখাই TTS-এ পাঠাও।")
                .setNegativeButton("স্ক্রিপ্ট সম্পাদনা", (dialog, which) -> {
                    status.setText("নির্বাচিত ভাষার উপযুক্ত লিপি ব্যবহার করলে উচ্চারণ ভালো হতে পারে।");
                })
                .setPositiveButton("তবুও চালাও", (dialog, which) -> startTtsJob(text))
                .show();
            return;
        }
        startTtsJob(text);
    }

    private String getScriptCompatibilityWarning(String value) {
        int selected = languageChoice == null ? 0 : languageChoice.getSelectedItemPosition();
        boolean latin = containsLatinLetters(value);
        boolean devanagari = containsScript(value, Character.UnicodeScript.DEVANAGARI);
        boolean bengali = containsScript(value, Character.UnicodeScript.BENGALI);
        if (selected == 0 && !devanagari && latin) {
            return "Hindi narration-এ Roman Hindi (English অক্ষর) পাওয়া গেছে। Hindi Offline voice সাধারণত Devanagari (हिन्दी) লেখায় ভালো কাজ করে। স্বয়ংক্রিয় transliteration এখনো নেই।";
        }
        if (selected == 2 && !bengali && latin) {
            return "Bengali narration-এ Latin অক্ষর পাওয়া গেছে। বাংলা Offline voice সাধারণত বাংলা লিপিতে ভালো উচ্চারণ দেয়। Roman Bangla স্বয়ংক্রিয়ভাবে রূপান্তর করা হয় না।";
        }
        if (selected == 1 && (devanagari || bengali)) {
            return "English voice-এর স্ক্রিপ্টে Hindi বা Bengali অক্ষর পাওয়া গেছে। English narration-এর অংশগুলো Latin অক্ষরে আছে কি না যাচাই করো।";
        }
        return null;
    }

    private boolean containsScript(String value, Character.UnicodeScript expected) {
        for (int i = 0; i < value.length();) {
            int codePoint = value.codePointAt(i);
            if (Character.UnicodeScript.of(codePoint) == expected) return true;
            i += Character.charCount(codePoint);
        }
        return false;
    }

    private void checkScriptCompatibility() {
        String value = script == null ? "" : script.getText().toString().trim();
        if (value.isEmpty()) {
            status.setText("আগে narration script দাও।");
            return;
        }
        String warning = getScriptCompatibilityWarning(value);
        status.setText(warning == null
            ? "স্ক্রিপ্ট নির্বাচিত ভাষার সঙ্গে সামঞ্জস্যপূর্ণ বলে মনে হচ্ছে। TTS উচ্চারণ voice ও শব্দের ওপরও নির্ভর করে।"
            : warning);
    }

    private boolean containsDevanagari(String value) {
        for (int i = 0; i < value.length();) {
            int codePoint = value.codePointAt(i);
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.DEVANAGARI) return true;
            i += Character.charCount(codePoint);
        }
        return false;
    }

    private boolean containsLatinLetters(String value) {
        for (int i = 0; i < value.length();) {
            int codePoint = value.codePointAt(i);
            if (Character.isLetter(codePoint)
                    && Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.LATIN) return true;
            i += Character.charCount(codePoint);
        }
        return false;
    }

    private void startTtsJob(String text) {
        audioFile = null;
        exportAudioButton.setEnabled(false);
        startedAt = System.currentTimeMillis();
        lastPercent = 0;
        progress.setProgress(0);
        timing.setText("প্রাথমিক আনুমানিক সময়: " + formatDuration(estimateTotalDuration(text.length())));
        status.setText("TTS service চালু হচ্ছে... স্ক্রিন বন্ধ করলেও foreground service-এ কাজ চলবে।");
        Intent work = new Intent(this, OfflineNarrationTtsService.class);
        work.setAction(OfflineNarrationTtsService.ACTION_START);
        work.putExtra("script", text);
        work.putExtra("fast", fastMode.isChecked());
        int selectedLanguage = languageChoice == null ? 0 : languageChoice.getSelectedItemPosition();
        String localeTag = selectedLanguage == 1 ? "en-US" : (selectedLanguage == 2 ? "bn-BD" : "hi-IN");
        work.putExtra("locale_tag", localeTag);
        String selectedVoiceName = offlineVoiceChoice != null && offlineVoiceChoice.getSelectedItemPosition() >= 0
            && offlineVoiceChoice.getSelectedItemPosition() < installedOfflineVoices.size()
            ? installedOfflineVoices.get(offlineVoiceChoice.getSelectedItemPosition()).getName() : "";
        work.putExtra("voice_name", selectedVoiceName);
        float selectedPitch = pitchControl == null ? 1.0f : 0.70f + pitchControl.getProgress() / 100.0f;
        work.putExtra("pitch", selectedPitch);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(work);
            else startService(work);
        } catch (Exception e) {
            status.setText("TTS শুরু করা যায়নি: " + e.getMessage());
        }
    }
    private void loadInstalledOfflineVoices() {
        if (offlineVoiceChoice == null || isFinishing()) return;
        if (voiceListTts != null) {
            try { voiceListTts.stop(); voiceListTts.shutdown(); } catch (Exception ignored) { }
            voiceListTts = null;
        }
        installedOfflineVoices.clear();
        int selected = languageChoice == null ? 0 : languageChoice.getSelectedItemPosition();
        final Locale requested = Locale.forLanguageTag(selected == 1 ? "en-US" : (selected == 2 ? "bn-BD" : "hi-IN"));
        ArrayAdapter<String> loading = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, new String[] {"Installed Offline voice পরীক্ষা হচ্ছে..."});
        loading.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        offlineVoiceChoice.setAdapter(loading);
        voiceListTts = new TextToSpeech(this, result -> {
            if (isFinishing() || offlineVoiceChoice == null || voiceListTts == null) return;
            java.util.ArrayList<String> labels = new java.util.ArrayList<>();
            if (result == TextToSpeech.SUCCESS) {
                java.util.Set<Voice> voices = voiceListTts.getVoices();
                if (voices != null) {
                    for (Voice voice : voices) {
                        if (voice == null || voice.getLocale() == null || voice.isNetworkConnectionRequired()) continue;
                        if (!requested.getLanguage().equals(voice.getLocale().getLanguage())) continue;
                        installedOfflineVoices.add(voice);
                    }
                }
                java.util.Collections.sort(installedOfflineVoices, (x, y) ->
                    Integer.compare(y.getQuality(), x.getQuality()) != 0 ? Integer.compare(y.getQuality(), x.getQuality()) : Boolean.compare(x.isNetworkConnectionRequired(), y.isNetworkConnectionRequired()));
                for (Voice voice : installedOfflineVoices) {
                    labels.add((voice.getQuality() >= Voice.QUALITY_HIGH ? "উচ্চ মান • " : "স্ট্যান্ডার্ড • ")
                        + voice.getName() + "  •  " + voice.getLocale().toLanguageTag()
                        + "  •  Quality " + voice.getQuality());
                }
            }
            if (labels.isEmpty()) labels.add("এই ভাষার কোনো Offline voice ইনস্টল নেই");
            ArrayAdapter<String> adapter = new ArrayAdapter<>(OfflineNarrationExportActivity.this,
                android.R.layout.simple_spinner_item, labels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            offlineVoiceChoice.setAdapter(adapter);
            android.content.SharedPreferences prefs = getSharedPreferences("mythrix_tts_voice", MODE_PRIVATE);
            String savedName = prefs.getString("voiceName_" + requested.getLanguage(), "");
            for (int i = 0; i < installedOfflineVoices.size(); i++) {
                if (installedOfflineVoices.get(i).getName().equals(savedName)) {
                    offlineVoiceChoice.setSelection(i);
                    break;
                }
            }
            offlineVoiceChoice.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                    if (position >= 0 && position < installedOfflineVoices.size()) {
                        prefs.edit().putString("voiceName_" + requested.getLanguage(),
                            installedOfflineVoices.get(position).getName()).apply();
                    }
                }
                @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
            });
            if (installedOfflineVoices.isEmpty()) {
                status.setText("এই ভাষার Offline voice নেই। Android Voice Data Settings থেকে voice data install করো।");
            } else {
                status.setText("এই ফোনে " + installedOfflineVoices.size() + "টি Offline voice পাওয়া গেছে। তালিকায় উচ্চ মানের voice আগে দেখানো হয়েছে; Preview শুনে বেছে নাও।");
            }
        });
    }

    private void inspectOfflineVoices() {
        if (previewTts != null) {
            try { previewTts.stop(); previewTts.shutdown(); } catch (Exception ignored) { }
            previewTts = null;
        }
        int selected = languageChoice == null ? 0 : languageChoice.getSelectedItemPosition();
        String tag = selected == 1 ? "en-US" : (selected == 2 ? "bn-BD" : "hi-IN");
        Locale requested = Locale.forLanguageTag(tag);
        status.setText("ফোনের Offline voice list পরীক্ষা হচ্ছে...");
        previewTts = new TextToSpeech(this, result -> {
            if (previewTts == null) return;
            if (result != TextToSpeech.SUCCESS) {
                status.setText("ফোনের TTS engine থেকে voice list পাওয়া যায়নি।");
                return;
            }
            StringBuilder report = new StringBuilder();
            report.append("নির্বাচিত ভাষা: ").append(tag).append("\n\n");
            int totalLocal = 0;
            int totalNetwork = 0;
            java.util.Set<Voice> voices = previewTts.getVoices();
            if (voices != null) {
                for (Voice voice : voices) {
                    if (voice == null || voice.getLocale() == null) continue;
                    if (!voice.getLocale().getLanguage().equals(requested.getLanguage())) continue;
                    boolean network = voice.isNetworkConnectionRequired();
                    if (network) totalNetwork++; else totalLocal++;
                    report.append(network ? "Network voice: " : "Offline voice: ")
                        .append(voice.getName()).append("\n")
                        .append("ভাষা: ").append(voice.getLocale().toLanguageTag())
                        .append(" • Quality: ").append(voice.getQuality()).append("\n\n");
                }
            }
            report.insert(0, "Offline voice: " + totalLocal + "টি • Network voice: " + totalNetwork + "টি\n\n");
            if (totalLocal == 0) {
                report.append("এই ভাষার Offline voice পাওয়া যায়নি। Android Voice Data Settings থেকে offline voice data install করো।");
            } else {
                report.append("TTS তৈরির সময় অ্যাপ শুধু Offline voice ব্যবহার করবে।");
            }
            status.setText(totalLocal > 0 ? "Offline voice পাওয়া গেছে: " + totalLocal + "টি" : "এই ভাষায় Offline voice নেই।");
            new android.app.AlertDialog.Builder(OfflineNarrationExportActivity.this)
                .setTitle("Installed Voice Report")
                .setMessage(report.toString())
                .setPositiveButton("ঠিক আছে", (dialog, which) -> { })
                .show();
        });
    }

    private void previewVoice() {
        if (previewTts != null) {
            try { previewTts.stop(); previewTts.shutdown(); } catch (Exception ignored) { }
            previewTts = null;
        }
        int selected = languageChoice == null ? 0 : languageChoice.getSelectedItemPosition();
        String tag = selected == 1 ? "en-US" : (selected == 2 ? "bn-BD" : "hi-IN");
        Locale locale = Locale.forLanguageTag(tag);
        int voiceIndex = offlineVoiceChoice == null ? -1 : offlineVoiceChoice.getSelectedItemPosition();
        if (voiceIndex < 0 || voiceIndex >= installedOfflineVoices.size()) {
            status.setText("এই ভাষার Offline voice নির্বাচন করা নেই। আগে voice list থেকে একটি voice বেছে নাও।");
            return;
        }
        final String selectedVoiceName = installedOfflineVoices.get(voiceIndex).getName();
        status.setText("নির্বাচিত Offline voice preview প্রস্তুত হচ্ছে...");
        previewTts = new TextToSpeech(this, result -> {
            if (previewTts == null) return;
            if (result != TextToSpeech.SUCCESS) {
                status.setText("Preview engine চালু হয়নি।");
                return;
            }
            int languageStatus = previewTts.setLanguage(locale);
            if (languageStatus == TextToSpeech.LANG_MISSING_DATA ||
                    languageStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
                status.setText("এই ভাষার voice data ইনস্টল নেই। Android TTS settings দেখো।");
                return;
            }
            Voice selectedVoice = null;
            java.util.Set<Voice> voices = previewTts.getVoices();
            if (voices != null) {
                for (Voice voice : voices) {
                    if (voice == null || voice.isNetworkConnectionRequired()) continue;
                    if (selectedVoiceName.equals(voice.getName())) {
                        selectedVoice = voice;
                        break;
                    }
                }
            }
            if (selectedVoice == null || previewTts.setVoice(selectedVoice) == TextToSpeech.ERROR) {
                status.setText("নির্বাচিত Offline voice এখন পাওয়া যাচ্ছে না। Voice list আবার Refresh করো।");
                return;
            }
            previewTts.setSpeechRate(fastMode != null && fastMode.isChecked() ? 1.15f : 1.0f);
            previewTts.setPitch(pitchControl == null ? 1.0f : 0.70f + pitchControl.getProgress() / 100.0f);
            String sample = selected == 1 ? "Welcome to Mythrix. Let's explore the unknown."
                : (selected == 2 ? "মিথ্রিক্সে স্বাগতম। চলুন অজানাকে খুঁজে দেখি।"
                : "Mythrix mein aapka swagat hai. Aaiye, anjaani duniya ko explore karein.");
            int speakResult = previewTts.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "MYTHRIX_PREVIEW");
            status.setText(speakResult == TextToSpeech.ERROR
                ? "Voice preview চালানো যায়নি।" : "নির্বাচিত Offline voice preview চলছে...");
        });
    }

    @Override protected void onDestroy() {
        stopLibraryPlayback();
        if (previewTts != null) {
            try { previewTts.stop(); previewTts.shutdown(); } catch (Exception ignored) { }
            previewTts = null;
        }
        if (voiceListTts != null) {
            try { voiceListTts.stop(); voiceListTts.shutdown(); } catch (Exception ignored) { }
            voiceListTts = null;
        }
        super.onDestroy();
    }

    private long estimateTotalDuration(int characters) {
        // Approximate local Hindi TTS throughput; actual time depends on the phone's voice engine.
        double charsPerSecond = fastMode != null && fastMode.isChecked() ? 11.5 : 10.0;
        return (long)(Math.max(1, characters) / charsPerSecond * 1000.0);
    }

    private void updateTiming(int percent) {
        long elapsed = System.currentTimeMillis() - startedAt;
        String estimate = "সময়: " + formatDuration(elapsed);
        if (percent > 0 && percent < 100) {
            long remaining = (long)(elapsed * (100.0 - percent) / percent);
            estimate += " • আনুমানিক বাকি: " + formatDuration(remaining);
        } else if (percent >= 100) {
            estimate += " • সম্পন্ন";
        } else {
            long totalEstimate = estimateTotalDuration(script == null ? 0 : script.getText().length());
            long remaining = Math.max(0L, totalEstimate - elapsed);
            estimate += " • প্রাথমিক অনুমান অনুযায়ী বাকি: " + formatDuration(remaining);
        }
        timing.setText(estimate);
    }

    private String formatDuration(long ms) {
        long seconds = Math.max(0L, ms / 1000L);
        long minutes = seconds / 60L;
        seconds %= 60L;
        return minutes > 0 ? minutes + " মিনিট " + seconds + " সেকেন্ড" : seconds + " সেকেন্ড";
    }

    private void showAudioLibrary() {
        File folder = new File(getFilesDir(), "narration");
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".wav"));
        if (files == null || files.length == 0) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("Audio Library")
                .setMessage("এখনো কোনো narration WAV তৈরি হয়নি। TTS তৈরি করলে এখানে জমা থাকবে।")
                .setPositiveButton("ঠিক আছে", null).show();
            return;
        }
        final java.util.ArrayList<File> allFiles = new java.util.ArrayList<>();
        java.util.Collections.addAll(allFiles, files);
        final java.util.ArrayList<File> filteredFiles = new java.util.ArrayList<>(allFiles);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("অডিওর নাম লিখে খুঁজুন...");
        content.addView(search, new LinearLayout.LayoutParams(-1, dp(52)));

        Spinner sortChoice = new Spinner(this);
        String[] sortOptions = {"নতুন আগে", "পুরোনো আগে", "নাম: A–Z", "নাম: Z–A", "দীর্ঘ অডিও আগে", "ছোট অডিও আগে"};
        ArrayAdapter<String> sortAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, sortOptions);
        sortAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sortChoice.setAdapter(sortAdapter);
        content.addView(sortChoice, new LinearLayout.LayoutParams(-1, dp(48)));

        TextView storageSummary = new TextView(this);
        storageSummary.setTextColor(Color.WHITE);
        storageSummary.setPadding(0, dp(8), 0, dp(8));
        storageSummary.setText(buildAudioStorageSummary(files));
        content.addView(storageSummary);

        TextView libraryHint = new TextView(this);
        libraryHint.setText("Export-এর জন্য ট্যাপ করে একাধিক ফাইল নির্বাচন করো। Play / Rename / Delete-এর জন্য ফাইলে লং-প্রেস করো।");
        libraryHint.setTextColor(Color.LTGRAY);
        libraryHint.setPadding(0, dp(6), 0, dp(6));
        content.addView(libraryHint);

        ListView list = new ListView(this);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
            android.R.layout.simple_list_item_multiple_choice, buildAudioLabels(filteredFiles));
        list.setAdapter(adapter);
        content.addView(list, new LinearLayout.LayoutParams(-1, dp(300)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button mergeSelected = new Button(this);
        mergeSelected.setText("Merge WAV");
        mergeSelected.setAllCaps(false);
        Button exportSelected = new Button(this);
        exportSelected.setText("নির্বাচিত Export");
        exportSelected.setAllCaps(false);
        Button clearSelection = new Button(this);
        clearSelection.setText("নির্বাচন বাতিল");
        clearSelection.setAllCaps(false);
        actions.addView(mergeSelected, new LinearLayout.LayoutParams(0, -2, 1f));
        actions.addView(exportSelected, new LinearLayout.LayoutParams(0, -2, 1f));
        actions.addView(clearSelection, new LinearLayout.LayoutParams(0, -2, 1f));
        content.addView(actions);

        LinearLayout maintenanceActions = new LinearLayout(this);
        maintenanceActions.setOrientation(LinearLayout.HORIZONTAL);
        Button refreshLibrary = new Button(this);
        refreshLibrary.setText("Refresh");
        refreshLibrary.setAllCaps(false);
        Button duplicateCheck = new Button(this);
        duplicateCheck.setText("Duplicate Check");
        duplicateCheck.setAllCaps(false);
        maintenanceActions.addView(refreshLibrary, new LinearLayout.LayoutParams(0, -2, 1f));
        maintenanceActions.addView(duplicateCheck, new LinearLayout.LayoutParams(0, -2, 1f));
        content.addView(maintenanceActions);

        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
            .setTitle("Audio Library — " + files.length + "টি")
            .setView(content)
            .setNegativeButton("বন্ধ", null)
            .create();

        Runnable refreshList = () -> {
            String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            filteredFiles.clear();
            for (File file : allFiles) {
                if (file.getName().toLowerCase(Locale.ROOT).contains(query)) filteredFiles.add(file);
            }
            sortAudioFiles(filteredFiles, sortChoice.getSelectedItemPosition());
            adapter.clear();
            adapter.addAll(buildAudioLabels(filteredFiles));
            adapter.notifyDataSetChanged();
            list.clearChoices();
            storageSummary.setText(buildAudioStorageSummary(allFiles.toArray(new File[0])));
        };
        refreshLibrary.setOnClickListener(v -> {
            File[] latest = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".wav"));
            allFiles.clear();
            if (latest != null) {
                for (File file : latest) if (file.isFile() && file.canRead()) allFiles.add(file);
            }
            refreshList.run();
            dialog.setTitle("Audio Library — " + allFiles.size() + "টি");
            status.setText("Audio Library রিফ্রেশ হয়েছে।");
        });
        duplicateCheck.setOnClickListener(v -> {
            java.util.ArrayList<File> snapshot = new java.util.ArrayList<>(allFiles);
            status.setText("Duplicate Audio পরীক্ষা হচ্ছে...");
            new Thread(() -> {
                String report;
                try {
                    java.util.HashMap<String, java.util.ArrayList<String>> groups = new java.util.HashMap<>();
                    for (File candidate : snapshot) {
                        if (candidate == null || !candidate.isFile() || !candidate.canRead()) continue;
                        String key = candidate.length() + ":" + sha256File(candidate);
                        java.util.ArrayList<String> names = groups.get(key);
                        if (names == null) {
                            names = new java.util.ArrayList<>();
                            groups.put(key, names);
                        }
                        names.add(candidate.getName());
                    }
                    StringBuilder found = new StringBuilder();
                    int duplicateGroups = 0;
                    for (java.util.ArrayList<String> names : groups.values()) {
                        if (names.size() > 1) {
                            duplicateGroups++;
                            found.append("\n• ");
                            for (int i = 0; i < names.size(); i++) {
                                if (i > 0) found.append(", ");
                                found.append(names.get(i));
                            }
                        }
                    }
                    report = duplicateGroups == 0
                        ? "একই কনটেন্টের কোনো Duplicate WAV পাওয়া যায়নি।"
                        : duplicateGroups + "টি Duplicate group পাওয়া গেছে:" + found
                            + "\nকোনো ফাইল স্বয়ংক্রিয়ভাবে মুছে ফেলা হয়নি।";
                } catch (Exception error) {
                    report = "Duplicate পরীক্ষা করা যায়নি: " + error.getMessage();
                }
                final String result = report;
                runOnUiThread(() -> {
                    status.setText("Duplicate Audio পরীক্ষা সম্পন্ন।");
                    if (!isFinishing()) new android.app.AlertDialog.Builder(this)
                        .setTitle("Duplicate Audio Report")
                        .setMessage(result)
                        .setPositiveButton("ঠিক আছে", null).show();
                });
            }, "Mythrix-Audio-Duplicate-Scan").start();
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { refreshList.run(); }
            @Override public void afterTextChanged(Editable value) { }
        });
        sortChoice.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                refreshList.run();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < filteredFiles.size()) {
                dialog.dismiss();
                showAudioFileActions(filteredFiles.get(position));
                return true;
            }
            return false;
        });
        mergeSelected.setOnClickListener(v -> {
            java.util.ArrayList<File> selected = new java.util.ArrayList<>();
            for (int i = 0; i < filteredFiles.size(); i++) {
                if (list.isItemChecked(i) && filteredFiles.get(i).exists()) selected.add(filteredFiles.get(i));
            }
            if (selected.size() < 2) {
                status.setText("Merge করতে অন্তত ২টি WAV নির্বাচন করো।");
                return;
            }
            dialog.dismiss();
            mergeSelectedAudioFiles(selected);
        });
        exportSelected.setOnClickListener(v -> {
            batchExportQueue.clear();
            for (int i = 0; i < filteredFiles.size(); i++) {
                if (list.isItemChecked(i) && filteredFiles.get(i).exists()) {
                    batchExportQueue.add(filteredFiles.get(i));
                }
            }
            if (batchExportQueue.isEmpty()) {
                status.setText("Export করার জন্য অন্তত একটি অডিও নির্বাচন করো।");
                return;
            }
            batchExportIndex = 0;
            dialog.dismiss();
            requestNextBatchExport();
        });
        clearSelection.setOnClickListener(v -> list.clearChoices());
        sortAudioFiles(filteredFiles, 0);
        adapter.clear();
        adapter.addAll(buildAudioLabels(filteredFiles));
        adapter.notifyDataSetChanged();
        dialog.show();
    }

    private void mergeSelectedAudioFiles(java.util.ArrayList<File> selectedFiles) {
        File folder = new File(getFilesDir(), "narration");
        if (!folder.exists() && !folder.mkdirs()) {
            status.setText("Merged audio সংরক্ষণের folder তৈরি করা যায়নি।");
            return;
        }
        File merged = new File(folder, "mythrix_merged_" + System.currentTimeMillis() + ".wav");
        status.setText("WAV Merge শুরু হচ্ছে... " + selectedFiles.size() + "টি ফাইল");
        new Thread(() -> {
            try {
                mergeWavFilesWithoutDeletingSources(selectedFiles, merged);
                runOnUiThread(() -> {
                    status.setText("WAV Merge সম্পন্ন: " + merged.getName());
                    showMergedAudioConfirmation(merged, selectedFiles.size());
                });
            } catch (Exception error) {
                if (merged.exists()) merged.delete();
                runOnUiThread(() -> status.setText("WAV Merge ব্যর্থ: " + error.getMessage()));
            }
        }, "Mythrix-Wav-Merge").start();
    }

    private void showMergedAudioConfirmation(File merged, int sourceCount) {
        if (isFinishing() || merged == null || !merged.exists()) return;
        String details = "ফাইল: " + merged.getName()
            + "\\nসাইজ: " + android.text.format.Formatter.formatShortFileSize(this, merged.length())
            + "\\nদৈর্ঘ্য: " + formatClock(readAudioDuration(merged))
            + "\\nএকত্র করা হয়েছে: " + sourceCount + "টি WAV থেকে";
        new android.app.AlertDialog.Builder(this)
            .setTitle("Merged WAV প্রস্তুত")
            .setMessage(details)
            .setPositiveButton("Export", (dialog, which) -> {
                audioFile = merged;
                exportAudioButton.setEnabled(true);
                askExport();
            })
            .setNeutralButton("Play", (dialog, which) -> playLibraryFile(merged))
            .setNegativeButton("পরে করব", null)
            .show();
    }

    private int findWavDataOffset(RandomAccessFile file) throws Exception {
        if (file.length() < 12) throw new Exception("WAV header অসম্পূর্ণ");
        byte[] riff = new byte[4];
        file.seek(0);
        file.readFully(riff);
        if (!"RIFF".equals(new String(riff, "US-ASCII"))) throw new Exception("সঠিক RIFF WAV নয়");
        file.seek(8);
        byte[] wave = new byte[4];
        file.readFully(wave);
        if (!"WAVE".equals(new String(wave, "US-ASCII"))) throw new Exception("WAVE format পাওয়া যায়নি");
        file.seek(12);
        while (file.getFilePointer() + 8 <= file.length()) {
            byte[] id = new byte[4];
            file.readFully(id);
            long size = readWavUInt32(file);
            String chunk = new String(id, "US-ASCII");
            if ("data".equals(chunk)) return (int)file.getFilePointer();
            long next = file.getFilePointer() + size + (size & 1L);
            if (next > file.length()) break;
            file.seek(next);
        }
        throw new Exception("WAV data section পাওয়া যায়নি");
    }

    private byte[] readWavFormat(RandomAccessFile file) throws Exception {
        file.seek(12);
        while (file.getFilePointer() + 8 <= file.length()) {
            byte[] id = new byte[4];
            file.readFully(id);
            long size = readWavUInt32(file);
            String chunk = new String(id, "US-ASCII");
            if ("fmt ".equals(chunk)) {
                if (size < 16L || size > 65536L || file.getFilePointer() + size > file.length()) {
                    throw new Exception("WAV format header সঠিক নয়");
                }
                byte[] format = new byte[(int)size];
                file.readFully(format);
                return format;
            }
            long next = file.getFilePointer() + size + (size & 1L);
            if (next > file.length()) break;
            file.seek(next);
        }
        throw new Exception("WAV format section পাওয়া যায়নি");
    }

    private long readWavUInt32(RandomAccessFile file) throws Exception {
        long a = file.readUnsignedByte();
        long b = file.readUnsignedByte();
        long c = file.readUnsignedByte();
        long d = file.readUnsignedByte();
        return a | (b << 8) | (c << 16) | (d << 24);
    }

    private void writeWavUInt32(RandomAccessFile file, long value) throws Exception {
        file.write((int)(value & 255));
        file.write((int)((value >> 8) & 255));
        file.write((int)((value >> 16) & 255));
        file.write((int)((value >> 24) & 255));
    }

    private void mergeWavFilesWithoutDeletingSources(java.util.ArrayList<File> files, File output) throws Exception {
        if (files == null || files.size() < 2) throw new Exception("Merge করতে অন্তত ২টি WAV লাগবে");
        long totalData = 0L;
        int dataOffset;
        try (RandomAccessFile first = new RandomAccessFile(files.get(0), "r")) {
            byte[] expectedFormat = readWavFormat(first);
            dataOffset = findWavDataOffset(first);
            byte[] header = new byte[dataOffset];
            first.seek(0);
            first.readFully(header);
            try (OutputStream out = new java.io.FileOutputStream(output)) {
                out.write(header);
                byte[] buffer = new byte[16384];
                for (File part : files) {
                    if (part == null || !part.isFile() || part.length() < 44) {
                        throw new Exception("একটি WAV ফাইল খালি বা অসম্পূর্ণ");
                    }
                    try (RandomAccessFile input = new RandomAccessFile(part, "r")) {
                        byte[] actualFormat = readWavFormat(input);
                        if (!Arrays.equals(expectedFormat, actualFormat)) {
                            throw new Exception("WAV format এক নয়; একই audio format-এর ফাইল নির্বাচন করো");
                        }
                        int offset = findWavDataOffset(input);
                        input.seek(offset - 4L);
                        long dataSize = readWavUInt32(input);
                        if (dataSize > input.length() - offset) throw new Exception("WAV data অসম্পূর্ণ");
                        totalData += dataSize;
                        if (totalData > 0xFFFFFFFFL - 36L) throw new Exception("Merged WAV 4GB-এর বেশি হতে পারবে না");
                        input.seek(offset);
                        long remaining = dataSize;
                        while (remaining > 0) {
                            int count = input.read(buffer, 0, (int)Math.min(buffer.length, remaining));
                            if (count <= 0) throw new Exception("WAV data পড়া যায়নি");
                            out.write(buffer, 0, count);
                            remaining -= count;
                        }
                    }
                }
                out.flush();
            }
        }
        try (RandomAccessFile result = new RandomAccessFile(output, "rw")) {
            result.seek(4);
            writeWavUInt32(result, output.length() - 8L);
            result.seek(dataOffset - 4L);
            writeWavUInt32(result, totalData);
        } catch (Exception error) {
            if (output.exists()) output.delete();
            throw error;
        }
    }

    private void sortAudioFiles(java.util.ArrayList<File> files, int mode) {
        java.util.Collections.sort(files, (left, right) -> {
            switch (mode) {
                case 1: return Long.compare(left.lastModified(), right.lastModified());
                case 2: return left.getName().compareToIgnoreCase(right.getName());
                case 3: return right.getName().compareToIgnoreCase(left.getName());
                case 4: return Long.compare(readAudioDuration(right), readAudioDuration(left));
                case 5: return Long.compare(readAudioDuration(left), readAudioDuration(right));
                default: return Long.compare(right.lastModified(), left.lastModified());
            }
        });
    }

    private java.util.ArrayList<String> buildAudioLabels(java.util.ArrayList<File> files) {
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        for (File file : files) {
            labels.add(file.getName() + "\n" +
                android.text.format.Formatter.formatShortFileSize(this, file.length()) +
                " • " + formatClock(readAudioDuration(file)) +
                " • " + android.text.format.DateFormat.format("dd MMM yyyy, hh:mm a", file.lastModified()));
        }
        return labels;
    }

    private String buildAudioStorageSummary(File[] files) {
        long totalBytes = 0L;
        int validCount = 0;
        if (files != null) {
            for (File file : files) {
                if (file != null && file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".wav")) {
                    totalBytes += Math.max(0L, file.length());
                    validCount++;
                }
            }
        }
        long freeBytes = getFilesDir().getUsableSpace();
        return "লাইব্রেরি: " + validCount + "টি WAV • মোট " +
            android.text.format.Formatter.formatShortFileSize(this, totalBytes) +
            "\\nঅ্যাপের Private Storage-এ খালি: " +
            android.text.format.Formatter.formatShortFileSize(this, freeBytes);
    }

    private String sha256File(File file) throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[32768];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        byte[] hash = digest.digest();
        StringBuilder value = new StringBuilder(hash.length * 2);
        for (byte part : hash) value.append(String.format(Locale.US, "%02x", part & 0xff));
        return value.toString();
    }

    private void validateWavForExport(File file) throws Exception {
        if (file == null || !file.isFile() || !file.canRead() || file.length() < 44L) {
            throw new Exception("WAV ফাইলটি পাওয়া যায়নি, পড়া যাচ্ছে না, অথবা অসম্পূর্ণ");
        }
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            byte[] format = readWavFormat(input);
            int blockAlign = (format[12] & 0xff) | ((format[13] & 0xff) << 8);
            if (blockAlign <= 0) throw new Exception("WAV block alignment সঠিক নয়");
            int dataOffset = findWavDataOffset(input);
            input.seek(dataOffset - 4L);
            long dataSize = readWavUInt32(input);
            if (dataSize <= 0L || dataSize > input.length() - dataOffset) {
                throw new Exception("WAV audio data অসম্পূর্ণ বা খালি");
            }
            if (dataSize % blockAlign != 0L) {
                throw new Exception("WAV audio data block alignment-এর সঙ্গে মেলে না");
            }
            input.seek(4L);
            long riffSize = readWavUInt32(input);
            if (riffSize < 4L || riffSize > input.length() - 8L) {
                throw new Exception("WAV RIFF size সঠিক নয়");
            }
        }
    }

    private long readAudioDuration(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return duration == null ? 0L : Long.parseLong(duration);
        } catch (Exception ignored) {
            return 0L;
        } finally {
            try { retriever.release(); } catch (Exception ignored) { }
        }
    }

    private String formatClock(long ms) {
        long seconds = Math.max(0L, ms / 1000L);
        return String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L);
    }

    private int safePlayerDuration() {
        if (libraryPlayer == null) return 0;
        try { return libraryPlayer.getDuration(); } catch (IllegalStateException ignored) { return 0; }
    }

    private void showAudioFileActions(File file) {
        if (file == null || !file.exists()) {
            status.setText("Audio file পাওয়া যায়নি।");
            return;
        }
        String[] actions = {"Play", "Export", "Rename", "Delete"};
        new android.app.AlertDialog.Builder(this)
            .setTitle(file.getName())
            .setItems(actions, (dialog, which) -> {
                if (which == 0) {
                    playLibraryFile(file);
                } else if (which == 1) {
                    audioFile = file;
                    exportAudioButton.setEnabled(true);
                    askExport();
                } else if (which == 2) {
                    renameLibraryFile(file);
                } else if (which == 3) {
                    deleteLibraryFile(file);
                }
            })
            .setNegativeButton("ফিরে যাও", (dialog, which) -> showAudioLibrary())
            .show();
    }

    private void renameLibraryFile(File file) {
        EditText nameInput = new EditText(this);
        String currentName = file.getName();
        int extension = currentName.toLowerCase(Locale.ROOT).endsWith(".wav")
            ? currentName.length() - 4 : currentName.length();
        nameInput.setSingleLine(true);
        nameInput.setText(currentName.substring(0, extension));
        new android.app.AlertDialog.Builder(this)
            .setTitle("Audio-এর নতুন নাম")
            .setView(nameInput)
            .setPositiveButton("Save", (dialog, which) -> {
                String safeName = nameInput.getText().toString().trim()
                    .replaceAll("[^A-Za-z0-9._ -]", "_")
                    .replaceAll("[. ]+$", "");
                if (safeName.isEmpty()) {
                    status.setText("নাম খালি রাখা যাবে না।");
                    return;
                }
                File renamed = new File(file.getParentFile(), safeName + ".wav");
                if (renamed.exists()) {
                    status.setText("এই নামে Audio আগে থেকেই আছে।");
                    return;
                }
                if (file.renameTo(renamed)) {
                    if (audioFile != null && audioFile.equals(file)) audioFile = renamed;
                    status.setText("Audio-এর নাম পরিবর্তন হয়েছে: " + renamed.getName());
                } else {
                    status.setText("নাম পরিবর্তন করা যায়নি।");
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void deleteLibraryFile(File file) {
        new android.app.AlertDialog.Builder(this)
            .setTitle("Audio Delete")
            .setMessage("এই WAV ফাইলটি স্থায়ীভাবে মুছে ফেলবে?")
            .setPositiveButton("Delete", (dialog, which) -> {
                stopLibraryPlayback();
                boolean deleted = file.delete();
                if (deleted) {
                    if (audioFile != null && audioFile.equals(file)) {
                        audioFile = null;
                        exportAudioButton.setEnabled(false);
                    }
                    status.setText("Audio Library থেকে ফাইল মুছে ফেলা হয়েছে।");
                } else {
                    status.setText("ফাইল Delete করা যায়নি।");
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void playLibraryFile(File file) {
        stopLibraryPlayback();
        if (file == null || !file.exists()) {
            status.setText("Audio file পাওয়া যায়নি।");
            return;
        }
        try {
            libraryPlayer = new MediaPlayer();
            libraryPlayer.setDataSource(file.getAbsolutePath());
            libraryPlayer.setOnPreparedListener(player -> {
                int duration = player.getDuration();
                if (librarySeekBar != null) {
                    librarySeekBar.setMax(Math.max(1, duration));
                    librarySeekBar.setProgress(0);
                }
                if (libraryPlaybackTime != null) {
                    libraryPlaybackTime.setText("00:00 / " + formatClock(duration));
                }
                player.start();
                playbackHandler.removeCallbacks(playbackTick);
                playbackHandler.post(playbackTick);
                status.setText("Audio Library থেকে চলছে: " + file.getName());
            });
            libraryPlayer.setOnCompletionListener(player -> {
                status.setText("Audio playback সম্পন্ন: " + file.getName());
                stopLibraryPlayback();
            });
            libraryPlayer.setOnErrorListener((player, what, extra) -> {
                status.setText("Audio playback চালানো যায়নি।");
                stopLibraryPlayback();
                return true;
            });
            libraryPlayer.prepareAsync();
            status.setText("Audio প্রস্তুত হচ্ছে...");
        } catch (Exception e) {
            status.setText("Audio খোলা যায়নি: " + e.getMessage());
            stopLibraryPlayback();
        }
    }

    private void stopLibraryPlayback() {
        playbackHandler.removeCallbacks(playbackTick);
        userSeekingPlayback = false;
        if (libraryPlayer != null) {
            try {
                if (libraryPlayer.isPlaying()) libraryPlayer.stop();
            } catch (Exception ignored) { }
            try { libraryPlayer.release(); } catch (Exception ignored) { }
            libraryPlayer = null;
        }
        if (librarySeekBar != null) librarySeekBar.setProgress(0);
        if (libraryPlaybackTime != null) libraryPlaybackTime.setText("00:00 / 00:00");
    }

    private void exportSubtitles() {
        String text = script.getText().toString().trim();
        if (text.isEmpty()) {
            status.setText("আগে narration script দাও।");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("application/x-subrip");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Subtitles.srt");
        startActivityForResult(intent, EXPORT_SRT);
    }

    private String buildEstimatedSrt(String text) {
        java.util.ArrayList<String> cues = new java.util.ArrayList<>();
        String[] sentences = text.replace("\r", "").split("(?<=[.!?।])\\s+|\n+");
        for (String sentence : sentences) {
            String trimmed = sentence.trim();
            if (trimmed.isEmpty()) continue;
            StringBuilder line = new StringBuilder();
            for (String word : trimmed.split("\\s+")) {
                if (line.length() > 0 && line.length() + word.length() + 1 > 42) {
                    cues.add(line.toString());
                    line.setLength(0);
                }
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
            if (line.length() > 0) cues.add(line.toString());
        }
        StringBuilder srt = new StringBuilder();
        long elapsedMs = 0;
        for (int i = 0; i < cues.size(); i++) {
            String cue = cues.get(i);
            int words = cue.split("\\s+").length;
            long durationMs = Math.max(1500L, (long)(words * 430.0));
            srt.append(i + 1).append("\n")
                .append(formatSrtTime(elapsedMs)).append(" --> ")
                .append(formatSrtTime(elapsedMs + durationMs)).append("\n")
                .append(cue).append("\n\n");
            elapsedMs += durationMs + 120L;
        }
        return srt.toString();
    }

    private String formatSrtTime(long ms) {
        long hours = ms / 3600000L;
        long minutes = (ms % 3600000L) / 60000L;
        long seconds = (ms % 60000L) / 1000L;
        long millis = ms % 1000L;
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis);
    }

    private void requestNextBatchExport() {
        if (batchExportIndex >= batchExportQueue.size()) {
            int count = batchExportQueue.size();
            batchExportQueue.clear();
            batchExportIndex = 0;
            status.setText(count + "টি WAV ফাইলের Batch Export সম্পন্ন হয়েছে।");
            return;
        }
        File next = batchExportQueue.get(batchExportIndex);
        if (next == null || !next.exists()) {
            batchExportIndex++;
            requestNextBatchExport();
            return;
        }
        try {
            validateWavForExport(next);
        } catch (Exception invalid) {
            batchExportQueue.clear();
            batchExportIndex = 0;
            status.setText("Export-এর আগে WAV যাচাই ব্যর্থ: " + invalid.getMessage());
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("audio/wav");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, next.getName());
        status.setText("Batch Export: " + (batchExportIndex + 1) + "/" + batchExportQueue.size());
        startActivityForResult(intent, EXPORT_AUDIO);
    }

    private void askExport() {
        try {
            validateWavForExport(audioFile);
        } catch (Exception invalid) {
            status.setText("Export-এর আগে WAV যাচাই ব্যর্থ: " + invalid.getMessage());
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("audio/wav");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Narration.wav");
        startActivityForResult(intent, EXPORT_AUDIO);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != EXPORT_AUDIO && request != EXPORT_SRT) return;
        if (result != RESULT_OK || data == null) {
            if (request == EXPORT_AUDIO && !batchExportQueue.isEmpty()) {
                batchExportQueue.clear();
                batchExportIndex = 0;
                status.setText("Batch Export বাতিল করা হয়েছে।");
            }
            return;
        }
        Uri uri = data.getData();
        if (uri == null) {
            status.setText("Export location পাওয়া যায়নি। আবার চেষ্টা করো।");
            return;
        }
        if (request == EXPORT_AUDIO) {
            File exportSource = !batchExportQueue.isEmpty()
                ? (batchExportIndex < batchExportQueue.size() ? batchExportQueue.get(batchExportIndex) : null)
                : audioFile;
            if (exportSource == null || !exportSource.exists() || exportSource.length() == 0) {
                status.setText("Export করার WAV ফাইল পাওয়া যায়নি।");
                if (!batchExportQueue.isEmpty()) {
                    batchExportQueue.clear();
                    batchExportIndex = 0;
                }
                return;
            }
        }
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new Exception("ফাইল খোলা যায়নি");
            if (request == EXPORT_AUDIO) {
                File source = !batchExportQueue.isEmpty()
                    ? batchExportQueue.get(batchExportIndex) : audioFile;
                if (source == null || !source.exists()) throw new Exception("অডিও ফাইল পাওয়া যায়নি");
                try (FileInputStream in = new FileInputStream(source)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                }
            } else {
                out.write(buildEstimatedSrt(script.getText().toString().trim()).getBytes("UTF-8"));
            }
            out.flush();
            if (request == EXPORT_AUDIO && !batchExportQueue.isEmpty()) {
                batchExportIndex++;
                requestNextBatchExport();
            } else {
                status.setText(request == EXPORT_AUDIO
                    ? "WAV narration export সম্পন্ন হয়েছে।"
                    : "Estimated SRT export হয়েছে। ভিডিওর ভয়েসের সঙ্গে timing মিলিয়ে নিও।");
            }
        } catch (Exception e) {
            if (request == EXPORT_AUDIO && !batchExportQueue.isEmpty()) {
                batchExportQueue.clear();
                batchExportIndex = 0;
            }
            status.setText("Export ব্যর্থ: " + e.getMessage());
        }
    }
}
