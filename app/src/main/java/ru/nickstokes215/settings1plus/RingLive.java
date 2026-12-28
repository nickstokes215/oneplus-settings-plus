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
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xCC000000);
        boolean profi = installed(activity, "com.lonelycatgames.PM");
        Stage stage = new Stage(activity, profi);
        root.addView(stage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.1f));
        ScrollView scroll = new ScrollView(activity);
        LinearLayout bars = new LinearLayout(activity);
        bars.setOrientation(LinearLayout.VERTICAL);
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
        scroll.addView(bars);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        TextView close = new TextView(activity);
        close.setText("Закрыть");
        close.setTextColor(Color.WHITE);
        close.setTextSize(18);
        close.setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 16), dp(activity, 20));
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close);
        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        }
        dialog.show();
    }

    private static LinearLayout bar(Activity activity, Stage stage, String title, String key, int fallback, int color, boolean thick) {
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
        try {
            return Integer.parseInt(TargetStore.get(activity, key, String.valueOf(fallback)));
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static boolean installed(Activity activity, String pkg) {
        try {
            activity.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int dp(Activity activity, int value) {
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
                    getLocationInWindow(loc);
                    cx = pick.centerX() - loc[0];
                    cy = pick.centerY() - loc[1];
                    hole = Math.max(pick.width(), pick.height()) / 2f;
                }
            } catch (Throwable ignored) {
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF2A2A2A);
            canvas.drawCircle(cx, cy, hole, paint);
            int[] colors = {0xFF3DA5FF, 0xFF3DDB7A, 0xFFC026D3, 0xFFA855F7};
            String[] outKeys = {"aod_ring_out", "aod_sms_out", "aod_gmail_out", "aod_profi_out"};
            String[] thKeys = {"aod_ring_th", "aod_sms_th", "aod_gmail_th", "aod_profi_th"};
            int[] outFb = {8, 16, 24, 32};
            float prev = hole;
            paint.setStyle(Paint.Style.STROKE);
            int count = profi ? 4 : 3;
            for (int i = 0; i < count; i++) {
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
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(activity, 14));
            canvas.drawText("Серый круг — вырез. Число — на сколько dp линия отходит от его края.", w / 2f, h * 0.72f, paint);
        }

        private int dp(Activity activity, int value) {
            return Math.round(value * activity.getResources().getDisplayMetrics().density);
        }
    }
}
