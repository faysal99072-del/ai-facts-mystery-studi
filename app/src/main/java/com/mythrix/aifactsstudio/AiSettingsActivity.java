package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;

public class AiSettingsActivity extends Activity {
    private EditText geminiKey, geminiModel;
    private SharedPreferences prefs;

    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mythrix_ai_settings", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • GEMINI FREE SETTINGS");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView note = label("এই অ্যাপে আপাতত Gemini API ব্যবহার হবে। Free tier-এর quota ও model availability Google account/project অনুযায়ী বদলাতে পারে। Free quota শেষ হলে billing চালু করার প্রয়োজন নেই—পরে quota reset হওয়া পর্যন্ত অপেক্ষা করতে পারো।");
        note.setTextColor(Color.LTGRAY);
        page.addView(note);

        page.addView(label("Gemini API Key"));
        geminiKey = edit("Gemini key এখানে বসাও");
        geminiKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        page.addView(geminiKey, params());

        page.addView(label("Gemini Free model"));
        geminiModel = edit("gemini-3.5-flash-lite");
        geminiModel.setText(prefs.getString("gemini_model", "gemini-3.5-flash-lite"));
        page.addView(geminiModel, params());

        TextView security = label("Key এই ফোনে Android Keystore দিয়ে এনক্রিপ্ট করে রাখা হয়। তবুও APK অন্য কাউকে দিলে key নিরাপদ থাকবে—এমন নিশ্চয়তা নেই। Key কাউকে পাঠিও না এবং এখানে চ্যাটেও দিও না।");
        security.setTextColor(Color.LTGRAY);
        page.addView(security);

        Button save = new Button(this);
        save.setText("SAVE GEMINI SETTINGS");
        save.setAllCaps(false);
        save.setOnClickListener(v -> saveSettings());
        page.addView(save, params());

        Button test = new Button(this);
        test.setText("TEST GEMINI CONNECTION");
        test.setAllCaps(false);
        test.setOnClickListener(v -> {
            test.setEnabled(false);
            test.setText("Testing...");
            new Thread(() -> {
                String message;
                boolean success;
                try {
                    String reply = AiProviderClient.generate(this,
                        "Reply with exactly this text: MYTHRIX GEMINI CONNECTION OK");
                    success = reply != null && reply.trim().length() > 0;
                    message = success
                        ? "Gemini connection successful.\n\nModel reply:\n" + reply.trim()
                        : "Gemini responded, but returned empty text.";
                } catch (Exception e) {
                    success = false;
                    message = "Connection failed:\n" + e.getMessage()
                        + "\n\nCheck the API key, model ID, internet connection and available quota.";
                }
                final String result = message;
                final boolean passed = success;
                runOnUiThread(() -> {
                    test.setEnabled(true);
                    test.setText("TEST GEMINI CONNECTION");
                    new android.app.AlertDialog.Builder(this)
                        .setTitle(passed ? "Gemini Connected" : "Gemini Test Failed")
                        .setMessage(result)
                        .setPositiveButton("OK", null)
                        .show();
                });
            }).start();
        });
        page.addView(test, params());

        Button clear = new Button(this);
        clear.setText("Clear Gemini Key");
        clear.setAllCaps(false);
        clear.setOnClickListener(v -> {
            SecretStore.clear(this, "gemini_key");
            geminiKey.setText("");
            Toast.makeText(this, "Gemini key মুছে ফেলা হয়েছে।", Toast.LENGTH_SHORT).show();
        });
        page.addView(clear, params());

        Button back = new Button(this);
        back.setText("Back");
        back.setAllCaps(false);
        back.setOnClickListener(v -> finish());
        page.addView(back, params());

        setContentView(scroll);
    }

    private TextView label(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.rgb(255, 190, 70));
        t.setTextSize(14);
        t.setPadding(0, dp(12), 0, dp(6));
        return t;
    }

    private EditText edit(String hint) {
        EditText e = new EditText(this);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.GRAY);
        e.setHint(hint);
        e.setSingleLine(true);
        return e;
    }

    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(4), 0, dp(10));
        return p;
    }

    private void saveSettings() {
        try {
            String key = geminiKey.getText().toString().trim();
            String model = geminiModel.getText().toString().trim();
            if (model.isEmpty()) {
                Toast.makeText(this, "Model name ফাঁকা রাখা যাবে না।", Toast.LENGTH_LONG).show();
                return;
            }
            if (!key.isEmpty()) SecretStore.put(this, "gemini_key", key);
            prefs.edit()
                    .putString("provider", "gemini")
                    .putString("gemini_model", model)
                    .apply();
            geminiKey.setText("");
            Toast.makeText(this, "Gemini settings সেভ হয়েছে।", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "সেভ করা যায়নি: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
