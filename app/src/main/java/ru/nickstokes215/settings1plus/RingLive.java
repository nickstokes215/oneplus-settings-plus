package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Кольцо вокруг выреза на обычном экране. Ждать погашенный экран не нужно.
 */
public final class RingLive {

    private RingLive() {
    }

    public static void show(Activity activity) {
        Tr.attach(activity);
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xCC000000);
        root.setFitsSystemWindows(false);
        root.setPadding(0, 0, 0, 0);
        boolean profi = installed(activity, "com.lonelycatgames.PM");
        Stage stage = new Stage(activity, profi);
        root.addView(stage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 220)));
        ScrollView scroll = new ScrollView(activity);
        LinearLayout bars = new LinearLayout(activity);
        bars.setOrientation(LinearLayout.VERTICAL);
        TextView caption = new TextView(activity);
        caption.setText(Tr.t("Серый круг — реальный вырез камеры, в том же месте и размере. Кольца не уменьшаются. Красная линия — край экрана: что уходит за неё, на экране уже не видно."));
        caption.setTextColor(Color.WHITE);
        caption.setTextSize(13);
        caption.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 4));
        bars.addView(caption);
        bars.addView(bar(activity, stage, "Отступ звонка от выреза", "aod_ring_out", 8, 0xFF3DA5FF, false));
        bars.addView(bar(activity, stage, "Толщина звонка", "aod_ring_th", 4, 0xFF3DA5FF, true));
        bars.addView(bar(activity, stage, "Отступ SMS от выреза", "aod_sms_out", 16, 0xFF3DDB7A, false));
        bars.addView(bar(activity, stage, "Толщина SMS", "aod_sms_th", 4, 0xFF3DDB7A, true));
        bars.addView(bar(activity, stage, "Отступ Gmail от выреза", "aod_gmail_out", 24, 0xFFC026D3, false));
        bars.addView(bar(activity, stage, "Толщина Gmail", "aod_gmail_th", 4, 0xFFC026D3, true));
        if (profi) {
            bars.addView(bar(activity, stage, "Отступ ProfiMail от выреза", "aod_profi_out", 32, 0xFFA855F7, false));
            bars.addView(bar(activity, stage, "Толщина ProfiMail", "aod_profi_th", 4, 0xFFA855F7, true));
        }
        bars.addView(bar(activity, stage, "Отступ Telegram от выреза", "aod_tg_out", 40, 0xFFF5C518, false));
        bars.addView(bar(activity, stage, "Толщина Telegram", "aod_tg_th", 4, 0xFFF5C518, true));
        scroll.addView(bars);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        TextView close = new TextView(activity);
        close.setText(Tr.t("Закрыть"));
        close.setTextColor(Color.WHITE);
        close.setTextSize(18);
        close.setGravity(android.view.Gravity.CENTER);
        int pad = dp(activity, 16);
        close.setPadding(pad, pad, pad, pad + dp(activity, 12));
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            android.view.Window window = dialog.getWindow();
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams attrs = window.getAttributes();
                attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                window.setAttributes(attrs);
            }
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
            }
            window.getDecorView().setPadding(0, 0, 0, 0);
        }
        dialog.show();
    }

    private static LinearLayout bar(Activity activity, Stage stage, String title, String key, int fallback, int color, boolean thick) {
        Tr.attach(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(activity, 16), dp(activity, 4), dp(activity, 16), 0);
        TextView label = new TextView(activity);
        int now = read(activity, key, fallback);
        label.setText(title + ": " + now + " dp");
        label.setTextColor(color);
        label.setTextSize(15);
        SeekBar bar = new SeekBar(activity);
        bar.setMax(80);
        bar.setProgress(Math.max(0, Math.min(80, now)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int value = thick ? Math.max(1, progress) : progress;
                label.setText(title + ": " + value + " dp");
                TargetStore.put(activity, key, String.valueOf(value));
                try {
                    PrefsBus.send(activity);
                } catch (Throwable ignored) {
                }
                stage.invalidate();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        box.addView(label);
        box.addView(bar);
        return box;
    }

    private static int read(Activity activity, String key, int fallback) {
        Tr.attach(activity);
        try {
            return Integer.parseInt(TargetStore.get(activity, key, String.valueOf(fallback)));
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static boolean installed(Activity activity, String pkg) {
        Tr.attach(activity);
        try {
            activity.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int dp(Activity activity, int value) {
        Tr.attach(activity);
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static final class Stage extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Activity activity;

        private final boolean profi;

        Stage(Activity activity, boolean profi) {
            super(activity);
            this.activity = activity;
            this.profi = profi;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF101010);
            canvas.drawRect(0, 0, w, h, paint);
            float cx = w / 2f;
            float cy = dp(activity, 28);
            float hole = dp(activity, 14);
            try {
                WindowInsets insets = getRootWindowInsets();
                DisplayCutout cut = insets == null ? null : insets.getDisplayCutout();
                if (cut != null && cut.getBoundingRects() != null && !cut.getBoundingRects().isEmpty()) {
                    Rect pick = cut.getBoundingRects().get(0);
                    int[] loc = new int[2];
                    getLocationOnScreen(loc);
                    cx = pick.centerX() - loc[0];
                    cy = pick.centerY() - loc[1];
                    hole = Math.max(pick.width(), pick.height()) / 2f;
                }
            } catch (Throwable ignored) {
            }
            float farthest = hole;
            int count = profi ? 5 : 4;
            int[] colors = new int[count];
            String[] outKeys = new String[count];
            String[] thKeys = new String[count];
            int[] outFb = new int[count];
            int n = 0;
            colors[n] = 0xFF3DA5FF;
            outKeys[n] = "aod_ring_out";
            thKeys[n] = "aod_ring_th";
            outFb[n] = 8;
            n++;
            colors[n] = 0xFF3DDB7A;
            outKeys[n] = "aod_sms_out";
            thKeys[n] = "aod_sms_th";
            outFb[n] = 16;
            n++;
            colors[n] = 0xFFC026D3;
            outKeys[n] = "aod_gmail_out";
            thKeys[n] = "aod_gmail_th";
            outFb[n] = 24;
            n++;
            if (profi) {
                colors[n] = 0xFFA855F7;
                outKeys[n] = "aod_profi_out";
                thKeys[n] = "aod_profi_th";
                outFb[n] = 32;
                n++;
            }
            colors[n] = 0xFFF5C518;
            outKeys[n] = "aod_tg_out";
            thKeys[n] = "aod_tg_th";
            outFb[n] = 40;
            n++;
            for (int i = 0; i < n; i++) {
                float th = dp(activity, read(activity, thKeys[i], 4));
                float extra = dp(activity, read(activity, outKeys[i], outFb[i]));
                float radius = hole + th + extra;
                if (radius > farthest) {
                    farthest = radius;
                }
            }
            int want = Math.round(Math.max(cy, 0f) + farthest + dp(activity, 36));
            int cap = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.46f);
            int band = Math.max(dp(activity, 200), Math.min(want, cap));
            if (getLayoutParams() != null && Math.abs(getLayoutParams().height - band) > dp(activity, 6)) {
                getLayoutParams().height = band;
                post(this::requestLayout);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(activity, 2));
            paint.setColor(0xFFFF3355);
            canvas.drawLine(0f, 1f, w, 1f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(dp(activity, 11));
            canvas.drawText(Tr.t("край экрана"), dp(activity, 8), dp(activity, 16), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF2A2A2A);
            canvas.drawCircle(cx, cy, hole, paint);
            paint.setStyle(Paint.Style.STROKE);
            boolean split = "split".equals(TargetStore.get(activity, "aod_ring_mode", "nest")) && n > 1;
            if (split) {
                float radius = hole;
                float thick = dp(activity, 4);
                for (int i = 0; i < n; i++) {
                    float th = dp(activity, read(activity, thKeys[i], 4));
                    float extra = dp(activity, read(activity, outKeys[i], outFb[i]));
                    float next = hole + th / 2f + extra;
                    if (next > radius) {
                        radius = next;
                        thick = th;
                    }
                }
                float sweep = 360f / n;
                paint.setStrokeWidth(thick);
                for (int i = 0; i < n; i++) {
                    paint.setColor(colors[i]);
                    android.graphics.RectF oval = new android.graphics.RectF(
                            cx - radius, cy - radius, cx + radius, cy + radius);
                    canvas.drawArc(oval, -90f + sweep * i, sweep - 4f, false, paint);
                }
            } else {
                float prev = hole;
                for (int i = 0; i < n; i++) {
                    float th = dp(activity, read(activity, thKeys[i], 4));
                    float extra = dp(activity, read(activity, outKeys[i], outFb[i]));
                    float radius = hole + th / 2f + extra;
                    float min = prev + th / 2f + dp(activity, 3);
                    if (i > 0 && radius < min) {
                        radius = min;
                    }
                    paint.setStrokeWidth(th);
                    paint.setColor(colors[i]);
                    canvas.drawCircle(cx, cy, radius, paint);
                    prev = radius + th / 2f;
                }
            }
        }

        private int dp(Activity activity, int value) {
            return Math.round(value * activity.getResources().getDisplayMetrics().density);
        }
    }
}
