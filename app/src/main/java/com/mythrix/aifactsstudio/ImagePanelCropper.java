package com.mythrix.aifactsstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

/**
 * Splits one generated 2x2 manhwa composite into four independent image files.
 * Cropping is performed sequentially to keep peak memory use modest.
 */
public final class ImagePanelCropper {
    private ImagePanelCropper() {}

    public static ArrayList<File> cropFour(Context context, File source) throws Exception {
        Bitmap bitmap = BitmapFactory.decodeFile(source.getAbsolutePath());
        if (bitmap == null) throw new Exception("Generated composite could not be decoded.");
        ArrayList<File> outputs = new ArrayList<>();
        File folder = new File(context.getFilesDir(), "generated_images/panels");
        if (!folder.exists() && !folder.mkdirs()) {
            bitmap.recycle();
            throw new Exception("Cannot create panel output folder.");
        }

        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int leftWidth = width / 2;
        int rightWidth = width - leftWidth;
        int topHeight = height / 2;
        int bottomHeight = height - topHeight;
        int[][] areas = new int[][] {
            {0, 0, leftWidth, topHeight},
            {leftWidth, 0, rightWidth, topHeight},
            {0, topHeight, leftWidth, bottomHeight},
            {leftWidth, topHeight, rightWidth, bottomHeight}
        };

        try {
            String base = source.getName();
            int dot = base.lastIndexOf('.');
            if (dot > 0) base = base.substring(0, dot);
            for (int i = 0; i < areas.length; i++) {
                int[] a = areas[i];
                Bitmap panel = Bitmap.createBitmap(bitmap, a[0], a[1], a[2], a[3]);
                File output = new File(folder, base + "_panel_" + (i + 1) + ".jpg");
                try (FileOutputStream stream = new FileOutputStream(output)) {
                    if (!panel.compress(Bitmap.CompressFormat.JPEG, 94, stream)) {
                        throw new Exception("Could not encode panel " + (i + 1) + ".");
                    }
                    stream.flush();
                } finally {
                    panel.recycle();
                }
                outputs.add(output);
            }
        } finally {
            bitmap.recycle();
        }
        return outputs;
    }
}
