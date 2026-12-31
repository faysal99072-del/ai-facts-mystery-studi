package com.mythrix.aifactsstudio;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/** Multi-provider image generation. Runs on a worker thread; never call from the UI thread. */
public final class ImageGenerationClient {
    private ImageGenerationClient() {}

    public static File generate(Context context, String prompt) throws Exception {
        if (prompt == null || prompt.trim().isEmpty()) throw new Exception("Image prompt is empty.");
        SharedPreferences prefs = context.getSharedPreferences("mythrix_ai_settings", Context.MODE_PRIVATE);
        String primary = prefs.getString("image_primary", "gemini");
        boolean fallback = prefs.getBoolean("image_auto_fallback", false);
        Exception firstError;

        if ("huggingface".equalsIgnoreCase(primary)) {
            try { return generateHuggingFace(context, prompt); }
            catch (Exception e) {
                firstError = e;
                if (!fallback) throw e;
                try { return generateGemini(context, prompt); }
                catch (Exception second) { second.addSuppressed(firstError); throw second; }
            }
        } else {
            try { return generateGemini(context, prompt); }
            catch (Exception e) {
                firstError = e;
                if (!fallback) throw e;
                try { return generateHuggingFace(context, prompt); }
                catch (Exception second) { second.addSuppressed(firstError); throw second; }
            }
        }
    }

    private static File generateGemini(Context context, String prompt) throws Exception {
        String key = SecretStore.get(context, "gemini_key");
        if (key.trim().isEmpty()) throw new Exception("Gemini API key is missing.");
        SharedPreferences prefs = context.getSharedPreferences("mythrix_ai_settings", Context.MODE_PRIVATE);
        String model = prefs.getString("gemini_image_model", "gemini-2.5-flash-image");
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                + model + ":generateContent";
        JSONObject part = new JSONObject().put("text",
                "Create ONE 16:9 landscape composite image laid out as an exact 3-column by 2-row grid of SIX separate sequential manhwa/webtoon scene panels. Each panel must show a distinct consecutive story moment. Read panels left-to-right across the top row, then left-to-right across the bottom row. Show six different consecutive story moments, not four copies of one moment. Keep the same recurring characters identical across all panels: same face, hairstyle, age, clothing, colors, body proportions and accessories. Use clear straight panel boundaries and narrow dark gutters so each quadrant can be cropped separately. No captions, letters, logos, speech bubbles, watermarks, or panel numbers. Cinematic, detailed, professional manhwa art. " + prompt);
        JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
        JSONObject config = new JSONObject().put("responseModalities", new JSONArray().put("IMAGE"));
        JSONObject body = new JSONObject().put("contents", new JSONArray().put(content))
                .put("generationConfig", config);
        HttpURLConnection c = open(endpoint, "POST");
        c.setRequestProperty("x-goog-api-key", key);
        write(c, body.toString().getBytes(StandardCharsets.UTF_8), "application/json; charset=utf-8");
        byte[] response = readResponse(c);
        JSONObject json = new JSONObject(new String(response, StandardCharsets.UTF_8));
        JSONArray candidates = json.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) throw new Exception("Gemini returned no image candidate.");
        JSONArray parts = candidates.getJSONObject(0).getJSONObject("content").optJSONArray("parts");
        if (parts != null) {
            for (int i=0; i<parts.length(); i++) {
                JSONObject inline = parts.getJSONObject(i).optJSONObject("inlineData");
                if (inline == null) inline = parts.getJSONObject(i).optJSONObject("inline_data");
                if (inline != null) {
                    String data = inline.optString("data", "");
                    if (!data.isEmpty()) return save(context, android.util.Base64.decode(data, android.util.Base64.DEFAULT), "gemini");
                }
            }
        }
        throw new Exception("Gemini response contained no image data. Check model access and image quota.");
    }

    private static File generateHuggingFace(Context context, String prompt) throws Exception {
        String key = SecretStore.get(context, "hf_image_key");
        if (key.trim().isEmpty()) throw new Exception("Hugging Face token is missing.");
        SharedPreferences prefs = context.getSharedPreferences("mythrix_ai_settings", Context.MODE_PRIVATE);
        String model = prefs.getString("hf_image_model", "black-forest-labs/FLUX.1-schnell");
        String endpoint = "https://router.huggingface.co/hf-inference/models/" + model;
        JSONObject params = new JSONObject().put("width", 1024).put("height", 576);
        JSONObject body = new JSONObject().put("inputs",
                "Create ONE 16:9 landscape composite image laid out as an exact 3-column by 2-row grid of SIX separate sequential manhwa/webtoon scene panels. Each panel must show a distinct consecutive story moment. Read left-to-right across the top row, then left-to-right across the bottom row. Make all six panels different consecutive story moments. Keep recurring characters identical in face, hairstyle, age, clothing, colors, proportions and accessories. Add clear straight panel boundaries with narrow dark gutters for separate cropping. No text, captions, logos, speech bubbles, watermarks or panel numbers. Cinematic professional manhwa illustration. " + prompt)
                .put("parameters", params);
        HttpURLConnection c = open(endpoint, "POST");
        c.setRequestProperty("Authorization", "Bearer " + key);
        write(c, body.toString().getBytes(StandardCharsets.UTF_8), "application/json; charset=utf-8");
        byte[] bytes = readResponse(c);
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (bitmap == null) throw new Exception("Hugging Face returned a non-image response. Check model/provider access.");
        return save(context, bytes, "huggingface");
    }

    private static HttpURLConnection open(String endpoint, String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
        c.setRequestMethod(method); c.setConnectTimeout(25000); c.setReadTimeout(180000);
        c.setDoOutput(true); c.setRequestProperty("Accept", "image/png, image/jpeg, application/json");
        return c;
    }

    private static void write(HttpURLConnection c, byte[] body, String contentType) throws Exception {
        c.setRequestProperty("Content-Type", contentType);
        try (OutputStream out = c.getOutputStream()) { out.write(body); }
    }

    private static byte[] readResponse(HttpURLConnection c) throws Exception {
        int code = c.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (stream != null) {
            byte[] buf = new byte[8192]; int n;
            while ((n = stream.read(buf)) != -1) out.write(buf, 0, n);
            stream.close();
        }
        byte[] bytes = out.toByteArray();
        if (code < 200 || code >= 300) {
            String message = new String(bytes, StandardCharsets.UTF_8);
            c.disconnect();
            throw new Exception("Image API HTTP " + code + ": " + message);
        }
        c.disconnect();
        return bytes;
    }

    private static File save(Context context, byte[] bytes, String provider) throws Exception {
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (bitmap == null) throw new Exception(provider + " returned invalid image data.");
        File dir = new File(context.getFilesDir(), "generated_images");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("Cannot create image output folder.");
        File file = new File(dir, provider + "_" + System.currentTimeMillis() + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.flush();
        } finally { bitmap.recycle(); }
        return file;
    }
}
