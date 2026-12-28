package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Кнопка «Перезапуск» под рядом «Открыть / Остановить / Удалить».
 * Root из процесса Настроек не запрашивается: имя пакета уходит в модуль.
 */
public final class AppRestart {

    private static final String TAG = "settings1plus.restart";
    private static final Uri PREFS = Uri.parse("content://ru.nickstokes215.settings1plus.prefs");
    private static boolean hooked;

    private AppRestart() {
    }

    public static void install(XC_LoadPackage.LoadPackageParam lpparam) {
        if (hooked || lpparam == null) {
            return;
        }
        hooked = true;
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Activity activity = activityOf(param.thisObject);
                if (activity == null || activity.isFinishing()) {
                    return;
                }
                View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
                if (decor == null) {
                    return;
                }
                decor.post(() -> place(activity));
                decor.postDelayed(() -> place(activity), 350L);
                decor.postDelayed(() -> place(activity), 900L);
            }
        };
        XposedBridge.hookAllMethods(Activity.class, "onResume", hook);
        hookFragment(lpparam.classLoader, "androidx.fragment.app.Fragment", hook);
        hookFragment(lpparam.classLoader, "android.app.Fragment", hook);
    }

    private static void hookFragment(ClassLoader loader, String name, XC_MethodHook hook) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XposedBridge.hookAllMethods(clazz, "onResume", hook);
        } catch (Throwable ignored) {
        }
    }

    private static Activity activityOf(Object host) {
        if (host instanceof Activity) {
            return (Activity) host;
        }
        try {
            Object activity = host.getClass().getMethod("getActivity").invoke(host);
            if (activity instanceof Activity) {
                return (Activity) activity;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void place(Activity activity) {
        try {
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) {
                return;
            }
            ViewGroup root = (ViewGroup) decor;
            if (!enabled()) {
                removeOurs(root);
                return;
            }
            String pkg = pagePackage(activity);
            ViewGroup row = findRow(root, new int[] {0});
            if (row == null || !RestartWork.allowed(pkg)) {
                removeOurs(root);
                return;
            }
            View sample = sampleButton(row);
            TextView text = sample instanceof TextView ? (TextView) sample : textOf(sample);
            if (text == null) {
                return;
            }
            ViewGroup host = row.getParent() instanceof ViewGroup ? (ViewGroup) row.getParent() : null;
            if (host instanceof LinearLayout
                    && ((LinearLayout) host).getOrientation() == LinearLayout.VERTICAL) {
                Button button = existing(host);
                if (button == null) {
                    button = new Button(activity);
                    button.setTag(TAG);
                    int index = host.indexOfChild(row);
                    host.addView(button, index + 1, barParams(row, text));
                }
                dress(button, sample, text, row);
                bind(button, activity, pkg);
                return;
            }
            if (host == null) {
                return;
            }
            View wrap = host.findViewWithTag(TAG + ".wrap");
            if (wrap instanceof LinearLayout) {
                Button button = existing((ViewGroup) wrap);
                if (button != null) {
                    dress(button, sample, text, row);
                    bind(button, activity, pkg);
                }
                return;
            }
            LinearLayout box = new LinearLayout(activity);
            box.setTag(TAG + ".wrap");
            box.setOrientation(LinearLayout.VERTICAL);
            int index = host.indexOfChild(row);
            ViewGroup.LayoutParams old = row.getLayoutParams();
            host.removeView(row);
            box.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            Button button = new Button(activity);
            button.setTag(TAG);
            box.addView(button, barParams(row, text));
            host.addView(box, index, old);
            dress(button, sample, text, row);
            bind(button, activity, pkg);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: перезапуск не встал: " + t.getClass().getSimpleName());
        }
    }

    private static void bind(Button button, Activity activity, String pkg) {
        button.setOnClickListener(v -> {
            v.setEnabled(false);
            new Thread(() -> {
                String text;
                try {
                    Bundle result = activity.getContentResolver().call(PREFS, "restart", pkg, null);
                    text = result == null ? "Модуль не ответил." : result.getString("message");
                } catch (Throwable t) {
                    text = t.getClass().getSimpleName()
                            + (t.getMessage() == null ? "" : ": " + t.getMessage());
                }
                final String shown = text == null || text.length() == 0 ? "Модуль не ответил." : text;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing()) {
                        return;
                    }
                    v.setEnabled(true);
                    Toast.makeText(activity, shown, Toast.LENGTH_LONG).show();
                });
            }).start();
        });
    }

    private static Button existing(ViewGroup host) {
        for (int i = 0; i < host.getChildCount(); i++) {
            View child = host.getChildAt(i);
            if (child instanceof Button && TAG.equals(child.getTag())) {
                return (Button) child;
            }
        }
        return null;
    }

    private static void removeOurs(ViewGroup root) {
        View marked = root.findViewWithTag(TAG);
        if (marked != null && marked.getParent() instanceof ViewGroup) {
            ((ViewGroup) marked.getParent()).removeView(marked);
        }
        View wrap = root.findViewWithTag(TAG + ".wrap");
        if (wrap instanceof ViewGroup && wrap.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) wrap.getParent();
            ViewGroup box = (ViewGroup) wrap;
            View row = null;
            for (int i = 0; i < box.getChildCount(); i++) {
                if (!TAG.equals(box.getChildAt(i).getTag())) {
                    row = box.getChildAt(i);
                    break;
                }
            }
            int index = parent.indexOfChild(wrap);
            parent.removeView(wrap);
            if (row != null) {
                box.removeView(row);
                parent.addView(row, index, wrap.getLayoutParams());
            }
        }
    }

    private static LinearLayout.LayoutParams barParams(View row, View sample) {
        int height = row.getHeight() > 0 ? row.getHeight() : ViewGroup.LayoutParams.WRAP_CONTENT;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        if (row.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams rowLp = (ViewGroup.MarginLayoutParams) row.getLayoutParams();
            lp.leftMargin = rowLp.leftMargin;
            lp.rightMargin = rowLp.rightMargin;
            lp.topMargin = rowLp.topMargin > 0 ? rowLp.topMargin : dp(sample, 8);
        } else {
            lp.topMargin = dp(sample, 8);
        }
        return lp;
    }

    private static void dress(Button button, View source, TextView sample, View row) {
        button.setAllCaps(false);
        button.setText("Перезапуск");
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, sample.getTextSize());
        button.setTypeface(sample.getTypeface());
        button.setGravity(sample.getGravity());
        button.setIncludeFontPadding(sample.getIncludeFontPadding());
        button.setPadding(source.getPaddingLeft(), source.getPaddingTop(),
                source.getPaddingRight(), source.getPaddingBottom());
        if (sample.getTextColors() != null) {
            button.setTextColor(sample.getTextColors());
        }
        int min = source.getHeight() > 0 ? source.getHeight() : source.getMinimumHeight();
        if (min <= 0) {
            min = sample.getHeight() > 0 ? sample.getHeight() : sample.getMinHeight();
        }
        if (min > 0) {
            button.setMinHeight(min);
            button.setMinimumHeight(min);
        }
        Drawable background = source.getBackground() != null ? source.getBackground() : sample.getBackground();
        if (background != null && background.getConstantState() != null) {
            button.setBackground(background.getConstantState().newDrawable().mutate());
        }
        if (Build.VERSION.SDK_INT >= 21) {
            button.setElevation(source.getElevation());
            button.setLetterSpacing(sample.getLetterSpacing());
        }
        if (Build.VERSION.SDK_INT >= 23) {
            Drawable foreground = source.getForeground() != null ? source.getForeground() : sample.getForeground();
            if (foreground != null && foreground.getConstantState() != null) {
                button.setForeground(foreground.getConstantState().newDrawable().mutate());
            }
        }
        if (row.getHeight() > 0) {
            ViewGroup.LayoutParams lp = button.getLayoutParams();
            if (lp != null && lp.height != row.getHeight()) {
                lp.height = row.getHeight();
                button.setLayoutParams(lp);
            }
        }
    }

    private static ViewGroup findRow(ViewGroup root, int[] budget) {
        if (budget[0] <= 0) {
            return null;
        }
        budget[0]--;
        if (isActionRow(root)) {
            return root;
        }
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof ViewGroup) {
                ViewGroup found = findRow((ViewGroup) child, budget);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean isActionRow(ViewGroup group) {
        if (!(group instanceof LinearLayout)) {
            return false;
        }
        if (((LinearLayout) group).getOrientation() != LinearLayout.HORIZONTAL) {
            return false;
        }
        if (group.getChildCount() < 3 || group.getChildCount() > 6) {
            return false;
        }
        boolean open = false;
        boolean stop = false;
        boolean drop = false;
        int buttons = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (TAG.equals(child.getTag())) {
                return false;
            }
            String text = label(child);
            if (text.length() == 0) {
                continue;
            }
            buttons++;
            if (text.contains("открыть") || text.equals("open")) {
                open = true;
            }
            if (text.contains("остановить") || text.contains("принуд") || text.contains("force stop")) {
                stop = true;
            }
            if (text.contains("удалить") || text.contains("отключить")
                    || text.contains("uninstall") || text.contains("disable")) {
                drop = true;
            }
        }
        return buttons >= 3 && open && stop && drop;
    }

    private static View sampleButton(ViewGroup row) {
        View fallback = null;
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            String text = label(child);
            if (text.contains("открыть") || text.equals("open")) {
                return child;
            }
            if (fallback == null) {
                fallback = child;
            }
        }
        return fallback;
    }

    private static TextView textOf(View view) {
        if (view instanceof TextView) {
            return (TextView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = textOf(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static String label(View view) {
        StringBuilder out = new StringBuilder();
        collect(view, out, 0);
        return out.toString().trim().toLowerCase(Locale.ROOT);
    }

    private static void collect(View view, StringBuilder out, int depth) {
        if (view == null || depth > 3) {
            return;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                if (out.length() > 0) {
                    out.append(' ');
                }
                out.append(text);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static String pagePackage(Activity activity) {
        String fromIntent = fromIntent(activity.getIntent());
        if (RestartWork.allowed(fromIntent) || RestartWork.blocked(fromIntent)) {
            return fromIntent == null ? "" : fromIntent;
        }
        String fromFragment = fromFragments(activity);
        if (fromFragment.length() > 0) {
            return fromFragment;
        }
        return fromFields(activity);
    }

    private static String fromIntent(Intent intent) {
        if (intent == null) {
            return "";
        }
        Uri data = intent.getData();
        if (data != null && "package".equals(data.getScheme())) {
            String pkg = data.getSchemeSpecificPart();
            if (pkg != null && pkg.indexOf('/') < 0) {
                return pkg;
            }
        }
        String[] keys = {
                "package",
                "pkg",
                "package_name",
                "packageName",
                "android.intent.extra.PACKAGE_NAME",
                ":settings:fragment_args_key"
        };
        for (int i = 0; i < keys.length; i++) {
            try {
                String value = intent.getStringExtra(keys[i]);
                if (looksLikePackage(value)) {
                    return value;
                }
            } catch (Throwable ignored) {
            }
        }
        Bundle extras = intent.getExtras();
        if (extras == null) {
            return "";
        }
        for (String key : extras.keySet()) {
            if (key == null || !key.toLowerCase(Locale.ROOT).contains("package")) {
                continue;
            }
            Object value = extras.get(key);
            if (value instanceof String && looksLikePackage((String) value)) {
                return (String) value;
            }
        }
        return "";
    }

    private static String fromFragments(Activity activity) {
        String found = scanManager(activity, "getSupportFragmentManager");
        if (found.length() > 0) {
            return found;
        }
        return scanManager(activity, "getFragmentManager");
    }

    private static String scanManager(Activity activity, String method) {
        try {
            Object manager = activity.getClass().getMethod(method).invoke(activity);
            if (manager == null) {
                return "";
            }
            Object list = manager.getClass().getMethod("getFragments").invoke(manager);
            if (!(list instanceof java.util.List)) {
                return "";
            }
            java.util.List<?> fragments = (java.util.List<?>) list;
            for (int i = fragments.size() - 1; i >= 0; i--) {
                Object fragment = fragments.get(i);
                if (fragment == null) {
                    continue;
                }
                String pkg = fragmentPackage(fragment);
                if (pkg.length() > 0) {
                    return pkg;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String fragmentPackage(Object fragment) {
        try {
            Object args = fragment.getClass().getMethod("getArguments").invoke(fragment);
            if (args instanceof Bundle) {
                String fromBundle = bundlePackage((Bundle) args);
                if (fromBundle.length() > 0) {
                    return fromBundle;
                }
            }
        } catch (Throwable ignored) {
        }
        return fromFields(fragment);
    }

    private static String bundlePackage(Bundle bundle) {
        String[] keys = {"package", "pkg", "package_name", "packageName"};
        for (int i = 0; i < keys.length; i++) {
            String value = bundle.getString(keys[i]);
            if (looksLikePackage(value)) {
                return value;
            }
        }
        return "";
    }

    private static String fromFields(Object host) {
        Class<?> type = host.getClass();
        int depth = 0;
        while (type != null && depth < 4 && type != Object.class && type != Activity.class) {
            java.lang.reflect.Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(host);
                    if (value instanceof android.content.pm.ApplicationInfo) {
                        String pkg = ((android.content.pm.ApplicationInfo) value).packageName;
                        if (looksLikePackage(pkg)) {
                            return pkg;
                        }
                    }
                    String name = fields[i].getName().toLowerCase(Locale.ROOT);
                    if (value instanceof String && name.contains("package") && looksLikePackage((String) value)) {
                        return (String) value;
                    }
                    if (value != null && (name.contains("entry") || name.contains("appinfo"))) {
                        String nested = nestedPackage(value);
                        if (nested.length() > 0) {
                            return nested;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
            depth++;
        }
        return "";
    }

    private static String nestedPackage(Object host) {
        java.lang.reflect.Field[] fields = host.getClass().getDeclaredFields();
        for (int i = 0; i < fields.length; i++) {
            try {
                fields[i].setAccessible(true);
                Object value = fields[i].get(host);
                if (value instanceof android.content.pm.ApplicationInfo) {
                    String pkg = ((android.content.pm.ApplicationInfo) value).packageName;
                    if (looksLikePackage(pkg)) {
                        return pkg;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    private static boolean looksLikePackage(String value) {
        return value != null && value.indexOf(' ') < 0 && value.indexOf('/') < 0
                && value.indexOf('=') < 0 && value.length() < 180
                && (RestartWork.allowed(value) || RestartWork.blocked(value));
    }

    private static boolean enabled() {
        String value = pref(RestartWork.KEY_ON);
        return !"0".equals(value);
    }

    private static String pref(String key) {
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            Object prefs = clazz.getConstructor(String.class, String.class)
                    .newInstance("ru.nickstokes215.settings1plus", "targets");
            try {
                clazz.getMethod("reload").invoke(prefs);
            } catch (Throwable ignored) {
            }
            Object value = clazz.getMethod("getString", String.class, String.class).invoke(prefs, key, "1");
            if (value instanceof String) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return "1";
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }
}
