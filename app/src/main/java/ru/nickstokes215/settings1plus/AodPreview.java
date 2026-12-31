package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Холст в модуле: как ляжет календарь, без настоящего AOD. */
public final class AodPreview extends View {

    private final boolean full;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public AodPreview(Context context) {
        this(context, false);
    }

    public AodPreview(Context context, boolean full) {
        super(context);
        Tr.attach(context);
        this.full = full;
        setBackgroundColor(Color.BLACK);
    }

    public static void showFull(Activity activity) {
        Tr.attach(activity);
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.BLACK);
        AodPreview preview = new AodPreview(activity, true);
        box.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Button close = new Button(activity);
        close.setText(Tr.t("Закрыть"));
        close.setTextColor(Look.text);
        close.setBackgroundColor(Look.chip);
        close.setOnClickListener(v -> dialog.dismiss());
        box.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(box);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            dialog.getWindow().setGravity(Gravity.CENTER);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int sh = getResources().getDisplayMetrics().heightPixels;
        int h = full ? (int) (sh * 0.86f) : (int) (sh * 0.58f);
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        paint.setColor(Color.BLACK);
        canvas.drawRect(0, 0, w, h, paint);
        String mode = pref("aod_cal", "0");
        if ("0".equals(mode)) {
            paint.setColor(0xFF9A9A9A);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(16));
            canvas.drawText(Tr.t("Календарь выключен"), w / 2f, h / 2f, paint);
            postInvalidateDelayed(1000L);
            return;
        }
        float timeScale = pct("aod_time_scale", 160);
        float dateScale = pct("aod_date_scale", 140);
        float weekScale = pct("aod_week_scale", 130);
        float gridScale = pct("aod_cal_scale", 60);
        boolean center = !"0".equals(pref("aod_num_center", "1"));
        String anchor = pref("aod_cal_anchor", "under");
        float y = h * 0.28f;
        if ("over".equals(anchor) || "slot".equals(anchor)) {
            y = h * 0.12f;
        }
        if ("low".equals(anchor) || "moji".equals(anchor)) {
            y = h * 0.5f;
        }
        if ("corners".equals(anchor)) {
            y = ((System.currentTimeMillis() / 60000L) % 2L) == 0L ? h * 0.08f : h * 0.62f;
        }
        paint.setTextAlign(Paint.Align.CENTER);
        if (!"0".equals(pref("aod_part_time", "1"))) {
            paint.setColor(Color.WHITE);
            paint.setFakeBoldText(true);
            paint.setTextSize(sp(Math.max(18, Math.round(22 * timeScale))));
            y += paint.getTextSize();
            canvas.drawText(format(pref("aod_time_pat", "HH:mm"), "HH:mm"), w / 2f, y, paint);
            y += dp(8);
        }
        paint.setFakeBoldText(false);
        if (!"0".equals(pref("aod_part_week", "1"))) {
            paint.setColor(0xFFE8E8E8);
            paint.setTextSize(sp(Math.max(12, Math.round(12 * weekScale))));
            y += paint.getTextSize();
            canvas.drawText(new SimpleDateFormat("EEEE", new Locale("ru")).format(new Date()), w / 2f, y, paint);
            y += dp(4);
        }
        if (!"0".equals(pref("aod_part_date", "1"))) {
            paint.setColor(0xFFE8E8E8);
            paint.setTextSize(sp(Math.max(12, Math.round(13 * dateScale))));
            y += paint.getTextSize();
            canvas.drawText(format(pref("aod_date_pat", "d MMMM yyyy"), "d MMMM yyyy"), w / 2f, y, paint);
            y += dp(10);
        }
        if (!"0".equals(pref("aod_part_grid", "1"))) {
            String[] heads = {Tr.t("Пн"), Tr.t("Вт"), Tr.t("Ср"), Tr.t("Чт"), Tr.t("Пт"), Tr.t("Сб"), Tr.t("Вс")};
            float cell = Math.min((w - dp(32)) / 7f, dp(Math.round(36 * gridScale)));
            float left = (w - cell * 7f) / 2f;
            paint.setTextSize(sp(Math.max(10, Math.round(11 * gridScale))));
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
            float daySp = sp(Math.max(11, Math.round(13 * gridScale * dayMul())));
            paint.setTextSize(daySp);
            for (int day = 1; day <= days; day++) {
                int index = lead + day - 1;
                int col = index % 7;
                int row = index / 7;
                float cx = left + cell * col + cell / 2f;
                float rowTop = y + dp(22) + row * cell;
                float mid = rowTop + cell / 2f;
                String text = Integer.toString(day);
                float cy;
                if (center) {
                    android.graphics.Rect box = new android.graphics.Rect();
                    paint.getTextBounds(text, 0, text.length(), box);
                    float ink = Math.max(1f, box.bottom - box.top);
                    cy = mid - (box.top + box.bottom) / 2f + ink * 0.08f;
                } else {
                    cy = rowTop + daySp * 0.8f;
                }
                String todayMode = pref("aod_today", "ring");
                if (day == today && !"none".equals(todayMode)) {
                    if ("invert".equals(todayMode)) {
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(Color.WHITE);
                        canvas.drawRect(cx - cell / 2f, rowTop, cx + cell / 2f, rowTop + cell, paint);
                        paint.setColor(Color.BLACK);
                    } else if ("square".equals(todayMode)) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(dp(2));
                        paint.setColor(0xFF3DA5FF);
                        float pad = cell * 0.12f;
                        canvas.drawRect(cx - cell / 2f + pad, rowTop + pad, cx + cell / 2f - pad, rowTop + cell - pad, paint);
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(Color.WHITE);
                    } else if ("fill".equals(todayMode)) {
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(0xFF3DA5FF);
                        canvas.drawCircle(cx, mid, cell * 0.36f, paint);
                        paint.setColor(Color.BLACK);
                    } else if ("cell".equals(todayMode)) {
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(0xFF3DA5FF);
                        canvas.drawRect(cx - cell / 2f, rowTop, cx + cell / 2f, rowTop + cell, paint);
                        paint.setColor(Color.BLACK);
                    } else if ("bar".equals(todayMode)) {
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(0xFF3DA5FF);
                        canvas.drawRect(cx - cell * 0.32f, rowTop + cell - dp(4), cx + cell * 0.32f, rowTop + cell - dp(1), paint);
                        paint.setColor(Color.WHITE);
                    } else if ("dot".equals(todayMode)) {
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(Color.WHITE);
                    } else {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(dp(1));
                        paint.setColor(0xFF3DA5FF);
                        canvas.drawCircle(cx, mid, cell * 0.36f, paint);
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(Color.WHITE);
                    }
                } else {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(col >= 5 ? 0xFF9BB8DD : Color.WHITE);
                }
                canvas.drawText(text, cx, cy, paint);
                if (day == today && "dot".equals(todayMode)) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF3DA5FF);
                    canvas.drawCircle(cx, rowTop + cell - dp(3), dp(2), paint);
                }
            }
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setColor(0xFF8A8A8A);
        paint.setTextSize(sp(12));
        String caption = "2".equals(mode) ? Tr.t("Вместо всего") : Tr.t("Поверх");
        if ("1".equals(pref("aod_num_center", "1"))) {
            caption = caption + Tr.t(" · числа по центру");
        }
        canvas.drawText(caption, dp(12), h - dp(12), paint);
        postInvalidateDelayed(1000L);
    }

    private float dayMul() {
        try {
            int raw = Integer.parseInt(pref("aod_day_size", "100"));
            if (raw < 50) {
                raw = 50;
            }
            if (raw > 200) {
                raw = 200;
            }
            return raw / 100f;
        } catch (Throwable t) {
            return 1f;
        }
    }

    private String pref(String key, String fallback) {
        String value = TargetStore.get(getContext(), key, fallback);
        return value == null || value.length() == 0 ? fallback : value;
    }

    private float pct(String key, int fallback) {
        try {
            return Integer.parseInt(pref(key, String.valueOf(fallback))) / 100f;
        } catch (Throwable t) {
            return fallback / 100f;
        }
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
