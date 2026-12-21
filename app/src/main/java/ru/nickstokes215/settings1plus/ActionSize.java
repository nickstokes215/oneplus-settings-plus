package ru.nickstokes215.settings1plus;

import android.graphics.Rect;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.TouchDelegate;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import java.util.ArrayList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопки действий в шторке. Ряд и так высокий, а серая пилюля внутри меньше
 * из-за отступов, поэтому прошлые правки высоты ряда на экране не были видны.
 * Здесь увеличивается сама пилюля: масштаб, без обрезки родителем, и зона нажатия.
 */
public final class ActionSize {

    private static final int TAG = 0x51a71023;
    private static boolean loggedHit = false;

    private ActionSize() {
    }

    public static void install(ClassLoader loader) {
        try {
            Class<?> text = XposedHelpers.findClass("android.widget.TextView", loader);
            XposedBridge.hookAllMethods(text, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof TextView) {
                            consider((TextView) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            hookKnown(loader, "android.widget.Button");
            hookKnown(loader, "com.android.internal.widget.EmphasizedNotificationButton");
            hookKnown(loader, "com.android.internal.widget.NotificationActionListLayout");
            XposedBridge.log("SettingsPlus: пилюли кнопок уведомлений слушаются");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: пилюли кнопок уведомлений не хукаются");
            XposedBridge.log(t);
        }
    }

    /** Класс кнопки действия. onLayout у TextView его не всегда зовёт. */
    private static void hookKnown(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View) || param.args == null || param.args.length < 2) {
                            return;
                        }
                        if (!(param.args[1] instanceof Integer)) {
                            return;
                        }
                        int want = minPx(((View) param.thisObject).getResources());
                        if (want <= 0) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        raise(view, "mRegularHeight", want);
                        raise(view, "mEmphasizedHeight", want);
                        int spec = ((Integer) param.args[1]).intValue();
                        int size = View.MeasureSpec.getSize(spec);
                        if (size < want) {
                            param.args[1] = Integer.valueOf(
                                    View.MeasureSpec.makeMeasureSpec(want, View.MeasureSpec.EXACTLY));
                        }
                    } catch (Throwable ignored) {
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof TextView) {
                            consider((TextView) param.thisObject);
                        } else if (param.thisObject instanceof ViewGroup) {
                            liftChildren((ViewGroup) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "onMeasure", hook);
            XposedBridge.hookAllMethods(clazz, "onLayout", hook);
            XposedBridge.log("SettingsPlus: кнопка «" + name + "»");
        } catch (Throwable ignored) {
        }
    }

    private static void consider(TextView text) {
        float scale = scaleOf(minDp());
        View pill = pillOf(text);
        if (pill == null) {
            String name = text.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("button") || name.contains("action") || name.contains("emphas")) {
                pill = text;
            } else {
                return;
            }
        }
        if (scale <= 1f) {
            if (pill.getTag(TAG) != null) {
                pill.setScaleX(1f);
                pill.setScaleY(1f);
                pill.setTag(TAG, null);
            }
            return;
        }
        if (!isAction(text, pill)) {
            return;
        }
        pill.setPivotX(pill.getWidth() / 2f);
        pill.setPivotY(pill.getHeight() / 2f);
        if (pill.getScaleX() != scale || pill.getScaleY() != scale) {
            pill.setScaleX(scale);
            pill.setScaleY(scale);
            pill.setTag(TAG, Float.valueOf(scale));
            note();
        }
        unclip(pill);
        expandTouch(pill, scale);
    }

    /** Короткая надпись в нижней пилюле уведомления, не заголовок и не плитка. */
    private static boolean isAction(TextView text, View pill) {
        String id = entryName(text);
        if (id.startsWith("action")) {
            return true;
        }
        String typeName = text.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (typeName.contains("emphasizednotification") || typeName.contains("notificationaction")) {
            return true;
        }
        CharSequence raw = text.getText();
        if (raw == null) {
            return false;
        }
        String word = raw.toString().trim();
        if (word.length() == 0 || word.length() > 36 || word.indexOf('\n') >= 0) {
            return false;
        }
        float density = text.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            density = 3f;
        }
        int height = pill.getHeight();
        if (height < Math.round(16f * density) || height > Math.round(96f * density)) {
            return false;
        }
        if (text.getTextSize() >= 18f * density && text.getWidth() > Math.round(180f * density)) {
            return false;
        }
        if (blocked(pill)) {
            return false;
        }
        String type = (text.getClass().getName() + " " + pill.getClass().getName()).toLowerCase(java.util.Locale.ROOT);
        boolean named = type.contains("action") || type.contains("emphas") || type.contains("coui")
                || type.contains("button");
        if (named && pill.getWidth() > 0 && pill.getWidth() < Math.round(340f * density)) {
            return true;
        }
        if (siblings(pill) >= 2) {
            return true;
        }
        if (pill.getBackground() != null && pill.isClickable()
                && pill.getWidth() < Math.round(280f * density) && belowStatusBar(pill)) {
            return true;
        }
        View row = notificationRow(pill);
        if (row == null || row.getHeight() < Math.round(70f * density)) {
            return false;
        }
        int[] at = new int[2];
        int[] rowAt = new int[2];
        text.getLocationOnScreen(at);
        row.getLocationOnScreen(rowAt);
        int rel = at[1] - rowAt[1];
        return rel > row.getHeight() * 0.40f;
    }

    private static String entryName(View view) {
        try {
            int id = view.getId();
            if (id == View.NO_ID || id == 0) {
                return "";
            }
            return view.getResources().getResourceEntryName(id).toLowerCase(java.util.Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static View pillOf(TextView text) {
        float density = text.getResources().getDisplayMetrics().density;
        int limit = Math.round(72f * density);
        if (text.isClickable() && text.getHeight() > 0 && text.getHeight() <= limit) {
            return text;
        }
        ViewParent parent = text.getParent();
        if (parent instanceof View) {
            View view = (View) parent;
            if (view.getHeight() > 0 && view.getHeight() <= limit && (view.isClickable() || view.getBackground() != null)) {
                return view;
            }
            ViewParent grand = view.getParent();
            if (grand instanceof View) {
                View outer = (View) grand;
                if (outer.getHeight() > 0 && outer.getHeight() <= limit && outer.isClickable()) {
                    return outer;
                }
            }
        }
        return null;
    }

    private static int siblings(View pill) {
        if (!(pill.getParent() instanceof ViewGroup)) {
            return 0;
        }
        ViewGroup group = (ViewGroup) pill.getParent();
        float density = pill.getResources().getDisplayMetrics().density;
        int limit = Math.round(72f * density);
        int count = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            if (child.getHeight() > 0 && child.getHeight() <= limit && (child.isClickable() || child.getBackground() != null)) {
                count++;
            }
        }
        return count;
    }

    private static boolean blocked(View view) {
        View walk = view;
        for (int i = 0; i < 12 && walk != null; i++) {
            String name = walk.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("qstile") || name.contains("quicksettings") || name.contains(".qs.")
                    || name.contains("volume") || name.contains("island") || name.contains("seedling")
                    || name.contains("capsule") || name.contains("fluid") || name.contains("controlcenter")
                    || name.contains("brightness")) {
                return true;
            }
            if (!(walk.getParent() instanceof View)) {
                break;
            }
            walk = (View) walk.getParent();
        }
        return false;
    }

    private static View notificationRow(View view) {
        View walk = view;
        View found = null;
        for (int i = 0; i < 14 && walk != null; i++) {
            String name = walk.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("notification") || name.contains("expandable")) {
                found = walk;
                if (walk.getHeight() > Math.round(70f * view.getResources().getDisplayMetrics().density)) {
                    return walk;
                }
            }
            if (!(walk.getParent() instanceof View)) {
                break;
            }
            walk = (View) walk.getParent();
        }
        return found;
    }

    private static boolean belowStatusBar(View view) {
        int[] loc = new int[2];
        try {
            view.getLocationOnScreen(loc);
        } catch (Throwable ignored) {
            return false;
        }
        float density = view.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            density = 3f;
        }
        return loc[1] > Math.round(90f * density);
    }

    private static void unclip(View pill) {
        View walk = pill;
        for (int i = 0; i < 8 && walk != null; i++) {
            if (walk instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) walk;
                group.setClipChildren(false);
                group.setClipToPadding(false);
            }
            if (!(walk.getParent() instanceof View)) {
                break;
            }
            walk = (View) walk.getParent();
        }
    }

    private static void expandTouch(View pill, float scale) {
        if (!(pill.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup parent = (ViewGroup) pill.getParent();
        Rect rect = new Rect();
        pill.getHitRect(rect);
        int extraX = Math.round(pill.getWidth() * (scale - 1f) / 2f);
        int extraY = Math.round(pill.getHeight() * (scale - 1f) / 2f);
        rect.inset(-extraX, -extraY);
        TouchDelegate current = parent.getTouchDelegate();
        Hits hits;
        if (current instanceof Hits) {
            hits = (Hits) current;
        } else {
            hits = new Hits(pill);
            parent.setTouchDelegate(hits);
        }
        hits.put(pill, rect);
    }

    private static float scaleOf(int dp) {
        if (dp >= 64) {
            return 2.15f;
        }
        if (dp >= 56) {
            return 1.9f;
        }
        if (dp >= 48) {
            return 1.6f;
        }
        return 1f;
    }

    private static int targetDp() {
        int mode = minDp();
        if (mode >= 64) {
            return 84;
        }
        if (mode >= 56) {
            return 72;
        }
        if (mode >= 48) {
            return 64;
        }
        return 0;
    }

    private static int minPx(android.content.res.Resources resources) {
        int dp = targetDp();
        if (dp <= 0 || resources == null) {
            return 0;
        }
        return Math.round(android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_DIP, dp, resources.getDisplayMetrics()));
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
            int now = found.getInt(view);
            if (now < want) {
                found.setInt(view, want);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void liftChildren(ViewGroup group) {
        int want = minPx(group.getResources());
        if (want <= 0) {
            return;
        }
        group.setMinimumHeight(Math.max(group.getMinimumHeight(), want));
        group.setClipChildren(false);
        group.setClipToPadding(false);
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null) {
                continue;
            }
            child.setMinimumHeight(Math.max(child.getMinimumHeight(), want));
            if (child instanceof TextView) {
                TextView text = (TextView) child;
                if (text.getMinHeight() < want) {
                    text.setMinHeight(want);
                }
            }
        }
    }

    private static int minDp() {
        String raw = flag("ntf_action_dp", "48");
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return 48;
        }
    }

    private static void note() {
        if (loggedHit) {
            return;
        }
        loggedHit = true;
        XposedBridge.log("SettingsPlus: пилюля кнопки уведомления увеличена");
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

    /** Несколько кнопок в одном ряду. У родителя может быть только один TouchDelegate. */
    public static final class Hits extends TouchDelegate {

        private final ArrayList<View> views = new ArrayList<View>();
        private final ArrayList<Rect> rects = new ArrayList<Rect>();

        Hits(View anchor) {
            super(new Rect(0, 0, 1, 1), anchor);
        }

        void put(View view, Rect rect) {
            for (int i = 0; i < views.size(); i++) {
                if (views.get(i) == view) {
                    rects.set(i, rect);
                    return;
                }
            }
            views.add(view);
            rects.add(rect);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int x = (int) event.getX();
            int y = (int) event.getY();
            for (int i = 0; i < rects.size(); i++) {
                if (!rects.get(i).contains(x, y)) {
                    continue;
                }
                View view = views.get(i);
                MotionEvent copy = MotionEvent.obtain(event);
                copy.offsetLocation(-view.getLeft(), -view.getTop());
                boolean handled = view.dispatchTouchEvent(copy);
                copy.recycle();
                return handled;
            }
            return false;
        }
    }
}
