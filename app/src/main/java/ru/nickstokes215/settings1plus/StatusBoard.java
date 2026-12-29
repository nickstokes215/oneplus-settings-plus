package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** Живой макет полосы: шкалы двигают его сразу, без заготовок. */
public final class StatusBoard extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public StatusBoard(Context context) {
        super(context);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = Math.round(72f * getResources().getDisplayMetrics().density);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF101010);
        canvas.drawRoundRect(0, 0, w, h, 16f * d, 16f * d, paint);
        boolean two = "1".equals(TargetStore.get(getContext(), "sb_two", "0"));
        float shift = num("sb_shift_y", 0) * d * 0.35f;
        float noteScale = num("sb_note_scale", 100) / 100f;
        float sysScale = num("sb_sys_scale", 100) / 100f;
        float noteGap = num("sb_note_gap", 0) * d * 0.15f;
        float sysGap = num("sb_sys_gap", 0) * d * 0.15f;
        float noteX = num("sb_note_dx", 0) * d * 0.25f;
        float noteY = num("sb_note_dy", 0) * d * 0.25f;
        float sysX = num("sb_sys_dx", 0) * d * 0.25f;
        float sysY = num("sb_sys_dy", 0) * d * 0.25f;
        float r1 = 5f * d * noteScale;
        float r2 = 5f * d * sysScale;
        float y1 = (two ? h * 0.32f : h * 0.48f) + shift + noteY;
        float y2 = (two ? h * 0.68f : h * 0.48f) + shift + noteY;
        paint.setColor(0xFF7EB6FF);
        for (int i = 0; i < 4; i++) {
            float y = !two || i < 2 ? y1 : y2;
            canvas.drawCircle(18f * d + noteX + i * (r1 * 2.2f + noteGap), y, r1, paint);
        }
        paint.setColor(Color.WHITE);
        float ySys1 = (two ? h * 0.32f : h * 0.48f) + shift + sysY;
        float ySys2 = (two ? h * 0.68f : h * 0.48f) + shift + sysY;
        for (int i = 0; i < 4; i++) {
            float y = !two || i < 2 ? ySys1 : ySys2;
            canvas.drawCircle(w - 18f * d + sysX - i * (r2 * 2.2f + sysGap), y, r2, paint);
        }
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setColor(0xFFB0B0B0);
        int op = num("sb_op_sp", 11);
        paint.setTextSize(op * d * 0.55f);
        if (!"off".equals(TargetStore.get(getContext(), "sb_op", "off"))) {
            canvas.drawText("MTS", 12f * d + num("sb_op_dx", 0) * d * 0.3f, h * 0.88f + num("sb_op_dy", 0) * d * 0.2f, paint);
        }
        paint.setTextAlign(Paint.Align.RIGHT);
        int wifi = num("sb_wifi_sp", 11);
        paint.setTextSize(wifi * d * 0.55f);
        if (!"off".equals(TargetStore.get(getContext(), "sb_wifi", "off"))) {
            canvas.drawText("Wi-Fi", w - 12f * d + num("sb_wifi_dx", 0) * d * 0.3f, h * 0.88f + num("sb_wifi_dy", 0) * d * 0.2f, paint);
        }
    }

    private int num(String key, int fallback) {
        try {
            return Integer.parseInt(TargetStore.get(getContext(), key, String.valueOf(fallback)));
        } catch (Throwable t) {
            return fallback;
        }
    }
}
