package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(36), dp(24), dp(24));
        root.setBackgroundColor(Color.rgb(10, 18, 38));

        TextView title = new TextView(this);
        title.setText("AI FACTS MYSTERY STUDIO");
        title.setTextColor(Color.WHITE);
        title.setTextSize(23);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = new TextView(this);
        subtitle.setText("Create stories, explore mysteries, and plan your next video.");
        subtitle.setTextColor(Color.LTGRAY);
        subtitle.setTextSize(15);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(12), 0, dp(28));
        root.addView(subtitle, new LinearLayout.LayoutParams(-1, -2));

        addButton(root, "Create a script", "Script creation will be added in a future update.");
        addButton(root, "My projects", "Project saving will be added in a future update.");
        addButton(root, "Video studio", "Video rendering is not connected yet.");
        addButton(root, "Settings", "Settings will be added in a future update.");

        TextView note = new TextView(this);
        note.setText("Starter version 1.0");
        note.setTextColor(Color.GRAY);
        note.setTextSize(12);
        note.setPadding(0, dp(28), 0, 0);
        root.addView(note);

        setContentView(root);
    }

    private void addButton(LinearLayout root, String label, String message) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v ->
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        );
        LinearLayout.LayoutParams params =
            new LinearLayout.LayoutParams(-1, dp(54));
        params.setMargins(0, 0, 0, dp(12));
        root.addView(button, params);
    }
}
