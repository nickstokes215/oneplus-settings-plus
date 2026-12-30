package ru.nickstokes215.settings1plus;

/** Тумблер: сначала живая рассылка, потом файл настроек модуля. */
final class LiveFlag {

    private static Object xprefs;
    private static long xprefsAt;

    private LiveFlag() {
    }

    static String get(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (xprefs == null || now - xprefsAt > 800L) {
                xprefsAt = now;
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                xprefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("reload").invoke(xprefs);
                } catch (Throwable ignored) {
                }
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object app = thread.getMethod("currentApplication").invoke(null);
            if (app instanceof android.content.Context) {
                PrefsBus.pull((android.content.Context) app);
                String again = PrefsBus.peek(key);
                if (again != null && again.length() > 0) {
                    return again;
                }
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }
}
