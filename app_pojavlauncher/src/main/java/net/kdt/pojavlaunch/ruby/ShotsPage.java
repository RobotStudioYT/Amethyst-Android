package net.kdt.pojavlaunch.ruby;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.io.File;
import java.util.Arrays;

public class ShotsPage extends Page {
    @Override
    protected String title() { return "Screenshots"; }

    @Override
    protected void build(Context c) {
        File[] files = new File(gameDir(), "screenshots").listFiles((dir, name) -> name.endsWith(".png"));
        if (files == null || files.length == 0) {
            status("No screenshots yet for the selected profile.");
            return;
        }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        LinearLayout row = null;
        for (int i = 0; i < Math.min(files.length, 60); i++) {
            if (i % 3 == 0) {
                row = Ui.row(c);
                Ui.add(content, row);
            }
            File file = files[i];
            ImageView picture = new ImageView(c);
            picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
            picture.setBackground(Ui.box(c, Ui.PANEL, 10));
            Ui.add(row, picture, 0, Ui.dp(c, 90), 1);
            Ui.run(() -> decode(file, 320), (image, error) -> picture.setImageBitmap(image));
            picture.setOnClickListener(v -> {
                Dialog dialog = new Dialog(c, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
                ImageView full = new ImageView(c);
                full.setImageBitmap(decode(file, 1920));
                full.setOnClickListener(x -> dialog.dismiss());
                dialog.setContentView(full);
                dialog.show();
            });
        }
    }

    private static Bitmap decode(File file, int width) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= width) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(file.getPath(), o);
    }
}
