package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;

public class AiSettingsActivity extends Activity {
    private EditText geminiKey, openAiKey, geminiModel, openAiModel;
    private Spinner provider;
    private SharedPreferences prefs;

    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mythrix_ai_settings", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(1);
        page.setPadding(dp(18), dp(22), dp(18), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • AI PROVIDER SETTINGS");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        TextView note = label("Gemini অথবা OpenAI বেছে নাও। API Key ডিভাইসে Android Keystore দিয়ে এনক্রিপ্ট করে রাখা হবে। তবুও APK/ডিভাইস পুরোপুরি নিরাপদ নয়—প্রকাশিত অ্যাপে API Key রাখার বদলে server proxy ব্যবহার করা উচিত।");
        page.addView(note);

        page.addView(label("One-Command-এর ডিফল্ট AI"));
        provider = new Spinner(this);
        String[] options = {"Gemini", "OpenAI"};
        provider.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, options));
        provider.setSelection(prefs.getString("provider", "gemini").equals("openai") ? 1 : 0);
        page.addView(provider, params());

        page.addView(label("Gemini API Key"));
        geminiKey = edit("Gemini key এখানে বসাও");
        geminiKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        page.addView(geminiKey, params());

        page.addView(label("Gemini Model"));
        geminiModel = edit("gemini-2.5-flash");
        geminiModel.setText(prefs.getString("gemini_model", "gemini-2.5-flash"));
        page.addView(geminiModel, params());

        page.addView(label("OpenAI API Key"));
        openAiKey = edit("OpenAI key এখানে বসাও");
        openAiKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        page.addView(openAiKey, params());

        page.addView(label("OpenAI Model"));
        openAiModel = edit("gpt-4.1-mini");
        openAiModel.setText(prefs.getString("openai_model", "gpt-4.1-mini"));
        page.addView(openAiModel, params());

        Button save = new Button(this);
        save.setText("SAVE AI SETTINGS");
        save.setAllCaps(false);
        save.setOnClickListener(v -> saveSettings());
        page.addView(save, params());

        Button clearGemini = new Button(this);
        clearGemini.setText("Clear Gemini Key");
        clearGemini.setAllCaps(false);
        clearGemini.setOnClickListener(v -> {
            SecretStore.clear(this, "gemini_key");
            Toast.makeText(this, "Gemini key মুছে ফেলা হয়েছে।", Toast.LENGTH_SHORT).show();
        });
        page.addView(clearGemini, params());

        Button clearOpenAi = new Button(this);
        clearOpenAi.setText("Clear OpenAI Key");
        clearOpenAi.setAllCaps(false);
        clearOpenAi.setOnClickListener(v -> {
            SecretStore.clear(this, "openai_key");
            Toast.makeText(this, "OpenAI key মুছে ফেলা হয়েছে।", Toast.LENGTH_SHORT).show();
        });
        page.addView(clearOpenAi, params());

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
            String g = geminiKey.getText().toString().trim();
            String o = openAiKey.getText().toString().trim();
            if (!g.isEmpty()) SecretStore.put(this, "gemini_key", g);
            if (!o.isEmpty()) SecretStore.put(this, "openai_key", o);
            String selected = provider.getSelectedItemPosition() == 1 ? "openai" : "gemini";
            String gm = geminiModel.getText().toString().trim();
            String om = openAiModel.getText().toString().trim();
            if (gm.isEmpty() || om.isEmpty()) {
                Toast.makeText(this, "Model name ফাঁকা রাখা যাবে না।", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putString("provider", selected)
                    .putString("gemini_model", gm)
                    .putString("openai_model", om).apply();
            geminiKey.setText("");
            openAiKey.setText("");
            Toast.makeText(this, "AI settings সেভ হয়েছে।", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "সেভ করা যায়নি: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
