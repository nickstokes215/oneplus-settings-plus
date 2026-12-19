package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Looper;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Две шкалы сигнала в одной иконке статус-бара. Вторую иконку прячем, дерево не дополняем.
 * Одна шкала обычная, вторая отражена по вертикали, между ними диагональ.
 */
public final class DualSignal {

    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint LINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path CLIP = new Path();
    private static final ArrayList<WeakReference<View>> SEEN = new ArrayList<WeakReference<View>>();
    private static boolean logged;
    private static boolean loggedHide;
    private static long levelsAt;
    private static int levelA = -1;
    private static int levelB = -1;

    private DualSignal() {
    }

    public static void install(ClassLoader loader) {
        hook(loader, "android.widget.ImageView", "onDraw");
        hook(loader, "android.view.View", "dispatchDraw");
        XposedBridge.log("SettingsPlus: двойной сигнал слушается");
    }

    private static void hook(ClassLoader loader, String className, String method) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, loader);
            XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View) || !(param.args != null && param.args.length > 0
                                && param.args[0] instanceof Canvas)) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        if (isSecondary(view) || isPrimary(view)) {
                            param.setResult(null);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("SettingsPlus: двойной сигнал before " + t);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View) || !(param.args != null && param.args.length > 0
                                && param.args[0] instanceof Canvas)) {
                            return;
                        }
                        draw((View) param.thisObject, (Canvas) param.args[0]);
                    } catch (Throwable t) {
                        XposedBridge.log("SettingsPlus: двойной сигнал after " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: двойной сигнал хук " + className + " " + t);
        }
    }

    private static void draw(View view, Canvas canvas) {
        if (view == null || canvas == null || Looper.myLooper() != Looper.getMainLooper()) {
            return;
        }
        if (!enabled(view.getContext())) {
            restore(view);
            return;
        }
        if (!signalView(view) || inShade(view)) {
            return;
        }
        remember(view);
        if (!logged) {
            logged = true;
            XposedBridge.log("SettingsPlus: кандидат сигнала " + view.getClass().getName()
                    + " id=" + entry(view) + " " + view.getWidth() + "x" + view.getHeight());
        }
        List<View> pair = pairOf(view);
        if (pair.size() < 2) {
            return;
        }
        View first = pair.get(0);
        View second = pair.get(1);
        hide(second);
        widen(first);
        if (view != first) {
            return;
        }
        int[] levels = levels(view.getContext());
        int a = levels[0] < 0 ? 3 : levels[0];
        int b = levels[1] < 0 ? 3 : levels[1];
        paint(view, canvas, a, b);
    }

    private static void paint(View view, Canvas canvas, int a, int b) {
        float left = view.getPaddingLeft();
        float top = view.getPaddingTop();
        float width = view.getWidth() - left - view.getPaddingRight();
        float height = view.getHeight() - top - view.getPaddingBottom();
        if (width < 8f || height < 8f) {
            return;
        }
        boolean dark = night(view);
        int on = dark ? 0xFFFFFFFF : 0xFF111111;
        int off = dark ? 0x66FFFFFF : 0x44111111;
        FILL.setStyle(Paint.Style.FILL);
        LINE.setStyle(Paint.Style.STROKE);
        LINE.setStrokeWidth(Math.max(1f, width * 0.06f));
        LINE.setColor(on);
        canvas.save();
        CLIP.reset();
        CLIP.moveTo(left, top);
        CLIP.lineTo(left + width, top);
        CLIP.lineTo(left, top + height);
        CLIP.close();
        canvas.clipPath(CLIP);
        bars(canvas, left + width * 0.06f, top + height * 0.08f, width * 0.42f, height * 0.84f, a, on, off, false);
        canvas.restore();
        canvas.save();
        CLIP.reset();
        CLIP.moveTo(left + width, top);
        CLIP.lineTo(left + width, top + height);
        CLIP.lineTo(left, top + height);
        CLIP.close();
        canvas.clipPath(CLIP);
        bars(canvas, left + width * 0.52f, top + height * 0.08f, width * 0.42f, height * 0.84f, b, on, off, true);
        canvas.restore();
        canvas.drawLine(left + width * 0.08f, top + height * 0.92f, left + width * 0.92f, top + height * 0.08f, LINE);
    }

    private static void bars(Canvas canvas, float x, float y, float width, float height,
                             int level, int on, int off, boolean flipped) {
        int count = 4;
        float gap = width * 0.12f;
        float bar = (width - gap * (count - 1)) / count;
        if (bar < 1f) {
            bar = 1f;
        }
        for (int i = 0; i < count; i++) {
            float h = height * (0.35f + 0.65f * (i + 1) / count);
            float bx = x + i * (bar + gap);
            float by = flipped ? y : y + height - h;
            FILL.setColor(i < level ? on : off);
            canvas.drawRoundRect(bx, by, bx + bar, by + h, bar * 0.3f, bar * 0.3f, FILL);
        }
    }

    private static boolean enabled(Context context) {
        PrefsBus.pull(context);
        return "1".equals(PrefsBus.peek("dual_signal"));
    }

    private static boolean signalView(View view) {
        if (view == null || view.getWidth() < 8 || view.getHeight() < 8) {
            return false;
        }
        float density = view.getResources().getDisplayMetrics().density;
        if (view.getWidth() > density * 48f || view.getHeight() > density * 36f) {
            return false;
        }
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        if (loc[1] > density * 48f) {
            return false;
        }
        String name = view.getClass().getName().toLowerCase(Locale.ROOT);
        String id = entry(view);
        String desc = view.getContentDescription() == null ? ""
                : view.getContentDescription().toString().toLowerCase(Locale.ROOT);
        String blob = name + " " + id + " " + desc;
        if (blob.contains("wifi") || blob.contains("wlan") || blob.contains("battery")
                || blob.contains("clock") || blob.contains("alarm") || blob.contains("bluetooth")
                || blob.contains("headset") || blob.contains("vpn") || blob.contains("airplane")
                || blob.contains("location") || blob.contains("nfc") || blob.contains("cast")
                || blob.contains("hotspot") || blob.contains("data_saver") || blob.contains("qs")) {
            return false;
        }
        if (blob.contains("mobile") || blob.contains("signal") || blob.contains("sim")
                || blob.contains("cellular") || blob.contains("сигнал") || blob.contains("сеть")
                || blob.contains("оператор")) {
            return true;
        }
        return view instanceof ImageView && loc[0] > view.getResources().getDisplayMetrics().widthPixels * 0.45f;
    }

    private static boolean inStatus(View view) {
        View cursor = view;
        for (int i = 0; i < 10 && cursor != null; i++) {
            String name = cursor.getClass().getName().toLowerCase(Locale.ROOT);
            String id = entry(cursor);
            if (name.contains("statusbar") || name.contains("status_bar") || id.contains("status_bar")
                    || id.contains("statusbar")) {
                return true;
            }
            if (!(cursor.getParent() instanceof View)) {
                break;
            }
            cursor = (View) cursor.getParent();
        }
        return false;
    }

    private static boolean inShade(View view) {
        View cursor = view;
        for (int i = 0; i < 8 && cursor != null; i++) {
            String name = cursor.getClass().getName().toLowerCase(Locale.ROOT);
            if (name.contains("shade") || name.contains("qspanel") || name.contains("quicksettings")
                    || name.contains("notificationpanel")) {
                return true;
            }
            if (!(cursor.getParent() instanceof View)) {
                break;
            }
            cursor = (View) cursor.getParent();
        }
        return false;
    }

    private static void remember(View view) {
        for (int i = SEEN.size() - 1; i >= 0; i--) {
            View old = SEEN.get(i).get();
            if (old == null) {
                SEEN.remove(i);
            } else if (old == view) {
                return;
            }
        }
        SEEN.add(new WeakReference<View>(view));
    }

    private static List<View> pairOf(View current) {
        ArrayList<View> list = new ArrayList<View>();
        for (int i = 0; i < SEEN.size(); i++) {
            View view = SEEN.get(i).get();
            if (view == null || !view.isAttachedToWindow() || view.getVisibility() == View.GONE) {
                continue;
            }
            if (!signalView(view)) {
                continue;
            }
            list.add(view);
        }
        list.sort((a, b) -> {
            int ax = 0;
            int bx = 0;
            try {
                int[] loc = new int[2];
                a.getLocationOnScreen(loc);
                ax = loc[0];
                b.getLocationOnScreen(loc);
                bx = loc[0];
            } catch (Throwable ignored) {
            }
            return Integer.compare(ax, bx);
        });
        if (list.size() > 2) {
            return new ArrayList<View>(list.subList(0, 2));
        }
        return list;
    }

    private static boolean isPrimary(View view) {
        if (!enabled(view.getContext()) || !signalView(view) || inShade(view)) {
            return false;
        }
        List<View> pair = pairOf(view);
        return pair.size() >= 2 && view == pair.get(0);
    }

    private static boolean isSecondary(View view) {
        if (!enabled(view.getContext()) || !signalView(view) || inShade(view)) {
            return false;
        }
        List<View> pair = pairOf(view);
        return pair.size() >= 2 && view == pair.get(1);
    }

    private static void widen(View view) {
        if (view == null) {
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        int want = (int) (density * 28f);
        if (view.getWidth() >= want) {
            return;
        }
        view.post(() -> {
            try {
                ViewGroup.LayoutParams lp = view.getLayoutParams();
                if (lp != null && lp.width < want) {
                    lp.width = want;
                    view.setLayoutParams(lp);
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private static void hide(View view) {
        if (view == null || view.getVisibility() == View.GONE) {
            return;
        }
        view.post(() -> {
            try {
                if (enabled(view.getContext()) && view.getVisibility() != View.GONE) {
                    view.setVisibility(View.GONE);
                    if (!loggedHide) {
                        loggedHide = true;
                        XposedBridge.log("SettingsPlus: вторая иконка сигнала скрыта");
                    }
                }
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: скрытие сигнала " + t);
            }
        });
    }

    private static void restore(View view) {
        if (view != null && view.getVisibility() == View.GONE && signalView(view)) {
            view.post(() -> {
                try {
                    if (!enabled(view.getContext()) && view.getVisibility() == View.GONE) {
                        view.setVisibility(View.VISIBLE);
                    }
                } catch (Throwable ignored) {
                }
            });
        }
    }

    private static int[] levels(Context context) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - levelsAt < 1500 && levelA >= 0 && levelB >= 0) {
            return new int[]{levelA, levelB};
        }
        levelsAt = now;
        levelA = -1;
        levelB = -1;
        try {
            SubscriptionManager subs = context.getSystemService(SubscriptionManager.class);
            TelephonyManager base = context.getSystemService(TelephonyManager.class);
            if (subs == null || base == null) {
                return new int[]{levelA, levelB};
            }
            List<SubscriptionInfo> list = subs.getActiveSubscriptionInfoList();
            if (list == null || list.size() < 2) {
                return new int[]{levelA, levelB};
            }
            levelA = levelOf(base, list.get(0).getSubscriptionId());
            levelB = levelOf(base, list.get(1).getSubscriptionId());
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: уровни сигнала " + t);
        }
        return new int[]{levelA, levelB};
    }

    private static int levelOf(TelephonyManager base, int subId) {
        try {
            TelephonyManager one = base.createForSubscriptionId(subId);
            SignalStrength strength = one.getSignalStrength();
            if (strength == null) {
                return 0;
            }
            int level = strength.getLevel();
            if (level < 0) {
                return 0;
            }
            if (level > 4) {
                return 4;
            }
            return level;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static boolean night(View view) {
        try {
            int night = view.getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            return night != android.content.res.Configuration.UI_MODE_NIGHT_NO;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static String entry(View view) {
        try {
            int id = view.getId();
            if (id == View.NO_ID) {
                return "";
            }
            return view.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }
}
