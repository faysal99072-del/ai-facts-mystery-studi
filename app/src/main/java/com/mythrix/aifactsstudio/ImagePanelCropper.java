package com.mythrix.aifactsstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

/**
 * Splits one generated 3x2 manhwa composite into six independent image files.
 * Cropping is performed sequentially to keep peak memory use modest.
 */
public final class ImagePanelCropper {
    private ImagePanelCropper() {}

    public static ArrayList<File> cropSix(Context context, File source) throws Exception {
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
        int col1 = width / 3;
        int col2 = width / 3;
        int col3 = width - col1 - col2;
        int row1 = height / 2;
        int row2 = height - row1;
        int[][] areas = new int[][] {
            {0, 0, col1, row1},
            {col1, 0, col2, row1},
            {col1 + col2, 0, col3, row1},
            {0, row1, col1, row2},
            {col1, row1, col2, row2},
            {col1 + col2, row1, col3, row2}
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
