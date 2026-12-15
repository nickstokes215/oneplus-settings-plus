package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.HashSet;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Экран «Живые оповещения» без своей персонализации.
 * Скрытие блока Swiggy и Zomato берётся из слоя уведомлений.
 */
public final class NotifyPatch {

    private static final HashSet<String> SEEN = new HashSet<String>();

    private NotifyPatch() {
    }

    public static boolean owns(Object root, Context context) {
        String key = titleOf(context);
        if (key.startsWith("живые оповещения")) {
            return true;
        }
        if (key.startsWith("уведомлени") || key.startsWith("другие настройки")) {
            return false;
        }
        return hasApp(root, "swiggy", 0) && hasApp(root, "zomato", 0);
    }

    public static void apply(Object root, Context context) {
        if (root == null || context == null) {
            return;
        }
        Activity activity = activityOf(context);
        if (activity != null && SEEN.add(activity.getClass().getName())) {
            XposedBridge.log("SettingsPlus: живые оповещения, класс " + activity.getClass().getName());
        }
        if (!"1".equals(stored(context, SectionMap.hideKey("notify", "ntf_food")))) {
            return;
        }
        setExact(root, "Оповещения приложений", 0);
        setExact(root, "Swiggy", 0);
        setExact(root, "Zomato", 0);
        hideViews(activity, "Оповещения приложений", "Swiggy", "Zomato");
    }

    /**
     * Повтор после onResume. Если заголовок активности пустой, слой по дереву не узнаёт экран,
     * а строки Swiggy, Zomato и «Погода и время» уже нарисованы.
     */
    public static void sweep(Activity activity) {
        if (activity == null) {
            return;
        }
        String pkg = activity.getPackageName();
        boolean manager = "com.oplus.notificationmanager".equals(pkg);
        if (!"com.android.settings".equals(pkg) && !manager) {
            return;
        }
        if (!manager && !notesish(activity)) {
            return;
        }
        if ("1".equals(stored(activity, SectionMap.hideKey("notify", "ntf_food")))) {
            hideViews(activity, "Оповещения приложений", "Swiggy", "Zomato");
        }
        if ("1".equals(stored(activity, SectionMap.hideKey("ntf_more", "ntfm_weather")))) {
            hideViews(activity, "Погода и время");
        }
        if ("1".equals(stored(activity, SectionMap.hideKey("notify", "ntf_place")))) {
            hideViews(activity, "По местоположению", "Экран блокировки", "Уведомление", "Значки приложений");
        }
    }

    static boolean notesish(Activity activity) {
        if (activity == null) {
            return false;
        }
        String cls = activity.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (cls.contains("notification") || cls.contains("notify")) {
            return true;
        }
        String title = activity.getTitle() == null ? "" : activity.getTitle().toString();
        String key = HomeOrder.norm(title + " " + SectionHook.chromeTitle(activity));
        return key.contains("уведом") || key.contains("оповещ");
    }

    /** Прячет подпись и карточку вокруг неё, если карточка уже измерена и не на всю ширину экрана. */
    public static void hideViews(Activity activity, String... titles) {
        if (activity == null || activity.getWindow() == null) {
            return;
        }
        View decor = activity.getWindow().getDecorView();
        for (int i = 0; i < titles.length; i++) {
            hideExact(decor, HomeOrder.norm(titles[i]));
        }
    }

    private static void hideExact(View view, String want) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && want.equals(HomeOrder.norm(text.toString()))) {
                lift(view).setVisibility(View.GONE);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                hideExact(group.getChildAt(i), want);
            }
        }
    }

    private static View lift(View view) {
        if (view.getWidth() <= 0) {
            return view;
        }
        View cur = view;
        int screen = view.getResources().getDisplayMetrics().widthPixels;
        for (int i = 0; i < 6; i++) {
            if (!(cur.getParent() instanceof View)) {
                return cur;
            }
            View parent = (View) cur.getParent();
            int width = parent.getWidth();
            if (width <= 0 || width > screen * 0.88f) {
                return cur;
            }
            cur = parent;
        }
        return cur;
    }

    private static void setExact(Object node, String title, int depth) {
        if (node == null || depth > 8) {
            return;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return;
        }
        String want = HomeOrder.norm(title);
        for (int i = 0; i < count; i++) {
            Object child;
            try {
                child = XposedHelpers.callMethod(node, "getPreference", Integer.valueOf(i));
            } catch (Throwable t) {
                continue;
            }
            if (child == null) {
                continue;
            }
            Object raw = null;
            try {
                raw = XposedHelpers.callMethod(child, "getTitle");
            } catch (Throwable ignored) {
            }
            if (raw != null && want.equals(HomeOrder.norm(raw.toString()))) {
                try {
                    XposedHelpers.callMethod(child, "setVisible", Boolean.FALSE);
                } catch (Throwable ignored) {
                }
            }
            setExact(child, title, depth + 1);
        }
    }

    private static boolean hasApp(Object node, String want, int depth) {
        if (node == null || depth > 8) {
            return false;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            Object child;
            try {
                child = XposedHelpers.callMethod(node, "getPreference", Integer.valueOf(i));
            } catch (Throwable t) {
                return false;
            }
            if (child == null) {
                continue;
            }
            Object raw = null;
            try {
                raw = XposedHelpers.callMethod(child, "getTitle");
            } catch (Throwable ignored) {
            }
            if (raw != null && want.equals(HomeOrder.norm(raw.toString()))) {
                return true;
            }
            if (hasApp(child, want, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static String titleOf(Context context) {
        Activity activity = activityOf(context);
        if (activity == null) {
            return "";
        }
        String chrome = HomeOrder.norm(SectionHook.chromeTitle(activity));
        if (chrome.startsWith("живые оповещения") || chrome.startsWith("другие настройки") || chrome.startsWith("уведомлени")) {
            return chrome;
        }
        String title = activity.getTitle() == null ? "" : HomeOrder.norm(activity.getTitle().toString());
        return title.length() > 0 ? title : chrome;
    }

    private static Activity activityOf(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private static String stored(Context context, String key) {
        try {
            Bundle bundle = context.getContentResolver().call(
                    Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "get", key, null);
            if (bundle != null && bundle.getString(key) != null) {
                return bundle.getString(key).trim();
            }
        } catch (Throwable ignored) {
        }
        return "";
    }
}
