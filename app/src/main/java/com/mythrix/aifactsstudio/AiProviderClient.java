package com.mythrix.aifactsstudio;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class AiProviderClient {
    private AiProviderClient() {}

    public static String generate(Context context, String prompt) throws Exception {
        return generateInternal(context, prompt, false);
    }

    public static String generateWithGoogleSearch(Context context, String prompt) throws Exception {
        return generateInternal(context, prompt, true);
    }

    private static String generateInternal(Context context, String prompt, boolean useGoogleSearch) throws Exception {
        SharedPreferences prefs = context.getSharedPreferences("mythrix_ai_settings", Context.MODE_PRIVATE);
        String model = prefs.getString("gemini_model", "gemini-3.5-flash-lite");
        String apiKey = SecretStore.get(context, "gemini_key");
        if (apiKey.trim().isEmpty()) {
            throw new Exception("AI Settings-এ Gemini API Key যোগ করো।");
        }
        return callGemini(apiKey, model, prompt, useGoogleSearch);
    }

    private static String callGemini(String key, String model, String prompt, boolean useGoogleSearch) throws Exception {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                + model + ":generateContent";
        JSONObject part = new JSONObject().put("text", prompt);
        JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
        JSONObject body = new JSONObject().put("contents", new JSONArray().put(content));
        JSONObject generation = new JSONObject().put("temperature", 0.7)
                .put("maxOutputTokens", 8192);
        body.put("generationConfig", generation);
        if (useGoogleSearch) {
            body.put("tools", new JSONArray().put(new JSONObject().put("google_search", new JSONObject())));
        }
        JSONObject result = post(endpoint, body.toString(), "x-goog-api-key", key);
        JSONArray candidates = result.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) {
            throw new Exception("Gemini কোনো লেখা ফেরত দেয়নি। API quota বা safety response পরীক্ষা করো।");
        }
        JSONObject candidate = candidates.getJSONObject(0);
        JSONObject responseContent = candidate.optJSONObject("content");
        JSONArray parts = responseContent == null ? null : responseContent.optJSONArray("parts");
        if (parts == null || parts.length() == 0) throw new Exception("Gemini response-এ text পাওয়া যায়নি।");
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) output.append(parts.getJSONObject(i).optString("text", ""));
        return output.toString().trim();
    }

    private static JSONObject post(String address, String body, String header, String value) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(120000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty(header, value);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            if (stream != null) {
                byte[] chunk = new byte[8192];
                int read;
                while ((read = stream.read(chunk)) != -1) buffer.write(chunk, 0, read);
                stream.close();
            }
            String response = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            if (code < 200 || code >= 300) {
                String message = response;
                try {
                    JSONObject error = new JSONObject(response).optJSONObject("error");
                    if (error != null) message = error.optString("message", response);
                } catch (Exception ignored) {}
                throw new Exception("Gemini API error (" + code + "): " + message);
            }
            return new JSONObject(response);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
