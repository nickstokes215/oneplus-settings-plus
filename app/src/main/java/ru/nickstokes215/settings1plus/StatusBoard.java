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
        int h = Math.round(128f * getResources().getDisplayMetrics().density);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF1A1A1A);
        canvas.drawRoundRect(0, 0, w, h, 16f * d, 16f * d, paint);
        float frameTop = 28f * d;
        float frameBot = h - 28f * d;
        paint.setColor(0xFF101010);
        canvas.drawRoundRect(8f * d, frameTop, w - 8f * d, frameBot, 10f * d, 10f * d, paint);
        paint.setColor(0xFF8A8A8A);
        paint.setTextSize(10f * d);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(Tr.t("выше полосы"), 12f * d, 16f * d, paint);
        canvas.drawText(Tr.t("ниже полосы"), 12f * d, h - 10f * d, paint);
        boolean two = "1".equals(TargetStore.get(getContext(), "sb_two", "0"));
        float shift = num("sb_shift_y", 0) * d * 0.28f;
        float noteScale = num("sb_note_scale", 100) / 100f;
        float sysScale = num("sb_sys_scale", 100) / 100f;
        float noteGap = num("sb_note_gap", 0) * d * 0.12f;
        float sysGap = num("sb_sys_gap", 0) * d * 0.12f;
        float noteX = num("sb_note_dx", 0) * d * 0.22f;
        float noteY = num("sb_note_dy", 0) * d * 0.28f;
        float sysX = num("sb_sys_dx", 0) * d * 0.22f;
        float sysY = num("sb_sys_dy", 0) * d * 0.28f;
        float noteSplit = num("sb_note_vgap", 8) * d * 0.22f;
        float sysSplit = num("sb_sys_vgap", 8) * d * 0.22f;
        float mid = (frameTop + frameBot) / 2f;
        float r1 = Math.max(3f * d, 5f * d * noteScale);
        float r2 = Math.max(3f * d, 5f * d * sysScale);
        paint.setColor(0xFF7EB6FF);
        for (int i = 0; i < 4; i++) {
            float y = mid + shift + noteY;
            if (two) {
                y = (i < 2 ? mid - 8f * d - noteSplit : mid + 8f * d + noteSplit) + shift + noteY;
            }
            float x = 22f * d + noteX + i * (r1 * 2.1f + noteGap);
            canvas.drawCircle(x, y, r1, paint);
        }
        paint.setColor(Color.WHITE);
        for (int i = 0; i < 4; i++) {
            float y = mid + shift + sysY;
            if (two) {
                y = (i < 2 ? mid - 8f * d - sysSplit : mid + 8f * d + sysSplit) + shift + sysY;
            }
            float x = w - 22f * d + sysX - i * (r2 * 2.1f + sysGap);
            canvas.drawCircle(x, y, r2, paint);
        }
        paint.setColor(0xFFFFB4B4);
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setTextSize(10f * d);
        String lost = lostText();
        if (lost.length() > 0) {
            canvas.drawText(lost, w - 12f * d, 16f * d, paint);
        }
    }

    private String lostText() {
        int note = num("sb_note_dy", 0) + num("sb_shift_y", 0);
        int sys = num("sb_sys_dy", 0) + num("sb_shift_y", 0);
        String text = "";
        if (note <= -12) {
            text = Tr.t("уведомления выше на ") + (-note);
        } else if (note >= 16) {
            text = Tr.t("уведомления ниже на ") + note;
        }
        if (sys <= -12) {
            text = text.length() == 0 ? Tr.t("индикаторы выше на ") + (-sys) : text + Tr.t(", индикаторы выше");
        } else if (sys >= 16) {
            text = text.length() == 0 ? Tr.t("индикаторы ниже на ") + sys : text + Tr.t(", индикаторы ниже");
        }
        return text;
    }

    private int num(String key, int fallback) {
        try {
            return Integer.parseInt(TargetStore.get(getContext(), key, String.valueOf(fallback)));
        } catch (Throwable t) {
            return fallback;
        }
    }
}
