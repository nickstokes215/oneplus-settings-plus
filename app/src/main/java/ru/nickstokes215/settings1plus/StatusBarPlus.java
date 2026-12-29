package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Статус-бар: размер значков, две строки, оператор, имя Wi-Fi, градусы и старая иконка GPS.
 * Часы и батарея по умолчанию не масштабируются: они уже свои.
 */
public final class StatusBarPlus {

    private static final int TAG = 0x51a71051;
    private static final int WEATHER = 0x51a71053;
    private static final int CARRIER = 0x51a71052;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final java.util.ArrayList<java.lang.ref.WeakReference<ImageView>> GPS_VIEWS =
            new java.util.ArrayList<java.lang.ref.WeakReference<ImageView>>();
    private static boolean hooked;
    private static boolean laying;
    private static Bitmap gpsOn;
    private static Bitmap gpsSeek;
    private static boolean gpsBlink;
    private static long gpsFlip;

    private StatusBarPlus() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        String[] bars = {
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                "com.oplus.systemui.statusbar.phone.PhoneStatusBarView",
                "com.android.systemui.statusbar.phone.fragment.CollapsedStatusBarFragment"
        };
        for (int i = 0; i < bars.length; i++) {
            hookAttach(loader, bars[i]);
        }
        String[] icons = {
                "com.android.systemui.statusbar.phone.NotificationIconContainer",
                "com.android.systemui.statusbar.phone.StatusIconContainer",
                "com.oplus.systemui.statusbar.phone.OplusNotificationIconContainer",
                "com.oplus.systemui.statusbar.phone.OplusStatusIconContainer"
        };
        for (int i = 0; i < icons.length; i++) {
            hookLayout(loader, icons[i]);
        }
        hookIconState(loader, "com.android.systemui.statusbar.StatusBarIconView");
        hookIconState(loader, "com.oplus.systemui.statusbar.phone.OplusStatusBarIconView");
        String[] shades = {
                "com.android.systemui.shade.NotificationsQuickSettingsContainer",
                "com.oplus.systemui.qs.OplusQSContainerImpl",
                "com.android.systemui.qs.QuickStatusBarHeader"
        };
        for (int i = 0; i < shades.length; i++) {
            hookShade(loader, shades[i]);
        }
        XposedBridge.hookAllMethods(ImageView.class, "setImageDrawable", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (param.thisObject instanceof ImageView) {
                        gps((ImageView) param.thisObject);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (param.args != null && param.args.length > 0 && param.args[0] instanceof CharSequence) {
                        LockFace.noteTemp(param.args[0].toString());
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        MAIN.post(TICK);
        XposedBridge.log("SettingsPlus: статус-бар слушается");
    }

    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            try {
                if ("1".equals(flag("sb_gps_old", "0"))) {
                    long now = android.os.SystemClock.uptimeMillis();
                    if (now - gpsFlip > 450L) {
                        gpsFlip = now;
                        gpsBlink = !gpsBlink;
                        refreshGps();
                    }
                }
            } catch (Throwable ignored) {
            }
            MAIN.postDelayed(this, 400L);
            try {
                VpnToast.tick(frontContext());
            } catch (Throwable ignored) {
            }
        }
    };

    private static void hookAttach(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        final View view = (View) param.thisObject;
                        view.post(new Runnable() {
                            @Override
                            public void run() {
                                labels(view);
                            }
                        });
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", hook);
            XposedBridge.hookAllMethods(clazz, "onLayout", hook);
        } catch (Throwable ignored) {
        }
    }

    private static void hookLayout(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XposedBridge.hookAllMethods(clazz, "onMeasure", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof ViewGroup)) {
                        return;
                    }
                    String low = param.thisObject.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                    if (!low.contains("notif")) {
                        return;
                    }
                    ViewGroup group = (ViewGroup) param.thisObject;
                    openLimit(group);
                    group.setMinimumWidth(Math.max(group.getMinimumWidth(), dp(group, 220)));
                }
            });
            XposedBridge.hookAllMethods(clazz, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (laying || !(param.thisObject instanceof ViewGroup)) {
                        return;
                    }
                    laying = true;
                    try {
                        layoutIcons((ViewGroup) param.thisObject);
                    } catch (Throwable ignored) {
                    } finally {
                        laying = false;
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookShade(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XposedBridge.hookAllMethods(clazz, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        carrierLine((View) param.thisObject);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void layoutIcons(ViewGroup group) {
        boolean notif = group.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("notif");
        if (notif) {
            layoutNotes(group);
        } else {
            layoutSys(group);
        }
    }

    /** Уведомления рисуются целиком. Точка остаётся только когда ряд уже некуда растить. */
    private static void layoutNotes(ViewGroup group) {
        openLimit(group);
        silence(group);
        unclip(group);
        boolean two = "1".equals(flag("sb_two", "0")) && !"icons".equals(flag("sb_two_what", "both"));
        float scale = pct(flag("sb_note_scale", "100"));
        int gap = gapOf("sb_note_gap");
        int extraX = num(flag("sb_note_dx", "0"), 0, -220, 160);
        int extraY = num(flag("sb_note_dy", "0"), 0, -80, 80);
        int vgap = num(flag("sb_note_vgap", "8"), 8, -24, 72);
        shiftBar(group, num(flag("sb_shift_y", "0"), 0, -60, 60));
        java.util.ArrayList<View> icons = new java.util.ArrayList<View>();
        View dot = null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            String slot = slotOf(child);
            if (slot.contains("clock") || slot.contains("battery")) {
                continue;
            }
            if (isOverflow(slot)) {
                dot = child;
                continue;
            }
            if (!isIcon(child)) {
                continue;
            }
            icons.add(child);
        }
        int natural = 0;
        for (int i = 0; i < icons.size(); i++) {
            View child = icons.get(i);
            natural = Math.max(natural, Math.max(child.getWidth(), child.getHeight()));
        }
        if (natural < dp(group, 8)) {
            natural = dp(group, 16);
        }
        int icon = Math.max(dp(group, 10), Math.round(natural * scale));
        int step = Math.max(dp(group, 8), icon + dp(group, gap));
        int room = roomWidth(group);
        int fit = Math.max(1, room / step);
        int per = fit;
        int rows = two ? 2 : 1;
        if (two && icons.size() > 1) {
            int half = (icons.size() + 1) / 2;
            int minStep = dp(group, 10);
            if (half * minStep <= Math.max(room, minStep)) {
                per = half;
                step = Math.max(minStep, room / Math.max(1, half));
            } else {
                per = Math.max(1, room / minStep);
                step = minStep;
            }
        }
        int capacity = per * rows;
        int show = Math.min(icons.size(), capacity);
        boolean needDot = icons.size() > capacity;
        for (int i = 0; i < icons.size(); i++) {
            if (i < show) {
                showState(icons.get(i), 0);
            } else if (needDot && dot == null && i == show) {
                showState(icons.get(i), 1);
            } else {
                showState(icons.get(i), 2);
            }
        }
        if (dot != null) {
            dot.setVisibility(needDot ? View.VISIBLE : View.GONE);
        }
        boolean odd = "odd".equals(flag("sb_note_order", "seq"));
        float rowH = Math.max(icon, dp(group, 12));
        float split = two ? Math.max(0, dp(group, vgap)) : 0f;
        if (two) {
            fitBar(group, Math.round(rowH * 2f + split + dp(group, 4)));
        }
        float start = dp(group, extraX);
        if ("left".equals(flag("sb_pin_note", ""))) {
            View bar = statusBarOf(group);
            int fix = num(flag("sb_fix_note_x", "0"), 0, -180, 220);
            if (bar != null) {
                int[] groupAt = new int[2];
                int[] barAt = new int[2];
                group.getLocationOnScreen(groupAt);
                bar.getLocationOnScreen(barAt);
                start = barAt[0] - groupAt[0] + dp(group, fix);
            }
        }
        int colCount = two && !odd ? Math.max(1, (show + 1) / 2) : per;
        for (int i = 0; i < show; i++) {
            int row;
            int col;
            if (!two) {
                row = 0;
                col = i;
            } else if (odd) {
                row = i % 2;
                col = i / 2;
            } else if ("2".equals(flag("sb_row_note", ""))) {
                row = 1;
                col = i;
            } else if ("1".equals(flag("sb_row_note", ""))) {
                row = 0;
                col = i;
            } else {
                row = i < colCount ? 0 : 1;
                col = row == 0 ? i : i - colCount;
            }
            float x = start + col * step;
            float y = dp(group, extraY) + (row == 0 ? 0f : rowH + split);
            lay(icons.get(i), scale, x - icons.get(i).getLeft(), y - icons.get(i).getTop());
        }
        if (needDot && dot != null) {
            int col = two ? Math.min(per - 1, show) : show;
            float x = start + col * step;
            float y = dp(group, extraY) + (two ? rowH + split : 0f);
            dot.setTranslationX(x - dot.getLeft());
            dot.setTranslationY(y - dot.getTop());
        }
    }

    /** Индикаторы в две строки встают столбцами: нижний ровно под верхним, а не сбоку. */
    private static void layoutSys(ViewGroup group) {
        boolean two = "1".equals(flag("sb_two", "0")) && !"notes".equals(flag("sb_two_what", "both"));
        float scale = pct(flag("sb_sys_scale", "100"));
        int gap = gapOf("sb_sys_gap");
        int dx = num(flag("sb_sys_dx", "0"), 0, -160, 160);
        int dy = num(flag("sb_sys_dy", "0"), 0, -80, 80);
        int shift = num(flag("sb_shift_y", "0"), 0, -60, 60);
        if (!two && Math.abs(scale - 1f) < 0.01f && gap == 0 && dx == 0 && dy == 0 && shift == 0) {
            return;
        }
        silence(group);
        unclip(group);
        if (shift != 0 || two) {
            shiftBar(group, shift);
        }
        if (!two) {
            if (Math.abs(scale - 1f) < 0.01f && gap == 0 && dx == 0 && dy == 0) {
                return;
            }
            int seen = 0;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE) {
                    continue;
                }
                String slot = slotOf(child);
                if (!"0".equals(flag("sb_keep_ends", "1")) && (slot.contains("clock") || slot.contains("battery"))) {
                    continue;
                }
                child.setScaleX(scale);
                child.setScaleY(scale);
                child.setTranslationX(child.getTranslationX() + dp(group, dx) + seen * dp(group, gap));
                child.setTranslationY(child.getTranslationY() + dp(group, dy));
                seen++;
            }
            return;
        }
        java.util.ArrayList<View> top = new java.util.ArrayList<View>();
        java.util.ArrayList<View> bottom = new java.util.ArrayList<View>();
        int natural = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            String slot = slotOf(child);
            if (!"0".equals(flag("sb_keep_ends", "1")) && (slot.contains("clock") || slot.contains("battery"))) {
                child.setScaleX(1f);
                child.setScaleY(1f);
                continue;
            }
            natural = Math.max(natural, Math.max(child.getWidth(), child.getHeight()));
            String raw = flag(rowKey(slot), "");
            if ("x".equals(raw)) {
                spanOne(child, group, rowKey(slot));
            } else if ("2".equals(raw)) {
                bottom.add(child);
            } else {
                top.add(child);
            }
        }
        sortIcons(top);
        sortIcons(bottom);
        if (natural < dp(group, 8)) {
            natural = dp(group, 16);
        }
        float icon = natural * scale;
        int vgap = num(flag("sb_sys_vgap", "8"), 8, -24, 72);
        float split = Math.max(0f, dp(group, vgap));
        float rowH = Math.max(icon, dp(group, 14));
        fitBar(group, Math.round(rowH * 2f + split + dp(group, 4)));
        float step = Math.max(dp(group, 8), icon + dp(group, gap));
        int cols = Math.max(top.size(), bottom.size());
        float right = group.getWidth() - dp(group, 1) + dp(group, dx);
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (slotOf(child).contains("battery")) {
                float edge = child.getLeft() + child.getTranslationX() - dp(group, 4);
                if (edge > dp(group, 20) && edge < right) {
                    right = edge;
                }
            }
        }
        float yTop = dp(group, dy);
        float yBot = rowH + split + dp(group, dy);
        for (int col = 0; col < cols; col++) {
            float x = right - (col + 1) * step;
            if (col < top.size()) {
                View child = top.get(col);
                lay(child, scale, x - child.getLeft(), yTop - child.getTop());
            }
            if (col < bottom.size()) {
                View child = bottom.get(col);
                lay(child, scale, x - child.getLeft(), yBot - child.getTop());
            }
        }
    }

    private static void openLimit(ViewGroup group) {
        Class<?> type = group.getClass();
        while (type != null && type != Object.class) {
            java.lang.reflect.Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                String name = fields[i].getName();
                try {
                    fields[i].setAccessible(true);
                    if (fields[i].getType() == boolean.class && (name.contains("ShowAll") || name.contains("showAll"))) {
                        fields[i].setBoolean(group, true);
                    }
                    if (fields[i].getType() == int.class) {
                        String low = name.toLowerCase(java.util.Locale.ROOT);
                        boolean cap = low.contains("max") && (low.contains("icon") || low.contains("visible") || low.contains("static"));
                        if (cap) {
                            int current = fields[i].getInt(group);
                            if (current > 0 && current < 24) {
                                fields[i].setInt(group, 24);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
    }

    private static boolean isIcon(View child) {
        String name = child.getClass().getName();
        return name.contains("StatusBarIcon") || name.contains("NotificationIcon");
    }

    private static boolean isOverflow(String slot) {
        return slot.contains("overflow") || slot.contains("moreicon") || slot.contains("more_icon");
    }

    private static void showState(View child, int state) {
        try {
            try {
                XposedHelpers.callMethod(child, "setVisibleState", Integer.valueOf(state), Boolean.FALSE);
            } catch (Throwable second) {
                XposedHelpers.callMethod(child, "setVisibleState", Integer.valueOf(state));
            }
        } catch (Throwable ignored) {
        }
        if (state == 0) {
            child.setVisibility(View.VISIBLE);
            child.setAlpha(1f);
        } else if (state == 2) {
            child.setVisibility(View.INVISIBLE);
        }
    }

    /** Система каждый кадр снова ставит точку. В полосе уведомлений оставляем сам значок. */
    private static void hookIconState(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XposedBridge.hookAllMethods(clazz, "setVisibleState", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof Integer)) {
                        return;
                    }
                    if (((Integer) param.args[0]).intValue() == 0) {
                        return;
                    }
                    if (!(param.thisObject instanceof View)) {
                        return;
                    }
                    if (!inNoteBar((View) param.thisObject)) {
                        return;
                    }
                    param.args[0] = Integer.valueOf(0);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static boolean inNoteBar(View view) {
        View cur = view;
        for (int i = 0; i < 8 && cur != null; i++) {
            String name = cur.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("shade") || name.contains("stackscroll") || name.contains("aod")) {
                return false;
            }
            if (name.contains("notificationicon")) {
                return true;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    private static int roomWidth(ViewGroup group) {
        View bar = statusBarOf(group);
        if (bar == null) {
            return Math.max(group.getWidth(), dp(group, 160));
        }
        int[] groupAt = new int[2];
        int[] barAt = new int[2];
        group.getLocationOnScreen(groupAt);
        bar.getLocationOnScreen(barAt);
        int limit = barAt[0] + bar.getWidth() - groupAt[0] - dp(group, 8);
        View sys = findSys(bar, 0);
        if (sys != null && sys != group) {
            int[] sysAt = new int[2];
            sys.getLocationOnScreen(sysAt);
            if (sysAt[0] > groupAt[0] + dp(group, 24)) {
                limit = sysAt[0] - groupAt[0] - dp(group, 6);
            }
        }
        return Math.max(group.getWidth(), limit);
    }

    private static View findSys(View view, int depth) {
        if (view == null || depth > 8) {
            return null;
        }
        String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (name.contains("statusicon") && !name.contains("notif")) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View found = findSys(parent.getChildAt(i), depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void unclip(View from) {
        View cur = from;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (cur instanceof ViewGroup) {
                ((ViewGroup) cur).setClipChildren(false);
                ((ViewGroup) cur).setClipToPadding(false);
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
    }

    /** Исключение: знак на всю высоту полосы, со своими сдвигами и размером. */
    private static void spanOne(View child, ViewGroup group, String key) {
        String id = key.startsWith("sb_row_") ? key.substring(7) : "other";
        float fit = pct(flag("sb_ex_" + id + "_s", "100"));
        int dx = num(flag("sb_ex_" + id + "_x", "0"), 0, -120, 120);
        int dy = num(flag("sb_ex_" + id + "_y", "0"), 0, -60, 60);
        child.setPivotX(child.getWidth() / 2f);
        child.setPivotY(child.getHeight() / 2f);
        child.setScaleX(fit);
        child.setScaleY(fit);
        float baseX = child.getTranslationX();
        float y = (group.getHeight() - child.getHeight()) / 2f - child.getTop();
        child.setTranslationX(baseX + dp(group, dx));
        child.setTranslationY(y + dp(group, dy));
        child.setTag(0x51a71071, "1");
        if (child instanceof ImageView) {
            gps((ImageView) child);
        }
    }

    private static void shiftBar(View from, int dyDp) {
        View cur = from;
        for (int i = 0; i < 6 && cur != null; i++) {
            String name = cur.getClass().getName();
            if (name.contains("StatusBarView") || name.contains("PhoneStatusBar")) {
                cur.setTranslationY(dp(cur, dyDp));
                return;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
    }

    /** Полоса вырастает на вторую строку. Ноль возвращает высоту, которая была до двух строк. */
    private static void fitBar(View from, int want) {
        View cur = from;
        for (int i = 0; i < 6 && cur != null; i++) {
            String name = cur.getClass().getName();
            if (name.contains("StatusBarView") || name.contains("PhoneStatusBar")) {
                ViewGroup.LayoutParams lp = cur.getLayoutParams();
                if (lp == null) {
                    return;
                }
                int live = cur.getHeight();
                if (!(cur.getTag(0x51a71072) instanceof Integer) && live > 8) {
                    cur.setTag(0x51a71072, Integer.valueOf(live));
                }
                int base = cur.getTag(0x51a71072) instanceof Integer
                        ? ((Integer) cur.getTag(0x51a71072)).intValue() : live;
                if (base < 8) {
                    return;
                }
                int next = want <= 0 ? base : Math.min(Math.max(base, want), base * 2 + dp(cur, 8));
                if (cur instanceof ViewGroup) {
                    ((ViewGroup) cur).setClipChildren(false);
                }
                if (lp.height != next) {
                    lp.height = next;
                    cur.setLayoutParams(lp);
                }
                return;
            }
            if (cur instanceof ViewGroup) {
                ((ViewGroup) cur).setClipChildren(false);
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
    }

    /** Контейнер не доигрывает свою анимацию поверх нашей раскладки, иначе значки мигают. */
    private static void silence(ViewGroup group) {
        try {
            java.lang.reflect.Field field = group.getClass().getDeclaredField("mAnimationsEnabled");
            field.setAccessible(true);
            field.setBoolean(group, false);
        } catch (Throwable ignored) {
        }
    }

    private static void placeRow(java.util.ArrayList<View> row, ViewGroup group, float top, float rowH,
                                 float userScale, float icon, boolean fromLeft, int gapDp, int extraX, int extraY) {
        java.util.ArrayList<View> flow = new java.util.ArrayList<View>();
        java.util.ArrayList<View> pinned = new java.util.ArrayList<View>();
        String pinnedIds = ",";
        for (int i = 0; i < row.size(); i++) {
            View child = row.get(i);
            String id = iconId(child);
            String pin = flag("sb_pin_" + id, "");
            boolean hold = "left".equals(pin) || "right".equals(pin) || "center".equals(pin);
            if ("note".equals(id)) {
                flow.add(child);
            } else if (hold && pinnedIds.indexOf("," + id + ",") < 0) {
                pinned.add(child);
                pinnedIds = pinnedIds + id + ",";
            } else {
                flow.add(child);
            }
        }
        View bar = statusBarOf(group);
        int[] groupAt = new int[2];
        int[] barAt = new int[2];
        group.getLocationOnScreen(groupAt);
        float origin = 0f;
        float barW = group.getWidth();
        if (bar != null) {
            bar.getLocationOnScreen(barAt);
            origin = barAt[0] - groupAt[0];
            barW = bar.getWidth();
        }
        int n = flow.size();
        float gap = dp(group, gapDp);
        float pad = dp(group, 1);
        float x = fromLeft ? pad : group.getWidth() - pad - icon;
        if (fromLeft) {
            String pin = flag("sb_pin_note", "");
            if ("left".equals(pin)) {
                int fix = num(flag("sb_fix_note_x", "0"), 0, -180, 220);
                x = origin + dp(group, fix);
            } else if ("center".equals(pin)) {
                x = origin + (barW - icon) / 2f;
            } else if ("right".equals(pin)) {
                x = origin + barW - icon - pad;
            }
        }
        float step = fromLeft ? icon + gap : -(icon + gap);
        float y = top + Math.max(0f, (rowH - icon) / 2f);
        float ox = dp(group, extraX);
        float oy = dp(group, extraY);
        for (int i = 0; i < n; i++) {
            lay(flow.get(i), userScale, x - flow.get(i).getLeft() + ox, y - flow.get(i).getTop() + oy);
            x += step;
        }
        for (int i = 0; i < pinned.size(); i++) {
            View child = pinned.get(i);
            String id = iconId(child);
            String pin = flag("sb_pin_" + id, "");
            float px;
            if ("center".equals(pin)) {
                px = origin + (barW - icon) / 2f;
            } else if ("right".equals(pin)) {
                px = origin + barW - icon - dp(group, 2);
            } else {
                int fix = num(flag("sb_fix_" + id + "_x", "0"), 0, -180, 220);
                px = origin + dp(group, fix);
            }
            lay(child, userScale, px - child.getLeft(), y - child.getTop() + oy);
        }
    }

    private static void lay(View child, float scale, float tx, float ty) {
        child.setPivotX(0f);
        child.setPivotY(0f);
        child.setScaleX(scale);
        child.setScaleY(scale);
        child.setTranslationX(tx);
        child.setTranslationY(ty);
        child.setTag(0x51a71071, "1");
        if (child instanceof ImageView) {
            gps((ImageView) child);
        }
    }

    private static void sortIcons(java.util.ArrayList<View> row) {
        final String order = flag("sb_icon_order", "");
        java.util.Collections.sort(row, new java.util.Comparator<View>() {
            @Override
            public int compare(View a, View b) {
                return rank(iconId(a), order) - rank(iconId(b), order);
            }
        });
    }

    private static int rank(String id, String order) {
        if (order == null || order.length() == 0 || id == null) {
            return 1000;
        }
        String[] parts = order.split(",");
        for (int i = 0; i < parts.length; i++) {
            if (id.equals(parts[i].trim())) {
                return i;
            }
        }
        return 1000;
    }

    private static String iconId(View child) {
        String key = rowKey(slotOf(child));
        if (key.startsWith("sb_row_")) {
            return key.substring(7);
        }
        return "other";
    }

    private static View statusBarOf(View from) {
        View cur = from;
        for (int i = 0; i < 6 && cur != null; i++) {
            String name = cur.getClass().getName();
            if (name.contains("StatusBarView") || name.contains("PhoneStatusBar")) {
                return cur;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return null;
    }

    private static int gapOf(String key) {
        try {
            int raw = Integer.parseInt(flag(key, "0"));
            if (raw < -48) {
                return -48;
            }
            if (raw > 48) {
                return 48;
            }
            return raw;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String rowOf(String slot, boolean firstHalf) {
        String key = rowKey(slot);
        String raw = flag(key, "");
        if ("1".equals(raw) || "2".equals(raw) || "x".equals(raw)) {
            return raw;
        }
        int mix = slot.hashCode();
        if (mix < 0) {
            mix = -mix;
        }
        return (mix & 1) == 0 ? "1" : "2";
    }

    private static String rowKey(String slot) {
        String extra = flag("sb_extra_pkgs", "");
        if (extra.length() > 0) {
            String[] parts = extra.split(",");
            for (int i = 0; i < parts.length; i++) {
                String pkg = parts[i].trim().toLowerCase(java.util.Locale.ROOT);
                if (pkg.length() > 2 && slot.contains(pkg)) {
                    return "sb_row_" + pkg.replace('.', '_');
                }
            }
        }
        if (slot.contains("vowifi") || slot.contains("wfc")) return "sb_row_vowifi";
        if (slot.contains("volte") || slot.contains("hd")) return "sb_row_volte";
        if (slot.contains("wifi")) return "sb_row_wifi";
        if (slot.contains("mobile") || slot.contains("signal")) return "sb_row_mobile";
        if (slot.contains("location") || slot.contains("gps")) return "sb_row_gps";
        if (slot.contains("bluetooth") || slot.contains(" bt")) return "sb_row_bt";
        if (slot.contains("alarm")) return "sb_row_alarm";
        if (slot.contains("airplane") || slot.contains("flight")) return "sb_row_plane";
        if (slot.contains("nfc")) return "sb_row_nfc";
        if (slot.contains("headset") || slot.contains("headphone")) return "sb_row_headset";
        if (slot.contains("saver")) return "sb_row_saver";
        if (slot.contains("performance") || slot.contains("highperf")) return "sb_row_perf";
        if (slot.contains("zen") || slot.contains("dnd")) return "sb_row_dnd";
        if (slot.contains("vpn")) return "sb_row_vpn";
        if (slot.contains("mute") || slot.contains("silent") || slot.contains("ringer")) return "sb_row_mute";
        if (slot.contains("speed") || slot.contains("rate") || slot.contains("traffic")
                || slot.contains("netspeed") || slot.contains("realtime") || slot.contains("kb/s")
                || slot.contains("kbps")) {
            return "sb_row_speed";
        }
        if (slot.contains("notif")) return "sb_row_note";
        return "sb_row_other";
    }

    private static int num(String raw, int fallback, int min, int max) {
        try {
            int value = Integer.parseInt(raw);
            if (value < min) {
                return min;
            }
            if (value > max) {
                return max;
            }
            return value;
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static String slotOf(View child) {
        String slot = "";
        try {
            Object value = XposedHelpers.callMethod(child, "getSlot");
            if (value != null) {
                slot = value.toString();
            }
        } catch (Throwable ignored) {
        }
        if (slot.length() == 0) {
            try {
                Object value = XposedHelpers.getObjectField(child, "mSlot");
                if (value != null) {
                    slot = value.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        String name = child.getClass().getName();
        CharSequence described = child.getContentDescription();
        String desc = described == null ? "" : described.toString();
        return (slot + " " + name + " " + desc).toLowerCase(java.util.Locale.ROOT);
    }

    private static void labels(View bar) {
        if (!(bar instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) bar;
        if (quietScreen(bar) || dozing(bar)) {
            hideId(group, TAG);
            hideId(group, WEATHER);
            hideId(group, 0x51a71054);
            hideId(group, 0x51a71055);
            lockClock(group, "1".equals(flag("lock_hide_clock", "0")));
            return;
        }
        lockClock(group, false);
        String op = "";
        String opMode = flag("sb_op", "off");
        if (!"off".equals(opMode)) {
            op = operators(bar.getContext(), opMode);
        }
        String wifi = "";
        String wifiMode = flag("sb_wifi", "off");
        if (!"off".equals(wifiMode)) {
            wifi = ssid(bar.getContext());
        }
        String opSide = "right".equals(flag("sb_op_side", "left")) ? "right" : "left";
        String wifiSide = "right".equals(wifiMode) ? "right" : "left";
        String opRow = flag("sb_op_row", flag("sb_text_row", "1"));
        String wifiRow = flag("sb_wifi_row", flag("sb_text_row", "1"));
        boolean same = opSide.equals(wifiSide) && opRow.equals(wifiRow) && op.length() > 0 && wifi.length() > 0;
        String left = "";
        String right = "";
        String left2 = "";
        String right2 = "";
        if (same) {
            String joined = op + " | " + wifi;
            if ("right".equals(opSide)) {
                if ("2".equals(opRow)) {
                    right2 = joined;
                } else {
                    right = joined;
                }
            } else if ("2".equals(opRow)) {
                left2 = joined;
            } else {
                left = joined;
            }
        } else {
            left = pieceRow(op, opSide, "left", opRow, "1");
            right = pieceRow(op, opSide, "right", opRow, "1");
            left2 = pieceRow(op, opSide, "left", opRow, "2");
            right2 = pieceRow(op, opSide, "right", opRow, "2");
            left = join(left, pieceRow(wifi, wifiSide, "left", wifiRow, "1"));
            right = join(right, pieceRow(wifi, wifiSide, "right", wifiRow, "1"));
            left2 = join(left2, pieceRow(wifi, wifiSide, "left", wifiRow, "2"));
            right2 = join(right2, pieceRow(wifi, wifiSide, "right", wifiRow, "2"));
        }
        placeLine(group, TAG, left, "left", "1", "sb_op");
        placeLine(group, WEATHER, right, "right", "1", "sb_wifi");
        placeLine(group, 0x51a71054, left2, "left", "2", "sb_op");
        placeLine(group, 0x51a71055, right2, "right", "2", "sb_wifi");
    }

    private static String pieceRow(String text, String side, String wantSide, String row, String wantRow) {
        if (text == null || text.length() == 0) {
            return "";
        }
        if (!wantSide.equals(side) || !wantRow.equals(row)) {
            return "";
        }
        return text;
    }

    private static boolean dozing(View bar) {
        try {
            android.view.Display display = bar.getDisplay();
            if (display != null) {
                int state = display.getState();
                if (state == android.view.Display.STATE_DOZE
                        || state == android.view.Display.STATE_DOZE_SUSPEND
                        || state == android.view.Display.STATE_OFF) {
                    return true;
                }
            }
            android.os.PowerManager pm = (android.os.PowerManager) bar.getContext()
                    .getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Часы в полосе на блокировке. На обычном экране вид возвращается. */
    private static void lockClock(View view, boolean hide) {
        walkClock(view, hide, 0);
    }

    private static void walkClock(View view, boolean hide, int depth) {
        if (view == null || depth > 7) {
            return;
        }
        String slot = slotOf(view);
        if (slot.contains("clock")) {
            if (hide) {
                if (view.getVisibility() != View.INVISIBLE) {
                    view.setTag(0x51a71060, Integer.valueOf(view.getVisibility()));
                    view.setVisibility(View.INVISIBLE);
                }
            } else if (view.getTag(0x51a71060) instanceof Integer) {
                view.setVisibility(((Integer) view.getTag(0x51a71060)).intValue());
                view.setTag(0x51a71060, null);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                walkClock(group.getChildAt(i), hide, depth + 1);
            }
        }
    }

    private static boolean quietScreen(View bar) {
        try {
            android.app.KeyguardManager km = (android.app.KeyguardManager) bar.getContext()
                    .getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && km.isKeyguardLocked()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        View root = bar.getRootView();
        return named(root, 0);
    }

    private static boolean named(View view, int depth) {
        if (view == null || depth > 5) {
            return false;
        }
        String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (name.contains("recents") || name.contains("overview")) {
            return view.isShown();
        }
        if (view instanceof ViewGroup && depth < 3) {
            ViewGroup group = (ViewGroup) view;
            int n = Math.min(group.getChildCount(), 8);
            for (int i = 0; i < n; i++) {
                if (named(group.getChildAt(i), depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void hideId(ViewGroup group, int id) {
        View line = group.findViewById(id);
        if (line != null) {
            line.setVisibility(View.GONE);
        }
    }

    private static String piece(String text, String mode, String want) {
        if (text == null || text.length() == 0 || "off".equals(mode)) {
            return "";
        }
        String side = "right".equals(mode) ? "right" : "left";
        return want.equals(side) ? text : "";
    }

    private static String join(String a, String b) {
        return join(a, b, "");
    }

    private static String join(String a, String b, String c) {
        StringBuilder sb = new StringBuilder();
        append(sb, a);
        append(sb, b);
        append(sb, c);
        return sb.toString();
    }

    private static void append(StringBuilder sb, String part) {
        if (part == null || part.length() == 0) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(' ');
        }
        sb.append(part);
    }

    private static void placeLine(ViewGroup group, int id, String text, String side, String row, String style) {
        TextView line = group.findViewById(id);
        if (text.length() == 0) {
            if (line != null) {
                line.setVisibility(View.GONE);
            }
            return;
        }
        if (line == null) {
            line = new TextView(group.getContext());
            line.setId(id);
            line.setTextColor(Color.WHITE);
            line.setSingleLine(true);
            line.setClickable(false);
            group.addView(line, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        line.setVisibility(View.VISIBLE);
        line.setText(text);
        int sp = num(flag(style + "_sp", flag("sb_text_sp", "11")), 11, 6, 28);
        int weight = num(flag(style + "_w", "400"), 400, 100, 900);
        line.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        line.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, weight, false));
        line.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        boolean right = "right".equals(side);
        int dx = num(flag(style + "_dx", "0"), 0, -160, 160);
        int dy = num(flag(style + "_dy", "0"), 0, -80, 80);
        float x = right ? group.getWidth() - line.getMeasuredWidth() - dp(group, 6) : dp(group, 6);
        float y = (group.getHeight() - line.getMeasuredHeight()) / 2f;
        if ("2".equals(row) && "1".equals(flag("sb_two", "0"))) {
            y = group.getHeight() * 0.55f;
        }
        line.setX(x + dp(group, dx));
        line.setY(Math.max(0f, y + dp(group, dy)));
    }

    /** Имена активных операторов. Одна сим, вторая или обе через интерпункт. */
    static String operators(Context ctx, String mode) {
        try {
            SubscriptionManager sm = (SubscriptionManager) ctx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (sm == null || tm == null) {
                return "";
            }
            List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list == null || list.isEmpty()) {
                return "";
            }
            String first = nameOf(tm, list.get(0));
            String second = list.size() > 1 ? nameOf(tm, list.get(1)) : "";
            if ("sim1".equals(mode)) {
                return first;
            }
            if ("sim2".equals(mode)) {
                return second;
            }
            if (second.length() == 0) {
                return first;
            }
            if (first.length() == 0) {
                return second;
            }
            return first + " • " + second;
        } catch (Throwable t) {
            return "";
        }
    }

    private static String nameOf(TelephonyManager tm, SubscriptionInfo info) {
        try {
            String name = tm.createForSubscriptionId(info.getSubscriptionId()).getNetworkOperatorName();
            if (name == null) {
                return "";
            }
            return name.trim();
        } catch (Throwable t) {
            CharSequence carrier = info.getCarrierName();
            return carrier == null ? "" : carrier.toString().trim();
        }
    }

    private static void carrierLine(View host) {
        if (!(host instanceof ViewGroup)) {
            return;
        }
        View old = ((ViewGroup) host).findViewById(CARRIER);
        if (old != null) {
            ((ViewGroup) host).removeView(old);
        }
    }

    private static Context frontContext() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object app = thread.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void gps(ImageView view) {
        if (!"1".equals(flag("sb_gps_old", "0"))) {
            return;
        }
        CharSequence desc = view.getContentDescription();
        String d = desc == null ? "" : desc.toString().toLowerCase(java.util.Locale.ROOT);
        boolean hinted = d.contains("location") || d.contains("gps") || d.contains("гео")
                || d.contains("местополож") || d.contains("поиск") || d.contains("search");
        if (!hinted) {
            String cls = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            Object parent = view.getParent();
            String pn = parent == null ? "" : parent.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (!cls.contains("location") && !cls.contains("gps") && !pn.contains("status")) {
                return;
            }
        }
        String slot = slotOf(view);
        String blob = slot + " " + d;
        if (!blob.contains("location") && !blob.contains("gps") && !blob.contains("гео") && !blob.contains("местополож")) {
            return;
        }
        boolean seek = d.contains("поиск") || d.contains("search") || d.contains("acquiring")
                || blob.contains("поиск") || blob.contains("search") || blob.contains("acquiring");
        remember(view);
        applyGps(view, seek);
    }

    private static void refreshGps() {
        for (int i = GPS_VIEWS.size() - 1; i >= 0; i--) {
            ImageView view = GPS_VIEWS.get(i).get();
            if (view == null) {
                GPS_VIEWS.remove(i);
                continue;
            }
            gps(view);
        }
    }

    private static void remember(ImageView view) {
        for (int i = GPS_VIEWS.size() - 1; i >= 0; i--) {
            ImageView old = GPS_VIEWS.get(i).get();
            if (old == null) {
                GPS_VIEWS.remove(i);
                continue;
            }
            if (old == view) {
                return;
            }
        }
        GPS_VIEWS.add(new java.lang.ref.WeakReference<ImageView>(view));
    }

    private static void applyGps(ImageView view, boolean seek) {
        Bitmap bitmap = seek ? seekIcon(view) : onIcon(view);
        int alpha = seek && !gpsBlink ? 70 : 255;
        if (view.getDrawable() instanceof BitmapDrawable) {
            Bitmap current = ((BitmapDrawable) view.getDrawable()).getBitmap();
            if (current == bitmap) {
                if (view.getImageAlpha() != alpha) {
                    view.setImageAlpha(alpha);
                }
                return;
            }
        }
        view.setImageDrawable(new BitmapDrawable(view.getResources(), bitmap));
        view.setImageAlpha(alpha);
    }

    private static Bitmap onIcon(View view) {
        if (gpsOn == null) {
            gpsOn = target(true);
        }
        return gpsOn;
    }

    private static Bitmap seekIcon(View view) {
        if (gpsSeek == null) {
            gpsSeek = target(false);
        }
        return gpsSeek;
    }

    /** Иконка GPS из Android 4: кольцо-мишень. Пустая середина — поиск, точка — сигнал есть. */
    private static Bitmap target(boolean fixed) {
        int s = 48;
        Bitmap bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(24, 24, 16, paint);
        canvas.drawCircle(24, 24, 8, paint);
        paint.setStrokeWidth(2f);
        canvas.drawLine(24, 2, 24, 8, paint);
        canvas.drawLine(24, 40, 24, 46, paint);
        canvas.drawLine(2, 24, 8, 24, paint);
        canvas.drawLine(40, 24, 46, 24, paint);
        if (fixed) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(24, 24, 3.5f, paint);
        }
        return bitmap;
    }

    private static String ssid(Context ctx) {
        String name = directSsid(ctx);
        if (name.length() > 0) {
            return name;
        }
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return "";
            }
            android.net.Network net = cm.getActiveNetwork();
            android.net.NetworkCapabilities caps = net == null ? null : cm.getNetworkCapabilities(net);
            if (caps != null && caps.getTransportInfo() instanceof WifiInfo) {
                name = clean(((WifiInfo) caps.getTransportInfo()).getSSID());
                if (name.length() > 0) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String directSsid(Context ctx) {
        try {
            WifiManager wifi = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) {
                return "";
            }
            WifiInfo info = wifi.getConnectionInfo();
            if (info == null) {
                return "";
            }
            String name = clean(info.getSSID());
            if (name.length() > 0) {
                return name;
            }
            int id = info.getNetworkId();
            java.util.List<android.net.wifi.WifiConfiguration> list = wifi.getConfiguredNetworks();
            if (list == null) {
                return "";
            }
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).networkId == id) {
                    return clean(list.get(i).SSID);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String name = raw.replace("\"", "").trim();
        if (name.length() == 0 || "<unknown ssid>".equals(name) || name.startsWith("0x")) {
            return "";
        }
        return name;
    }

    private static float pct(String raw) {
        try {
            int value = Integer.parseInt(raw);
            if (value < 40) {
                return 0.4f;
            }
            if (value > 220) {
                return 2.2f;
            }
            return value / 100f;
        } catch (Throwable t) {
            return 1f;
        }
    }

    private static int pctSp(String raw) {
        try {
            int value = Integer.parseInt(raw);
            if (value < 8) {
                return 8;
            }
            if (value > 16) {
                return 16;
            }
            return value;
        } catch (Throwable t) {
            return 11;
        }
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    private static String flag(String key, String fallback) {
        return LiveFlag.get(key, fallback);
    }
}
