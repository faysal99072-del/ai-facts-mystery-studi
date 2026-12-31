package com.mythrix.aifactsstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

/** Lightweight local gallery for automatically cropped manhwa panels. */
public class GeneratedPanelGalleryActivity extends Activity {
    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(14), dp(18), dp(14), dp(24));
        page.setBackgroundColor(Color.rgb(10, 18, 38));
        scroll.addView(page);

        TextView title = new TextView(this);
        title.setText("MYTHRIX • GENERATED PANEL GALLERY");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        page.addView(title);

        File folder = new File(getFilesDir(), "generated_images/panels");
        File[] files = folder.listFiles((dir, name) ->
            name.toLowerCase(java.util.Locale.US).endsWith(".jpg")
                || name.toLowerCase(java.util.Locale.US).endsWith(".jpeg")
                || name.toLowerCase(java.util.Locale.US).endsWith(".png"));
        if (files == null || files.length == 0) {
            TextView empty = new TextView(this);
            empty.setText("এখনো কোনো cropped panel পাওয়া যায়নি। আগে Image Batch থেকে ছবি তৈরি করো।");
            empty.setTextColor(Color.LTGRAY);
            empty.setPadding(0, dp(24), 0, dp(10));
            page.addView(empty);
        } else {
            Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
            TextView count = new TextView(this);
            count.setText(files.length + "টি panel পাওয়া গেছে • সর্বশেষ ১২০টি দেখানো হচ্ছে");
            count.setTextColor(Color.LTGRAY);
            count.setPadding(0, dp(12), 0, dp(14));
            page.addView(count);
            int limit = Math.min(files.length, 120);
            for (int i = 0; i < limit; i += 2) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                for (int k = i; k < Math.min(i + 2, limit); k++) {
                    final File file = files[k];
                    LinearLayout cell = new LinearLayout(this);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setPadding(dp(4), dp(4), dp(4), dp(10));
                    cell.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
                    ImageView image = new ImageView(this);
                    image.setBackgroundColor(Color.rgb(28, 39, 62));
                    image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    int target = dp(190);
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(file.getAbsolutePath(), options);
                    int sample = 1;
                    while (options.outWidth / (sample * 2) >= target
                            && options.outHeight / (sample * 2) >= target) sample *= 2;
                    options.inJustDecodeBounds = false;
                    options.inSampleSize = sample;
                    Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
                    if (bitmap != null) image.setImageBitmap(bitmap);
                    cell.addView(image, new LinearLayout.LayoutParams(-1, dp(190)));
                    TextView label = new TextView(this);
                    label.setText(file.getName());
                    label.setTextColor(Color.WHITE);
                    label.setTextSize(11);
                    label.setMaxLines(2);
                    cell.addView(label);
                    cell.setOnClickListener(v -> showLargePreview(file));
                    row.addView(cell);
                }
                page.addView(row);
            }
        }

        TextView note = new TextView(this);
        note.setText("ছবিতে চাপ দিলে বড় preview দেখা যাবে। Panel-গুলো app-এর local storage-এ থাকে।");
        note.setTextColor(Color.LTGRAY);
        note.setPadding(0, dp(12), 0, 0);
        page.addView(note);
        setContentView(scroll);
    }

    private void showLargePreview(File file) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        int sample = 1;
        while (options.outWidth / (sample * 2) >= 1000
                && options.outHeight / (sample * 2) >= 1000) sample *= 2;
        options.inJustDecodeBounds = false;
        options.inSampleSize = sample;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (bitmap == null) return;
        ImageView preview = new ImageView(this);
        preview.setImageBitmap(bitmap);
        preview.setAdjustViewBounds(true);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        new AlertDialog.Builder(this)
            .setTitle(file.getName())
            .setView(preview)
            .setPositiveButton("বন্ধ", (dialog, which) -> {
                preview.setImageDrawable(null);
                bitmap.recycle();
            })
            .show();
    }
}
