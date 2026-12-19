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
    private static final ArrayList<WeakReference<View>> LOCKED = new ArrayList<WeakReference<View>>();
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
        lock(first);
        lock(second);
        hide(second);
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
        FILL.setStyle(Paint.Style.FILL);
        LINE.setStyle(Paint.Style.STROKE);
        LINE.setStrokeCap(Paint.Cap.ROUND);
        LINE.setStrokeWidth(Math.max(2f, Math.min(width, height) * 0.11f));
        LINE.setColor(on);
        float right = left + width;
        float bottom = top + height;
        canvas.save();
        CLIP.reset();
        CLIP.moveTo(left, top);
        CLIP.lineTo(right, top);
        CLIP.lineTo(left, bottom);
        CLIP.close();
        canvas.clipPath(CLIP);
        bars(canvas, left + width * 0.06f, top + height * 0.08f, width * 0.55f, height * 0.78f, a, on, false);
        canvas.restore();
        canvas.save();
        CLIP.reset();
        CLIP.moveTo(right, top);
        CLIP.lineTo(right, bottom);
        CLIP.lineTo(left, bottom);
        CLIP.close();
        canvas.clipPath(CLIP);
        bars(canvas, left + width * 0.40f, top + height * 0.14f, width * 0.55f, height * 0.78f, b, on, true);
        canvas.restore();
        canvas.drawLine(left + width * 0.04f, bottom - height * 0.06f, right - width * 0.04f, top + height * 0.06f, LINE);
    }

    /** Сплошные палочки, без пустых. Вторая шкала отражена: растёт вниз. */
    private static void bars(Canvas canvas, float x, float y, float width, float height,
                             int level, int on, boolean flipped) {
        int count = 4;
        int shown = level <= 0 ? 1 : Math.min(level, count);
        float gap = width * 0.10f;
        float bar = (width - gap * (count - 1)) / count;
        if (bar < 1.2f) {
            bar = 1.2f;
        }
        FILL.setColor(on);
        for (int i = 0; i < shown; i++) {
            float h = height * (0.38f + 0.62f * (i + 1) / count);
            float bx = x + i * (bar + gap);
            float by = flipped ? y : y + height - h;
            canvas.drawRoundRect(bx, by, bx + bar, by + h, bar * 0.35f, bar * 0.35f, FILL);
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
        String slot = slotName(view);
        if ("wifi".equals(slot) || "battery".equals(slot) || "ethernet".equals(slot)) {
            return false;
        }
        if ("mobile".equals(slot)) {
            return true;
        }
        String name = view.getClass().getName().toLowerCase(Locale.ROOT);
        String id = entry(view);
        String desc = view.getContentDescription() == null ? ""
                : view.getContentDescription().toString().toLowerCase(Locale.ROOT);
        String blob = name + " " + id + " " + desc + " " + slot;
        if (blob.contains("wifi") || blob.contains("wlan") || blob.contains("battery")
                || blob.contains("clock") || blob.contains("alarm") || blob.contains("bluetooth")
                || blob.contains("headset") || blob.contains("vpn") || blob.contains("airplane")
                || blob.contains("location") || blob.contains("nfc") || blob.contains("cast")
                || blob.contains("hotspot") || blob.contains("data_saver") || blob.contains("qs")
                || blob.contains("speed") || blob.contains("container")) {
            return false;
        }
        return blob.contains("mobile") || blob.contains("cellular") || blob.contains("sim")
                || blob.contains("сотов") || blob.contains("сигнал");
    }

    /** Слот иконки статус-бара. У сотовой связи это «mobile». Чужие слоты не трогаем. */
    private static String slotName(View view) {
        String[] fields = new String[]{"mSlot", "slot", "mIconSlot"};
        for (int i = 0; i < fields.length; i++) {
            try {
                Object value = XposedHelpers.getObjectField(view, fields[i]);
                if (value instanceof String && ((String) value).length() > 0) {
                    return ((String) value).toLowerCase(Locale.ROOT);
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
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

    private static void lock(View view) {
        for (int i = LOCKED.size() - 1; i >= 0; i--) {
            View old = LOCKED.get(i).get();
            if (old == null) {
                LOCKED.remove(i);
            } else if (old == view) {
                return;
            }
        }
        LOCKED.add(new WeakReference<View>(view));
    }

    private static boolean locked(View view) {
        for (int i = 0; i < LOCKED.size(); i++) {
            if (LOCKED.get(i).get() == view) {
                return true;
            }
        }
        return false;
    }

    private static List<View> pairOf(View current) {
        ArrayList<View> list = new ArrayList<View>();
        for (int i = 0; i < SEEN.size(); i++) {
            View view = SEEN.get(i).get();
            if (view == null || !view.isAttachedToWindow()) {
                continue;
            }
            if (view.getVisibility() == View.GONE && !locked(view)) {
                continue;
            }
            if (!locked(view) && !signalView(view)) {
                continue;
            }
            list.add(view);
        }
        list.sort((a, b) -> {
            if (a.getVisibility() == View.GONE && b.getVisibility() != View.GONE) {
                return 1;
            }
            if (b.getVisibility() == View.GONE && a.getVisibility() != View.GONE) {
                return -1;
            }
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

    private static WeakReference<View> hiddenSlot = new WeakReference<View>(null);

    /** Прячем только саму вторую иконку. Родителя и ряд статус-бара не трогаем. */
    private static void hide(View second) {
        if (second == null) {
            return;
        }
        float density = second.getResources().getDisplayMetrics().density;
        if (second.getWidth() > density * 48f || second.getHeight() > density * 36f) {
            return;
        }
        hiddenSlot = new WeakReference<View>(second);
        second.post(() -> {
            try {
                if (!enabled(second.getContext())) {
                    return;
                }
                if (second.getWidth() > second.getResources().getDisplayMetrics().density * 48f) {
                    return;
                }
                ViewGroup.LayoutParams lp = second.getLayoutParams();
                if (lp != null) {
                    lp.width = 0;
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams margin = (ViewGroup.MarginLayoutParams) lp;
                        margin.leftMargin = 0;
                        margin.rightMargin = 0;
                    }
                    second.setLayoutParams(lp);
                }
                second.setVisibility(View.GONE);
                if (second.getParent() instanceof View) {
                    ((View) second.getParent()).requestLayout();
                }
                if (!loggedHide) {
                    loggedHide = true;
                    XposedBridge.log("SettingsPlus: вторая иконка mobile скрыта");
                }
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: скрытие сигнала " + t);
            }
        });
    }

    private static void restore(View view) {
        View slot = hiddenSlot.get();
        if (slot == null || !enabled(view.getContext()) && slot.getVisibility() == View.GONE) {
            View target = slot != null ? slot : view;
            if (target.getVisibility() != View.GONE) {
                return;
            }
            target.post(() -> {
                try {
                    if (enabled(target.getContext())) {
                        return;
                    }
                    ViewGroup.LayoutParams lp = target.getLayoutParams();
                    if (lp != null) {
                        lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        target.setLayoutParams(lp);
                    }
                    target.setVisibility(View.VISIBLE);
                    if (target.getParent() instanceof View) {
                        ((View) target.getParent()).requestLayout();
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
