package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.Map;

/** Подтверждение перед сменой авиарежима в приложении Настройки. */
public final class AirplaneGuard {

    private static final ThreadLocal<Boolean> PASS = new ThreadLocal<Boolean>();
    private static volatile boolean showing;

    private AirplaneGuard() {
    }

    public static void install(ClassLoader loader) {
        hookClick(loader, "androidx.preference.Preference", "performClick");
        hookClick(loader, "android.support.v7.preference.Preference", "performClick");
        hookClick(loader, "com.coui.appcompat.preference.COUISwitchPreference", "performClick");
        hookClick(loader, "com.coui.appcompat.preference.COUISwitchLoadingPreference", "performClick");
        hookClick(loader, "androidx.preference.TwoStatePreference", "onClick");
        hookClick(loader, "android.support.v7.preference.TwoStatePreference", "onClick");
        hookClick(loader, "com.coui.appcompat.preference.COUISwitchPreference", "onClick");
        hookChange(loader, "androidx.preference.Preference");
        hookChange(loader, "android.support.v7.preference.Preference");
        XposedBridge.log((String) "SettingsPlus: авиарежим под защитой");
    }

    private static void hookClick(ClassLoader loader, String className, final String method) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, loader);
            XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!isPlane(param.thisObject)) {
                        return;
                    }
                    boolean enabling = !checked(param.thisObject);
                    if (block(contextOf(param.thisObject), enabling, replay(param))) {
                        param.setResult(null);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookChange(ClassLoader loader, String className) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, loader);
            XposedBridge.hookAllMethods(clazz, "callChangeListener", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!isPlane(param.thisObject)) {
                        return;
                    }
                    boolean enabling = nextFromArg(param, !checked(param.thisObject));
                    if (block(contextOf(param.thisObject), enabling, replay(param))) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static Runnable replay(final XC_MethodHook.MethodHookParam param) {
        return new Runnable() {
            @Override
            public void run() {
                try {
                    XposedBridge.invokeOriginalMethod(param.method, param.thisObject, param.args);
                } catch (Throwable throwable) {
                    XposedBridge.log((String) ("SettingsPlus: авиарежим " + throwable));
                }
            }
        };
    }

    /** true — исходный вызов надо отменить, ждём кнопку. */
    public static boolean block(Context context, final boolean enabling, final Runnable replay) {
        if (Boolean.TRUE.equals(PASS.get())) {
            return false;
        }
        final Activity activity = activityOf(context);
        Context source = context != null ? context : activity;
        if (!confirmOn(source)) {
            return false;
        }
        if (activity == null || activity.isFinishing()) {
            return false;
        }
        if (showing) {
            return true;
        }
        showing = true;
        Runnable show = new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing()) {
                    showing = false;
                    return;
                }
                try {
                    showMaterial(activity, enabling, replay);
                } catch (Throwable throwable) {
                    showing = false;
                    XposedBridge.log((String) ("SettingsPlus: диалог авиарежима " + throwable));
                    PASS.set(Boolean.TRUE);
                    try {
                        replay.run();
                    } finally {
                        PASS.set(Boolean.FALSE);
                    }
                }
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            show.run();
        } else {
            new Handler(Looper.getMainLooper()).post(show);
        }
        return true;
    }

    /** Карточка в духе Material 3: скругление 28, тон и две кнопки. */
    private static void showMaterial(final Activity activity, boolean enabling, final Runnable replay) {
        final boolean dark = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        final int surface = dark ? 0xFF1C1B1F : 0xFFFFFBFE;
        final int onSurface = dark ? 0xFFE6E1E5 : 0xFF1C1B1F;
        final int variant = dark ? 0xFFCAC4D0 : 0xFF49454F;
        final int primary = dark ? 0xFFD0BCFF : 0xFF6750A4;
        final int onPrimary = dark ? 0xFF381E72 : 0xFFFFFFFF;
        final int container = dark ? 0xFF4F378B : 0xFFEADDFF;

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 24);
        panel.setPadding(pad, pad, pad, dp(activity, 16));
        GradientDrawable plate = new GradientDrawable();
        plate.setColor(surface);
        plate.setCornerRadius(dp(activity, 28));
        panel.setBackground(plate);
        panel.setElevation(dp(activity, 6));

        TextView badge = new TextView(activity);
        badge.setText("\u2708");
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(primary);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        badge.setIncludeFontPadding(false);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(container);
        badge.setBackground(circle);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48));
        badgeLp.bottomMargin = dp(activity, 16);
        panel.addView(badge, badgeLp);

        TextView title = new TextView(activity);
        title.setText("Авиарежим");
        title.setTextColor(onSurface);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setPadding(0, 0, 0, dp(activity, 12));
        panel.addView(title);

        TextView body = new TextView(activity);
        body.setText(enabling
                ? "Сейчас включится авиарежим. Сотовая связь, Wi-Fi и Bluetooth отключатся."
                : "Сейчас выключится авиарежим. Связь снова включится.");
        body.setTextColor(variant);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        body.setLineSpacing(dp(activity, 2), 1f);
        panel.addView(body);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(activity, 20);
        panel.addView(row, rowLp);

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnCancelListener(d -> showing = false);
        dialog.setOnDismissListener(d -> showing = false);

        TextView cancel = materialButton(activity, "Отмена", primary, 0, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showing = false;
                dialog.dismiss();
            }
        });
        row.addView(cancel);

        TextView ok = materialButton(activity, enabling ? "Включить" : "Отключить", onPrimary, primary, true);
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        okLp.leftMargin = dp(activity, 8);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showing = false;
                dialog.setOnDismissListener(null);
                dialog.dismiss();
                PASS.set(Boolean.TRUE);
                try {
                    replay.run();
                } finally {
                    PASS.set(Boolean.FALSE);
                }
            }
        });
        row.addView(ok, okLp);

        dialog.setContentView(panel);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            // На внутреннем экране Open 88% ширины — это почти весь планшет. Диалог не шире 480 dp.
            int screen = activity.getResources().getDisplayMetrics().widthPixels;
            int width = Math.min((int) (screen * 0.88f), dp(activity, 480));
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static TextView materialButton(Context context, String label, int text, int fill, boolean filled) {
        TextView view = new TextView(context);
        view.setText(label);
        view.setTextColor(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(context, 40));
        int h = dp(context, 16);
        int v = dp(context, 10);
        view.setPadding(h, v, h, v);
        view.setClickable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 20));
        if (filled) {
            bg.setColor(fill);
        } else {
            bg.setColor(0);
        }
        view.setBackground(bg);
        return view;
    }

    /** Пустое значение и «1» — диалог включён. «0» — выключен. */
    private static boolean confirmOn(Context context) {
        String value = readPref(context, "airplane_confirm");
        return value == null || value.length() == 0 || !"0".equals(value);
    }

    private static String readPref(Context context, String key) {
        if (context != null) {
            try {
                Bundle bundle = context.getContentResolver().call(
                        Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "get", key, null);
                if (bundle != null) {
                    String value = bundle.getString(key);
                    if (value != null && value.length() > 0) {
                        return value;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Class<?> clazz = XposedHelpers.findClass("de.robv.android.xposed.XSharedPreferences", null);
            Object prefs = XposedHelpers.newInstance(clazz, "ru.nickstokes215.settings1plus", "targets");
            try {
                XposedHelpers.callMethod(prefs, "reload");
            } catch (Throwable ignored) {
            }
            Object value = XposedHelpers.callMethod(prefs, "getString", key, "");
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static boolean isPlane(Object pref) {
        String key = text(call(pref, "getKey"));
        String title = text(call(pref, "getTitle"));
        String blob = (key + " " + title).toLowerCase();
        return blob.contains("airplane")
                || blob.contains("aeroplane")
                || blob.contains("авиареж")
                || blob.contains("flight mode")
                || blob.contains("режим полёта")
                || blob.contains("режим полета");
    }

    private static boolean checked(Object pref) {
        try {
            Object value = call(pref, "isChecked");
            if (value instanceof Boolean) {
                return (Boolean) value;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean nextFromArg(XC_MethodHook.MethodHookParam param, boolean fallback) {
        if (param.args != null && param.args.length > 0 && param.args[0] instanceof Boolean) {
            return (Boolean) param.args[0];
        }
        return fallback;
    }

    private static Context contextOf(Object pref) {
        try {
            Object context = call(pref, "getContext");
            if (context instanceof Context) {
                return (Context) context;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Activity activityOf(Context context) {
        Context cursor = context;
        while (cursor instanceof ContextWrapper) {
            if (cursor instanceof Activity) {
                return (Activity) cursor;
            }
            cursor = ((ContextWrapper) cursor).getBaseContext();
        }
        try {
            Class<?> threadClass = Class.forName("android.app.ActivityThread");
            Object thread = threadClass.getMethod("currentActivityThread").invoke(null);
            Object map = XposedHelpers.getObjectField(thread, "mActivities");
            if (!(map instanceof Map)) {
                return null;
            }
            Activity paused = null;
            for (Object record : ((Map<?, ?>) map).values()) {
                Activity activity = (Activity) XposedHelpers.getObjectField(record, "activity");
                if (activity == null || activity.isFinishing()) {
                    continue;
                }
                boolean isPaused = false;
                try {
                    isPaused = (Boolean) XposedHelpers.getObjectField(record, "paused");
                } catch (Throwable ignored) {
                }
                if (!isPaused) {
                    return activity;
                }
                paused = activity;
            }
            return paused;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object call(Object target, String name) {
        return XposedHelpers.callMethod(target, name);
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
