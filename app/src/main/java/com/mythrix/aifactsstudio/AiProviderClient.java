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
        SharedPreferences prefs = context.getSharedPreferences("mythrix_ai_settings", Context.MODE_PRIVATE);
        String provider = prefs.getString("provider", "gemini");
        String model = prefs.getString(provider + "_model",
                provider.equals("openai") ? "gpt-4.1-mini" : "gemini-2.5-flash");
        String apiKey = SecretStore.get(context, provider + "_key");
        if (apiKey.trim().isEmpty()) {
            throw new Exception("Settings-এ " + (provider.equals("openai") ? "OpenAI" : "Gemini") + " API Key যোগ করো।");
        }
        if (provider.equals("openai")) return callOpenAi(apiKey, model, prompt);
        return callGemini(apiKey, model, prompt);
    }

    private static String callGemini(String key, String model, String prompt) throws Exception {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                + model + ":generateContent";
        JSONObject part = new JSONObject().put("text", prompt);
        JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
        JSONObject body = new JSONObject().put("contents", new JSONArray().put(content));
        JSONObject generation = new JSONObject().put("temperature", 0.7)
                .put("maxOutputTokens", 8192);
        body.put("generationConfig", generation);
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

    private static String callOpenAi(String key, String model, String prompt) throws Exception {
        JSONObject message = new JSONObject().put("role", "user").put("content", prompt);
        JSONObject body = new JSONObject().put("model", model)
                .put("messages", new JSONArray().put(message))
                .put("temperature", 0.7)
                .put("max_tokens", 8192);
        JSONObject result = post("https://api.openai.com/v1/chat/completions",
                body.toString(), "Authorization", "Bearer " + key);
        JSONArray choices = result.optJSONArray("choices");
        if (choices == null || choices.length() == 0) throw new Exception("OpenAI কোনো লেখা ফেরত দেয়নি।");
        JSONObject choice = choices.getJSONObject(0);
        JSONObject responseMessage = choice.optJSONObject("message");
        String output = responseMessage == null ? "" : responseMessage.optString("content", "");
        if (output.trim().isEmpty()) throw new Exception("OpenAI response-এ text পাওয়া যায়নি।");
        return output.trim();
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
                throw new Exception("API error (" + code + "): " + message);
            }
            return new JSONObject(response);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
