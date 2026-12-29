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
        String scaleKey = group.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("notif")
                ? "sb_note_scale" : "sb_sys_scale";
        float scale = pct(flag(scaleKey, "100"));
        String twoWhat = flag("sb_two_what", "both");
        boolean twoMaster = "1".equals(flag("sb_two", "0"));
        boolean notif = scaleKey.equals("sb_note_scale");
        boolean two = twoMaster && (notif ? !"icons".equals(twoWhat) : !"notes".equals(twoWhat));
        int gap = gapOf(notif ? "sb_note_gap" : "sb_sys_gap");
        boolean keep = !"0".equals(flag("sb_keep_ends", "1"));
        silence(group);
        group.setClipChildren(false);
        group.setClipToPadding(false);
        java.util.ArrayList<View> top = new java.util.ArrayList<View>();
        java.util.ArrayList<View> bottom = new java.util.ArrayList<View>();
        int shown = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i).getVisibility() == View.VISIBLE) {
                shown++;
            }
        }
        int half = Math.max(1, (shown + 1) / 2);
        int seen = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            String slot = slotOf(child);
            if (keep && (slot.contains("clock") || slot.contains("battery"))) {
                child.setScaleX(1f);
                child.setScaleY(1f);
                seen++;
                continue;
            }
            if (!two || group.getHeight() < 8 || group.getWidth() < 8) {
                child.setScaleX(scale);
                child.setScaleY(scale);
                if ("1".equals(child.getTag(0x51a71071))) {
                    child.setTranslationY(0f);
                    child.setTag(0x51a71071, null);
                }
                if (child instanceof ImageView) {
                    gps((ImageView) child);
                }
                seen++;
                continue;
            }
            boolean upper;
            if (notif && "odd".equals(flag("sb_note_order", "seq"))) {
                upper = seen % 2 == 0;
            } else {
                upper = seen < half;
            }
            String row = rowOf(slot, upper);
            if ("2".equals(row)) {
                bottom.add(child);
            } else {
                top.add(child);
            }
            seen++;
        }
        if (!two || group.getHeight() < 8 || group.getWidth() < 8) {
            if (!two) {
                fitBar(group, 0);
            }
            return;
        }
        float natural = 0f;
        for (int i = 0; i < top.size(); i++) {
            natural = Math.max(natural, Math.max(top.get(i).getWidth(), top.get(i).getHeight()));
        }
        for (int i = 0; i < bottom.size(); i++) {
            natural = Math.max(natural, Math.max(bottom.get(i).getWidth(), bottom.get(i).getHeight()));
        }
        if (natural < 1f) {
            natural = dp(group, 16);
        }
        float icon = natural * scale;
        float rowH = Math.max(icon, dp(group, 12));
        fitBar(group, Math.round(rowH * 2f + dp(group, 4)));
        placeRow(top, group, 0f, rowH, scale, icon, notif, gap);
        placeRow(bottom, group, rowH, rowH, scale, icon, notif, gap);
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
                                 float userScale, float icon, boolean fromLeft, int gapDp) {
        int n = row.size();
        if (n == 0) {
            return;
        }
        float gap = dp(group, gapDp);
        float pad = dp(group, 1);
        float x = fromLeft ? pad : group.getWidth() - pad - icon;
        float step = fromLeft ? icon + gap : -(icon + gap);
        float y = top + Math.max(0f, (rowH - icon) / 2f);
        for (int i = 0; i < n; i++) {
            View child = row.get(i);
            child.setPivotX(0f);
            child.setPivotY(0f);
            child.setScaleX(userScale);
            child.setScaleY(userScale);
            child.setTranslationX(x - child.getLeft());
            child.setTranslationY(y - child.getTop());
            child.setTag(0x51a71071, "1");
            if (child instanceof ImageView) {
                gps((ImageView) child);
            }
            x += step;
        }
    }

    private static int gapOf(String key) {
        try {
            int raw = Integer.parseInt(flag(key, "0"));
            if (raw < -16) {
                return -16;
            }
            if (raw > 24) {
                return 24;
            }
            return raw;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String rowOf(String slot, boolean firstHalf) {
        String key = "sb_row_note";
        if (slot.contains("wifi")) key = "sb_row_wifi";
        else if (slot.contains("mobile") || slot.contains("signal")) key = "sb_row_mobile";
        else if (slot.contains("location") || slot.contains("gps")) key = "sb_row_gps";
        else if (slot.contains("bluetooth") || slot.contains("bt")) key = "sb_row_bt";
        else if (slot.contains("alarm")) key = "sb_row_alarm";
        else if (slot.contains("airplane")) key = "sb_row_plane";
        String raw = flag(key, "");
        if ("1".equals(raw) || "2".equals(raw)) {
            return raw;
        }
        return firstHalf ? "1" : "2";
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
        return (slot + " " + name).toLowerCase(java.util.Locale.ROOT);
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
        String weather = "";
        String weatherMode = flag("sb_weather", "off");
        if (!"off".equals(weatherMode)) {
            weather = LockFace.temperature();
        }
        String opSide = "right".equals(flag("sb_op_side", "left")) ? "right" : "left";
        String wifiSide = "right".equals(wifiMode) ? "right" : "left";
        String weatherSide = "right".equals(weatherMode) ? "right" : "left";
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
                    right2 = join(joined, weatherSide.equals("right") ? weather : "");
                } else {
                    right = join(joined, weatherSide.equals("right") ? weather : "");
                }
            } else if ("2".equals(opRow)) {
                left2 = join(joined, weatherSide.equals("left") ? weather : "");
            } else {
                left = join(joined, weatherSide.equals("left") ? weather : "");
            }
            if (!weatherSide.equals(opSide)) {
                if ("right".equals(weatherSide)) {
                    right = join(right, weather);
                } else {
                    left = join(left, weather);
                }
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
            if ("left".equals(weatherSide)) {
                if ("2".equals(flag("sb_text_row", "1"))) {
                    left2 = join(left2, weather);
                } else {
                    left = join(left, weather);
                }
            } else if ("right".equals(weatherSide)) {
                if ("2".equals(flag("sb_text_row", "1"))) {
                    right2 = join(right2, weather);
                } else {
                    right = join(right, weather);
                }
            }
        }
        placeLine(group, TAG, left, "left", "1");
        placeLine(group, WEATHER, right, "right", "1");
        placeLine(group, 0x51a71054, left2, "left", "2");
        placeLine(group, 0x51a71055, right2, "right", "2");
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

    private static void placeLine(ViewGroup group, int id, String text, String side, String row) {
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
        line.setTextSize(TypedValue.COMPLEX_UNIT_SP, pctSp(flag("sb_text_sp", "10")));
        line.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        boolean right = "right".equals(side);
        float x = right ? group.getWidth() - line.getMeasuredWidth() - dp(group, 6) : dp(group, 6);
        float y = (group.getHeight() - line.getMeasuredHeight()) / 2f;
        if ("2".equals(row) && "1".equals(flag("sb_two", "0"))) {
            y = group.getHeight() * 0.55f;
        }
        line.setX(Math.max(0f, x));
        line.setY(Math.max(0f, y));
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
            if (value < 60) {
                return 0.6f;
            }
            if (value > 160) {
                return 1.6f;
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
