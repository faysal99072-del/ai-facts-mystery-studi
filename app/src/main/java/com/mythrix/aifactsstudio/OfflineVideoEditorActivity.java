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
    private static final int PICK_MERGE_INPUT = 203;
    private static final int PICK_MERGE_OUTPUT = 204;
    private Uri inputUri;
    private final ArrayList<Uri> mergeUris = new ArrayList<>();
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

        Button chooseMerge = new Button(this);
        chooseMerge.setText("একাধিক ক্লিপ নির্বাচন করে Merge");
        chooseMerge.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.setType("video/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(pick, PICK_MERGE_INPUT);
        });
        page.addView(chooseMerge);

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

        Button merge = new Button(this);
        merge.setText("নির্বাচিত ক্লিপগুলো Merge করে Export");
        merge.setOnClickListener(v -> requestMergeOutput());
        page.addView(merge);

        status = new TextView(this);
        status.setText("প্রথমে একটি ভিডিও নির্বাচন করো।");
        status.setTextColor(Color.WHITE);
        status.setPadding(0, dp(18), 0, 0);
        page.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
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
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == PICK_MERGE_INPUT) {
            mergeUris.clear();
            if (data.getClipData() != null) {
                android.content.ClipData clips = data.getClipData();
                for (int i = 0; i < clips.getItemCount(); i++) {
                    Uri uri = clips.getItemAt(i).getUri();
                    mergeUris.add(uri);
                    try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                    catch (Exception ignored) {}
                }
            } else if (data.getData() != null) {
                Uri uri = data.getData();
                mergeUris.add(uri);
                try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                catch (Exception ignored) {}
            }
            status.setText(mergeUris.size() + "টি ক্লিপ নির্বাচন হয়েছে। অন্তত ২টি ক্লিপ লাগবে।");
            return;
        }
        if (data.getData() == null) return;
        if (requestCode == PICK_INPUT) {
            inputUri = data.getData();
            try { getContentResolver().takePersistableUriPermission(inputUri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) {}
            status.setText("ভিডিও নির্বাচিত হয়েছে। শুরুর ও শেষের সময় দাও।");
        } else if (requestCode == PICK_OUTPUT) {
            Uri outputUri = data.getData();
            trimVideo(outputUri);
        } else if (requestCode == PICK_MERGE_OUTPUT) {
            mergeVideos(data.getData());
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
    private void requestMergeOutput() {
        if (mergeUris.size() < 2) {
            status.setText("Merge করতে অন্তত ২টি ভিডিও নির্বাচন করো।");
            return;
        }
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.setType("video/mp4");
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.putExtra(Intent.EXTRA_TITLE, "Mythrix_Merged.mp4");
        startActivityForResult(create, PICK_MERGE_OUTPUT);
    }

    private boolean formatsMatch(MediaFormat a, MediaFormat b) {
        String mimeA = a.getString(MediaFormat.KEY_MIME);
        String mimeB = b.getString(MediaFormat.KEY_MIME);
        if (mimeA == null || !mimeA.equals(mimeB)) return false;
        String[] keys = {MediaFormat.KEY_WIDTH, MediaFormat.KEY_HEIGHT,
                MediaFormat.KEY_SAMPLE_RATE, MediaFormat.KEY_CHANNEL_COUNT,
                MediaFormat.KEY_PROFILE, MediaFormat.KEY_LEVEL};
        for (String key : keys) {
            if (a.containsKey(key) != b.containsKey(key)) return false;
            if (a.containsKey(key) && a.getInteger(key) != b.getInteger(key)) return false;
        }
        for (int i = 0; i < 4; i++) {
            String key = "csd-" + i;
            if (a.containsKey(key) != b.containsKey(key)) return false;
            if (a.containsKey(key)) {
                ByteBuffer ba = a.getByteBuffer(key).duplicate();
                ByteBuffer bb = b.getByteBuffer(key).duplicate();
                if (!ba.equals(bb)) return false;
            }
        }
        return true;
    }

    private void mergeVideos(Uri outputUri) {
        status.setText("ক্লিপগুলো যাচাই ও Merge হচ্ছে... অ্যাপ বন্ধ কোরো না।");
        new Thread(() -> {
            File temp = new File(getCacheDir(), "mythrix_merge_" + System.currentTimeMillis() + ".mp4");
            MediaMuxer muxer = null;
            boolean muxerStarted = false;
            ArrayList<MediaFormat> referenceFormats = new ArrayList<>();
            long offsetUs = 0;
            int totalWritten = 0;
            try {
                for (int clipIndex = 0; clipIndex < mergeUris.size(); clipIndex++) {
                    MediaExtractor extractor = new MediaExtractor();
                    try {
                        extractor.setDataSource(this, mergeUris.get(clipIndex), null);
                        ArrayList<Integer> sourceTracks = new ArrayList<>();
                        ArrayList<MediaFormat> clipFormats = new ArrayList<>();
                        long clipDurationUs = 0;
                        boolean hasVideo = false;
                        for (int i = 0; i < extractor.getTrackCount(); i++) {
                            MediaFormat format = extractor.getTrackFormat(i);
                            String mime = format.getString(MediaFormat.KEY_MIME);
                            if (mime == null || (!mime.startsWith("video/") && !mime.startsWith("audio/"))) continue;
                            if (mime.startsWith("video/")) hasVideo = true;
                            if (!format.containsKey(MediaFormat.KEY_DURATION)) {
                                throw new Exception("একটি ক্লিপের duration পড়া যায়নি।");
                            }
                            clipDurationUs = Math.max(clipDurationUs, format.getLong(MediaFormat.KEY_DURATION));
                            sourceTracks.add(i);
                            clipFormats.add(format);
                        }
                        if (clipFormats.isEmpty() || !hasVideo) {
                            throw new Exception("প্রতিটি ক্লিপে অন্তত একটি ভিডিও ট্র্যাক থাকতে হবে।");
                        }
                        if (clipIndex == 0) {
                            muxer = new MediaMuxer(temp.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                            for (MediaFormat format : clipFormats) muxer.addTrack(format);
                            MediaFormat videoFormat = null;
                            for (MediaFormat format : clipFormats) {
                                if (format.getString(MediaFormat.KEY_MIME).startsWith("video/")) {
                                    videoFormat = format;
                                    break;
                                }
                            }
                            if (videoFormat != null && videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                                muxer.setOrientationHint(videoFormat.getInteger(MediaFormat.KEY_ROTATION));
                            }
                            referenceFormats.addAll(clipFormats);
                            muxer.start();
                            muxerStarted = true;
                        } else {
                            if (clipFormats.size() != referenceFormats.size()) {
                                throw new Exception("ক্লিপগুলোর অডিও/ভিডিও ট্র্যাক সংখ্যা এক নয়। একই সেটিংসে Export করা ক্লিপ ব্যবহার করো।");
                            }
                            for (int i = 0; i < clipFormats.size(); i++) {
                                if (!formatsMatch(referenceFormats.get(i), clipFormats.get(i))) {
                                    throw new Exception("ক্লিপগুলোর codec বা resolution আলাদা। একই resolution ও codec-এর MP4 ব্যবহার করো।");
                                }
                            }
                        }
                        for (int track : sourceTracks) extractor.selectTrack(track);
                        extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                        ByteBuffer buffer = ByteBuffer.allocate(4 * 1024 * 1024);
                        android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
                        while (true) {
                            int sourceTrack = extractor.getSampleTrackIndex();
                            if (sourceTrack < 0) break;
                            long pts = extractor.getSampleTime();
                            if (pts < 0) break;
                            int destTrack = sourceTracks.indexOf(sourceTrack);
                            buffer.clear();
                            int size = extractor.readSampleData(buffer, 0);
                            if (size < 0) break;
                            info.offset = 0;
                            info.size = size;
                            info.presentationTimeUs = pts + offsetUs;
                            info.flags = extractor.getSampleFlags();
                            muxer.writeSampleData(destTrack, buffer, info);
                            totalWritten++;
                            if (!extractor.advance()) break;
                        }
                        offsetUs += clipDurationUs;
                    } finally {
                        extractor.release();
                    }
                }
                if (totalWritten == 0) throw new Exception("কোনো ভিডিও ডেটা পাওয়া যায়নি।");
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
                runOnUiThread(() -> status.setText("Merge সম্পন্ন! MP4 ফাইল সেভ হয়েছে।"));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Merge হয়নি: " + e.getMessage()));
            } finally {
                if (muxer != null) {
                    try { if (muxerStarted) muxer.stop(); } catch (Exception ignored) {}
                    try { muxer.release(); } catch (Exception ignored) {}
                }
                if (temp.exists()) temp.delete();
            }
        }).start();
    }

}
