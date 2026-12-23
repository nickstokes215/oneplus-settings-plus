package ru.nickstokes215.settings1plus;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;

/** Белая трубка как у телефона Google. Круг под ней ставит кнопка блокировки, как у камеры. */
public final class Glyph {

    private Glyph() {
    }

    public static Bitmap phone() {
        int size = 128;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Path path = path(
                "M6.62,10.79c1.44,2.83,3.76,5.14,6.59,6.59l2.2,-2.2"
                        + "c0.27,-0.27,0.67,-0.36,1.02,-0.24c1.12,0.37,2.33,0.57,3.57,0.57"
                        + "c0.55,0,1,0.45,1,1V20c0,0.55,-0.45,1,-1,1"
                        + "C10.61,21,3,13.39,3,4c0,-0.55,0.45,-1,1,-1h3.5"
                        + "c0.55,0,1,0.45,1,1c0,1.25,0.2,2.45,0.57,3.57"
                        + "c0.11,0.35,0.03,0.74,-0.25,1.02l-2.2,2.2z");
        float factor = size / 24f * 0.86f;
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.setScale(factor, factor);
        matrix.postTranslate((size - 24f * factor) / 2f, (size - 24f * factor) / 2f);
        path.transform(matrix);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, paint);
        return bitmap;
    }

    /** Колокол с прочерком. Прочерк прозрачный, чтобы был виден цвет круглой кнопки. */
    public static Bitmap bell(int color) {
        int size = 128;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        canvas.drawRoundRect(size * 0.30f, size * 0.20f, size * 0.70f, size * 0.66f, size * 0.20f, size * 0.20f, paint);
        canvas.drawCircle(size * 0.50f, size * 0.18f, size * 0.045f, paint);
        canvas.drawRoundRect(size * 0.18f, size * 0.62f, size * 0.82f, size * 0.72f, size * 0.04f, size * 0.04f, paint);
        canvas.drawCircle(size * 0.50f, size * 0.80f, size * 0.065f, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(size * 0.09f);
        canvas.drawLine(size * 0.22f, size * 0.80f, size * 0.80f, size * 0.18f, paint);
        return bitmap;
    }

    /** Команды M L H V C и их относительные варианты. Этого хватает для значка звонка. */
    private static Path path(String spec) {
        Path path = new Path();
        int i = 0;
        float x = 0f;
        float y = 0f;
        float startX = 0f;
        float startY = 0f;
        char cmd = 0;
        while (i < spec.length()) {
            char c = spec.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                cmd = c;
                i++;
            }
            if (cmd == 'Z' || cmd == 'z') {
                path.close();
                x = startX;
                y = startY;
                continue;
            }
            boolean rel = cmd >= 'a' && cmd <= 'z';
            if (cmd == 'M' || cmd == 'm') {
                float nx = num(spec, i);
                i = at;
                float ny = num(spec, i);
                i = at;
                if (rel) {
                    nx += x;
                    ny += y;
                }
                path.moveTo(nx, ny);
                x = nx;
                y = ny;
                startX = x;
                startY = y;
                cmd = rel ? 'l' : 'L';
            } else if (cmd == 'L' || cmd == 'l') {
                float nx = num(spec, i);
                i = at;
                float ny = num(spec, i);
                i = at;
                if (rel) {
                    nx += x;
                    ny += y;
                }
                path.lineTo(nx, ny);
                x = nx;
                y = ny;
            } else if (cmd == 'H' || cmd == 'h') {
                float nx = num(spec, i);
                i = at;
                if (rel) {
                    nx += x;
                }
                path.lineTo(nx, y);
                x = nx;
            } else if (cmd == 'V' || cmd == 'v') {
                float ny = num(spec, i);
                i = at;
                if (rel) {
                    ny += y;
                }
                path.lineTo(x, ny);
                y = ny;
            } else if (cmd == 'C' || cmd == 'c') {
                float x1 = num(spec, i);
                i = at;
                float y1 = num(spec, i);
                i = at;
                float x2 = num(spec, i);
                i = at;
                float y2 = num(spec, i);
                i = at;
                float nx = num(spec, i);
                i = at;
                float ny = num(spec, i);
                i = at;
                if (rel) {
                    x1 += x;
                    y1 += y;
                    x2 += x;
                    y2 += y;
                    nx += x;
                    ny += y;
                }
                path.cubicTo(x1, y1, x2, y2, nx, ny);
                x = nx;
                y = ny;
            } else {
                break;
            }
        }
        return path;
    }

    private static int at;

    private static float num(String spec, int from) {
        int i = from;
        while (i < spec.length()) {
            char c = spec.charAt(i);
            if (c == '-' || c == '.' || (c >= '0' && c <= '9')) {
                break;
            }
            i++;
        }
        int start = i;
        if (i < spec.length() && spec.charAt(i) == '-') {
            i++;
        }
        while (i < spec.length()) {
            char c = spec.charAt(i);
            if ((c >= '0' && c <= '9') || c == '.') {
                i++;
            } else {
                break;
            }
        }
        at = i;
        return Float.parseFloat(spec.substring(start, i));
    }
}
