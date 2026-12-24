package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.Arrays;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;
import com.google.common.collect.ImmutableSet;

/** Combines one selected video with a separate narration/audio file into an MP4 locally. */
@UnstableApi
public class NarrationVideoExportActivity extends Activity {
    private static final int PICK_VIDEO = 801;
    private static final int PICK_AUDIO = 802;
    private static final int PICK_OUTPUT = 803;

    private Uri videoUri;
    private Uri audioUri;
    private Uri outputUri;
    private TextView status;
    private Button exportButton;
    private File outputFile;
    private Transformer transformer;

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
        title.setText("MYTHRIX • NARRATION + VIDEO");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView note = new TextView(this);
        note.setText("ভিডিও ও আলাদা narration/audio ফাইল বেছে MP4 তৈরি করো। সব processing ফোনেই হবে। ভিডিওর পুরোনো audio বাদ দিয়ে নতুন audio বসানো হবে।");
        note.setTextColor(Color.LTGRAY);
        note.setPadding(0, dp(14), 0, dp(16));
        page.addView(note);

        Button pickVideo = new Button(this);
        pickVideo.setText("১) ভিডিও নির্বাচন");
        pickVideo.setAllCaps(false);
        pickVideo.setOnClickListener(v -> pick(PICK_VIDEO, "video/*"));
        page.addView(pickVideo);

        Button pickAudio = new Button(this);
        pickAudio.setText("২) WAV / MP3 narration নির্বাচন");
        pickAudio.setAllCaps(false);
        pickAudio.setOnClickListener(v -> pick(PICK_AUDIO, "audio/*"));
        page.addView(pickAudio);

        exportButton = new Button(this);
        exportButton.setText("৩) MP4 তৈরি ও Export");
        exportButton.setAllCaps(false);
        exportButton.setEnabled(false);
        exportButton.setOnClickListener(v -> chooseOutput());
        page.addView(exportButton);

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setPadding(0, dp(18), 0, 0);
        status.setText("প্রথমে ভিডিও ও narration নির্বাচন করো।");
        page.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
    }

    private void pick(int request, String type) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType(type);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, request);
    }

    private void chooseOutput() {
        if (videoUri == null || audioUri == null) {
            status.setText("ভিডিও ও narration দুটোই নির্বাচন করতে হবে।");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("video/mp4");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_TITLE, "Mythrix_Final_Video.mp4");
        startActivityForResult(intent, PICK_OUTPUT);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == PICK_VIDEO) {
            videoUri = uri;
            keepPermission(uri);
            status.setText("ভিডিও নির্বাচন হয়েছে।");
        } else if (request == PICK_AUDIO) {
            audioUri = uri;
            keepPermission(uri);
            status.setText("Narration নির্বাচন হয়েছে।");
        } else if (request == PICK_OUTPUT) {
            outputUri = uri;
            startExport();
        }
        exportButton.setEnabled(videoUri != null && audioUri != null);
    }

    private void keepPermission(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {}
    }

    private void startExport() {
        exportButton.setEnabled(false);
        status.setText("ভিডিও ও narration একসঙ্গে রেন্ডার হচ্ছে... ফোনে সময় লাগতে পারে।");
        outputFile = new File(getCacheDir(), "mythrix_render_" + System.currentTimeMillis() + ".mp4");
        try {
            MediaItem video = MediaItem.fromUri(videoUri);
            MediaItem narration = MediaItem.fromUri(audioUri);

            EditedMediaItem videoItem = new EditedMediaItem.Builder(video)
                .setRemoveAudio(true)
                .build();
            EditedMediaItem audioItem = new EditedMediaItem.Builder(narration)
                .setRemoveVideo(true)
                .build();

            EditedMediaItemSequence videoSequence =
                new EditedMediaItemSequence.Builder(ImmutableSet.of(C.TRACK_TYPE_VIDEO))
                    .addItem(videoItem)
                    .build();
            EditedMediaItemSequence audioSequence =
                new EditedMediaItemSequence.Builder(ImmutableSet.of(C.TRACK_TYPE_AUDIO))
                    .addItem(audioItem)
                    .build();

            Composition composition = new Composition.Builder(videoSequence, audioSequence).build();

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
                    status.setText("MP4 Export সম্পন্ন হয়েছে। Gallery/Files-এ সেভ করা ফাইলটি পরীক্ষা করো।");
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
