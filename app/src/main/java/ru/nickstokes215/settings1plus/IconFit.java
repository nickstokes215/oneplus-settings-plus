package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Приводит свою картинку к тому же размеру, что системные значки Настроек. */
public final class IconFit {

    public static final int CANVAS = 192;
    /** Доля непрозрачного знака внутри квадрата. Больше — пункт снова раздувается. */
    private static final float FILL = 0.74f;

    private IconFit() {
    }

    public static File file(Context context, String id) {
        return new File(context.getFilesDir(), "icon_" + id + ".png");
    }

    public static void save(Context context, Uri uri, String id) throws Exception {
        Bitmap raw;
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new IllegalStateException("empty");
        }
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inScaled = false;
            raw = BitmapFactory.decodeStream(in, null, options);
        } finally {
            in.close();
        }
        if (raw == null) {
            throw new IllegalStateException("decode");
        }
        Bitmap fitted = fit(raw);
        if (fitted != raw) {
            raw.recycle();
        }
        File out = file(context, id);
        FileOutputStream stream = new FileOutputStream(out);
        try {
            fitted.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } finally {
            stream.close();
        }
        fitted.recycle();
    }

    private static Bitmap fit(Bitmap source) {
        int side = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - side) / 2;
        int y = (source.getHeight() - side) / 2;
        Bitmap square = Bitmap.createBitmap(source, x, y, side, side);
        int[] pixels = new int[square.getWidth() * square.getHeight()];
        square.getPixels(pixels, 0, square.getWidth(), 0, 0, square.getWidth(), square.getHeight());
        int left = square.getWidth();
        int top = square.getHeight();
        int right = 0;
        int bottom = 0;
        for (int row = 0; row < square.getHeight(); row++) {
            for (int col = 0; col < square.getWidth(); col++) {
                int alpha = (pixels[row * square.getWidth() + col] >>> 24) & 0xFF;
                if (alpha < 16) {
                    continue;
                }
                if (col < left) {
                    left = col;
                }
                if (col > right) {
                    right = col;
                }
                if (row < top) {
                    top = row;
                }
                if (row > bottom) {
                    bottom = row;
                }
            }
        }
        Bitmap content = square;
        if (right > left && bottom > top) {
            content = Bitmap.createBitmap(square, left, top, right - left + 1, bottom - top + 1);
        }
        int box = Math.round(CANVAS * FILL);
        float scale = box / (float) Math.max(content.getWidth(), content.getHeight());
        int w = Math.max(1, Math.round(content.getWidth() * scale));
        int h = Math.max(1, Math.round(content.getHeight() * scale));
        Bitmap scaled = Bitmap.createScaledBitmap(content, w, h, true);
        Bitmap canvas = Bitmap.createBitmap(CANVAS, CANVAS, Bitmap.Config.ARGB_8888);
        Canvas draw = new Canvas(canvas);
        draw.drawBitmap(scaled, (CANVAS - w) / 2f, (CANVAS - h) / 2f, null);
        if (scaled != content) {
            scaled.recycle();
        }
        if (content != square) {
            content.recycle();
        }
        if (square != source) {
            square.recycle();
        }
        return canvas;
    }
}
