package ru.nickstokes215.settings1plus;

import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопки действий делят ширину карточки поровну и растут по высоте выбранного режима.
 * Карточка уведомления подрастает на ту же величину, чтобы кнопки не наезжали и не обрезались.
 */
public final class ActionSize {

    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static final int ROW = 0x51a71026;
    private static final int CARD = 0x51a71027;
    private static final int CALL = 0x51a71028;
    private static final int DONE = 0x51a71029;

    private ActionSize() {
    }

    public static void install(ClassLoader loader) {
        int hooked = 0;
        if (hookList(loader, "com.android.internal.widget.NotificationActionListLayout")) {
            hooked++;
        }
        if (hookList(loader, "com.oplus.systemui.statusbar.notification.row.OplusNotificationActionListLayout")) {
            hooked++;
        }
        hookPad(loader, "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow");
        hookPad(loader, "com.oplus.systemui.statusbar.notification.row.OplusExpandableNotificationRow");
        XposedBridge.log("SettingsPlus: ряды кнопок уведомлений, классов " + hooked);
    }

    private static boolean hookList(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        countLayout();
                        if (param.thisObject instanceof ViewGroup) {
                            spread((ViewGroup) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void spread(ViewGroup row) {
        countSpread();
        if (Boolean.TRUE.equals(BUSY.get())) {
            countSkip();
            return;
        }
        int modeDp = minDp();
        boolean light = lightPace();
        // Лёгкий режим пропускает свёрнутые и невидимые ряды: шторка не считает их на каждом кадре.
        if (modeDp <= 0 || row.getWidth() <= 0 || row.getHeight() <= 0) {
            countSkip();
            return;
        }
        if (light && (row.getHeight() < px(row, 24) || !row.isShown())) {
            countSkip();
            return;
        }
        if (incomingCall(row)) {
            countSkip();
            return;
        }
        if (light) {
            View host = findCard(row);
            if (host != null && host != row && !expanded(host)) {
                countSkip();
                return;
            }
        }
        int count = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child != null && child.getVisibility() == View.VISIBLE) {
                count++;
            }
        }
        if (count == 0) {
            countSkip();
            return;
        }
        int side = px(row, 8);
        int leftEdge = side;
        int rightEdge = row.getWidth() - side;
        int[] saved = row.getTag(ROW) instanceof int[] ? (int[]) row.getTag(ROW) : null;
        if (saved != null && saved.length >= 5 && saved[0] == row.getWidth() && saved[1] == modeDp && saved[2] == count) {
            leftEdge = saved[3];
            rightEdge = saved[4];
        } else {
            View card = findCard(row);
            if (card != null && card.getWidth() > 0) {
                int[] rowAt = new int[2];
                int[] cardAt = new int[2];
                row.getLocationOnScreen(rowAt);
                card.getLocationOnScreen(cardAt);
                countLoc();
                int left = cardAt[0] + side - rowAt[0];
                int right = cardAt[0] + card.getWidth() - side - rowAt[0];
                if (right - left > px(row, 80) && right - left < row.getWidth() + px(row, 72)) {
                    leftEdge = left;
                    rightEdge = right;
                    if (row.getClipChildren()) {
                        row.setClipChildren(false);
                        row.setClipToPadding(false);
                    }
                    if (row.getParent() instanceof ViewGroup) {
                        ViewGroup parent = (ViewGroup) row.getParent();
                        if (parent.getClipChildren()) {
                            parent.setClipChildren(false);
                        }
                    }
                }
            }
            row.setTag(ROW, new int[] {row.getWidth(), modeDp, count, leftEdge, rightEdge});
        }
        int innerW = rightEdge - leftEdge;
        if (row.getResources().getConfiguration().screenWidthDp >= 600 && innerW > px(row, 480)) {
            int extra = innerW - px(row, 480);
            leftEdge += extra / 2;
            rightEdge -= extra / 2;
            innerW = rightEdge - leftEdge;
        }
        int gap = px(row, 8);
        if (innerW < px(row, 48)) {
            countSkip();
            return;
        }
        int each = (innerW - gap * Math.max(0, count - 1)) / count;
        if (each < px(row, 36)) {
            countSkip();
            return;
        }
        int top = row.getPaddingTop();
        int wantH = px(row, targetDp());
        int keep = px(row, 8);
        if (row.getParent() instanceof View) {
            View parent = (View) row.getParent();
            int room = parent.getHeight() - row.getBottom() - parent.getPaddingBottom();
            int need = top + wantH + keep - row.getHeight();
            if (room > 0 && need > 0) {
                row.setBottom(row.getBottom() + Math.min(room, need));
            }
        }
        int buttonH = Math.min(wantH, Math.max(1, row.getHeight() - keep - top));
        boolean rtl = row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int x = rtl ? rightEdge : leftEdge;
        int bottom = top + buttonH;
        BUSY.set(Boolean.TRUE);
        try {
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child == null || child.getVisibility() != View.VISIBLE) {
                    continue;
                }
                child.setScaleX(1f);
                child.setScaleY(1f);
                child.setTranslationX(0f);
                child.setTranslationY(0f);
                int left;
                int right;
                if (rtl) {
                    right = x;
                    left = right - each;
                    x = left - gap;
                } else {
                    left = x;
                    right = left + each;
                    x = right + gap;
                }
                if (child instanceof TextView) {
                    TextView text = (TextView) child;
                    if (text.getGravity() != Gravity.CENTER) {
                        text.setGravity(Gravity.CENTER);
                    }
                    int pad = px(row, 8);
                    if (text.getPaddingLeft() != pad || text.getPaddingRight() != pad) {
                        text.setPadding(pad, 0, pad, 0);
                        text.setIncludeFontPadding(false);
                        text.setSingleLine(true);
                        text.setEllipsize(TextUtils.TruncateAt.END);
                    }
                    int sp = textSp();
                    if (sp <= 0) {
                        sp = buttonH >= px(row, 40) ? 15 : 13;
                    }
                    float wantPx = TypedValue.applyDimension(
                            TypedValue.COMPLEX_UNIT_SP, sp, row.getResources().getDisplayMetrics());
                    if (Math.abs(text.getTextSize() - wantPx) > 0.5f) {
                        text.setTextSize(TypedValue.COMPLEX_UNIT_PX, wantPx);
                        countText();
                    }
                }
                int w = Math.max(1, right - left);
                int h = Math.max(1, bottom - top);
                if (child.getMeasuredWidth() != w || child.getMeasuredHeight() != h) {
                    child.measure(
                            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                    countMeasure();
                }
                if (child.getLeft() != left || child.getTop() != top || child.getRight() != right || child.getBottom() != bottom) {
                    child.layout(left, top, right, bottom);
                    countPlace();
                }
            }
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    /** Низ кнопок не должен выходить за скругление карточки. Карточка подрастает, кнопки поднимаются внутрь. */
    private static void reveal(ViewGroup row) {
        View card = findCard(row);
        if (card == null) {
            return;
        }
        int[] rowAt = new int[2];
        int[] cardAt = new int[2];
        row.getLocationOnScreen(rowAt);
        card.getLocationOnScreen(cardAt);
        int limit = cardAt[1] + card.getHeight() - px(row, 12);
        int lowest = rowAt[1] + row.getHeight();
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) {
                continue;
            }
            int[] at = new int[2];
            child.getLocationOnScreen(at);
            lowest = Math.max(lowest, at[1] + child.getHeight());
        }
        int overflow = lowest - limit;
        if (overflow > px(row, 2)) {
            Integer marked = card.getTag(CARD) instanceof Integer ? (Integer) card.getTag(CARD) : 0;
            int need = Math.max(marked, overflow + px(row, 8));
            if (need > marked) {
                stretch(card, need - marked);
                card.setTag(CARD, Integer.valueOf(need));
            }
            card.getLocationOnScreen(cardAt);
            limit = cardAt[1] + card.getHeight() - px(row, 12);
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child == null || child.getVisibility() != View.VISIBLE) {
                    continue;
                }
                int[] at = new int[2];
                child.getLocationOnScreen(at);
                int over = at[1] + child.getHeight() - limit;
                if (over > 0) {
                    child.offsetTopAndBottom(-over);
                }
            }
        }
    }

    private static void hookPad(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "getExtraBottomPadding", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.getResult() instanceof Integer) || !(param.thisObject instanceof View)) {
                            return;
                        }
                        if (minDp() <= 0 || incomingCall((View) param.thisObject)) {
                            return;
                        }
                        if (lightPace() && !expanded(param.thisObject)) {
                            return;
                        }
                        int extra = px((View) param.thisObject, padDp());
                        param.setResult(Integer.valueOf(((Integer) param.getResult()).intValue() + extra));
                        countPad();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Входящий звонок: кнопки «Ответить» и «Отклонить» остаются системной высоты.
     *  Ответ кэшируется на виде вместе с записью уведомления, чтобы прокрутка шторки не ходила в отражение каждый кадр. */
    private static boolean incomingCall(View start) {
        if (!lightPace()) {
            return incomingCallRaw(start);
        }
        long now = android.os.SystemClock.uptimeMillis();
        Object cached = start.getTag(CALL);
        if (cached instanceof Object[]) {
            Object[] pair = (Object[]) cached;
            if (pair.length == 2 && pair[1] instanceof Long && now - ((Long) pair[1]).longValue() < 1200L) {
                return Boolean.TRUE.equals(pair[0]);
            }
        }
        boolean yes = incomingCallRaw(start);
        start.setTag(CALL, new Object[] {Boolean.valueOf(yes), Long.valueOf(now)});
        return yes;
    }

    private static boolean incomingCallRaw(View start) {
        countCall();
        View cursor = start;
        int guard = 0;
        while (cursor != null && guard < 14) {
            String name = cursor.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("incall") || name.contains("callstyle") || name.contains("callnotification")
                    || name.contains("headsupcall")) {
                return true;
            }
            if (callEntry(cursor)) {
                return true;
            }
            ViewParent parent = cursor.getParent();
            cursor = parent instanceof View ? (View) parent : null;
            guard++;
        }
        return false;
    }

    private static boolean callEntry(View view) {
        Object entry = null;
        try {
            entry = XposedHelpers.callMethod(view, "getEntry");
        } catch (Throwable ignored) {
        }
        if (entry == null) {
            try {
                entry = XposedHelpers.getObjectField(view, "mEntry");
            } catch (Throwable ignored) {
            }
        }
        if (entry == null) {
            return false;
        }
        Object sbn = null;
        try {
            sbn = XposedHelpers.callMethod(entry, "getSbn");
        } catch (Throwable ignored) {
        }
        if (sbn == null) {
            try {
                sbn = XposedHelpers.getObjectField(entry, "mSbn");
            } catch (Throwable ignored) {
            }
        }
        if (sbn == null) {
            return false;
        }
        String pkg = "";
        try {
            Object value = XposedHelpers.callMethod(sbn, "getPackageName");
            if (value != null) {
                pkg = String.valueOf(value).toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        if (pkg.contains("dialer") || pkg.contains("incall") || "com.android.phone".equals(pkg)) {
            return true;
        }
        try {
            Object note = XposedHelpers.callMethod(sbn, "getNotification");
            if (note != null) {
                Object category = XposedHelpers.getObjectField(note, "category");
                if (category != null && "call".equals(String.valueOf(category))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Предок, который обрезает низ кнопок: его низ выше низа ряда. */
    private static View clipHost(View row) {
        int[] rowAt = new int[2];
        row.getLocationOnScreen(rowAt);
        int rowBottom = rowAt[1] + row.getHeight();
        View host = null;
        ViewParent parent = row.getParent();
        int guard = 0;
        while (parent instanceof View && guard < 12) {
            View view = (View) parent;
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            if (host == null && at[1] + view.getHeight() < rowBottom - px(row, 2)) {
                host = view;
            }
            String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("stackscroll") || name.contains("notificationscroll")) {
                break;
            }
            parent = view.getParent();
            guard++;
        }
        if (host == null) {
            host = findCard(row);
        }
        return host == row ? null : host;
    }

    private static View findCard(View row) {
        View host = row;
        ViewParent parent = row.getParent();
        int guard = 0;
        while (parent instanceof View && guard < 12) {
            View view = (View) parent;
            host = view;
            String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("expandable") || name.contains("notificationrow")) {
                return view;
            }
            if (name.contains("stackscroll") || name.contains("notificationscroll")) {
                return host;
            }
            parent = view.getParent();
            guard++;
        }
        return host == row ? null : host;
    }

    private static void stretch(View card, int extra) {
        if (extra <= 0) {
            return;
        }
        card.setBottom(card.getBottom() + extra);
        raise(card, "mActualHeight", card.getHeight());
        if (card instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) card;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child == null) {
                    continue;
                }
                String name = child.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                if (name.contains("background") || name.contains("clipping")) {
                    child.setBottom(child.getBottom() + extra);
                }
            }
        }
        try {
            XposedHelpers.callMethod(card, "notifyHeightChanged", Boolean.FALSE);
        } catch (Throwable ignored) {
        }
    }

    /** Карточка уведомления становится выше на ту же величину, что и кнопки. */
    private static void growCard(View row, int extra) {
        if (extra <= 0) {
            return;
        }
        View host = row;
        ViewParent parent = row.getParent();
        int guard = 0;
        while (parent instanceof View && guard < 10) {
            View view = (View) parent;
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                group.setClipToPadding(false);
            }
            String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            host = view;
            if (name.contains("expandable") || name.contains("notificationrow")) {
                break;
            }
            if (name.contains("stackscroll") || name.contains("notificationscroll")) {
                break;
            }
            parent = view.getParent();
            guard++;
        }
        Integer marked = host.getTag(CARD) instanceof Integer ? (Integer) host.getTag(CARD) : 0;
        if (marked >= extra) {
            return;
        }
        int add = extra - marked;
        host.setTag(CARD, Integer.valueOf(extra));
        boolean raised = false;
        try {
            Object actual = XposedHelpers.callMethod(host, "getActualHeight");
            if (actual instanceof Integer) {
                int next = ((Integer) actual).intValue() + add;
                try {
                    XposedHelpers.callMethod(host, "setActualHeight", Integer.valueOf(next), Boolean.TRUE);
                } catch (Throwable ignored) {
                    XposedHelpers.callMethod(host, "setActualHeight", Integer.valueOf(next));
                }
                raised = true;
            }
        } catch (Throwable ignored) {
        }
        if (!raised) {
            int next = Math.max(host.getHeight(), 0) + add;
            host.setMinimumHeight(next);
            ViewGroup.LayoutParams lp = host.getLayoutParams();
            if (lp != null && lp.height > 0) {
                lp.height = lp.height + add;
                host.setLayoutParams(lp);
            }
        }
        try {
            XposedHelpers.callMethod(host, "notifyHeightChanged", Boolean.FALSE);
        } catch (Throwable ignored) {
        }
    }

    private static void markCard(View row) {
        View card = findCard(row);
        if (card == null) {
            return;
        }
        int extra = cardExtra(card);
        if (extra <= 0) {
            card.setTag(CARD, null);
            return;
        }
        card.setTag(CARD, Integer.valueOf(extra));
    }

    private static int need(View view) {
        Object tag = view.getTag(CARD);
        if (!(tag instanceof Integer)) {
            return 0;
        }
        return Math.max(0, ((Integer) tag).intValue());
    }

    private static void hookActual(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "setActualHeight", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
                            return;
                        }
                        if (!(param.args[0] instanceof Integer)) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        int extra = need(view);
                        if (extra <= 0) {
                            return;
                        }
                        int incoming = ((Integer) param.args[0]).intValue();
                        Object last = view.getTag(ROW);
                        if (last instanceof Integer && ((Integer) last).intValue() == incoming) {
                            return;
                        }
                        int next = incoming + extra;
                        view.setTag(ROW, Integer.valueOf(next));
                        param.args[0] = Integer.valueOf(next);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static final ThreadLocal<View> JUST = new ThreadLocal<View>();

    /** Раскрытая карточка выше, чтобы низ кнопок оставался внутри скругления. */
    private static void hookRowHeight(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "getIntrinsicHeight", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.getResult() instanceof Integer) || !(param.thisObject instanceof View)) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        int extra = need(view);
                        if (extra <= 0) {
                            return;
                        }
                        param.setResult(Integer.valueOf(((Integer) param.getResult()).intValue() + extra));
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static boolean expanded(Object row) {
        try {
            Object value = XposedHelpers.callMethod(row, "isExpanded");
            if (value instanceof Boolean) {
                return ((Boolean) value).booleanValue();
            }
        } catch (Throwable ignored) {
        }
        if (row instanceof View) {
            return ((View) row).getHeight() > px((View) row, 90);
        }
        return false;
    }

    private static int cardExtra(View view) {
        int mode = minDp();
        if (mode >= 64) {
            return px(view, 48);
        }
        if (mode >= 56) {
            return px(view, 36);
        }
        if (mode >= 48) {
            return px(view, 28);
        }
        return 0;
    }

    private static int cachedMode = -1;
    private static int cachedSp = Integer.MIN_VALUE;
    private static boolean cachedLight = true;
    private static long cachedAt;

    private static void readPrefs() {
        long now = android.os.SystemClock.uptimeMillis();
        if (cachedMode >= 0 && now - cachedAt < 1500L) {
            return;
        }
        cachedAt = now;
        countPrefs();
        cachedMode = parse(flag("ntf_action_dp", "48"), 48);
        cachedSp = parse(flag("ntf_action_sp", "0"), 0);
        cachedLight = !"full".equals(flag("ntf_action_pace", "light"));
    }

    /** Лёгкий режим — пропуски ради шторки. Полный — каждая карточка, без этих пропусков. */
    private static boolean lightPace() {
        readPrefs();
        return cachedLight;
    }

    private static int parse(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int textSp() {
        readPrefs();
        return cachedSp;
    }

    private static void raise(View view, String field, int want) {
        try {
            java.lang.reflect.Field found = null;
            Class<?> type = view.getClass();
            while (type != null && found == null) {
                try {
                    found = type.getDeclaredField(field);
                } catch (Throwable ignored) {
                    type = type.getSuperclass();
                }
            }
            if (found == null) {
                return;
            }
            found.setAccessible(true);
            if (found.getInt(view) != want) {
                found.setInt(view, want);
            }
        } catch (Throwable ignored) {
        }
    }

    private static int targetDp() {
        int mode = minDp();
        if (mode >= 64) {
            return 56;
        }
        if (mode >= 56) {
            return 48;
        }
        if (mode > 0) {
            return 40;
        }
        return 0;
    }

    /** Насколько карточка подрастает снизу, чтобы выбранный размер вообще поместился. */
    private static int padDp() {
        int mode = minDp();
        if (mode >= 64) {
            return 24;
        }
        if (mode >= 56) {
            return 14;
        }
        if (mode > 0) {
            return 6;
        }
        return 0;
    }

    private static int minDp() {
        readPrefs();
        return cachedMode;
    }

    private static int px(View view, int dp) {
        if (dp <= 0) {
            return 0;
        }
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, view.getResources().getDisplayMetrics()));
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            Object prefs = clazz.getConstructor(String.class, String.class)
                    .newInstance("ru.nickstokes215.settings1plus", "targets");
            try {
                clazz.getMethod("reload").invoke(prefs);
            } catch (Throwable ignored) {
            }
            Object value = clazz.getMethod("getString", String.class, String.class).invoke(prefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    /** Счётчик только для лога. На размер кнопок не влияет. Строка раз в 2 секунды, не на каждый вызов. */
    private static long cLayout;
    private static long cSpread;
    private static long cSkip;
    private static long cLoc;
    private static long cText;
    private static long cMeasure;
    private static long cPlace;
    private static long cPad;
    private static long cCall;
    private static long cPrefs;
    private static long snapLayout;
    private static long snapSpread;
    private static long snapSkip;
    private static long snapLoc;
    private static long snapText;
    private static long snapMeasure;
    private static long snapPlace;
    private static long snapPad;
    private static long snapCall;
    private static long snapPrefs;
    private static long lastCountLog;

    private static void countLayout() {
        cLayout++;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastCountLog < 2000L) {
            return;
        }
        lastCountLog = now;
        long dLayout = cLayout - snapLayout;
        long dSpread = cSpread - snapSpread;
        long dSkip = cSkip - snapSkip;
        long dLoc = cLoc - snapLoc;
        long dText = cText - snapText;
        long dMeasure = cMeasure - snapMeasure;
        long dPlace = cPlace - snapPlace;
        long dPad = cPad - snapPad;
        long dCall = cCall - snapCall;
        long dPrefs = cPrefs - snapPrefs;
        snapLayout = cLayout;
        snapSpread = cSpread;
        snapSkip = cSkip;
        snapLoc = cLoc;
        snapText = cText;
        snapMeasure = cMeasure;
        snapPlace = cPlace;
        snapPad = cPad;
        snapCall = cCall;
        snapPrefs = cPrefs;
        if (dLayout + dSpread + dPad == 0L) {
            return;
        }
        XposedBridge.log("SettingsPlus: счётчик 2с layout=" + dLayout
                + " spread=" + dSpread
                + " skip=" + dSkip
                + " экран=" + dLoc
                + " текст=" + dText
                + " measure=" + dMeasure
                + " place=" + dPlace
                + " pad=" + dPad
                + " звонок=" + dCall
                + " prefs=" + dPrefs);
    }

    private static void countSpread() {
        cSpread++;
    }

    private static void countSkip() {
        cSkip++;
    }

    private static void countLoc() {
        cLoc++;
    }

    private static void countText() {
        cText++;
    }

    private static void countMeasure() {
        cMeasure++;
    }

    private static void countPlace() {
        cPlace++;
    }

    private static void countPad() {
        cPad++;
    }

    private static void countCall() {
        cCall++;
    }

    private static void countPrefs() {
        cPrefs++;
    }
}
