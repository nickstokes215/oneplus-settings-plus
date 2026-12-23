package ru.nickstokes215.settings1plus;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * «Приостановить работу в неактивный период» и «Остановить работу приложения при простое»
 * включают одно и то же. Прячем повтор внутри разрешений. Тумблер на странице приложения остаётся.
 */
public final class IdleDup {

    public static final String KEY = "hide_idle_dup";
    private static boolean hooked;

    private IdleDup() {
    }

    public static void install() {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    hide(param.thisObject);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: повтор простоя: " + t));
        }
    }

    private static void hide(Object host) {
        try {
            if (!(host instanceof TextView) || "0".equals(mode())) {
                return;
            }
            TextView view = (TextView) host;
            CharSequence raw = view.getText();
            if (raw == null) {
                return;
            }
            String text = raw.toString().replace('\n', ' ').trim();
            if (!dup(text)) {
                return;
            }
            View row = row(view);
            row.setVisibility(View.GONE);
            ViewGroup.LayoutParams lp = row.getLayoutParams();
            if (lp != null) {
                lp.height = 0;
                lp.width = 0;
                row.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean dup(String text) {
        return "Настройки неиспользуемых приложений".equals(text)
                || "Приостановить работу в неактивный период".equals(text)
                || "Pause app activity if unused".equalsIgnoreCase(text);
    }

    private static View row(View view) {
        View row = view;
        View parent = view.getParent() instanceof View ? (View) view.getParent() : null;
        int guard = 0;
        while (parent instanceof ViewGroup && guard < 8) {
            String name = parent.getClass().getName();
            if (name.contains("RecyclerView") || name.contains("ListView") || name.contains("ScrollView")) {
                break;
            }
            row = parent;
            parent = parent.getParent() instanceof View ? (View) parent.getParent() : null;
            guard++;
        }
        return row;
    }

    private static String mode() {
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            Object prefs = clazz.getConstructor(String.class, String.class)
                    .newInstance("ru.nickstokes215.settings1plus", "targets");
            try {
                clazz.getMethod("makeWorldReadable").invoke(prefs);
            } catch (Throwable ignored) {
            }
            clazz.getMethod("reload").invoke(prefs);
            Object value = clazz.getMethod("getString", String.class, String.class).invoke(prefs, KEY, "1");
            return value instanceof String ? (String) value : "1";
        } catch (Throwable ignored) {
            return "1";
        }
    }
}
