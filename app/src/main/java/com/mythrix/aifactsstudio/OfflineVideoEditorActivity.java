package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.Intent;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import android.graphics.Color;
import android.content.ContentValues;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Locale;

public class OfflineVideoEditorActivity extends Activity {
    private static final int PICK_INPUT = 201;
    private static final int PICK_OUTPUT = 202;
    private Uri inputUri;
    private EditText startField, endField;
    private TextView status;

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(24), dp(20), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));

        TextView title = new TextView(this);
        title.setText("MYTHRIX • OFFLINE VIDEO CUTTER");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView note = new TextView(this);
        note.setText("ভিডিও ফোনেই প্রসেস হবে। কোনো ভিডিও সার্ভারে আপলোড হবে না।");
        note.setTextColor(Color.LTGRAY);
        note.setPadding(0, dp(14), 0, dp(18));
        page.addView(note);

        Button choose = new Button(this);
        choose.setText("ভিডিও নির্বাচন");
        choose.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.setType("video/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(pick, PICK_INPUT);
        });
        page.addView(choose);

        startField = new EditText(this);
        startField.setSingleLine(true);
        startField.setText("0");
        startField.setHint("শুরুর সময় (সেকেন্ড)");
        startField.setTextColor(Color.WHITE);
        startField.setHintTextColor(Color.GRAY);
        page.addView(startField);

        endField = new EditText(this);
        endField.setSingleLine(true);
        endField.setHint("শেষের সময় (সেকেন্ড)");
        endField.setTextColor(Color.WHITE);
        endField.setHintTextColor(Color.GRAY);
        page.addView(endField);

        Button export = new Button(this);
        export.setText("কাট করা ভিডিও Export");
        export.setOnClickListener(v -> requestOutput());
        page.addView(export);

        status = new TextView(this);
        status.setText("প্রথমে একটি ভিডিও নির্বাচন করো।");
        status.setTextColor(Color.WHITE);
        status.setPadding(0, dp(18), 0, 0);
        page.addView(status);
        setContentView(page);
    }

    private void requestOutput() {
        if (inputUri == null) {
            status.setText("আগে ভিডিও নির্বাচন করো।");
            return;
        }
        try {
            double start = Double.parseDouble(startField.getText().toString().trim());
            double end = Double.parseDouble(endField.getText().toString().trim());
            if (start < 0 || end <= start) {
                status.setText("সময় ঠিক দাও: শেষের সময় শুরুর সময়ের চেয়ে বেশি হতে হবে।");
                return;
            }
        } catch (Exception e) {
            status.setText("শুরুর ও শেষের সময় সংখ্যায় লিখো।");
            return;
        }
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.setType("video/mp4");
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.putExtra(Intent.EXTRA_TITLE, "Mythrix_Cut.mp4");
        startActivityForResult(create, PICK_OUTPUT);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == PICK_INPUT) {
            inputUri = data.getData();
            try { getContentResolver().takePersistableUriPermission(inputUri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) {}
            status.setText("ভিডিও নির্বাচিত হয়েছে। শুরুর ও শেষের সময় দাও।");
        } else if (requestCode == PICK_OUTPUT) {
            Uri outputUri = data.getData();
            trimVideo(outputUri);
        }
    }

    private void trimVideo(Uri outputUri) {
        final long startUs;
        final long endUs;
        try {
            startUs = (long)(Double.parseDouble(startField.getText().toString().trim()) * 1_000_000d);
            endUs = (long)(Double.parseDouble(endField.getText().toString().trim()) * 1_000_000d);
        } catch (Exception e) {
            status.setText("সময় সঠিক নয়।");
            return;
        }
        status.setText("ভিডিও কাট হচ্ছে... অ্যাপ বন্ধ কোরো না।");
        new Thread(() -> {
            File temp = new File(getCacheDir(), "mythrix_cut_" + System.currentTimeMillis() + ".mp4");
            MediaExtractor extractor = new MediaExtractor();
            MediaMuxer muxer = null;
            boolean muxerStarted = false;
            try {
                extractor.setDataSource(this, inputUri, null);
                ArrayList<Integer> trackMap = new ArrayList<>();
                int trackCount = extractor.getTrackCount();
                int firstVideoTrack = -1;
                for (int i = 0; i < trackCount; i++) {
                    MediaFormat format = extractor.getTrackFormat(i);
                    String mime = format.getString(MediaFormat.KEY_MIME);
                    if (mime == null || (!mime.startsWith("video/") && !mime.startsWith("audio/"))) continue;
                    int dst = -1;
                    if (firstVideoTrack < 0 && mime.startsWith("video/")) firstVideoTrack = i;
                    if (muxer == null) muxer = new MediaMuxer(temp.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                    dst = muxer.addTrack(format);
                    trackMap.add(i);
                    extractor.selectTrack(i);
                }
                if (muxer == null || trackMap.isEmpty()) throw new Exception("এই ফাইলে সমর্থিত অডিও/ভিডিও ট্র্যাক নেই।");
                if (firstVideoTrack >= 0) {
                    MediaFormat vf = extractor.getTrackFormat(firstVideoTrack);
                    if (vf.containsKey(MediaFormat.KEY_ROTATION)) {
                        muxer.setOrientationHint(vf.getInteger(MediaFormat.KEY_ROTATION));
                    }
                }
                muxer.start();
                muxerStarted = true;
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                long actualStartUs = extractor.getSampleTime();
                if (actualStartUs < 0) throw new Exception("নির্বাচিত সময় থেকে ভিডিও ডেটা পাওয়া যায়নি।");
                ByteBuffer buffer = ByteBuffer.allocate(2 * 1024 * 1024);
                android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
                int written = 0;
                while (true) {
                    int sourceTrack = extractor.getSampleTrackIndex();
                    if (sourceTrack < 0) break;
                    long pts = extractor.getSampleTime();
                    if (pts < 0 || pts > endUs) break;
                    int destTrack = trackMap.indexOf(sourceTrack);
                    if (destTrack >= 0 && pts >= actualStartUs) {
                        buffer.clear();
                        int size = extractor.readSampleData(buffer, 0);
                        if (size < 0) break;
                        info.offset = 0;
                        info.size = size;
                        info.presentationTimeUs = pts - actualStartUs;
                        info.flags = extractor.getSampleFlags();
                        muxer.writeSampleData(destTrack, buffer, info);
                        written++;
                    }
                    if (!extractor.advance()) break;
                }
                if (written == 0) throw new Exception("এই সময়ের মধ্যে ভিডিও ডেটা পাওয়া যায়নি।");
                muxer.stop();
                muxerStarted = false;
                muxer.release();
                muxer = null;
                try (FileInputStream in = new FileInputStream(temp);
                     OutputStream out = getContentResolver().openOutputStream(outputUri, "w")) {
                    if (out == null) throw new Exception("Export ফাইল খোলা যায়নি।");
                    byte[] bytes = new byte[64 * 1024];
                    int count;
                    while ((count = in.read(bytes)) != -1) out.write(bytes, 0, count);
                    out.flush();
                }
                runOnUiThread(() -> status.setText("Export সম্পন্ন! MP4 ফাইল সেভ হয়েছে।"));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Export হয়নি: " + e.getMessage()));
            } finally {
                try { extractor.release(); } catch (Exception ignored) {}
                if (muxer != null) {
                    try { if (muxerStarted) muxer.stop(); } catch (Exception ignored) {}
                    try { muxer.release(); } catch (Exception ignored) {}
                }
                if (temp.exists()) temp.delete();
            }
        }).start();
    }
}
