package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.*;

public class SceneImageAutomationActivity extends Activity {
    private EditText story, prompts;
    private TextView status;
    private Button analyze, generate;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16),dp(18),dp(16),dp(22));
        page.setBackgroundColor(Color.rgb(10,18,38));
        ScrollView scroll = new ScrollView(this); scroll.addView(page);
        TextView title = label("AUTO SCENE → MANHWA IMAGE");
        title.setTextSize(20); title.setTextColor(Color.WHITE); title.setGravity(Gravity.CENTER);
        page.addView(title);
        page.addView(label("Novel / narration text"));
        story = new EditText(this); story.setTextColor(Color.WHITE); story.setHintTextColor(Color.GRAY);
        story.setHint("Paste a chapter or narration (short sections work best)");
        story.setGravity(Gravity.TOP); story.setMinLines(8); page.addView(story,params());
        analyze = new Button(this); analyze.setText("1. ANALYZE STORY & CREATE SCENE PROMPTS");
        analyze.setOnClickListener(v -> analyzeStory()); page.addView(analyze,params());
        page.addView(label("Generated prompts — one prompt per line"));
        prompts = new EditText(this); prompts.setTextColor(Color.WHITE); prompts.setHintTextColor(Color.GRAY);
        prompts.setGravity(Gravity.TOP); prompts.setMinLines(8);
        prompts.setHint("AI scene prompts will appear here. You can edit them.");
        page.addView(prompts,params());
        generate = new Button(this); generate.setText("2. GENERATE ALL SCENE IMAGES");
        generate.setOnClickListener(v -> generateImages()); page.addView(generate,params());
        status = label("Ready. Requires Gemini text API and an image API key.");
        status.setTextColor(Color.LTGRAY); page.addView(status);
        Button back = new Button(this); back.setText("Back"); back.setOnClickListener(v -> finish()); page.addView(back,params());
        setContentView(scroll);
        String incoming = getIntent().getStringExtra("mythrix_story");
        if (incoming != null) story.setText(incoming);
    }

    private TextView label(String s) {
        TextView t=new TextView(this); t.setText(s); t.setTextColor(Color.rgb(255,190,70));
        t.setTextSize(14); t.setPadding(0,dp(12),0,dp(6)); return t;
    }
    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(4),0,dp(10)); return p;
    }

    private void analyzeStory() {
        String source=story.getText().toString().trim();
        if(source.length()<100) { status.setText("Paste at least a short story section first."); return; }
        analyze.setEnabled(false); status.setText("AI is identifying scenes and building consistent prompts...");
        worker.execute(() -> {
            try {
                String key=SecretStore.get(this,"gemini_key");
                if(key.trim().isEmpty()) throw new Exception("Add Gemini API key in Image API Settings first.");
                String model=getSharedPreferences("mythrix_ai_settings",MODE_PRIVATE)
                        .getString("gemini_model","gemini-3.5-flash-lite");
                String instruction="Read the story and divide it into groups of exactly six sequential visual moments per generated image. Create 1 to 4 composite-image prompts depending on story length. "
                    +"Return ONLY one prompt per line, no numbering, markdown or explanations. "
                    +"Each prompt must request ONE single 16:9 image laid out as a clean 3-column by 2-row grid of exactly SIX equal-sized sequential Korean manhwa/webtoon panels. "
                    +"Panel order: top-left, top-middle, top-right, bottom-left, bottom-middle, bottom-right. No gutters, borders or extra panels; each panel must be independently crop-ready. "
                    +"Preserve every character's face, hairstyle, age, outfit and colors identically across all six panels and across prompts. "
                    +"Show six distinct consecutive moments with clear progression and consistent locations. Do not combine moments into fewer panels. "
                    +"Keep content suitable for a general audience; do not add events absent from the story. No captions, text, speech bubbles, logos or watermarks. STORY:\n"+source; do not add events absent from the story. "
                    +"Avoid text, captions, speech bubbles, logos and watermarks. STORY:\n"+source;
                JSONObject part=new JSONObject().put("text",instruction);
                JSONObject body=new JSONObject().put("contents",new JSONArray().put(
                    new JSONObject().put("parts",new JSONArray().put(part))));
                String endpoint="https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent";
                HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();
                c.setRequestMethod("POST"); c.setConnectTimeout(20000); c.setReadTimeout(120000);
                c.setDoOutput(true); c.setRequestProperty("x-goog-api-key",key);
                c.setRequestProperty("Content-Type","application/json; charset=utf-8");
                try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
                int code=c.getResponseCode();
                InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                if(in!=null){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)bytes.write(b,0,n);in.close();}
                c.disconnect();
                String response=new String(bytes.toByteArray(),StandardCharsets.UTF_8);
                if(code<200||code>=300) throw new Exception("Gemini HTTP "+code+": "+response);
                JSONObject json=new JSONObject(response);
                JSONArray candidates=json.optJSONArray("candidates");
                if(candidates==null||candidates.length()==0) throw new Exception("Gemini returned no scene prompts.");
                JSONArray parts=candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts");
                String text=parts.getJSONObject(0).optString("text","").trim();
                ArrayList<String> clean=new ArrayList<>();
                for(String line:text.split("\r?\n")) {
                    String p=line.trim().replaceFirst("^([0-9]+[.)、:-]\\s*)","");
                    if(p.length()>20) clean.add(p);
                    if(clean.size()==20) break;
                }
                if(clean.isEmpty()) throw new Exception("No usable prompts returned. Try a shorter story section.");
                String result=android.text.TextUtils.join("\n",clean);
                runOnUiThread(() -> { prompts.setText(result); status.setText(clean.size()+" scene prompts ready. Review/edit, then generate."); analyze.setEnabled(true); });
            } catch(Exception e) {
                runOnUiThread(() -> {status.setText("Scene analysis failed: "+e.getMessage()); analyze.setEnabled(true);});
            }
        });
    }

    private void generateImages() {
        String raw=prompts.getText().toString().trim();
        if(raw.isEmpty()){status.setText("Generate or paste scene prompts first.");return;}
        String[] lines=raw.split("\r?\n");
        ArrayList<String> list=new ArrayList<>();
        for(String s:lines) if(s.trim().length()>20 && list.size()<20) list.add(s.trim());
        if(list.isEmpty()){status.setText("No valid prompts found.");return;}
        generate.setEnabled(false); analyze.setEnabled(false);
        worker.execute(() -> {
            int ok=0; StringBuilder report=new StringBuilder();
            for(int i=0;i<list.size();i++){
                final int index=i+1;
                runOnUiThread(() -> status.setText("Generating scene "+index+" of "+list.size()+"..."));
                try {
                    File image=ImageGenerationClient.generate(this,list.get(i));
                    ArrayList<File> panels=ImagePanelCropper.cropSix(this,image);
                    ok++; report.append("Composite ").append(index).append(": ").append(image.getAbsolutePath()).append("\n");
                    report.append("Six panels cropped: ").append(panels.size()).append("\n");
                } catch(Exception e){report.append("Scene ").append(index).append(" FAILED: ").append(e.getMessage()).append("\n");}
            }
            final int completed=ok; final String details=report.toString();
            runOnUiThread(() -> {status.setText("Finished: "+completed+"/"+list.size()+" images saved in app storage.\n"+details);generate.setEnabled(true);analyze.setEnabled(true);});
        });
    }

    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
