package ru.nickstokes215.settings1plus;

import android.content.res.Resources;
import android.graphics.Rect;
import android.util.SparseIntArray;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопки уведомлений крупнее, но шторка не пересчитывается на каждом кадре.
 * Высота задаётся ресурсами и один раз при создании ряда. Палец ловится
 * расширенной зоной только в момент касания, не во время прокрутки.
 */
public final class ActionSize {

    private static final int TAG_APPLIED = 0x5A31C001;
    private static final int TAG_HIT = 0x5A31C002;
    private static final int TAG_CALL = 0x5A31C003;
    private static final SparseIntArray DIMENS = new SparseIntArray();
    private static final ThreadLocal<Rect> RECT = new ThreadLocal<Rect>() {
        @Override
        protected Rect initialValue() {
            return new Rect();
        }
    };
    private static final ThreadLocal<View[]> SLOTS = new ThreadLocal<View[]>() {
        @Override
        protected View[] initialValue() {
            return new View[8];
        }
    };

    private static volatile boolean dimensReady;
    private static volatile int sizeDp = 48;
    private static volatile int hitDp = 16;
    private static volatile int configHash = 4816;
    private static volatile int actionsId;
    private static volatile int expandId;
    private static long prefAt;
    private static Resources systemRes;

    private ActionSize() {
    }

    public static void install(ClassLoader loader) {
        hookDimensions();
        hookContent(loader, "com.android.systemui.statusbar.notification.row.NotificationContentView");
        hookContent(loader, "com.oplus.systemui.statusbar.notification.row.NotificationContentView");
        hookList(loader, "com.android.internal.widget.NotificationActionListLayout");
        hookList(loader, "com.oplus.systemui.statusbar.notification.row.OplusNotificationActionListLayout");
        hookHeader(loader, "com.android.systemui.statusbar.notification.row.wrapper.NotificationHeaderViewWrapper");
        hookTouch(loader, "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow");
        hookTouch(loader, "com.oplus.systemui.statusbar.notification.row.OplusExpandableNotificationRow");
        XposedBridge.log("SettingsPlus: кнопки уведомлений без покадровой вёрстки");
    }

    private static void hookDimensions() {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof Integer)) {
                    return;
                }
                if (!dimensReady && param.thisObject instanceof Resources) {
                    ensureDimens((Resources) param.thisObject);
                }
                int value;
                synchronized (DIMENS) {
                    value = DIMENS.get(((Integer) param.args[0]).intValue(), -1);
                }
                if (value >= 0) {
                    param.setResult(Integer.valueOf(value));
                }
            }
        };
        try {
            XposedBridge.hookAllMethods(Resources.class, "getDimensionPixelSize", hook);
        } catch (Throwable ignored) {
        }
    }

    private static void ensureDimens(Resources resources) {
        if (dimensReady || resources == null) {
            return;
        }
        synchronized (DIMENS) {
            if (dimensReady) {
                return;
            }
            systemRes = resources;
            readPrefs(true);
            fillDimens(resources);
            dimensReady = true;
            XposedBridge.log("SettingsPlus: размеры кнопок в кэше " + DIMENS.size());
        }
    }

    private static void fillDimens(Resources resources) {
        DIMENS.clear();
        if (sizeDp <= 0) {
            return;
        }
        String[] names = {
                "notification_action_list_height",
                "notification_action_height",
                "notification_action_button_height",
                "notification_action_icon_size",
                "notification_expand_button_pill_height",
                "notification_header_expand_icon_size",
                "notification_expand_button_size",
                "coui_notification_action_height"
        };
        String[] pkgs = {null, "com.android.systemui", "android"};
        int height = px(resources, Math.min(sizeDp, 48));
        int icon = px(resources, Math.min(22, Math.max(18, sizeDp / 2)));
        for (int i = 0; i < names.length; i++) {
            int px = names[i].contains("icon") || names[i].contains("expand") ? icon : height;
            for (int p = 0; p < pkgs.length; p++) {
                int id = 0;
                try {
                    id = resources.getIdentifier(names[i], "dimen", pkgs[p]);
                } catch (Throwable ignored) {
                }
                if (id != 0) {
                    DIMENS.put(id, px);
                }
            }
        }
    }

    private static void hookContent(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        restyle((View) param.thisObject);
                    }
                }
            };
            hookIfExists(clazz, "setExpandedChild", hook);
            hookIfExists(clazz, "setContractedChild", hook);
            hookIfExists(clazz, "setHeadsUpChild", hook);
        } catch (Throwable ignored) {
        }
    }

    private static void hookList(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        restyle((View) param.thisObject);
                    }
                }
            };
            hookIfExists(clazz, "onFinishInflate", hook);
            hookIfExists(clazz, "onViewAdded", hook);
        } catch (Throwable ignored) {
        }
    }

    private static void hookHeader(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object host = param.thisObject;
                    try {
                        Object view = XposedHelpers.callMethod(host, "getView");
                        if (view instanceof View) {
                            restyle((View) view);
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Object view = XposedHelpers.getObjectField(host, "mView");
                        if (view instanceof View) {
                            restyle((View) view);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            hookIfExists(clazz, "onContentUpdated", hook);
        } catch (Throwable ignored) {
        }
    }

    private static void hookTouch(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "dispatchTouchEvent", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof ViewGroup) || param.args == null
                            || param.args.length == 0 || !(param.args[0] instanceof MotionEvent)) {
                        return;
                    }
                    if (offer((ViewGroup) param.thisObject, (MotionEvent) param.args[0], param)) {
                        param.setResult(Boolean.TRUE);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookIfExists(Class<?> clazz, String method, XC_MethodHook hook) {
        try {
            XposedBridge.hookAllMethods(clazz, method, hook);
        } catch (Throwable ignored) {
        }
    }

    private static void restyle(View root) {
        readPrefs(false);
        if (sizeDp <= 0 || root == null || callCached(root)) {
            return;
        }
        int hash = configHash;
        View actions = findActions(root);
        if (actions instanceof ViewGroup) {
            ViewGroup row = (ViewGroup) actions;
            applyOnce(row, hash, true);
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child != null) {
                    applyOnce(child, hash, false);
                }
            }
        } else if (looksLikeActions(root)) {
            applyOnce(root, hash, true);
        }
        View expand = findExpand(root);
        if (expand != null) {
            applyOnce(expand, hash, false);
        }
    }

    private static void applyOnce(View button, int hash, boolean row) {
        Object mark = button.getTag(TAG_APPLIED);
        if (mark instanceof Integer && ((Integer) mark).intValue() == hash) {
            return;
        }
        int target = px(button, row ? Math.min(sizeDp, 48) : Math.min(sizeDp, 48));
        if (!row && button.getId() == expandId && expandId != 0) {
            target = px(button, 28);
        }
        boolean changed = false;
        if (button.getMinimumHeight() != target) {
            button.setMinimumHeight(target);
            changed = true;
        }
        int pad = px(button, row ? 0 : 2);
        if (!row && (button.getPaddingTop() != pad || button.getPaddingBottom() != pad)) {
            button.setPadding(button.getPaddingLeft(), pad, button.getPaddingRight(), pad);
            changed = true;
        }
        button.setTag(TAG_APPLIED, Integer.valueOf(hash));
        if (changed && !button.isInLayout()) {
            button.requestLayout();
        }
    }

    /** true — касание забрано расширенной зоной. На скролле метод не вызывается. */
    private static boolean offer(ViewGroup row, MotionEvent event, XC_MethodHook.MethodHookParam param) {
        readPrefs(false);
        if (hitDp <= 0 || callCached(row)) {
            return false;
        }
        int action = event.getActionMasked();
        Hit hit = row.getTag(TAG_HIT) instanceof Hit ? (Hit) row.getTag(TAG_HIT) : null;
        if (action == MotionEvent.ACTION_DOWN) {
            if (hit == null) {
                hit = new Hit();
                row.setTag(TAG_HIT, hit);
            }
            hit.claimed = false;
            hit.target = null;
            float x = event.getX();
            float y = event.getY();
            View target = nearest(row, x, y, px(row, hitDp));
            if (target == null || contains(row, target, x, y)) {
                return false;
            }
            hit.target = target;
            hit.downX = x;
            hit.downY = y;
            hit.claimed = true;
            forward(row, target, event, true);
            return true;
        }
        if (hit == null || !hit.claimed || hit.target == null) {
            return false;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = event.getX() - hit.downX;
            float dy = event.getY() - hit.downY;
            int slop = ViewConfiguration.get(row.getContext()).getScaledTouchSlop();
            if (dx * dx + dy * dy > (float) slop * slop) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                forward(row, hit.target, cancel, false);
                cancel.recycle();
                hit.claimed = false;
                hit.target = null;
                return false;
            }
            forward(row, hit.target, event, true);
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            forward(row, hit.target, event, action == MotionEvent.ACTION_UP);
            hit.claimed = false;
            hit.target = null;
            return true;
        }
        return false;
    }

    private static void forward(ViewGroup row, View target, MotionEvent event, boolean clampInside) {
        Rect rect = RECT.get();
        rect.set(0, 0, target.getWidth(), target.getHeight());
        try {
            row.offsetDescendantRectToMyCoords(target, rect);
        } catch (Throwable ignored) {
            return;
        }
        MotionEvent copy = MotionEvent.obtain(event);
        copy.offsetLocation(-rect.left, -rect.top);
        if (clampInside && target.getWidth() > 2 && target.getHeight() > 2) {
            float x = copy.getX();
            float y = copy.getY();
            float nx = Math.max(1f, Math.min(target.getWidth() - 1f, x));
            float ny = Math.max(1f, Math.min(target.getHeight() - 1f, y));
            copy.offsetLocation(nx - x, ny - y);
        }
        try {
            target.dispatchTouchEvent(copy);
        } catch (Throwable ignored) {
        }
        copy.recycle();
    }

    private static View nearest(View row, float x, float y, int slop) {
        View[] slots = SLOTS.get();
        int count = collect(row, slots);
        View best = null;
        float bestDist = Float.MAX_VALUE;
        Rect rect = RECT.get();
        for (int i = 0; i < count; i++) {
            View child = slots[i];
            slots[i] = null;
            if (child == null || child.getVisibility() != View.VISIBLE || !child.isEnabled()) {
                continue;
            }
            rect.set(0, 0, child.getWidth(), child.getHeight());
            try {
                if (row instanceof ViewGroup) {
                    ((ViewGroup) row).offsetDescendantRectToMyCoords(child, rect);
                }
            } catch (Throwable ignored) {
                continue;
            }
            if (x >= rect.left && x <= rect.right && y >= rect.top && y <= rect.bottom) {
                return child;
            }
            if (x < rect.left - slop || x > rect.right + slop || y < rect.top - slop || y > rect.bottom + slop) {
                continue;
            }
            float cx = Math.max(rect.left, Math.min(rect.right, x));
            float cy = Math.max(rect.top, Math.min(rect.bottom, y));
            float dx = x - cx;
            float dy = y - cy;
            float dist = dx * dx + dy * dy;
            if (dist < bestDist) {
                bestDist = dist;
                best = child;
            }
        }
        return best;
    }

    private static int collect(View row, View[] slots) {
        int count = 0;
        View actions = findActions(row);
        if (actions instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) actions;
            for (int i = 0; i < group.getChildCount() && count < slots.length - 1; i++) {
                View child = group.getChildAt(i);
                if (child != null && (child.isClickable() || child instanceof android.widget.Button)) {
                    slots[count++] = child;
                }
            }
        }
        View expand = findExpand(row);
        if (expand != null && count < slots.length) {
            slots[count++] = expand;
        }
        return count;
    }

    private static boolean contains(View row, View child, float x, float y) {
        Rect rect = RECT.get();
        rect.set(0, 0, child.getWidth(), child.getHeight());
        try {
            if (row instanceof ViewGroup) {
                ((ViewGroup) row).offsetDescendantRectToMyCoords(child, rect);
            }
        } catch (Throwable ignored) {
            return false;
        }
        return x >= rect.left && x <= rect.right && y >= rect.top && y <= rect.bottom;
    }

    private static View findActions(View root) {
        int id = actionsId;
        if (id == 0) {
            id = identify(root, "actions");
            if (id == 0) {
                id = identify(root, "actions_container");
            }
            if (id == 0) {
                id = identify(root, "notification_actions");
            }
            actionsId = id;
        }
        if (id != 0) {
            View found = root.findViewById(id);
            if (found != null) {
                return found;
            }
        }
        return findByClass(root, "ActionList", 0);
    }

    private static View findExpand(View root) {
        int id = expandId;
        if (id == 0) {
            id = identify(root, "expand_button");
            if (id == 0) {
                id = identify(root, "expand_button_pill");
            }
            expandId = id;
        }
        if (id != 0) {
            View found = root.findViewById(id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static int identify(View view, String name) {
        try {
            int id = view.getResources().getIdentifier(name, "id", "com.android.systemui");
            if (id != 0) {
                return id;
            }
            return view.getResources().getIdentifier(name, "id", "android");
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static View findByClass(View view, String piece, int depth) {
        if (view == null || depth > 4) {
            return null;
        }
        if (view.getClass().getName().contains(piece)) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByClass(group.getChildAt(i), piece, depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean looksLikeActions(View view) {
        return view.getClass().getName().contains("ActionList");
    }

    private static boolean callCached(View start) {
        Object tag = start.getTag(TAG_CALL);
        if (tag instanceof Boolean) {
            return ((Boolean) tag).booleanValue();
        }
        boolean yes = false;
        View cursor = start;
        int guard = 0;
        while (cursor != null && guard < 8) {
            String name = cursor.getClass().getName();
            if (name.contains("InCall") || name.contains("CallStyle") || name.contains("HeadsUpCall")) {
                yes = true;
                break;
            }
            ViewParent parent = cursor.getParent();
            cursor = parent instanceof View ? (View) parent : null;
            guard++;
        }
        start.setTag(TAG_CALL, Boolean.valueOf(yes));
        return yes;
    }

    private static void readPrefs(boolean force) {
        long now = android.os.SystemClock.uptimeMillis();
        if (!force && prefAt != 0L && now - prefAt < 1500L) {
            return;
        }
        prefAt = now;
        int size = parse(flag("ntf_action_dp", "48"), 48);
        if (size > 48) {
            size = 48;
        }
        if (size < 0) {
            size = 0;
        }
        int hit = parse(flag("ntf_action_hit", "16"), 16);
        if (hit < 0) {
            hit = 0;
        }
        if (hit > 24) {
            hit = 24;
        }
        int hash = size * 100 + hit;
        if (hash == configHash && dimensReady) {
            return;
        }
        sizeDp = size;
        hitDp = hit;
        configHash = hash;
        if (dimensReady && systemRes != null) {
            synchronized (DIMENS) {
                fillDimens(systemRes);
            }
        }
    }

    private static int parse(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int px(View view, int dp) {
        return px(view.getResources(), dp);
    }

    private static int px(Resources resources, int dp) {
        if (dp <= 0 || resources == null) {
            return 0;
        }
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, resources.getDisplayMetrics()));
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

    private static final class Hit {
        View target;
        float downX;
        float downY;
        boolean claimed;
    }
}
