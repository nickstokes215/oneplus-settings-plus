package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.view.View;
import android.widget.ImageView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Долгое нажатие на аватар в раскрытой шторке открывает меню питания.
 * Обычный тап не трогается. По умолчанию выключено.
 */
public final class AvatarPower {

    private static boolean hooked;
    private static final int TAG = 0x51a71091;

    private AvatarPower() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XposedBridge.hookAllMethods(ImageView.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof ImageView) {
                        arm((ImageView) param.thisObject);
                    }
                }
            });
            XposedBridge.log("SettingsPlus: аватар шторки слушается");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: аватар шторки " + t);
        }
    }

    private static void arm(ImageView view) {
        if (!"1".equals(PrefsBus.peek("qs_avatar_power"))) {
            return;
        }
        if (!avatar(view)) {
            return;
        }
        if (Boolean.TRUE.equals(view.getTag(TAG))) {
            return;
        }
        view.setTag(TAG, Boolean.TRUE);
        view.setLongClickable(true);
        view.setOnLongClickListener(v -> {
            show(v.getContext());
            return true;
        });
    }

    /** Круглая картинка в шапке шторки, не значок уведомления. */
    private static boolean avatar(ImageView view) {
        float density = view.getResources().getDisplayMetrics().density;
        int w = view.getWidth();
        int h = view.getHeight();
        if (w > 0 && h > 0) {
            float min = 28f * density;
            float max = 84f * density;
            if (w < min || h < min || w > max || h > max) {
                return false;
            }
        }
        String blob = "";
        try {
            if (view.getId() != View.NO_ID) {
                blob = view.getResources().getResourceEntryName(view.getId()).toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        CharSequence desc = view.getContentDescription();
        if (desc != null) {
            blob = blob + " " + desc.toString().toLowerCase(java.util.Locale.ROOT);
        }
        boolean named = blob.contains("user") || blob.contains("avatar") || blob.contains("account")
                || blob.contains("пользов");
        boolean shade = false;
        boolean note = false;
        android.view.ViewParent parent = view.getParent();
        int depth = 0;
        while (parent instanceof View && depth < 16) {
            String name = parent.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("notification") && !name.contains("notificationpanel") && !name.contains("shade")) {
                note = true;
            }
            if (name.contains("qsfooter") || name.contains("qsheader") || name.contains("qs_footer")
                    || name.contains("qs_header") || name.contains("footer") || name.contains("useravatar")
                    || name.contains("oplusqs") || name.contains("quickstatus")) {
                shade = true;
            }
            parent = parent.getParent();
            depth++;
        }
        return shade && named && !note;
    }

    private static void show(Context context) {
        try {
            Class<?> dep = Class.forName("com.android.systemui.Dependency");
            Class<?> face = Class.forName("com.android.systemui.plugins.GlobalActions");
            Object impl = dep.getMethod("get", Class.class).invoke(null, face);
            impl.getClass().getMethod("showShutdownUi", boolean.class, boolean.class).invoke(impl, true, true);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object wm = wmg.getMethod("getWindowManagerService").invoke(null);
            wm.getClass().getMethod("showGlobalActions").invoke(wm);
            return;
        } catch (Throwable ignored) {
        }
        try {
            new ProcessBuilder("su", "-c", "input keyevent --longpress 26").start();
        } catch (Throwable ignored) {
        }
    }
}
