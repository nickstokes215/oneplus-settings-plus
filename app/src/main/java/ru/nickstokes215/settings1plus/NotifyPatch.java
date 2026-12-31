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
        Tr.attach(context);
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
        Tr.attach(context);
        if (root == null || context == null) {
            return;
        }
        Activity activity = activityOf(context);
        if (activity != null && SEEN.add(activity.getClass().getName())) {
            XposedBridge.log("SettingsPlus: живые оповещения, класс " + activity.getClass().getName());
        }
        if (!foodWanted(context)) {
            return;
        }
        setExact(root, "Оповещения приложений", 0);
        setExact(root, "Уведомления приложений", 0);
        setExact(root, "Swiggy", 0);
        setExact(root, "Zomato", 0);
        hideViews(activity, "Оповещения приложений", "Уведомления приложений", "Swiggy", "Zomato");
    }

    /**
     * Повтор после onResume. Если заголовок активности пустой, слой по дереву не узнаёт экран,
     * а строки Swiggy, Zomato и «Погода и время» уже нарисованы.
     */
    public static void sweep(Activity activity) {
        Tr.attach(activity);
        if (activity == null) {
            return;
        }
        String pkg = activity.getPackageName();
        boolean manager = "com.oplus.notificationmanager".equals(pkg);
        if (!"com.android.settings".equals(pkg) && !manager) {
            return;
        }
        boolean screen = manager || notesish(activity);
        // Метод 2 прячет те же строки по тексту и вне узнанного экрана. Сам по себе пункт не прячет.
        boolean wide = screen || textMethod(activity);
        if (foodWanted(activity) && wide) {
            hideViews(activity, "Оповещения приложений", "Уведомления приложений", "Swiggy", "Zomato");
        }
        if (weatherWanted(activity) && wide) {
            hideViews(activity, "Погода и время");
        }
        if (!screen) {
            return;
        }
        if ("1".equals(stored(activity, SectionMap.hideKey("notify", "ntf_place")))) {
            hideViews(activity, "По местоположению", "Экран блокировки", "Уведомление", "Значки приложений");
        }
    }

    static boolean notesish(Activity activity) {
        Tr.attach(activity);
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
        Tr.attach(activity);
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
        Tr.attach(context);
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
        Tr.attach(context);
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private static String stored(Context context, String key) {
        Tr.attach(context);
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

    public static final int NONE = 0;
    public static final int HIDE = 1;
    public static final int CLEAR = 2;
    public static final int RENAME = 3;

    private static String renameTo = "";

    public static final String BUBBLE_TITLE = "Плавающие уведомления";

    /**
     * Пустая строка — это не Bubble. Иначе имя, которым надо заменить «Bubble-уведомления».
     * Уже заменённый текст сюда не возвращается, чтобы не зациклить setText.
     */
    public static String bubbleRename(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.equals(BUBBLE_TITLE)) {
            return "";
        }
        String norm = HomeOrder.norm(trimmed);
        if ("bubble-уведомления".equals(norm)) {
            return BUBBLE_TITLE;
        }
        if (norm.startsWith("bubble") && norm.contains("уведом")) {
            return BUBBLE_TITLE;
        }
        return "";
    }

    /** Метод 2: прятать по тексту. Пустое значение и всё, кроме «2», — метод 1. */
    public static boolean textMethod(Context context) {
        Tr.attach(context);
        return "2".equals(stored(context, "notify_hide_mode"));
    }

    /**
     * Скрытие только когда в слое нажато «Скрыть». Само по себе не включается.
     */
    public static boolean foodWanted(Context context) {
        Tr.attach(context);
        return "1".equals(stored(context, SectionMap.hideKey("notify", "ntf_food")));
    }

    public static boolean weatherWanted(Context context) {
        Tr.attach(context);
        return "1".equals(stored(context, SectionMap.hideKey("ntf_more", "ntfm_weather")));
    }

    public static boolean dimmingTitle(String raw) {
        String norm = HomeOrder.norm(raw);
        return norm.contains("затемнен") && norm.contains("сторонн");
    }

    public static String renameTo() {
        return renameTo;
    }

    /** Что сделать с уже нарисованным текстом. Свой setText отсюда не зовётся. */
    public static int onText(TextView view, String raw) {
        renameTo = "";
        if (view == null || raw == null || !host(view.getContext())) {
            return NONE;
        }
        String norm = HomeOrder.norm(raw);
        String bubble = bubbleRename(raw);
        if (bubble.length() > 0) {
            if (textMethod(view.getContext())
                    && "1".equals(stored(view.getContext(), SectionMap.hideKey("ntf_more", "ntfm_bubble")))) {
                return HIDE;
            }
            renameTo = bubble;
            return RENAME;
        }
        if (textMethod(view.getContext())) {
            if (foodLine(norm) && foodWanted(view.getContext())) {
                return HIDE;
            }
            if ("погода и время".equals(norm) && weatherWanted(view.getContext())) {
                return HIDE;
            }
        }
        if (appCount(raw) && dimmingAround(view)) {
            return CLEAR;
        }
        return menuLine(view.getContext(), raw, norm);
    }

    public static void hideLater(final TextView view) {
        if (view == null) {
            return;
        }
        view.post(new Runnable() {
            @Override
            public void run() {
                View card = lift(view);
                card.setVisibility(View.GONE);
                if (card.getWidth() <= 0) {
                    card.post(new Runnable() {
                        @Override
                        public void run() {
                            lift(view).setVisibility(View.GONE);
                        }
                    });
                }
            }
        });
    }

    /** У строки затемнения стирает «N приложений», стрелку не трогает. */
    public static void blankCounts(TextView title) {
        if (title == null) {
            return;
        }
        View cur = title;
        int screen = title.getResources().getDisplayMetrics().widthPixels;
        for (int i = 0; i < 5 && cur.getParent() instanceof ViewGroup; i++) {
            ViewGroup parent = (ViewGroup) cur.getParent();
            blankIn(parent, title, 0);
            cur = parent;
            if (parent.getWidth() > screen * 0.92f) {
                break;
            }
        }
    }

    private static int menuLine(Context context, String raw, String norm) {
        Tr.attach(context);
        String[] sections = {"notify", "ntf_more"};
        for (int s = 0; s < sections.length; s++) {
            SectionMap.Item[] items = SectionMap.items(sections[s]);
            for (int i = 0; i < items.length; i++) {
                String forced = SectionMap.forcedTitle(items[i].id);
                boolean hit = norm.equals(HomeOrder.norm(items[i].title))
                        || (forced.length() > 0 && norm.equals(HomeOrder.norm(forced)));
                if (!hit) {
                    continue;
                }
                if ("ntf_place".equals(items[i].id) && !notesScreen(context)) {
                    return NONE;
                }
                if (textMethod(context)
                        && "1".equals(stored(context, SectionMap.hideKey(sections[s], items[i].id)))) {
                    return HIDE;
                }
                if (SectionMap.lockedName(items[i].id)) {
                    if (forced.length() > 0 && !forced.equals(raw)) {
                        renameTo = forced;
                        return RENAME;
                    }
                    return NONE;
                }
                String custom = stored(context, SectionMap.titleKey(sections[s], items[i].id));
                if (custom.length() > 0 && !custom.equals(raw)) {
                    renameTo = custom;
                    return RENAME;
                }
                if (forced.length() > 0 && !forced.equals(raw)) {
                    renameTo = forced;
                    return RENAME;
                }
                return NONE;
            }
        }
        return NONE;
    }

    private static boolean notesScreen(Context context) {
        Tr.attach(context);
        Activity activity = activityOf(context);
        if (activity == null) {
            return false;
        }
        if ("com.oplus.notificationmanager".equals(activity.getPackageName())) {
            return true;
        }
        return notesish(activity);
    }

    private static boolean foodLine(String norm) {
        return "swiggy".equals(norm)
                || "zomato".equals(norm)
                || "оповещения приложений".equals(norm)
                || "уведомления приложений".equals(norm);
    }

    private static boolean appCount(String raw) {
        String norm = HomeOrder.norm(raw);
        return norm.matches(".*\\d+\\s+приложени(е|я|й).*");
    }

    private static boolean host(Context context) {
        Tr.attach(context);
        if (context == null) {
            return false;
        }
        String pkg;
        try {
            pkg = context.getPackageName();
        } catch (Throwable t) {
            return false;
        }
        return "com.android.settings".equals(pkg) || "com.oplus.notificationmanager".equals(pkg);
    }

    private static boolean dimmingAround(View view) {
        View cur = view;
        int screen = view.getResources().getDisplayMetrics().widthPixels;
        for (int i = 0; i < 6 && cur.getParent() instanceof ViewGroup; i++) {
            ViewGroup parent = (ViewGroup) cur.getParent();
            if (hasDimming(parent, 0)) {
                return true;
            }
            if (parent.getWidth() > screen * 0.92f) {
                return false;
            }
            cur = parent;
        }
        return false;
    }

    private static boolean hasDimming(View view, int depth) {
        if (view == null || depth > 5) {
            return false;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && dimmingTitle(text.toString())) {
                return true;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasDimming(group.getChildAt(i), depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void blankIn(View view, TextView title, int depth) {
        if (view == null || depth > 5) {
            return;
        }
        if (view instanceof TextView && view != title) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && appCount(text.toString())) {
                ((TextView) view).setText("");
                view.setVisibility(View.GONE);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                blankIn(group.getChildAt(i), title, depth + 1);
            }
        }
    }
}
