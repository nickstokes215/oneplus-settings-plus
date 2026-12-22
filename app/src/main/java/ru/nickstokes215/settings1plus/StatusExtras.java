package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Две отдельные опции SystemUI.
 * Тикер: иконка и имя текущего приложения сразу после часов.
 * Трансляция: диалог «Начать» на Android 15 подтверждается сам, если опция включена.
 */
public final class StatusExtras {

    private static final int CHIP = 0x51a71021;
    private static final int ICON = 0x51a71022;
    private static final int LABEL = 0x51a71023;

    private static View chip;
    private static String shownPkg = "";
    private static boolean loopOn;
    private static long prefsAt;
    private static String prefsXml = "";
    private static Object xprefs;
    private static long xprefsAt;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            try {
                refresh();
            } catch (Throwable ignored) {
            }
            if (loopOn && chip != null) {
                MAIN.postDelayed(this, 1000L);
            }
        }
    };

    private StatusExtras() {
    }

    public static void install(ClassLoader loader) {
        hookClock(loader, "com.android.systemui.statusbar.policy.Clock");
        hookClock(loader, "com.oplus.systemui.statusbar.policy.Clock");
        hookClock(loader, "com.oplus.systemui.statusbar.widget.Clock");
        hookCast(loader);
        XposedBridge.log("SettingsPlus: тикер и трансляция слушаются");
    }

    private static void hookClock(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof View) {
                            place((View) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                        }
                    }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void place(View clock) {
        if (!(clock.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) clock.getParent();
        if (group.findViewById(CHIP) != null) {
            chip = group.findViewById(CHIP);
            arm();
            return;
        }
        Context context = clock.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            density = 3f;
        }
        LinearLayout row = new LinearLayout(context);
        row.setId(CHIP);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setVisibility(View.GONE);
        int gap = Math.round(4f * density);
        row.setPadding(gap, 0, gap, 0);

        ImageView icon = new ImageView(context);
        icon.setId(ICON);
        int size = Math.round(14f * density);
        row.addView(icon, new LinearLayout.LayoutParams(size, size));

        TextView label = new TextView(context);
        label.setId(LABEL);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setTextColor(Color.WHITE);
        label.setShadowLayer(3f, 0f, 1f, 0xCC000000);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, 11f * density);
        label.setMaxWidth(Math.round(92f * density));
        label.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.leftMargin = Math.round(3f * density);
        row.addView(label, textLp);

        int index = group.indexOfChild(clock);
        if (index < 0) {
            group.addView(row);
        } else {
            group.addView(row, index + 1);
        }
        chip = row;
        arm();
    }

    private static void arm() {
        if (loopOn) {
            return;
        }
        loopOn = true;
        MAIN.removeCallbacks(TICK);
        MAIN.post(TICK);
    }

    private static void refresh() {
        View row = chip;
        if (row == null) {
            loopOn = false;
            return;
        }
        if (!row.isAttachedToWindow()) {
            chip = null;
            loopOn = false;
            shownPkg = "";
            return;
        }
        if (!"1".equals(flag("ticker_app", "0"))) {
            row.setVisibility(View.GONE);
            shownPkg = "";
            return;
        }
        Context context = row.getContext();
        if (locked(context)) {
            row.setVisibility(View.GONE);
            return;
        }
        ComponentName top = top(context);
        if (top == null || skip(top.getPackageName())) {
            row.setVisibility(View.GONE);
            shownPkg = "";
            return;
        }
        TextView label = row.findViewById(LABEL);
        ImageView icon = row.findViewById(ICON);
        if (label == null || icon == null) {
            return;
        }
        if (!top.getPackageName().equals(shownPkg)) {
            shownPkg = top.getPackageName();
            try {
                PackageManager pm = context.getPackageManager();
                ApplicationInfo info = pm.getApplicationInfo(shownPkg, 0);
                CharSequence name = info.loadLabel(pm);
                label.setText(name == null ? "" : name.toString());
                Drawable drawable = info.loadIcon(pm);
                icon.setImageDrawable(drawable);
            } catch (Throwable t) {
                row.setVisibility(View.GONE);
                return;
            }
        }
        row.setVisibility(View.VISIBLE);
    }

    private static boolean locked(Context context) {
        try {
            KeyguardManager manager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return manager != null && manager.isKeyguardLocked();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean skip(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return true;
        }
        return pkg.equals("com.android.systemui")
                || pkg.equals("com.android.launcher")
                || pkg.equals("com.android.launcher3")
                || pkg.equals("com.oplus.launcher")
                || pkg.equals("com.google.android.apps.nexuslauncher")
                || pkg.contains("launcher");
    }

    private static ComponentName top(Context context) {
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) {
                return null;
            }
            java.util.List<ActivityManager.RunningTaskInfo> tasks = manager.getRunningTasks(1);
            if (tasks != null && !tasks.isEmpty() && tasks.get(0) != null) {
                return tasks.get(0).topActivity;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> atm = Class.forName("android.app.ActivityTaskManager");
            Object service = atm.getMethod("getService").invoke(null);
            Object info = service.getClass().getMethod("getFocusedRootTaskInfo").invoke(service);
            if (info == null) {
                return null;
            }
            Object value = info.getClass().getField("topActivity").get(info);
            if (value instanceof ComponentName) {
                return (ComponentName) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Диалог согласия на показ экрана. На Android 15 кнопка «Начать» сама уже не нажимается. */
    private static void hookCast(ClassLoader loader) {
        try {
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof Activity)) {
                            return;
                        }
                        Activity activity = (Activity) param.thisObject;
                        String name = activity.getClass().getName();
                        if (name.indexOf("MediaProjection") < 0
                                && name.indexOf("ScreenRecord") < 0
                                && name.indexOf("ScreenShare") < 0
                                && name.indexOf("CastPermission") < 0) {
                            return;
                        }
                        if (!"1".equals(flag("cast_auto", "0"))) {
                            return;
                        }
                        activity.getWindow().getDecorView().postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                accept(activity);
                            }
                        }, 350L);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: трансляция не хукается");
        }
    }

    private static void accept(Activity activity) {
        try {
            if (activity.isFinishing()) {
                return;
            }
            if (!"1".equals(flag("cast_auto", "0"))) {
                return;
            }
            if (grant(activity)) {
                return;
            }
            View root = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (root == null) {
                return;
            }
            clickMatch(root, true);
            root.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        clickMatch(root, false);
                    } catch (Throwable ignored) {
                    }
                }
            }, 220L);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: трансляция не подтвердилась");
        }
    }

    /** ENTIRE_SCREEN в Android 14/15 равен 1. Выдаём весь экран, не одно приложение. */
    private static boolean grant(Activity activity) {
        Class<?> type = activity.getClass();
        while (type != null && type != Object.class) {
            Method[] methods;
            try {
                methods = type.getDeclaredMethods();
            } catch (Throwable t) {
                type = type.getSuperclass();
                continue;
            }
            for (int i = 0; i < methods.length; i++) {
                Method method = methods[i];
                if (!"grantMediaProjectionPermission".equals(method.getName())) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 0 || params[0] != int.class) {
                    continue;
                }
                try {
                    Object[] args = new Object[params.length];
                    args[0] = Integer.valueOf(1);
                    for (int p = 1; p < params.length; p++) {
                        if (params[p] == boolean.class) {
                            args[p] = Boolean.FALSE;
                        } else if (params[p] == int.class) {
                            args[p] = Integer.valueOf(0);
                        } else {
                            args[p] = null;
                        }
                    }
                    method.setAccessible(true);
                    method.invoke(activity, args);
                    XposedBridge.log("SettingsPlus: трансляция всего экрана выдана");
                    return true;
                } catch (Throwable t) {
                    XposedBridge.log("SettingsPlus: выдача трансляции не прошла, жму кнопку");
                }
            }
            type = type.getSuperclass();
        }
        return false;
    }

    private static void clickMatch(View view, boolean entire) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && hit(text.toString(), entire)) {
                press(view);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child != null) {
                    clickMatch(child, entire);
                }
            }
        }
    }

    private static boolean hit(String raw, boolean entire) {
        String text = raw.toLowerCase().trim();
        if (text.length() == 0 || text.length() > 36) {
            return false;
        }
        if (entire) {
            return text.contains("весь экран")
                    || text.contains("полный экран")
                    || text.contains("entire screen")
                    || text.contains("full screen");
        }
        if (text.contains("отмена") || text.contains("cancel") || text.contains("одно приложение")
                || text.contains("single app")) {
            return false;
        }
        return text.contains("начать")
                || text.contains("start")
                || text.contains("продолж")
                || text.contains("share")
                || text.contains("поделиться")
                || text.contains("разрешить")
                || text.contains("allow");
    }

    private static void press(View view) {
        View target = view;
        for (int i = 0; i < 5 && target != null && !target.isClickable(); i++) {
            if (!(target.getParent() instanceof View)) {
                break;
            }
            target = (View) target.getParent();
        }
        if (target != null && target.isShown()) {
            target.performClick();
        }
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        String fromXposed = xposedFlag(key);
        if (fromXposed != null) {
            return fromXposed;
        }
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
        if (end <= start) {
            return fallback;
        }
        return xml.substring(start, end).trim();
    }

    private static String xposedFlag(String key) {
        try {
            long now = SystemClock.uptimeMillis();
            if (xprefs == null || now - xprefsAt > 500L) {
                xprefsAt = now;
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                Object prefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("reload").invoke(prefs);
                } catch (Throwable ignored) {
                }
                xprefs = prefs;
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String prefs() {
        long now = SystemClock.uptimeMillis();
        if (now - prefsAt < 800L && prefsXml != null) {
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
            byte[] data = new byte[(int) file.length()];
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
            return new String(data, 0, off, "UTF-8");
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
