package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Маленький холст в модуле: как ляжет календарь, без настоящего AOD. */
public final class AodPreview extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public AodPreview(Context context) {
        super(context);
        setBackgroundColor(Color.BLACK);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int h = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 220, getResources().getDisplayMetrics()));
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        paint.setColor(Color.BLACK);
        canvas.drawRect(0, 0, w, h, paint);
        String mode = TargetStore.get(getContext(), "aod_cal", "0");
        if ("0".equals(mode)) {
            paint.setColor(0xFF9A9A9A);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(14));
            canvas.drawText("Календарь выключен", w / 2f, h / 2f, paint);
            postInvalidateDelayed(1000L);
            return;
        }
        String timePat = TargetStore.get(getContext(), "aod_time_pat", "HH:mm");
        String datePat = TargetStore.get(getContext(), "aod_date_pat", "d MMMM yyyy");
        if (timePat == null || timePat.trim().length() == 0) {
            timePat = "HH:mm";
        }
        if (datePat == null || datePat.trim().length() == 0) {
            datePat = "d MMMM yyyy";
        }
        float y = dp(28);
        if (!"0".equals(TargetStore.get(getContext(), "aod_part_time", "1"))) {
            paint.setColor(Color.WHITE);
            paint.setFakeBoldText(true);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(28));
            y += paint.getTextSize();
            canvas.drawText(format(timePat, "HH:mm"), w / 2f, y, paint);
            y += dp(8);
        }
        paint.setFakeBoldText(false);
        if (!"0".equals(TargetStore.get(getContext(), "aod_part_week", "1"))) {
            paint.setColor(0xFFE8E8E8);
            paint.setTextSize(sp(13));
            y += paint.getTextSize();
            canvas.drawText(new SimpleDateFormat("EEEE", new Locale("ru")).format(new Date()), w / 2f, y, paint);
            y += dp(4);
        }
        if (!"0".equals(TargetStore.get(getContext(), "aod_part_date", "1"))) {
            paint.setColor(0xFFE8E8E8);
            paint.setTextSize(sp(14));
            y += paint.getTextSize();
            canvas.drawText(format(datePat, "d MMMM yyyy"), w / 2f, y, paint);
            y += dp(10);
        }
        if (!"0".equals(TargetStore.get(getContext(), "aod_part_grid", "1"))) {
            String[] heads = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
            float cell = Math.min((w - dp(32)) / 7f, dp(28));
            float left = (w - cell * 7f) / 2f;
            paint.setTextSize(sp(11));
            for (int i = 0; i < 7; i++) {
                paint.setColor(i >= 5 ? 0xFF7EB6FF : 0xFFB0B0B0);
                canvas.drawText(heads[i], left + cell * i + cell / 2f, y + dp(12), paint);
            }
            Calendar now = Calendar.getInstance();
            int today = now.get(Calendar.DAY_OF_MONTH);
            Calendar cursor = (Calendar) now.clone();
            cursor.set(Calendar.DAY_OF_MONTH, 1);
            int lead = (cursor.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            int days = cursor.getActualMaximum(Calendar.DAY_OF_MONTH);
            paint.setTextSize(sp(12));
            for (int day = 1; day <= days; day++) {
                int index = lead + day - 1;
                int col = index % 7;
                int row = index / 7;
                float cx = left + cell * col + cell / 2f;
                float cy = y + dp(28) + row * cell * 0.9f;
                if (day == today) {
                    paint.setColor(0xFF3DA5FF);
                    canvas.drawCircle(cx, cy - dp(4), dp(8), paint);
                    paint.setColor(Color.BLACK);
                } else {
                    paint.setColor(col >= 5 ? 0xFF9BB8DD : Color.WHITE);
                }
                canvas.drawText(Integer.toString(day), cx, cy, paint);
            }
        }
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setColor(0xFF8A8A8A);
        paint.setTextSize(sp(11));
        String caption = "2".equals(mode) ? "Вместо всего" : ("3".equals(mode) ? "Вместо часов, Bitmoji остаётся" : "Поверх");
        canvas.drawText(caption, dp(12), h - dp(10), paint);
        postInvalidateDelayed(1000L);
    }

    private String format(String pattern, String fallback) {
        try {
            return new SimpleDateFormat(pattern, new Locale("ru")).format(new Date());
        } catch (Throwable ignored) {
            try {
                return new SimpleDateFormat(fallback, new Locale("ru")).format(new Date());
            } catch (Throwable again) {
                return "";
            }
        }
    }

    private float sp(int value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
