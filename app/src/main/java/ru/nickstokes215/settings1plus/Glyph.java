package ru.nickstokes215.settings1plus;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

/** Белая трубка для тёмного экрана блокировки. */
public final class Glyph {

    private Glyph() {
    }

    public static Bitmap phone() {
        int size = 128;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(new RectF(46, 14, 82, 114), 16, 16, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        canvas.drawRoundRect(new RectF(56, 26, 72, 36), 4, 4, paint);
        canvas.drawCircle(64, 98, 5, paint);
        return bitmap;
    }
}
