package ru.nickstokes215.settings1plus;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;

/** Белая трубка первой сборки: узкий корпус, как на экране блокировки. Круг к ней не рисуется. */
public final class Glyph {

    private Glyph() {
    }

    public static Bitmap phone() {
        int size = 128;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(new android.graphics.RectF(46, 14, 82, 114), 16, 16, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        canvas.drawRoundRect(new android.graphics.RectF(56, 26, 72, 36), 4, 4, paint);
        canvas.drawCircle(64, 98, 5, paint);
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
