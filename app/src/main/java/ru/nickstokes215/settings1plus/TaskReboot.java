package ru.nickstokes215.settings1plus;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Пункт «Перезагрузка» в меню трёх точек карточки недавних приложений.
 * Первое нажатие меняет подпись, второе перезагружает телефон той же командой, что кнопка внизу модуля.
 */
public final class TaskReboot {

    private static final int TAG = 0x51a71093;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean hooked;

    private TaskReboot() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XposedBridge.hookAllMethods(PopupWindow.class, "showAtLocation", shown());
            XposedBridge.hookAllMethods(PopupWindow.class, "showAsDropDown", shown());
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: меню недавних " + t.getClass().getSimpleName());
        }
        try {
            XposedBridge.hookAllMethods(Dialog.class, "show", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Dialog)) {
                        return;
                    }
                    Dialog dialog = (Dialog) param.thisObject;
                    if (dialog.getWindow() == null) {
                        return;
                    }
                    View decor = dialog.getWindow().getDecorView();
                    if (decor == null) {
                        return;
                    }
                    decor.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                inject(decor);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof TextView)) {
                        return;
                    }
                    TextView view = (TextView) param.thisObject;
                    CharSequence text = view.getText();
                    if (!menuWord(text)) {
                        return;
                    }
                    view.post(new Runnable() {
                        @Override
                        public void run() {
                            View root = view.getRootView();
                            if (root == null) {
                                return;
                            }
                            try {
                                inject(root);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static XC_MethodHook shown() {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.thisObject instanceof PopupWindow)) {
                    return;
                }
                View content = ((PopupWindow) param.thisObject).getContentView();
                if (content == null) {
                    return;
                }
                content.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            inject(content);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        };
    }

    private static void inject(View content) {
        if ("1".equals(String.valueOf(content.getTag(TAG)))) {
            return;
        }
        String blob = texts(content).toLowerCase(java.util.Locale.ROOT);
        int hits = 0;
        if (blob.contains("раздел") || blob.contains("split")) {
            hits++;
        }
        if (blob.contains("приложен") || blob.contains("app info")) {
            hits++;
        }
        if (blob.contains("скрыть") || blob.contains("hide content") || blob.contains("скрыть контент")) {
            hits++;
        }
        if (blob.contains("блокир") || blob.contains("заблок") || blob.contains("lock app")) {
            hits++;
        }
        if (blob.contains("управля") || blob.contains("manage")) {
            hits++;
        }
        if (blob.contains("закрыть активн")) {
            hits++;
        }
        if (hits < 2) {
            return;
        }
        if (hasLabel(content, "перезагруз")) {
            content.setTag(TAG, "1");
            return;
        }
        ViewGroup host = unwrap(findHost(content));
        if (host == null) {
            return;
        }
        host.addView(row(host));
        content.setTag(TAG, "1");
    }

    private static View row(ViewGroup host) {
        Context ctx = host.getContext();
        int density = Math.round(ctx.getResources().getDisplayMetrics().density);
        if (density < 1) {
            density = 1;
        }
        LinearLayout line = new LinearLayout(ctx);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        int pad = 14 * density;
        line.setPadding(pad, 12 * density, pad, 12 * density);
        line.setMinimumHeight(48 * density);
        ImageView icon = new ImageView(ctx);
        int size = 24 * density;
        icon.setImageDrawable(power(ctx, size, sampleColor(host)));
        line.addView(icon, new LinearLayout.LayoutParams(size, size));
        TextView label = new TextView(ctx);
        label.setText("Перезагрузка");
        label.setTextColor(sampleColor(host));
        label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        label.setPadding(12 * density, 0, 0, 0);
        line.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x00000000);
        line.setBackground(bg);
        line.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Object armed = v.getTag();
                long now = android.os.SystemClock.uptimeMillis();
                if (armed instanceof Long && now - ((Long) armed).longValue() < 2500L) {
                    v.setEnabled(false);
                    label.setText("Перезагрузка…");
                    reboot(v.getContext());
                    return;
                }
                v.setTag(Long.valueOf(now));
                label.setText("Ещё раз — перезагрузка");
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (v.getTag() instanceof Long && now == ((Long) v.getTag()).longValue()) {
                            label.setText("Перезагрузка");
                            v.setTag(null);
                        }
                    }
                }, 2500L);
            }
        });
        return line;
    }

    /** Та же команда, что кнопка «Перезагрузка» внизу модуля. */
    public static void reboot(Context ctx) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String[] bins = {
                        "su",
                        "/system/bin/su",
                        "/debug_ramdisk/su",
                        "/data/adb/ksu/bin/su",
                        "/data/adb/magisk/su"
                };
                String script = "svc power reboot || reboot || /system/bin/reboot\nexit\n";
                for (int i = 0; i < bins.length; i++) {
                    try {
                        Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                        process.getOutputStream().write(script.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        process.getOutputStream().flush();
                        process.getOutputStream().close();
                        if (process.waitFor(12, java.util.concurrent.TimeUnit.SECONDS) && process.exitValue() == 0) {
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                XposedBridge.log("SettingsPlus: перезагрузка не ушла, root не ответил");
            }
        }, "s1p-reboot").start();
    }

    private static int sampleColor(ViewGroup host) {
        int color = textColor(host, 0);
        return color == 0 ? 0xFFF2F2F2 : color;
    }

    private static int textColor(View view, int depth) {
        if (view == null || depth > 5) {
            return 0;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.length() > 0) {
                return ((TextView) view).getCurrentTextColor();
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                int color = textColor(group.getChildAt(i), depth + 1);
                if (color != 0) {
                    return color;
                }
            }
        }
        return 0;
    }

    private static BitmapDrawable power(Context ctx, int size, int color) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(2f, size * 0.08f));
        float inset = size * 0.18f;
        canvas.drawArc(inset, inset, size - inset, size - inset, 130f, 280f, false, paint);
        canvas.drawLine(size / 2f, size * 0.08f, size / 2f, size * 0.46f, paint);
        return new BitmapDrawable(ctx.getResources(), bitmap);
    }

    private static boolean menuWord(CharSequence text) {
        if (text == null) {
            return false;
        }
        String low = text.toString().toLowerCase(java.util.Locale.ROOT);
        return low.contains("раздел") || low.contains("split")
                || low.contains("приложен") || low.contains("app info")
                || low.contains("скрыть") || low.contains("блокир")
                || low.contains("управля") || low.contains("закрыть активн")
                || low.contains("сведения");
    }

    private static ViewGroup unwrap(ViewGroup group) {
        if (group == null) {
            return null;
        }
        String name = group.getClass().getName();
        if (name.contains("Recycler") || name.contains("ListView") || name.contains("AdapterView")) {
            Object parent = group.getParent();
            if (parent instanceof ViewGroup) {
                return (ViewGroup) parent;
            }
        }
        return group;
    }

    private static ViewGroup findHost(View root) {
        ViewGroup[] best = new ViewGroup[1];
        int[] score = new int[1];
        walkHost(root, best, score, 0);
        return best[0];
    }

    private static void walkHost(View view, ViewGroup[] best, int[] score, int depth) {
        if (!(view instanceof ViewGroup) || depth > 16) {
            return;
        }
        ViewGroup group = (ViewGroup) view;
        String blob = texts(group).toLowerCase(java.util.Locale.ROOT);
        int hits = 0;
        if (blob.contains("приложен") || blob.contains("app info")) {
            hits++;
        }
        if (blob.contains("раздел") || blob.contains("split")) {
            hits++;
        }
        if (blob.contains("управля") || blob.contains("скрыть") || blob.contains("блокир")) {
            hits++;
        }
        if (hits > score[0] && group.getChildCount() >= 2 && group.getChildCount() <= 16) {
            boolean vertical = !(group instanceof LinearLayout)
                    || ((LinearLayout) group).getOrientation() == LinearLayout.VERTICAL;
            if (vertical) {
                score[0] = hits;
                best[0] = group;
            }
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            walkHost(group.getChildAt(i), best, score, depth + 1);
        }
    }

    private static boolean hasLabel(View view, String piece) {
        return texts(view).toLowerCase(java.util.Locale.ROOT).contains(piece);
    }

    private static String texts(View view) {
        StringBuilder out = new StringBuilder();
        collect(view, out, 0);
        return out.toString();
    }

    private static void collect(View view, StringBuilder out, int depth) {
        if (view == null || depth > 14) {
            return;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                out.append(' ').append(text);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), out, depth + 1);
            }
        }
    }
}
