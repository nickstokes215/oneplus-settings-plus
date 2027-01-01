package ru.nickstokes215.settings1plus;

import java.lang.reflect.Field;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * «Использование памяти» падает, если контроллер размеров ещё null, а refreshUi уже зовёт getLastResult.
 * Пока поля нет, экран просто не обновляется в этот заход, вместо краша Настроек.
 */
public final class StorageGuard {

    private static boolean hooked;

    private StorageGuard() {
    }

    private static final ThreadLocal<Object> SCREEN = new ThreadLocal<Object>();

    public static void install(ClassLoader loader) {
        if (hooked || loader == null) {
            return;
        }
        hooked = true;
        guardCrash(loader);
        guardMemory(loader);
        guardPosted(loader);
        hideBrokenRam(loader);
        String[] screens = {
                "com.android.settings.applications.AppStorageSettings",
                "com.oplus.settings.feature.appmanager.OplusAppStorageSettings",
                "com.oplus.settings.feature.appmanager.details.OplusAppStorageSettings",
                "com.android.settings.applications.ProcessStatsSummary",
                "com.android.settings.applications.ProcessStatsUi",
                "com.android.settings.applications.ProcessStatsBase",
                "com.android.settings.Settings$ProcessStatsSummaryActivity",
                "com.android.settings.Settings$ProcessStatsUiActivity",
                "com.oplus.settings.feature.othersettings.development.OplusProcessStatsSummary",
                "com.oplus.settings.feature.othersettings.development.OplusProcessStatsUi",
                "com.oplus.settings.feature.othersettings.development.OplusMemoryUsage",
                "com.oplus.settings.feature.othersettings.development.OplusAppMemoryUsage"
        };
        for (int i = 0; i < screens.length; i++) {
            try {
                guardScreen(Class.forName(screens[i], false, loader));
            } catch (Throwable ignored) {
            }
        }
        try {
            guardBuilder(Class.forName(
                    "com.android.settings.applications.AppStorageSizesController$Builder", false, loader));
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: память сборщик " + t.getClass().getSimpleName());
        }
    }

    /** «Добавлено %s» — сломанная подстановка. Прячем строку, не выдумываем число. */
    private static void hideBrokenRam(ClassLoader loader) {
        try {
            XposedBridge.hookAllMethods(android.widget.TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof CharSequence)) {
                        return;
                    }
                    String raw = param.args[0].toString();
                    String low = raw.toLowerCase(java.util.Locale.ROOT);
                    if (raw.contains("%s") && (low.contains("добавлен") || low.contains("added"))) {
                        param.args[0] = "";
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void guardScreen(Class<?> clazz) {
        // Нет метода — хук бросает. Иначе refreshUi так и не встанет, и экран снова уронит Настройки.
        String[] plain = {"onCreate", "onCreateView", "onViewCreated", "onCreatePreferences", "onResume"};
        for (int i = 0; i < plain.length; i++) {
            try {
                XposedBridge.hookAllMethods(clazz, plain[i], swallow(plain[i]));
            } catch (Throwable ignored) {
            }
        }
        try {
            XposedBridge.hookAllMethods(clazz, "setupViews", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    SCREEN.set(param.thisObject);
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    SCREEN.remove();
                    Throwable thrown = param.getThrowable();
                    if (thrown != null) {
                        XposedBridge.log("SettingsPlus: память setup " + thrown.getClass().getSimpleName());
                        param.setThrowable(null);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.hookAllMethods(clazz, "refreshUi", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getThrowable() == null) {
                        return;
                    }
                    XposedBridge.log("SettingsPlus: память refresh " + param.getThrowable().getClass().getSimpleName());
                    param.setThrowable(null);
                    if (((java.lang.reflect.Method) param.method).getReturnType() == boolean.class) {
                        param.setResult(Boolean.TRUE);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.hookAllMethods(clazz, "onLoadFinished", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getThrowable() != null) {
                        XposedBridge.log("SettingsPlus: память load " + param.getThrowable().getClass().getSimpleName());
                        param.setThrowable(null);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * Краш «Память» приходит не из onResume, а из Handler: ProcessStatsSummaryFeature
     * зовёт setSummary у уже пустой Preference. Хук жизненного цикла это не видит.
     */
    private static void guardPosted(ClassLoader loader) {
        try {
            XposedBridge.hookAllMethods(android.os.Handler.class, "dispatchMessage", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Throwable thrown = param.getThrowable();
                    if (thrown == null || !memoryBlame(thrown)) {
                        return;
                    }
                    XposedBridge.log("SettingsPlus: память отложена " + thrown.getClass().getSimpleName());
                    param.setThrowable(null);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Краш экрана не должен ронять всё приложение «Настройки». Пустой кадр лучше вылета. */
    private static XC_MethodHook swallow(String where) {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Throwable thrown = param.getThrowable();
                if (thrown == null) {
                    return;
                }
                XposedBridge.log("SettingsPlus: память " + where + " " + thrown.getClass().getSimpleName());
                param.setThrowable(null);
            }
        };
    }

    /**
     * «Использование памяти» в параметрах разработчика — это ProcessStats, не карточка хранилища приложения.
     * Падение ловится и на Activity, и на фрагменте: иначе Настройки закрываются целиком.
     */
    private static void guardMemory(ClassLoader loader) {
        hookLife(loader, "android.app.Activity", new String[] {"onCreate", "onStart", "onPostCreate", "onResume"});
        hookLife(loader, "androidx.fragment.app.Fragment", new String[] {
                "onCreate", "onCreateView", "onViewCreated", "onCreatePreferences", "onResume"
        });
    }

    private static void hookLife(ClassLoader loader, String type, String[] methods) {
        Class<?> clazz;
        try {
            clazz = Class.forName(type, false, loader);
        } catch (Throwable t) {
            return;
        }
        for (int i = 0; i < methods.length; i++) {
            try {
                XposedBridge.hookAllMethods(clazz, methods[i], new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Throwable thrown = param.getThrowable();
                        if (thrown == null) {
                            return;
                        }
                        if (!memoryName(param.thisObject) && !memoryIntent(param.thisObject) && !memoryBlame(thrown)) {
                            return;
                        }
                        XposedBridge.log("SettingsPlus: память "
                                + param.thisObject.getClass().getSimpleName() + " "
                                + thrown.getClass().getSimpleName());
                        param.setThrowable(null);
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean memoryName(Object host) {
        if (host == null) {
            return false;
        }
        String name = host.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        return name.contains("processstats")
                || name.contains("procstats")
                || name.contains("appstorage")
                || name.contains("memoryusage")
                || name.contains("appmemory")
                || name.contains("runningprocess")
                || name.contains("storagesize");
    }

    /**
     * Экран открывается внутри SubSettings: падает фрагмент, а активность называется иначе.
     * Ошибку этого экрана Настройки больше не показывают как падение всего приложения.
     */
    private static void guardCrash(ClassLoader loader) {
        try {
            Class<?> clazz = Class.forName("android.app.Instrumentation", false, loader);
            XposedBridge.hookAllMethods(clazz, "onException", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object who = param.args != null && param.args.length > 0 ? param.args[0] : null;
                    Throwable err = null;
                    if (param.args != null) {
                        for (int i = 0; i < param.args.length; i++) {
                            if (param.args[i] instanceof Throwable) {
                                err = (Throwable) param.args[i];
                            }
                        }
                    }
                    if (err != null && (memoryName(who) || memoryIntent(who) || memoryBlame(err))) {
                        XposedBridge.log("SettingsPlus: память погашена " + err.getClass().getSimpleName());
                        param.setResult(Boolean.TRUE);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: память сторож " + t.getClass().getSimpleName());
        }
    }

    private static boolean memoryIntent(Object host) {
        if (!(host instanceof android.app.Activity)) {
            return false;
        }
        try {
            android.content.Intent intent = ((android.app.Activity) host).getIntent();
            if (intent == null) {
                return false;
            }
            if (memoryText(String.valueOf(intent.getComponent()))) {
                return true;
            }
            if (memoryText(intent.getStringExtra(":settings:show_fragment"))) {
                return true;
            }
            android.os.Bundle extras = intent.getExtras();
            if (extras == null) {
                return false;
            }
            for (String key : extras.keySet()) {
                if (memoryText(String.valueOf(extras.get(key)))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean memoryBlame(Throwable err) {
        Throwable cur = err;
        int guard = 0;
        while (cur != null && guard < 8) {
            guard++;
            if (memoryText(cur.getMessage()) || memoryText(cur.getClass().getName())) {
                return true;
            }
            StackTraceElement[] stack = cur.getStackTrace();
            if (stack != null) {
                int limit = Math.min(stack.length, 40);
                for (int i = 0; i < limit; i++) {
                    if (memoryText(stack[i].getClassName())) {
                        return true;
                    }
                }
            }
            cur = cur.getCause();
        }
        return false;
    }

    private static boolean memoryText(String raw) {
        if (raw == null || raw.length() == 0) {
            return false;
        }
        String name = raw.toLowerCase(java.util.Locale.ROOT);
        return name.contains("processstats")
                || name.contains("procstats")
                || name.contains("memoryusage")
                || name.contains("appmemory")
                || name.contains("appstoragesizes");
    }

    private static void guardBuilder(Class<?> builder) {
        XposedBridge.hookAllMethods(builder, "build", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                fill(param.thisObject);
            }
        });
    }

    private static void fill(Object builder) {
        Class<?> type = builder.getClass();
        while (type != null && type != Object.class) {
            Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                if (!fields[i].getType().getName().contains("Preference")) {
                    continue;
                }
                fields[i].setAccessible(true);
                try {
                    if (fields[i].get(builder) != null) {
                        continue;
                    }
                    Object pref = standIn(fields[i].getName());
                    if (pref != null) {
                        fields[i].set(builder, pref);
                        XposedBridge.log("SettingsPlus: память добавлена строка " + fields[i].getName());
                    }
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
    }

    private static Object standIn(String field) {
        Object screen = SCREEN.get();
        if (screen == null) {
            return null;
        }
        try {
            Object context = screen.getClass().getMethod("getContext").invoke(screen);
            if (context == null) {
                return null;
            }
            ClassLoader loader = screen.getClass().getClassLoader();
            Class<?> prefClass = Class.forName("androidx.preference.Preference", false, loader);
            Object pref = prefClass.getConstructor(android.content.Context.class).newInstance(context);
            String key = "s1p_" + field;
            prefClass.getMethod("setKey", String.class).invoke(pref, key);
            prefClass.getMethod("setTitle", CharSequence.class).invoke(pref, titleOf(field));
            prefClass.getMethod("setSelectable", boolean.class).invoke(pref, Boolean.FALSE);
            prefClass.getMethod("setPersistent", boolean.class).invoke(pref, Boolean.FALSE);
            return pref;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: память строка " + t.getClass().getSimpleName());
            return null;
        }
    }

    private static String titleOf(String field) {
        String low = field == null ? "" : field.toLowerCase(java.util.Locale.ROOT);
        if (low.contains("cache")) {
            return Tr.t("Кэш");
        }
        if (low.contains("data")) {
            return Tr.t("Данные");
        }
        if (low.contains("app")) {
            return Tr.t("Приложение");
        }
        if (low.contains("total")) {
            return Tr.t("Всего");
        }
        return Tr.t("Размер");
    }

    private static void hook(ClassLoader loader, String name) {
        try {
            hookClass(Class.forName(name, false, loader));
        } catch (Throwable ignored) {
        }
    }

    private static final java.util.HashSet<String> DONE = new java.util.HashSet<String>();

    private static void hookClass(Class<?> clazz) {
        if (clazz == null) {
            return;
        }
        synchronized (DONE) {
            if (!DONE.add(clazz.getName())) {
                return;
            }
        }
        try {
            XposedBridge.hookAllMethods(clazz, "refreshUi", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (ready(param.thisObject)) {
                        return;
                    }
                    wake(param.thisObject);
                    ensure(param.thisObject);
                    if (!ready(param.thisObject)) {
                        // false здесь Настройки читают как «экрана нет» и сразу закрывают его.
                        param.setResult(Boolean.TRUE);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.hookAllMethods(clazz, "onLoadFinished", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    wake(param.thisObject);
                    ensure(param.thisObject);
                    if (!ready(param.thisObject)) {
                        param.setResult(null);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static boolean ready(Object fragment) {
        if (fragment == null) {
            return true;
        }
        boolean seen = false;
        Class<?> type = fragment.getClass();
        while (type != null && type != Object.class) {
            Field[] fields;
            try {
                fields = type.getDeclaredFields();
            } catch (Throwable t) {
                break;
            }
            for (int i = 0; i < fields.length; i++) {
                if (!fields[i].getType().getName().contains("StorageSizes")) {
                    continue;
                }
                seen = true;
                try {
                    fields[i].setAccessible(true);
                    if (fields[i].get(fragment) == null) {
                        return false;
                    }
                } catch (Throwable ignored) {
                    return false;
                }
            }
            type = type.getSuperclass();
        }
        return true;
    }

    private static void wake(Object fragment) {
        if (fragment == null) {
            return;
        }
        try {
            java.lang.reflect.Method setup = fragment.getClass().getDeclaredMethod("setupViews");
            setup.setAccessible(true);
            setup.invoke(fragment);
        } catch (Throwable ignored) {
        }
    }

    private static void ensure(Object fragment) {
        if (fragment == null || ready(fragment)) {
            return;
        }
        try {
            java.lang.reflect.Method find = findPreference(fragment.getClass());
            if (find == null) {
                return;
            }
            find.setAccessible(true);
            Object total = find.invoke(fragment, "total_size");
            Object app = find.invoke(fragment, "app_size");
            Object data = find.invoke(fragment, "data_size");
            Object cache = find.invoke(fragment, "cache_size");
            if (total == null || app == null || data == null || cache == null) {
                return;
            }
            ClassLoader loader = fragment.getClass().getClassLoader();
            Class<?> controller = Class.forName(
                    "com.android.settings.applications.AppStorageSizesController", false, loader);
            Class<?> builderClass = null;
            Class<?>[] inners = controller.getDeclaredClasses();
            for (int i = 0; i < inners.length; i++) {
                if ("Builder".equals(inners[i].getSimpleName())) {
                    builderClass = inners[i];
                    break;
                }
            }
            if (builderClass == null) {
                return;
            }
            java.lang.reflect.Constructor<?> ctor = builderClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object builder = ctor.newInstance();
            call(builder, "setTotalSizePreference", total);
            call(builder, "setAppSizePreference", app);
            call(builder, "setDataSizePreference", data);
            call(builder, "setCacheSizePreference", cache);
            Object built = builderClass.getMethod("build").invoke(builder);
            Class<?> type = fragment.getClass();
            while (type != null && type != Object.class) {
                java.lang.reflect.Field[] fields = type.getDeclaredFields();
                for (int i = 0; i < fields.length; i++) {
                    if (!fields[i].getType().getName().contains("StorageSizes")) {
                        continue;
                    }
                    fields[i].setAccessible(true);
                    fields[i].set(fragment, built);
                    return;
                }
                type = type.getSuperclass();
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: память " + t.getClass().getSimpleName());
        }
    }

    private static java.lang.reflect.Method findPreference(Class<?> type) {
        while (type != null && type != Object.class) {
            try {
                return type.getDeclaredMethod("findPreference", String.class);
            } catch (Throwable ignored) {
            }
            try {
                return type.getDeclaredMethod("findPreference", CharSequence.class);
            } catch (Throwable ignored) {
            }
            type = type.getSuperclass();
        }
        return null;
    }

    private static void call(Object host, String name, Object arg) throws Throwable {
        java.lang.reflect.Method[] methods = host.getClass().getMethods();
        for (int i = 0; i < methods.length; i++) {
            if (!name.equals(methods[i].getName()) || methods[i].getParameterTypes().length != 1) {
                continue;
            }
            methods[i].invoke(host, arg);
            return;
        }
    }
}
