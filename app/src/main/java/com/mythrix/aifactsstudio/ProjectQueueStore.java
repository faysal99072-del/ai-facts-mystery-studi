package com.mythrix.aifactsstudio;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Durable app-private project queue metadata with atomic JSON replacement. */
public final class ProjectQueueStore {
    private static final String FILE_NAME = "mythrix_production_queue.json";
    private static final int VERSION = 1;
    private ProjectQueueStore() { }

    private static File file(Context c) { return new File(c.getFilesDir(), FILE_NAME); }

    public static synchronized JSONArray list(Context c) throws Exception {
        File f = file(c);
        if (!f.exists()) return new JSONArray();
        byte[] data = new byte[(int)Math.min(f.length(), 4L * 1024L * 1024L)];
        try (FileInputStream in = new FileInputStream(f)) {
            int offset = 0, n;
            while (offset < data.length && (n = in.read(data, offset, data.length - offset)) > 0) offset += n;
            if (offset != data.length) throw new Exception("Queue file could not be read completely.");
        }
        JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
        if (root.optInt("version", -1) != VERSION) throw new Exception("Unsupported queue file version.");
        return root.optJSONArray("projects") == null ? new JSONArray() : root.getJSONArray("projects");
    }

    private static synchronized void save(Context c, JSONArray projects) throws Exception {
        JSONObject root = new JSONObject().put("version", VERSION).put("updatedAt", System.currentTimeMillis()).put("projects", projects);
        File target = file(c);
        File temp = new File(c.getFilesDir(), FILE_NAME + ".tmp");
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream out = new FileOutputStream(temp)) { out.write(bytes); out.flush(); out.getFD().sync(); }
        if (target.exists() && !target.delete()) throw new Exception("Cannot replace old queue file.");
        if (!temp.renameTo(target)) throw new Exception("Cannot commit queue checkpoint.");
    }

    public static synchronized JSONObject create(Context c, String title) throws Exception {
        JSONArray projects = list(c);
        String id = "mx-" + System.currentTimeMillis();
        JSONObject p = new JSONObject();
        p.put("id", id).put("title", title).put("createdAt", System.currentTimeMillis())
         .put("updatedAt", System.currentTimeMillis()).put("state", "queued")
         .put("stage", "images").put("retryCount", 0).put("lastError", "")
         .put("imagesState", "pending").put("ttsState", "pending").put("exportState", "pending");
        projects.put(p); save(c, projects); return p;
    }

    public static synchronized void update(Context c, String id, String state, String stage, String error) throws Exception {
        JSONArray projects = list(c); boolean found = false;
        for (int i = 0; i < projects.length(); i++) {
            JSONObject p = projects.getJSONObject(i);
            if (!id.equals(p.optString("id"))) continue;
            if (state != null) p.put("state", state);
            if (stage != null) p.put("stage", stage);
            if (error != null) p.put("lastError", error);
            p.put("updatedAt", System.currentTimeMillis());
            if ("images".equals(stage) && "succeeded".equals(state)) p.put("imagesState", "succeeded");
            if ("tts".equals(stage) && "succeeded".equals(state)) p.put("ttsState", "succeeded");
            if ("export".equals(stage) && "succeeded".equals(state)) p.put("exportState", "succeeded");
            if ("failed".equals(state)) p.put("retryCount", p.optInt("retryCount") + 1);
            found = true; break;
        }
        if (!found) throw new Exception("Project not found in queue.");
        save(c, projects);
    }

    public static synchronized void retry(Context c, String id) throws Exception {
        JSONArray projects = list(c); boolean found = false;
        for (int i = 0; i < projects.length(); i++) {
            JSONObject p = projects.getJSONObject(i);
            if (!id.equals(p.optString("id"))) continue;
            String stage = p.optString("stage", "images");
            p.put("state", "queued").put("lastError", "").put("updatedAt", System.currentTimeMillis());
            if ("images".equals(stage)) p.put("imagesState", "pending");
            else if ("tts".equals(stage)) p.put("ttsState", "pending");
            else p.put("exportState", "pending");
            found = true; break;
        }
        if (!found) throw new Exception("Project not found in queue.");
        save(c, projects);
    }
}
