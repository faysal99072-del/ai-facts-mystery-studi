package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.media.MediaMetadataRetriever;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Locale;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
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
    private final ArrayList<Uri> imageUris = new ArrayList<>();
    private Uri audioUri;
    private Uri outputUri;
    private TextView status;
    private Button exportButton;
    private RadioGroup resolutionGroup;
    private int exportWidth = 1920;
    private int exportHeight = 1080;
    private Transformer transformer;
    private File outputFile;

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
        fullHd.setChecked(true);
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
        exportButton.setText("৩) Slideshow MP4 তৈরি ও Export");
        exportButton.setAllCaps(false);
        exportButton.setEnabled(false);
        exportButton.setOnClickListener(v -> chooseOutput());
        page.addView(exportButton);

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
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.setType("video/mp4");
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.putExtra(Intent.EXTRA_TITLE, "Mythrix_Image_Narration_Slideshow.mp4");
        startActivityForResult(create, PICK_OUTPUT);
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
            for (int sceneIndex = 0; sceneIndex < imageUris.size(); sceneIndex++) {
                Uri uri = imageUris.get(sceneIndex);
                MediaItem image = new MediaItem.Builder()
                    .setUri(uri)
                    .setImageDurationMs(baseSceneDurationMs + (sceneIndex < remainderMs ? 1L : 0L))
                    .build();
                EditedMediaItem edited = new EditedMediaItem.Builder(image)
                    .setFrameRate(30)
                    .setEffects(new Effects(
                        java.util.Collections.emptyList(),
                        java.util.Collections.singletonList(
                            Presentation.createForWidthAndHeight(
                                exportWidth, exportHeight, Presentation.LAYOUT_SCALE_TO_FIT))))
                    .build();
                videoBuilder.addItem(edited);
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
                            status.setText("MP4 তৈরি হয়নি: " + error.getMessage());
                            exportButton.setEnabled(true);
                        });
                        if (outputFile != null) outputFile.delete();
                    }
                })
                .build();
            transformer.start(composition, outputFile.getAbsolutePath());
        } catch (Exception e) {
            status.setText("রেন্ডার শুরু করা যায়নি: " + e.getMessage());
            exportButton.setEnabled(true);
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

    private void copyResult() {
        new Thread(() -> {
            try (FileInputStream in = new FileInputStream(outputFile);
                 OutputStream out = getContentResolver().openOutputStream(outputUri, "w")) {
                if (out == null) throw new Exception("Export ফাইল খোলা যায়নি।");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
                runOnUiThread(() -> {
                    status.setText("Slideshow MP4 Export সম্পন্ন • " + exportWidth + "×" + exportHeight + " • 30 FPS। ভিডিও চালিয়ে narration ও ছবির timing পরীক্ষা করো।");
                    exportButton.setEnabled(true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    status.setText("ফাইল সেভ হয়নি: " + e.getMessage());
                    exportButton.setEnabled(true);
                });
            } finally {
                if (outputFile != null) outputFile.delete();
            }
        }).start();
    }

    @Override protected void onDestroy() {
        if (transformer != null) {
            try { transformer.cancel(); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }
}
