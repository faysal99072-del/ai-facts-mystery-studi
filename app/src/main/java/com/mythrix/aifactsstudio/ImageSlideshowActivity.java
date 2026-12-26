package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.content.ContentValues;
import android.provider.MediaStore;
import android.os.Build;
import android.media.MediaMetadataRetriever;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.AbsoluteSizeSpan;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import android.widget.ScrollView;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Locale;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.ScaleAndRotateTransformation;
import androidx.media3.effect.TextOverlay;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.StaticOverlaySettings;
import androidx.media3.common.OverlaySettings;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import com.google.common.collect.ImmutableSet;

/**
 * Builds a local MP4 slideshow from selected still images and a narration track.
 * Images are processed on-device with Media3 Transformer.
 */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public class ImageSlideshowActivity extends Activity {
    private static final int PICK_IMAGES = 901;
    private static final int PICK_AUDIO = 902;
    private static final int PICK_OUTPUT = 903;
    private static final int PICK_SUBTITLE = 904;
    private final ArrayList<Uri> imageUris = new ArrayList<>();
    private Uri audioUri;
    private Uri outputUri;
    private Uri subtitleUri;
    private TextView status;
    private Button exportButton;
    private Button subtitleButton;
    private ProgressBar exportProgressBar;
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private final ProgressHolder progressHolder = new ProgressHolder();
    private Runnable progressPoller;
    private RadioGroup resolutionGroup;
    // HD defaults reduce memory and encoder load on mid-range phones.
    private int exportWidth = 1280;
    private int exportHeight = 720;
    private Transformer transformer;
    private File outputFile;
    private File finalOutputFile;

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(24), dp(18), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));

        TextView title = new TextView(this);
        title.setText("MYTHRIX • IMAGE + VOICE EDITOR");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView note = new TextView(this);
        note.setText("একাধিক ছবি ও narration অডিও একত্র করে ফোনেই MP4 slideshow তৈরি হবে। কোনো ফাইল সার্ভারে আপলোড হবে না।");
        note.setTextColor(Color.LTGRAY);
        note.setPadding(0, dp(14), 0, dp(16));
        page.addView(note);

        Button pickImages = new Button(this);
        pickImages.setText("১) Scene Images নির্বাচন");
        pickImages.setAllCaps(false);
        pickImages.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(pick, PICK_IMAGES);
        });
        page.addView(pickImages);

        Button pickAudio = new Button(this);
        pickAudio.setText("২) Narration WAV / MP3 নির্বাচন");
        pickAudio.setAllCaps(false);
        pickAudio.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.setType("audio/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(pick, PICK_AUDIO);
        });
        page.addView(pickAudio);

        subtitleButton = new Button(this);
        subtitleButton.setText("৩) Optional SRT Subtitle নির্বাচন");
        subtitleButton.setAllCaps(false);
        subtitleButton.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.setType("*/*");
            pick.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/x-subrip", "text/plain"});
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(pick, PICK_SUBTITLE);
        });
        page.addView(subtitleButton);

        TextView resolutionLabel = new TextView(this);
        resolutionLabel.setText("ভিডিও Resolution নির্বাচন");
        resolutionLabel.setTextColor(Color.WHITE);
        resolutionLabel.setPadding(0, dp(14), 0, dp(4));
        page.addView(resolutionLabel);

        resolutionGroup = new RadioGroup(this);
        resolutionGroup.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton fullHd = new RadioButton(this);
        fullHd.setText("1080p • Full HD");
        fullHd.setTextColor(Color.WHITE);
        fullHd.setId(1080);
        RadioButton hd = new RadioButton(this);
        hd.setText("720p • HD");
        hd.setTextColor(Color.WHITE);
        hd.setId(720);
        resolutionGroup.addView(fullHd);
        resolutionGroup.addView(hd);
        hd.setChecked(true);
        resolutionGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == 720) {
                exportWidth = 1280;
                exportHeight = 720;
            } else {
                exportWidth = 1920;
                exportHeight = 1080;
            }
        });
        page.addView(resolutionGroup);

        TextView timingNote = new TextView(this);
        timingNote.setText("Scene Timing narration-এর দৈর্ঘ্য অনুযায়ী স্বয়ংক্রিয়ভাবে ভাগ হবে।");
        timingNote.setTextColor(Color.rgb(255, 190, 70));
        timingNote.setPadding(0, dp(14), 0, dp(8));
        page.addView(timingNote);

        exportButton = new Button(this);
        exportButton.setText("৪) Slideshow MP4 তৈরি ও Export");
        exportButton.setAllCaps(false);
        exportButton.setEnabled(false);
        exportButton.setOnClickListener(v -> chooseOutput());
        page.addView(exportButton);

        Button libraryButton = new Button(this);
        libraryButton.setText("আমার Final Video Library");
        libraryButton.setAllCaps(false);
        libraryButton.setOnClickListener(v -> showFinalVideoLibrary());
        page.addView(libraryButton);

        exportProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        exportProgressBar.setMax(100);
        exportProgressBar.setProgress(0);
        page.addView(exportProgressBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(8)));

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setPadding(0, dp(18), 0, 0);
        status.setText("ছবি ও narration নির্বাচন করো।");
        page.addView(status);
        ArrayList<String> suppliedPaths = getIntent().getStringArrayListExtra("mythrix_image_paths");
        if (suppliedPaths != null && !suppliedPaths.isEmpty()) {
            for (String path : suppliedPaths) {
                File image = new File(path);
                if (image.exists() && image.isFile()) imageUris.add(Uri.fromFile(image));
            }
            note.setText("Google Flow workflow থেকে " + imageUris.size() +
                "টি imported still image পাওয়া গেছে। Narration audio নির্বাচন করে MP4 export করো।");
        }

        String suppliedAudioPath = getIntent().getStringExtra("mythrix_audio_path");
        if (suppliedAudioPath != null && !suppliedAudioPath.trim().isEmpty()) {
            File suppliedAudio = new File(suppliedAudioPath);
            if (suppliedAudio.exists() && suppliedAudio.isFile() && suppliedAudio.length() > 0) {
                audioUri = Uri.fromFile(suppliedAudio);
                note.setText("Offline TTS WAV স্বয়ংক্রিয়ভাবে যুক্ত হয়েছে। " + imageUris.size() +
                    "টি imported image ও narration দিয়ে MP4 export করতে পারো।");
                status.setText("ছবি: " + imageUris.size() + "টি • Offline narration WAV যুক্ত হয়েছে।");
                exportButton.setEnabled(!imageUris.isEmpty());
            } else {
                status.setText("TTS WAV পাওয়া যায়নি। অডিও ফাইলটি আবার তৈরি করো।");
            }
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
        if (getIntent().getBooleanExtra("mythrix_auto_choose_output", false)
                && !imageUris.isEmpty() && audioUri != null) {
            exportButton.post(() -> chooseOutput());
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        if (request == PICK_IMAGES) {
            imageUris.clear();
            try {
                if (data.getClipData() != null) {
                    android.content.ClipData clips = data.getClipData();
                    for (int i = 0; i < clips.getItemCount(); i++) {
                        Uri uri = clips.getItemAt(i).getUri();
                        imageUris.add(uri);
                        keepPermission(uri);
                    }
                } else if (data.getData() != null) {
                    imageUris.add(data.getData());
                    keepPermission(data.getData());
                }
            } catch (Exception e) {
                status.setText("ছবি নির্বাচন পড়া যায়নি: " + e.getMessage());
            }
            status.setText(imageUris.size() + "টি ছবি নির্বাচিত। ছবি বাছাইয়ের ক্রমেই slideshow হবে।");
        } else if (request == PICK_AUDIO && data.getData() != null) {
            audioUri = data.getData();
            keepPermission(audioUri);
            status.setText("Narration অডিও নির্বাচিত হয়েছে।");
        } else if (request == PICK_SUBTITLE && data.getData() != null) {
            subtitleUri = data.getData();
            keepPermission(subtitleUri);
            status.setText("SRT subtitle file নির্বাচিত হয়েছে। Export করলে subtitle ভিডিওতে burn-in হবে।");
        } else if (request == PICK_OUTPUT && data.getData() != null) {
            outputUri = data.getData();
            startExport();
        }
        exportButton.setEnabled(!imageUris.isEmpty() && audioUri != null);
    }

    private void keepPermission(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {}
    }

    private void chooseOutput() {
        if (imageUris.isEmpty() || audioUri == null) {
            status.setText("কমপক্ষে একটি ছবি ও narration অডিও নির্বাচন করো।");
            return;
        }
        if (imageUris.size() > 80) {
            status.setText("একবারে সর্বোচ্চ ৮০টি ছবি ব্যবহার করো, যাতে ফোনে চাপ কম পড়ে।");
            return;
        }
        File finalFolder = new File(getFilesDir(), "final_videos");
        if (!finalFolder.exists() && !finalFolder.mkdirs()) {
            status.setText("App Private Storage-এ Final Video folder তৈরি করা যায়নি।");
            return;
        }
        String fileName = "Mythrix_Final_" +
            new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(new java.util.Date()) + ".mp4";
        finalOutputFile = new File(finalFolder, fileName);
        startExport();
    }

    private void startExport() {
        exportButton.setEnabled(false);
        long audioDurationMs = readAudioDurationMs();
        if (audioDurationMs <= 0) {
            status.setText("অডিওর দৈর্ঘ্য পড়া যায়নি। অন্য MP3/WAV ফাইল নির্বাচন করে আবার চেষ্টা করো।");
            exportButton.setEnabled(true);
            return;
        }
        // Distribute every millisecond of narration across the scenes.
        // The first remainder scenes receive one extra millisecond, so the
        // sum of all still-image durations equals the audio duration exactly.
        final long baseSceneDurationMs = audioDurationMs / imageUris.size();
        final long remainderMs = audioDurationMs % imageUris.size();
        final ArrayList<SubtitleCue> subtitleCues;
        try {
            subtitleCues = readSubtitleCues();
        } catch (Exception subtitleError) {
            status.setText("SRT পড়া যায়নি: " + subtitleError.getMessage());
            exportButton.setEnabled(true);
            return;
        }
        if (baseSceneDurationMs < 1L) {
            status.setText("অডিওর দৈর্ঘ্য ছবির সংখ্যার তুলনায় খুব কম। কম ছবি নির্বাচন করো।");
            exportButton.setEnabled(true);
            return;
        }
        status.setText(String.format(Locale.US,
            "%dটি ছবি • narration %.1f মিনিট • প্রতি Scene প্রায় %.2f সেকেন্ড। মোট Scene Timing অডিওর সঙ্গে নির্ভুলভাবে মেলানো হবে।",
            imageUris.size(), audioDurationMs / 60000.0,
            (audioDurationMs / (double) imageUris.size()) / 1000.0));

        outputFile = new File(getCacheDir(), "mythrix_slideshow_" + System.currentTimeMillis() + ".mp4");
        try {
            EditedMediaItemSequence.Builder videoBuilder =
                new EditedMediaItemSequence.Builder(ImmutableSet.of(C.TRACK_TYPE_VIDEO));
            long sceneStartMs = 0L;
            for (int sceneIndex = 0; sceneIndex < imageUris.size(); sceneIndex++) {
                Uri uri = imageUris.get(sceneIndex);
                MediaItem image = new MediaItem.Builder()
                    .setUri(uri)
                    .setImageDurationMs(baseSceneDurationMs + (sceneIndex < remainderMs ? 1L : 0L))
                    .build();
                long sceneDurationMs = baseSceneDurationMs + (sceneIndex < remainderMs ? 1L : 0L);
                ArrayList<androidx.media3.common.Effect> videoEffects = new ArrayList<>();
                videoEffects.add(Presentation.createForWidthAndHeight(
                    exportWidth, exportHeight, Presentation.LAYOUT_SCALE_TO_FIT));
                // Lightweight automatic visual variation: alternate a subtle static
                // push-in on every second still scene without allocating extra frames.
                // Keep the scale modest for mid-range Android devices.
                if (sceneIndex % 2 == 1) {
                    videoEffects.add(new ScaleAndRotateTransformation.Builder()
                        .setScale(1.06f, 1.06f)
                        .build());
                }
                if (!subtitleCues.isEmpty()) {
                    videoEffects.add(new OverlayEffect(java.util.Collections.singletonList(
                        new SrtTextOverlay(subtitleCues, sceneStartMs))));
                }
                EditedMediaItem edited = new EditedMediaItem.Builder(image)
                    .setFrameRate(24)
                    .setEffects(new Effects(java.util.Collections.emptyList(), videoEffects))
                    .build();
                videoBuilder.addItem(edited);
                sceneStartMs += sceneDurationMs;
            }

            MediaItem audio = MediaItem.fromUri(audioUri);
            EditedMediaItem audioItem = new EditedMediaItem.Builder(audio)
                .setRemoveVideo(true)
                .build();
            EditedMediaItemSequence audioSequence =
                new EditedMediaItemSequence.Builder(ImmutableSet.of(C.TRACK_TYPE_AUDIO))
                    .addItem(audioItem)
                    .build();

            Composition composition = new Composition.Builder(videoBuilder.build(), audioSequence).build();
            transformer = new Transformer.Builder(this)
                .setVideoMimeType("video/avc")
                .setAudioMimeType("audio/mp4a-latm")
                .addListener(new Transformer.Listener() {
                    @Override public void onCompleted(Composition done, ExportResult result) {
                        copyResult();
                    }
                    @Override public void onError(Composition failed, ExportResult result, ExportException error) {
                        runOnUiThread(() -> {
                            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            status.setText("MP4 তৈরি হয়নি: " + error.getMessage());
                            exportButton.setEnabled(true);
                        });
                        if (outputFile != null) outputFile.delete();
                    }
                })
                .build();
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            transformer.start(composition, outputFile.getAbsolutePath());
            startProgressPolling();
        } catch (Exception e) {
            stopProgressPolling();
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            status.setText("রেন্ডার শুরু করা যায়নি: " + e.getMessage());
            exportButton.setEnabled(true);
        }
    }

    private void startProgressPolling() {
        stopProgressPolling();
        exportProgressBar.setProgress(0);
        progressPoller = new Runnable() {
            @Override public void run() {
                if (transformer == null) return;
                int state = transformer.getProgress(progressHolder);
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    int percent = Math.max(0, Math.min(100, progressHolder.progress));
                    exportProgressBar.setProgress(percent);
                    status.setText("ভিডিও Export হচ্ছে... " + percent + "%");
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    progressHandler.postDelayed(this, 500);
                }
            }
        };
        progressHandler.post(progressPoller);
    }

    private void stopProgressPolling() {
        if (progressPoller != null) {
            progressHandler.removeCallbacks(progressPoller);
            progressPoller = null;
        }
    }

    @Override protected void onDestroy() {
        stopProgressPolling();
        if (transformer != null) {
            try { transformer.cancel(); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    private ArrayList<SubtitleCue> readSubtitleCues() throws Exception {
        ArrayList<SubtitleCue> cues = new ArrayList<>();
        if (subtitleUri == null) return cues;
        StringBuilder content = new StringBuilder();
        try (InputStream input = getContentResolver().openInputStream(subtitleUri)) {
            if (input == null) throw new Exception("ফাইলটি খোলা যায়নি");
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    content.append(line).append('\n');
                    if (content.length() > 2 * 1024 * 1024) {
                        throw new Exception("SRT ফাইল ২ MB-এর বেশি। ছোট SRT ব্যবহার করো।");
                    }
                }
            }
        }
        String[] blocks = content.toString().replace("\r", "").split("\n\\s*\n");
        java.util.regex.Pattern timePattern = java.util.regex.Pattern.compile(
            "(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})");
        for (String block : blocks) {
            String[] lines = block.split("\n");
            int timeLine = -1;
            java.util.regex.Matcher matcher = null;
            for (int i = 0; i < lines.length; i++) {
                java.util.regex.Matcher candidate = timePattern.matcher(lines[i].trim());
                if (candidate.matches()) { timeLine = i; matcher = candidate; break; }
            }
            if (timeLine < 0 || matcher == null) continue;
            long start = srtTime(matcher, 1);
            long end = srtTime(matcher, 5);
            StringBuilder text = new StringBuilder();
            for (int i = timeLine + 1; i < lines.length; i++) {
                String cueLine = lines[i].trim();
                if (cueLine.isEmpty()) continue;
                if (text.length() > 0) text.append('\n');
                text.append(cueLine.replaceAll("<[^>]*>", ""));
            }
            if (end > start && text.length() > 0) {
                cues.add(new SubtitleCue(start, end, text.toString()));
            }
        }
        java.util.Collections.sort(cues, (a, b) -> Long.compare(a.startMs, b.startMs));
        if (cues.isEmpty()) throw new Exception("কোনো valid SRT cue পাওয়া যায়নি।");
        return cues;
    }

    private long srtTime(java.util.regex.Matcher matcher, int offset) {
        long hours = Long.parseLong(matcher.group(offset));
        long minutes = Long.parseLong(matcher.group(offset + 1));
        long seconds = Long.parseLong(matcher.group(offset + 2));
        long millis = Long.parseLong(matcher.group(offset + 3));
        return ((hours * 60L + minutes) * 60L + seconds) * 1000L + millis;
    }

    private static final class SubtitleCue {
        final long startMs;
        final long endMs;
        final String text;
        SubtitleCue(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    private static final class SrtTextOverlay extends TextOverlay {
        private final ArrayList<SubtitleCue> cues;
        private final long sceneStartMs;
        private final OverlaySettings settings;

        SrtTextOverlay(ArrayList<SubtitleCue> cues, long sceneStartMs) {
            this.cues = cues;
            this.sceneStartMs = sceneStartMs;
            this.settings = new StaticOverlaySettings.Builder()
                .setOverlayFrameAnchor(0f, -1f)
                .setBackgroundFrameAnchor(0f, -0.82f)
                .build();
        }

        @Override public SpannableString getText(long presentationTimeUs) {
            long globalMs = sceneStartMs + presentationTimeUs / 1000L;
            // Cues are sorted; binary search avoids scanning all subtitles on every frame.
            int low = 0;
            int high = cues.size() - 1;
            while (low <= high) {
                int mid = low + ((high - low) / 2);
                SubtitleCue cue = cues.get(mid);
                if (globalMs < cue.startMs) {
                    high = mid - 1;
                } else if (globalMs >= cue.endMs) {
                    low = mid + 1;
                } else {
                    SpannableString styled = new SpannableString(cue.text);
                    if (styled.length() > 0) {
                        styled.setSpan(new ForegroundColorSpan(Color.WHITE), 0, styled.length(),
                            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                        styled.setSpan(new BackgroundColorSpan(Color.argb(210, 0, 0, 0)), 0,
                            styled.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                        styled.setSpan(new AbsoluteSizeSpan(42), 0, styled.length(),
                            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    return styled;
                }
            }
            return new SpannableString("");
        }

        @Override public OverlaySettings getOverlaySettings(long presentationTimeUs) {
            return settings;
        }
    }

    private long readAudioDurationMs() {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, audioUri);
            String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return duration == null ? -1L : Long.parseLong(duration);
        } catch (Exception e) {
            return -1L;
        } finally {
            try { retriever.release(); } catch (Exception ignored) {}
        }
    }

    /**
     * Delete only Mythrix-owned temporary inputs after the MP4 has been
     * successfully copied to the user's chosen destination. SAF/content URIs
     * and user-owned files are deliberately left untouched.
     */
    private void cleanupTemporaryInputs() {
        try {
            File flowImages = new File(getFilesDir(), "flow_scene_images").getCanonicalFile();
            for (Uri imageUri : imageUris) {
                if (imageUri != null && "file".equalsIgnoreCase(imageUri.getScheme())) {
                    File imageFile = new File(imageUri.getPath()).getCanonicalFile();
                    if (imageFile.getPath().startsWith(flowImages.getPath() + File.separator)
                            && imageFile.isFile()) {
                        imageFile.delete();
                    }
                }
            }

            if (audioUri != null && "file".equalsIgnoreCase(audioUri.getScheme())) {
                File audio = new File(audioUri.getPath()).getCanonicalFile();
                File narrationRoot = new File(getFilesDir(), "narration").getCanonicalFile();
                if (audio.getPath().startsWith(narrationRoot.getPath() + File.separator)
                        && audio.isFile()) {
                    audio.delete();
                }
            }
        } catch (Exception ignored) {
            // Cleanup is best-effort; never invalidate a successfully exported MP4.
        }
    }


    private void showFinalVideoLibrary() {
        File folder = new File(getFilesDir(), "final_videos");
        File[] videos = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".mp4"));
        if (videos == null || videos.length == 0) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("Final Video Library")
                .setMessage("এখনো কোনো Final Video তৈরি হয়নি। ভিডিও Export হলে এখানে থাকবে।")
                .setPositiveButton("ঠিক আছে", null).show();
            return;
        }
        java.util.Arrays.sort(videos, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        String[] labels = new String[videos.length];
        for (int i = 0; i < videos.length; i++) {
            labels[i] = videos[i].getName() + " • " +
                android.text.format.Formatter.formatShortFileSize(this, videos[i].length());
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle("Final Video Library • " + videos.length + "টি")
            .setItems(labels, (dialog, which) -> {
                File selected = videos[which];
                new android.app.AlertDialog.Builder(this)
                    .setTitle(selected.getName())
                    .setMessage("App Private Storage\\n" + selected.getAbsolutePath() +
                        "\\n\\nSize: " + android.text.format.Formatter.formatShortFileSize(this, selected.length()) +
                        "\\n\\nএই Final Video অ্যাপের ভিতরে সংরক্ষিত থাকবে।")
                    .setPositiveButton("ঠিক আছে", null).show();
            })
            .setNegativeButton("বন্ধ", null).show();
    }

    /**
     * Publishes the completed MP4 to the phone's public Movies/Mythrix folder.
     * MediaStore makes the file visible in Android 10+ file managers without
     * broad storage permission. Older Android versions keep the private copy.
     */
    private Uri publishToPhoneMovies(File source) throws Exception {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw new Exception("এই Android সংস্করণে public Movies export-এর জন্য অতিরিক্ত storage permission প্রয়োজন। Private copy রাখা হয়েছে।");
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, source.getName());
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH,
            android.os.Environment.DIRECTORY_MOVIES + "/Mythrix");
        values.put(MediaStore.Video.Media.IS_PENDING, 1);
        Uri collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri savedUri = getContentResolver().insert(collection, values);
        if (savedUri == null) throw new Exception("Movies/Mythrix ফোল্ডারে MP4 তৈরি করা যায়নি।");
        boolean published = false;
        try {
            try (FileInputStream in = new FileInputStream(source);
                 OutputStream out = getContentResolver().openOutputStream(savedUri, "w")) {
                if (out == null) throw new Exception("File Manager-এ লেখার stream পাওয়া যায়নি।");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Video.Media.IS_PENDING, 0);
            int updated = getContentResolver().update(savedUri, ready, null, null);
            if (updated <= 0) throw new Exception("MP4 File Manager-এ publish করা যায়নি।");
            published = true;
            return savedUri;
        } finally {
            if (!published) {
                try { getContentResolver().delete(savedUri, null, null); } catch (Exception ignored) {}
            }
        }
    }

    private void copyResult() {
        new Thread(() -> {
            try {
                if (finalOutputFile == null) throw new Exception("Final Video-এর private path তৈরি হয়নি।");
                try (FileInputStream in = new FileInputStream(outputFile);
                     OutputStream out = new java.io.FileOutputStream(finalOutputFile)) {
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.flush();
                }
                if (!finalOutputFile.isFile() || finalOutputFile.length() < 1024L) {
                    throw new Exception("Final MP4 অসম্পূর্ণ; temporary media রাখা হয়েছে।");
                }
                Uri publicVideoUri = publishToPhoneMovies(finalOutputFile);
                runOnUiThread(() -> {
                    getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    cleanupTemporaryInputs();
                    status.setText("সম্পূর্ণ ভিডিও File Manager → Movies → Mythrix-এ সেভ হয়েছে। Temporary images ও narration audio মুছে ফেলা হয়েছে।");
                    exportButton.setEnabled(true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    status.setText("File Manager-এ Final Video সেভ হয়নি: " + e.getMessage() + "। Temporary images/audio রাখা হয়েছে।");
                    if (finalOutputFile != null && finalOutputFile.exists()) finalOutputFile.delete();
                    exportButton.setEnabled(true);
                });
            } finally {
                if (outputFile != null) outputFile.delete();
            }
        }).start();
    }

}
