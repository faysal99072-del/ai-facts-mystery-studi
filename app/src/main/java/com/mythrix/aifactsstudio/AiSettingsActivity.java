package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;

public class AiSettingsActivity extends Activity {
    private EditText geminiKey, geminiTextModel, geminiImageModel, hfKey, hfModel, primary;
    private CheckBox autoFallback;
    private SharedPreferences prefs;
    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mythrix_ai_settings", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(24));
        page.setBackgroundColor(Color.rgb(10,18,38));
        scroll.addView(page);

        TextView title = label("MYTHRIX • AI & IMAGE API SETTINGS");
        title.setTextColor(Color.WHITE); title.setTextSize(20);
        title.setGravity(Gravity.CENTER); title.setTypeface(null,1);
        page.addView(title);
        page.addView(note("একাধিক image API ব্যবহার করা যাবে। প্রতিটি provider-এর quota, billing ও model access আলাদা। Free বা unlimited generation নিশ্চিত নয়। API ব্যবহার করার আগে provider-এর খরচ ও শর্ত যাচাই করো।"));

        page.addView(label("Gemini API Key (Text + Image)"));
        geminiKey = secret("Gemini API key");
        page.addView(geminiKey, params());

        page.addView(label("Gemini Text Model"));
        geminiTextModel = edit(prefs.getString("gemini_model","gemini-3.5-flash-lite"));
        page.addView(geminiTextModel, params());

        page.addView(label("Gemini Image Model"));
        geminiImageModel = edit(prefs.getString("gemini_image_model","gemini-2.5-flash-image"));
        page.addView(geminiImageModel, params());

        page.addView(label("Hugging Face Token"));
        hfKey = secret("hf_ token");
        page.addView(hfKey, params());

        page.addView(label("Hugging Face Image Model"));
        hfModel = edit(prefs.getString("hf_image_model","black-forest-labs/FLUX.1-schnell"));
        page.addView(hfModel, params());

        page.addView(label("Primary Image Provider (gemini / huggingface)"));
        primary = edit(prefs.getString("image_primary","gemini"));
        page.addView(primary, params());

        autoFallback = new CheckBox(this);
        autoFallback.setText("প্রথম API ব্যর্থ হলে অন্য API-তে স্বয়ংক্রিয় চেষ্টা অনুমোদন");
        autoFallback.setTextColor(Color.WHITE);
        autoFallback.setChecked(prefs.getBoolean("image_auto_fallback",false));
        page.addView(autoFallback);

        page.addView(note("Automatic fallback ডিফল্টভাবে বন্ধ। চালু করলে প্রথম provider ব্যর্থ হলে দ্বিতীয় provider-এ request যেতে পারে এবং তার billing/quota ব্যবহার হতে পারে। API key এই ফোনে Android Keystore দিয়ে encrypt করে রাখা হয়; তবুও APK share করলে key নিরাপদ থাকবে এমন নিশ্চয়তা নেই।"));

        Button save = new Button(this);
        save.setText("SAVE API SETTINGS"); save.setAllCaps(false);
        save.setOnClickListener(v -> saveSettings()); page.addView(save,params());

        Button test = new Button(this);
        test.setText("TEST GEMINI TEXT CONNECTION"); test.setAllCaps(false);
        test.setOnClickListener(v -> testGemini(test)); page.addView(test,params());

        Button clear = new Button(this);
        clear.setText("CLEAR ALL API KEYS"); clear.setAllCaps(false);
        clear.setOnClickListener(v -> {
            SecretStore.clear(this,"gemini_key");
            SecretStore.clear(this,"hf_image_key");
            geminiKey.setText(""); hfKey.setText("");
            Toast.makeText(this,"API keys cleared.",Toast.LENGTH_SHORT).show();
        }); page.addView(clear,params());

        Button back = new Button(this);
        back.setText("Back"); back.setAllCaps(false);
        back.setOnClickListener(v -> finish()); page.addView(back,params());
        setContentView(scroll);
    }

    private TextView label(String value) {
        TextView t=new TextView(this); t.setText(value);
        t.setTextColor(Color.rgb(255,190,70)); t.setTextSize(14);
        t.setPadding(0,dp(12),0,dp(6)); return t;
    }
    private TextView note(String value) {
        TextView t=new TextView(this); t.setText(value);
        t.setTextColor(Color.LTGRAY); t.setTextSize(13);
        t.setPadding(0,dp(8),0,dp(8)); return t;
    }
    private EditText edit(String value) {
        EditText e=new EditText(this); e.setText(value);
        e.setTextColor(Color.WHITE); e.setHintTextColor(Color.GRAY); e.setSingleLine(true); return e;
    }
    private EditText secret(String hint) {
        EditText e=edit(""); e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD); return e;
    }
    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(4),0,dp(10)); return p;
    }
    private void saveSettings() {
        try {
            String g=geminiKey.getText().toString().trim();
            String h=hfKey.getText().toString().trim();
            String textModel=geminiTextModel.getText().toString().trim();
            String imageModel=geminiImageModel.getText().toString().trim();
            String hf=hfModel.getText().toString().trim();
            String p=primary.getText().toString().trim().toLowerCase();
            if (!p.equals("gemini")&&!p.equals("huggingface")) {
                Toast.makeText(this,"Primary provider must be gemini or huggingface.",Toast.LENGTH_LONG).show(); return;
            }
            if (g.isEmpty() && h.isEmpty()
                    && SecretStore.get(this,"gemini_key").isEmpty()
                    && SecretStore.get(this,"hf_image_key").isEmpty()) {
                Toast.makeText(this,"কমপক্ষে একটি API key যোগ করো।",Toast.LENGTH_LONG).show(); return;
            }
            if (!g.isEmpty()) SecretStore.put(this,"gemini_key",g);
            if (!h.isEmpty()) SecretStore.put(this,"hf_image_key",h);
            prefs.edit()
                .putString("provider","gemini")
                .putString("gemini_model",textModel.isEmpty()?"gemini-3.5-flash-lite":textModel)
                .putString("gemini_image_model",imageModel.isEmpty()?"gemini-2.5-flash-image":imageModel)
                .putString("hf_image_model",hf.isEmpty()?"black-forest-labs/FLUX.1-schnell":hf)
                .putString("image_primary",p)
                .putBoolean("image_auto_fallback",autoFallback.isChecked())
                .apply();
            geminiKey.setText(""); hfKey.setText("");
            Toast.makeText(this,"API settings saved.",Toast.LENGTH_LONG).show();
        } catch(Exception e) {
            Toast.makeText(this,"Save failed: "+e.getMessage(),Toast.LENGTH_LONG).show();
        }
    }
    private void testGemini(Button button) {
        button.setEnabled(false); button.setText("Testing...");
        new Thread(() -> {
            String result; boolean ok;
            try {
                String reply=AiProviderClient.generate(this,"Reply with exactly: MYTHRIX GEMINI CONNECTION OK");
                ok=reply!=null&&!reply.trim().isEmpty();
                result=ok?"Gemini text connection successful.\n"+reply:"Gemini returned empty text.";
            } catch(Exception e) { ok=false; result="Connection failed:\n"+e.getMessage(); }
            final boolean passed=ok; final String message=result;
            runOnUiThread(() -> {
                button.setEnabled(true); button.setText("TEST GEMINI TEXT CONNECTION");
                new android.app.AlertDialog.Builder(this)
                    .setTitle(passed?"Gemini Connected":"Gemini Test Failed")
                    .setMessage(message).setPositiveButton("OK",null).show();
            });
        }).start();
    }
}
