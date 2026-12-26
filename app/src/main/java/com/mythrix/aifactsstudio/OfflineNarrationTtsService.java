package com.mythrix.aifactsstudio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

/** Foreground service that synthesizes long scripts in safe-sized chunks and joins WAV audio. */
public class OfflineNarrationTtsService extends Service {
    public static final String ACTION_START = "com.mythrix.aifactsstudio.TTS_START";
    public static final String ACTION_CANCEL = "com.mythrix.aifactsstudio.TTS_CANCEL";
    public static final String ACTION_PAUSE = "com.mythrix.aifactsstudio.TTS_PAUSE";
    public static final String ACTION_RESUME = "com.mythrix.aifactsstudio.TTS_RESUME";
    public static final String ACTION_STATE = "com.mythrix.aifactsstudio.TTS_STATE";
    public static final String ACTION_PROGRESS = "com.mythrix.aifactsstudio.TTS_PROGRESS";
    public static final String ACTION_DONE = "com.mythrix.aifactsstudio.TTS_DONE";
    public static final String ACTION_ERROR = "com.mythrix.aifactsstudio.TTS_ERROR";
    public static final String ACTION_CANCELLED = "com.mythrix.aifactsstudio.TTS_CANCELLED";
    private static final String CHANNEL_ID = "mythrix_tts_channel";
    private static final int NOTIFICATION_ID = 7401;
    static final String PREFS = "mythrix_tts_state";

    private TextToSpeech tts;
    private final ArrayList<String> chunks = new ArrayList<>();
    private final ArrayList<File> partFiles = new ArrayList<>();
    private int current = 0;
    private long totalChars = 0L;
    private long completedChars = 0L;
    private boolean cancelled = false;
    private boolean initialized = false;
    private boolean pauseRequested = false;
    private boolean paused = false;
    private boolean synthesisInFlight = false;
    private float speechRate = 1.0f;
    private float speechPitch = 1.0f;
    private File outputFile;
    private PowerManager.WakeLock wakeLock;

    @Override public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_PAUSE.equals(intent.getAction())) { pauseWork(); return START_NOT_STICKY; }
        if (intent != null && ACTION_RESUME.equals(intent.getAction())) { resumeWork(); return START_NOT_STICKY; }
        if (intent != null && ACTION_CANCEL.equals(intent.getAction())) {
            cancelWork();
            return START_NOT_STICKY;
        }
        if (intent == null || !ACTION_START.equals(intent.getAction())) return START_NOT_STICKY;
        if (tts != null) {
            sendTransientError("আগের TTS কাজটি এখনো চলছে। আগে সেটি শেষ বা বন্ধ করো।");
            return START_NOT_STICKY;
        }
        String script = intent.getStringExtra("script");
        if (script == null || script.trim().isEmpty()) {
            sendError("স্ক্রিপ্ট খালি।");
            stopSelf();
            return START_NOT_STICKY;
        }
        speechRate = intent.getBooleanExtra("fast", false) ? 1.05f : 1.0f;
        speechPitch = Math.max(0.70f, Math.min(1.30f, intent.getFloatExtra("pitch", 1.0f)));
        cancelled = false;
        paused = false;
        pauseRequested = false;
        synthesisInFlight = false;
        current = 0;
        totalChars = 0L;
        completedChars = 0L;
        chunks.clear();
        partFiles.clear();
        String cleanScript = normalizeForSpeech(script.trim(), intent.getStringExtra("locale_tag"));
        if (cleanScript.isEmpty()) {
            sendError("পরিষ্কার narration text পাওয়া যায়নি। শুধু গল্পের narration পাঠাও।");
            stopSelf();
            return START_NOT_STICKY;
        }
        splitIntoChunks(cleanScript);
        restoreCompletedChunks(cleanScript);
        for (String chunk : chunks) totalChars += chunk.length();
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", "running").putInt("processId", android.os.Process.myPid())
            .putLong("startedAt", System.currentTimeMillis())
            .putInt("percent", getPercent()).putInt("done", current).putInt("total", chunks.size())
            .putString("scriptHash", String.valueOf(cleanScript.hashCode()))
            .putString("chunksJson", chunksToJson())
            .putString("outputFile", "").putString("message", current > 0 ? "আগের TTS কাজ থেকে Resume হচ্ছে..." : "TTS তৈরি হচ্ছে...").commit();
        startForeground(NOTIFICATION_ID, buildNotification("TTS শুরু হচ্ছে...", 0));
        PowerManager power = (PowerManager)getSystemService(POWER_SERVICE);
        if (power != null) {
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Mythrix:TTS");
            wakeLock.acquire(6L * 60L * 60L * 1000L);
        }
        tts = new TextToSpeech(this, result -> {
            if (cancelled) return;
            if (result != TextToSpeech.SUCCESS) {
                sendError("ফোনের Text-to-Speech engine চালু হয়নি।");
                finishService();
                return;
            }
            String requestedTag = intent.getStringExtra("locale_tag");
            if (requestedTag == null || requestedTag.trim().isEmpty()) requestedTag = "hi-IN";
            Locale requestedLocale = Locale.forLanguageTag(requestedTag);
            int language = tts.setLanguage(requestedLocale);
            if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                sendError("নির্বাচিত ভাষার TTS voice এই ফোনে নেই। Android Text-to-Speech settings থেকে voice data install করো।");
                finishService();
                return;
            }
            android.speech.tts.Voice offlineVoice = null;
            String requestedVoiceName = intent.getStringExtra("voice_name");
            java.util.Set<android.speech.tts.Voice> voices = tts.getVoices();
            if (voices != null) {
                for (android.speech.tts.Voice voice : voices) {
                    if (voice == null || voice.isNetworkConnectionRequired()) continue;
                    Locale voiceLocale = voice.getLocale();
                    if (voiceLocale == null || !voiceLocale.getLanguage().equals(requestedLocale.getLanguage())) continue;
                    if (requestedVoiceName != null && !requestedVoiceName.trim().isEmpty()) {
                        if (requestedVoiceName.equals(voice.getName())) { offlineVoice = voice; break; }
                    } else if (offlineVoice == null ||
                            requestedLocale.getCountry().equalsIgnoreCase(voiceLocale.getCountry())) {
                        offlineVoice = voice;
                        if (requestedLocale.getCountry().equalsIgnoreCase(voiceLocale.getCountry())) break;
                    }
                }
            }
            if (offlineVoice == null) {
                sendError("এই ভাষার Offline voice পাওয়া যায়নি। ফোনের Text-to-Speech settings-এ গিয়ে offline voice data install করো; network voice ব্যবহার করা হবে না।");
                finishService();
                return;
            }
            int voiceResult = tts.setVoice(offlineVoice);
            if (voiceResult == TextToSpeech.ERROR) {
                sendError("Offline voice চালু করা যায়নি। অন্য installed offline voice বেছে নাও।");
                finishService();
                return;
            }
            initialized = true;
            tts.setSpeechRate(speechRate);
            tts.setPitch(speechPitch);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String utteranceId) { }
                @Override public void onDone(String utteranceId) {
                    if (cancelled) return;
                    synthesisInFlight = false;
                    if (current < chunks.size()) completedChars += chunks.get(current).length();
                    current++;
                    persistChunkCheckpoint();
                    broadcastProgress();
                    if (pauseRequested) {
                        paused = true;
                        pauseRequested = false;
                        savePausedState();
                        updateNotification("TTS বিরতিতে আছে", getPercent());
                        sendState("paused", "বর্তমান অংশ শেষ। TTS বিরতিতে আছে।");
                        return;
                    }
                    synthesizeNext();
                }
                @Override public void onError(String utteranceId) {
                    synthesisInFlight = false;
                    if (!cancelled) {
                        sendError("একটি অংশের ভয়েস তৈরি হয়নি। ফোনের TTS voice বা storage পরীক্ষা করো।");
                        finishService();
                    }
                }
            });
            synthesizeNext();
        });
        return START_NOT_STICKY;
    }

    /** Conservative speech cleanup; never attempts unreliable Roman-Hindi transliteration. */
    private String normalizeForSpeech(String input, String localeTag) {
        if (input == null) return "";
        String text = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFC);
        text = text.replace(String.valueOf((char)0xFEFF), "")
            .replace(String.valueOf((char)0x200B), "")
            .replace(String.valueOf((char)0x200C), "")
            .replace(String.valueOf((char)0x200D), "")
            .replace("\r", "\n");
        text = text.replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "")
            .replaceAll("(?m)^\\s*[-*•]+\\s+", "")
            .replace("**", "").replace("__", "");
        // Remove only common production directions, not ordinary explanatory parentheses.
        text = text.replaceAll("(?i)\\[(?:pause|music|background music|sound effect|sfx|visual|scene direction)[^\\]]*\\]", " ");
        text = text.replaceAll("[“”]", "\"").replace("’", "'").replace("‘", "'");
        text = text.replaceAll("[ \\t]+", " ");
        text = text.replaceAll(" *([,;:!?।]) *", "$1 ");
        text = text.replaceAll(" *([.!?।])(?:[.!?।])+", "$1");
        text = text.replaceAll(" *— *", " — ");
        text = text.replaceAll("\\n{3,}", "\n\n").trim();
        text = text.replaceAll("(?m)^\\s*[-–—]+\\s*$", "");
        return text.trim();
    }

    private void splitIntoChunks(String text) {
        int limit = Math.max(500, Math.min(3500, TextToSpeech.getMaxSpeechInputLength() - 200));
        String[] sentences = text.split("(?<=[.!?।])\\s+|\\n+");
        StringBuilder part = new StringBuilder();
        for (String sentence : sentences) {
            String s = sentence.trim();
            if (s.isEmpty()) continue;
            if (s.length() > limit) {
                if (part.length() > 0) {
                    chunks.add(part.toString());
                    part.setLength(0);
                }
                StringBuilder words = new StringBuilder();
                for (String word : s.split("\\s+")) {
                    if (word.length() > limit) {
                        if (words.length() > 0) {
                            chunks.add(words.toString());
                            words.setLength(0);
                        }
                        addOversizedToken(word, limit);
                        continue;
                    }
                    if (words.length() > 0 && words.length() + word.length() + 1 > limit) {
                        chunks.add(words.toString());
                        words.setLength(0);
                    }
                    if (words.length() > 0) words.append(' ');
                    words.append(word);
                }
                if (words.length() > 0) chunks.add(words.toString());
            } else {
                if (part.length() > 0 && part.length() + s.length() + 1 > limit) {
                    chunks.add(part.toString());
                    part.setLength(0);
                }
                if (part.length() > 0) part.append(' ');
                part.append(s);
            }
        }
        if (part.length() > 0) chunks.add(part.toString());
    }

    private void addOversizedToken(String token, int limit) {
        StringBuilder segment = new StringBuilder();
        for (int offset = 0; offset < token.length();) {
            int codePoint = token.codePointAt(offset);
            int charCount = Character.charCount(codePoint);
            if (segment.length() > 0 && segment.length() + charCount > limit) {
                chunks.add(segment.toString());
                segment.setLength(0);
            }
            segment.appendCodePoint(codePoint);
            offset += charCount;
        }
        if (segment.length() > 0) chunks.add(segment.toString());
    }

    private void synthesizeNext() {
        if (cancelled || paused) return;
        if (current >= chunks.size()) {
            try {
                File narrationDir = new File(getFilesDir(), "narration");
                if (!narrationDir.exists() && !narrationDir.mkdirs()) {
                    throw new Exception("স্থায়ী audio folder তৈরি করা যায়নি");
                }
                outputFile = new File(narrationDir, "mythrix_narration_" + System.currentTimeMillis() + ".wav");
                mergeWavFiles(partFiles, outputFile);
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("state", "completed").putInt("percent", 100)
                    .putInt("done", chunks.size()).putInt("total", chunks.size())
                    .putString("outputFile", outputFile.getAbsolutePath())
                    .putString("message", "TTS তৈরি সম্পন্ন").commit();
                Intent done = new Intent(ACTION_DONE);
                done.setPackage(getPackageName());
                done.putExtra("file", outputFile.getAbsolutePath());
                sendBroadcast(done);
                cleanupPartFiles();
                showFinishedNotification();
            } catch (Exception e) {
                sendError("WAV ফাইল একত্র করা যায়নি: " + e.getMessage());
            }
            finishService();
            return;
        }
        File tempDir = new File(getFilesDir(), "narration_temp");
        if (!tempDir.exists() && !tempDir.mkdirs()) {
            sendError("TTS recovery folder তৈরি করা যায়নি।");
            finishService();
            return;
        }
        File part = new File(tempDir, "mythrix_tts_part_" + current + ".wav");
        if (part.exists()) part.delete();
        if (partFiles.size() == current) partFiles.add(part);
        else if (partFiles.size() > current) partFiles.set(current, part);
        synthesisInFlight = true;
        int result = tts.synthesizeToFile(chunks.get(current), null, part, "MYTHRIX_PART_" + current);
        if (result == TextToSpeech.ERROR) {
            synthesisInFlight = false;
            sendError("TTS অংশ " + (current + 1) + " শুরু করা যায়নি।");
            finishService();
        } else {
            updateNotification("TTS তৈরি হচ্ছে: " + (current + 1) + "/" + chunks.size(), getPercent());
            broadcastProgress();
        }
    }

    private void pauseWork() {
        if (tts == null || cancelled || paused) return;
        if (synthesisInFlight) {
            pauseRequested = true;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("message", "বর্তমান অংশ শেষ হলে TTS বিরতি নেবে।").apply();
            sendState("pause_pending", "বর্তমান অংশ শেষ হলে TTS বিরতি নেবে।");
        } else {
            paused = true;
            savePausedState();
            updateNotification("TTS বিরতিতে আছে", getPercent());
            sendState("paused", "TTS বিরতিতে আছে। Resume চাপলে আবার শুরু হবে।");
        }
    }

    private void resumeWork() {
        if (tts == null || cancelled || !paused) return;
        paused = false;
        pauseRequested = false;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", "running").putString("message", "TTS আবার শুরু হয়েছে।").apply();
        sendState("running", "TTS আবার শুরু হয়েছে।");
        synthesizeNext();
    }

    private void savePausedState() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", "paused").putInt("percent", getPercent())
            .putInt("done", current).putInt("total", chunks.size())
            .putString("message", "TTS বিরতিতে আছে।").apply();
    }

    private void sendState(String state, String message) {
        Intent update = new Intent(ACTION_STATE);
        update.setPackage(getPackageName());
        update.putExtra("state", state);
        update.putExtra("message", message);
        update.putExtra("percent", getPercent());
        update.putExtra("done", current);
        update.putExtra("total", chunks.size());
        sendBroadcast(update);
    }

    private int getPercent() {
        if (totalChars <= 0L) return 0;
        return Math.min(99, (int)(completedChars * 100.0 / totalChars));
    }

    private void broadcastProgress() {
        int percent = getPercent();
        Intent update = new Intent(ACTION_PROGRESS);
        update.setPackage(getPackageName());
        update.putExtra("percent", percent);
        update.putExtra("done", current);
        update.putExtra("total", chunks.size());
        sendBroadcast(update);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", "running").putInt("percent", percent)
            .putInt("done", current).putInt("total", chunks.size())
            .putString("message", "TTS তৈরি হচ্ছে...").apply();
        updateNotification("TTS তৈরি হচ্ছে: " + current + "/" + chunks.size(), percent);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Mythrix TTS", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Background narration generation progress");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private PendingIntent createOpenPendingIntent() {
        Intent open = new Intent(this, OfflineNarrationExportActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(this, 7402, open, flags);
    }

    private Notification buildNotification(String text, int percent) {
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        builder.setContentTitle("Mythrix — Offline TTS")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(createOpenPendingIntent())
            .setOngoing(percent < 100)
            .setProgress(100, percent, false);
        return builder.build();
    }

    private void updateNotification(String text, int percent) {
        NotificationManager manager = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification(text, percent));
    }


    private void showFinishedNotification() {
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        builder.setContentTitle("Mythrix — TTS সম্পন্ন")
            .setContentText("তোমার narration WAV তৈরি হয়েছে। অ্যাপে ফিরে Export করো।")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(createOpenPendingIntent())
            .setAutoCancel(true)
            .setOngoing(false);
        NotificationManager manager = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID + 1, builder.build());
    }

    private void sendTransientError(String message) {
        updateNotification(message, getPercent());
    }

    private String chunksToJson() {
        org.json.JSONArray array = new org.json.JSONArray();
        for (String chunk : chunks) array.put(chunk);
        return array.toString();
    }

    private void restoreCompletedChunks(String script) {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String oldState = prefs.getString("state", "");
        String oldHash = prefs.getString("scriptHash", "");
        if (!String.valueOf(script.hashCode()).equals(oldHash) ||
                !("running".equals(oldState) || "paused".equals(oldState) || "failed".equals(oldState))) return;
        try {
            org.json.JSONArray saved = new org.json.JSONArray(prefs.getString("chunksJson", "[]"));
            if (saved.length() != chunks.size()) return;
            for (int i = 0; i < chunks.size(); i++) if (!chunks.get(i).equals(saved.getString(i))) return;
            int requestedDone = Math.max(0, Math.min(chunks.size(), prefs.getInt("done", 0)));
            File tempDir = new File(getFilesDir(), "narration_temp");
            for (int i = 0; i < requestedDone; i++) {
                File part = new File(tempDir, "mythrix_tts_part_" + i + ".wav");
                if (!part.isFile() || part.length() < 44L) break;
                partFiles.add(part);
                completedChars += chunks.get(i).length();
                current++;
            }
            for (int i = current; i < requestedDone; i++) {
                File stale = new File(tempDir, "mythrix_tts_part_" + i + ".wav");
                if (stale.exists()) stale.delete();
            }
        } catch (Exception ignored) { current = 0; completedChars = 0L; partFiles.clear(); }
    }

    private void persistChunkCheckpoint() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", "running").putInt("done", current)
            .putInt("total", chunks.size()).putInt("percent", getPercent())
            .putString("chunksJson", chunksToJson())
            .putString("message", "TTS recovery checkpoint সংরক্ষিত।").commit();
    }
    private void cleanupPartFiles() {
        for (File file : partFiles) {
            if (file != null && file.exists()) file.delete();
        }
        partFiles.clear();
    }

    private void sendError(String message) {
        // Keep completed chunk files so the next run can resume after a failure.
        Intent error = new Intent(ACTION_ERROR);
        error.setPackage(getPackageName());
        error.putExtra("message", message);
        sendBroadcast(error);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", "failed").putInt("percent", getPercent())
            .putString("message", message).apply();
    }

    private void cancelWork() {
        cancelled = true;
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) { }
        }
        cleanupPartFiles();
        String message = "ব্যবহারকারী TTS বন্ধ করেছেন।";
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", "cancelled").putString("message", message).apply();
        Intent cancelledIntent = new Intent(ACTION_CANCELLED);
        cancelledIntent.setPackage(getPackageName());
        cancelledIntent.putExtra("message", message);
        sendBroadcast(cancelledIntent);
        finishService();
    }

    private void finishService() {
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) { }
            tts.shutdown();
            tts = null;
        }
        initialized = false;
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        wakeLock = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        stopSelf();
    }

    private int findDataOffset(RandomAccessFile file) throws Exception {
        file.seek(12);
        while (file.getFilePointer() + 8 <= file.length()) {
            byte[] id = new byte[4];
            file.readFully(id);
            long size = readUInt32(file);
            String name = new String(id, "US-ASCII");
            if ("data".equals(name)) return (int)file.getFilePointer();
            long next = file.getFilePointer() + size + (size & 1L);
            if (next > file.length()) break;
            file.seek(next);
        }
        throw new Exception("WAV data section পাওয়া যায়নি");
    }

    private byte[] readFormatChunk(RandomAccessFile file) throws Exception {
        file.seek(12);
        while (file.getFilePointer() + 8 <= file.length()) {
            byte[] id = new byte[4];
            file.readFully(id);
            long size = readUInt32(file);
            String name = new String(id, "US-ASCII");
            if ("fmt ".equals(name)) {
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

    private void validateWavContainer(RandomAccessFile file) throws Exception {
        if (file.length() < 44L) throw new Exception("WAV ফাইল খুব ছোট বা অসম্পূর্ণ");
        file.seek(0);
        byte[] riff = new byte[4];
        byte[] wave = new byte[4];
        file.readFully(riff);
        readUInt32(file);
        file.readFully(wave);
        if (!"RIFF".equals(new String(riff, "US-ASCII"))
                || !"WAVE".equals(new String(wave, "US-ASCII"))) {
            throw new Exception("সঠিক RIFF/WAVE ফাইল নয়");
        }
    }

    private long readUInt32(RandomAccessFile file) throws Exception {
        long a = file.readUnsignedByte();
        long b = file.readUnsignedByte();
        long c = file.readUnsignedByte();
        long d = file.readUnsignedByte();
        return a | (b << 8) | (c << 16) | (d << 24);
    }

    private void writeUInt32(RandomAccessFile file, long value) throws Exception {
        file.write((int)(value & 255));
        file.write((int)((value >> 8) & 255));
        file.write((int)((value >> 16) & 255));
        file.write((int)((value >> 24) & 255));
    }

    private void mergeWavFiles(ArrayList<File> files, File output) throws Exception {
        if (files.isEmpty()) throw new Exception("কোনো অডিও অংশ তৈরি হয়নি");
        long totalData = 0L;
        int dataOffset;
        try {
            try (RandomAccessFile first = new RandomAccessFile(files.get(0), "r")) {
                validateWavContainer(first);
                byte[] expectedFormat = readFormatChunk(first);
                if (expectedFormat.length < 14) throw new Exception("WAV format chunk অসম্পূর্ণ");
                int blockAlign = (expectedFormat[12] & 255) | ((expectedFormat[13] & 255) << 8);
                if (blockAlign <= 0) throw new Exception("WAV audio block alignment সঠিক নয়");
                dataOffset = findDataOffset(first);
                if (dataOffset < 12 || dataOffset > first.length()) {
                    throw new Exception("প্রথম WAV ফাইলের header সঠিক নয়");
                }
                byte[] header = new byte[dataOffset];
                first.seek(0);
                first.readFully(header);
                try (FileOutputStream out = new FileOutputStream(output)) {
                    out.write(header);
                    byte[] buffer = new byte[16384];
                    for (File part : files) {
                        if (part == null || !part.isFile() || part.length() == 0) {
                            throw new Exception("একটি WAV অংশ পাওয়া যায়নি বা খালি");
                        }
                        try (RandomAccessFile input = new RandomAccessFile(part, "r")) {
                            validateWavContainer(input);
                            byte[] actualFormat = readFormatChunk(input);
                            if (!Arrays.equals(expectedFormat, actualFormat)) {
                                throw new Exception("WAV অংশগুলোর audio format এক নয়; ফাইল একত্র করা বন্ধ করা হয়েছে");
                            }
                            int offset = findDataOffset(input);
                            if (offset < 4 || offset > input.length()) {
                                throw new Exception("WAV data offset সঠিক নয়");
                            }
                            input.seek(offset - 4);
                            long dataSize = readUInt32(input);
                            if (dataSize == 0L || dataSize > input.length() - offset
                                    || dataSize % blockAlign != 0L) {
                                throw new Exception("WAV audio data অসম্পূর্ণ বা ভুল দৈর্ঘ্যের");
                            }
                            if (totalData > 0xFFFFFFFFL - dataSize) {
                                throw new Exception("WAV ফাইলের audio data সীমা ছাড়িয়ে গেছে");
                            }
                            totalData += dataSize;
                            input.seek(offset);
                            long remaining = dataSize;
                            while (remaining > 0) {
                                int count = input.read(buffer, 0, (int)Math.min(buffer.length, remaining));
                                if (count <= 0) throw new Exception("WAV অংশ অসম্পূর্ণ");
                                out.write(buffer, 0, count);
                                remaining -= count;
                            }
                        }
                    }
                    // RIFF chunks are word-aligned; pad the single merged data chunk if needed.
                    if ((totalData & 1L) != 0L) out.write(0);
                    out.flush();
                }
            }
            try (RandomAccessFile merged = new RandomAccessFile(output, "rw")) {
                long riffSize = output.length() - 8L;
                if (riffSize < 36L || riffSize > 0xFFFFFFFFL || totalData > 0xFFFFFFFFL) {
                    throw new Exception("চূড়ান্ত WAV ফাইলের আকার সমর্থিত সীমার বাইরে");
                }
                merged.seek(4);
                writeUInt32(merged, riffSize);
                merged.seek(dataOffset - 4);
                writeUInt32(merged, totalData);
                validateWavContainer(merged);
                if (merged.length() != riffSize + 8L) {
                    throw new Exception("চূড়ান্ত WAV ফাইল যাচাই করা যায়নি");
                }
            }
        } catch (Exception e) {
            if (output.exists()) output.delete();
            throw e;
        }
        for (File part : files) if (part.exists()) part.delete();
    }

    @Override public void onDestroy() {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if ("running".equals(prefs.getString("state", "idle"))) {
            // Preserve completed WAV chunks and their checkpoint. A later ACTION_START
            // with the same normalized script can validate and reuse these files.
            sendError("TTS service অপ্রত্যাশিতভাবে বন্ধ হয়েছে। সংরক্ষিত অংশ থেকে আবার শুরু করা যাবে।");
        }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        wakeLock = null;
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) { }
            tts.shutdown();
            tts = null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
