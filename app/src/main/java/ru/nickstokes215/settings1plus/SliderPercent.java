package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.AbsSeekBar;

import java.io.File;
import java.io.FileInputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Проценты на шкалах яркости и громкости. Рисуются в onDraw, дерево SystemUI не меняется.
 */
public final class SliderPercent {

    private static final int TAG_KIND = 0x51a71003;
    private static final int KIND_NO = 3;
    private static final int KIND_BRIGHT = 1;
    private static final int KIND_VOL = 2;
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final ArrayList<WeakReference<View>> SEEN = new ArrayList<WeakReference<View>>();
    private static boolean receiverOn;
    private static boolean loggedBright;
    private static boolean loggedVol;
    private static long prefsAt;
    private static String prefsXml = "";

    private SliderPercent() {
    }

    public static void install(ClassLoader loader) {
        try {
            Class<?> bar = XposedHelpers.findClass("android.widget.AbsSeekBar", loader);
            XposedBridge.hookAllMethods(bar, "onDraw", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof AbsSeekBar)) {
                            return;
                        }
                        Canvas canvas = null;
                        if (param.args != null) {
                            for (int i = 0; i < param.args.length; i++) {
                                if (param.args[i] instanceof Canvas) {
                                    canvas = (Canvas) param.args[i];
                                    break;
                                }
                            }
                        }
                        draw((AbsSeekBar) param.thisObject, canvas);
                    } catch (Throwable t) {
                        XposedBridge.log("SettingsPlus: процент шкалы не нарисован");
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log("SettingsPlus: проценты шкал слушаются");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: проценты шкал не хукаются");
            XposedBridge.log(t);
        }
    }

    private static void draw(AbsSeekBar bar, Canvas canvas) {
        if (bar == null || canvas == null) {
            return;
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            return;
        }
        int kind = kindOf(bar);
        if (kind != KIND_BRIGHT && kind != KIND_VOL) {
            return;
        }
        if (!enabled(kind)) {
            return;
        }
        if (dragOnly() && !bar.isPressed()) {
            return;
        }
        int percent = percentOf(bar);
        if (percent < 0) {
            return;
        }
        String label = Integer.toString(percent) + "%";
        float width = bar.getWidth() - bar.getPaddingLeft() - bar.getPaddingRight();
        float height = bar.getHeight() - bar.getPaddingTop() - bar.getPaddingBottom();
        if (width < 8f || height < 8f) {
            return;
        }
        boolean dark = night(bar.getContext());
        PAINT.setStyle(Paint.Style.FILL);
        PAINT.setFakeBoldText(true);
        PAINT.setTextAlign(Paint.Align.LEFT);
        float size = Math.min(height * 0.55f, width * 0.45f);
        if (size < 8f) {
            size = 8f;
        }
        PAINT.setTextSize(size);
        float textWidth = PAINT.measureText(label);
        int guard = 0;
        while (textWidth > width * 0.92f && PAINT.getTextSize() > 8f && guard < 6) {
            PAINT.setTextSize(PAINT.getTextSize() * 0.86f);
            textWidth = PAINT.measureText(label);
            guard++;
        }
        float x = bar.getPaddingLeft() + (width - textWidth) / 2f;
        float y = bar.getPaddingTop() + height / 2f - (PAINT.ascent() + PAINT.descent()) / 2f;
        PAINT.setShadowLayer(bar.getResources().getDisplayMetrics().density * 1.5f, 0f, 0f, dark ? 0xCC000000 : 0xE6FFFFFF);
        PAINT.setColor(dark ? 0xFFF4F6F8 : 0xFF101114);
        canvas.drawText(label, x, y, PAINT);
        remember(bar);
        if (kind == KIND_BRIGHT && !loggedBright) {
            loggedBright = true;
            XposedBridge.log("SettingsPlus: процент яркости " + label);
        }
        if (kind == KIND_VOL && !loggedVol) {
            loggedVol = true;
            XposedBridge.log("SettingsPlus: процент громкости " + label);
        }
    }

    private static int percentOf(AbsSeekBar bar) {
        int max = bar.getMax();
        int min = 0;
        if (Build.VERSION.SDK_INT >= 26) {
            min = bar.getMin();
        }
        int span = max - min;
        if (span <= 0) {
            return -1;
        }
        int progress = bar.getProgress();
        if (progress < min) {
            progress = min;
        }
        if (progress > max) {
            progress = max;
        }
        int percent = Math.round((progress - min) * 100f / span);
        if (percent < 0) {
            return 0;
        }
        if (percent > 100) {
            return 100;
        }
        return percent;
    }

    private static int kindOf(View view) {
        try {
            Object cached = view.getTag(TAG_KIND);
            if (cached instanceof Integer) {
                return ((Integer) cached).intValue();
            }
            int kind = KIND_NO;
            View cursor = view;
            for (int i = 0; i < 8 && cursor != null; i++) {
                String name = cursor.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                String id = entry(cursor);
                if (name.contains("brightness") || id.contains("brightness")) {
                    kind = KIND_BRIGHT;
                    break;
                }
                if (name.contains("volume") || id.contains("volume")) {
                    kind = KIND_VOL;
                    break;
                }
                if (!(cursor.getParent() instanceof View)) {
                    break;
                }
                cursor = (View) cursor.getParent();
            }
            view.setTag(TAG_KIND, Integer.valueOf(kind));
            return kind;
        } catch (Throwable t) {
            return KIND_NO;
        }
    }

    private static String entry(View view) {
        try {
            int id = view.getId();
            if (id == 0 || id == View.NO_ID) {
                return "";
            }
            return view.getResources().getResourceEntryName(id).toLowerCase(java.util.Locale.ROOT);
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean night(Context context) {
        if (context == null) {
            return true;
        }
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode != Configuration.UI_MODE_NIGHT_NO;
    }

    private static boolean enabled(int kind) {
        if (kind == KIND_BRIGHT) {
            return "1".equals(flag("qs_pct_bright", "0"));
        }
        if (kind == KIND_VOL) {
            return "1".equals(flag("qs_pct_vol", "0"));
        }
        return false;
    }

    private static boolean dragOnly() {
        return "1".equals(flag("qs_pct_drag", "0"));
    }

    private static void remember(View view) {
        for (int i = SEEN.size() - 1; i >= 0; i--) {
            View has = SEEN.get(i).get();
            if (has == null) {
                SEEN.remove(i);
                continue;
            }
            if (has == view) {
                ensureReceiver(view.getContext());
                return;
            }
        }
        if (SEEN.size() > 24) {
            SEEN.remove(0);
        }
        SEEN.add(new WeakReference<View>(view));
        ensureReceiver(view.getContext());
    }

    private static void ensureReceiver(Context context) {
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                try {
                    prefsAt = 0L;
                    for (int i = SEEN.size() - 1; i >= 0; i--) {
                        View view = SEEN.get(i).get();
                        if (view == null) {
                            SEEN.remove(i);
                            continue;
                        }
                        view.postInvalidateOnAnimation();
                    }
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(QsLabels.REFRESH);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            receiverOn = true;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: приёмник процентов не встал");
        }
    }

    private static String flag(String key, String fallback) {
        String xml = prefs();
        if (xml == null || xml.length() == 0) {
            return fallback;
        }
        String needle = "name=\"" + key + "\">";
        int at = xml.indexOf(needle);
        if (at < 0) {
            return fallback;
        }
        int start = at + needle.length();
        int end = xml.indexOf('<', start);
        if (end < start) {
            return fallback;
        }
        String value = xml.substring(start, end).trim();
        if (value.length() == 0) {
            return fallback;
        }
        return value;
    }

    private static String prefs() {
        long now = SystemClock.uptimeMillis();
        if (now - prefsAt < 400L && prefsXml != null) {
            return prefsXml;
        }
        prefsAt = now;
        String[] paths = {
                "/data/user/0/ru.nickstokes215.settings1plus/shared_prefs/targets.xml",
                "/data/data/ru.nickstokes215.settings1plus/shared_prefs/targets.xml"
        };
        for (int i = 0; i < paths.length; i++) {
            String text = read(paths[i]);
            if (text != null) {
                prefsXml = text;
                return text;
            }
        }
        prefsXml = "";
        return "";
    }

    private static String read(String path) {
        FileInputStream in = null;
        try {
            File file = new File(path);
            if (!file.isFile() || file.length() > 200000L) {
                return null;
            }
            in = new FileInputStream(file);
            byte[] buf = new byte[(int) file.length()];
            int got = 0;
            while (got < buf.length) {
                int n = in.read(buf, got, buf.length - got);
                if (n < 0) {
                    break;
                }
                got += n;
            }
            return new String(buf, 0, got, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
