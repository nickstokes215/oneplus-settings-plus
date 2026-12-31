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
        try {
            guardScreen(Class.forName("com.android.settings.applications.AppStorageSettings", false, loader));
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: память экран " + t.getClass().getSimpleName());
        }
        try {
            guardBuilder(Class.forName(
                    "com.android.settings.applications.AppStorageSizesController$Builder", false, loader));
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: память сборщик " + t.getClass().getSimpleName());
        }
    }

    private static void guardScreen(Class<?> clazz) {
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
        XposedBridge.hookAllMethods(clazz, "onLoadFinished", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getThrowable() != null) {
                    XposedBridge.log("SettingsPlus: память load " + param.getThrowable().getClass().getSimpleName());
                    param.setThrowable(null);
                }
            }
        });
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
            try {
                Object root = screen.getClass().getMethod("getPreferenceScreen").invoke(screen);
                if (root != null) {
                    java.lang.reflect.Method add = null;
                    Class<?> look = root.getClass();
                    while (look != null && add == null) {
                        try {
                            add = look.getDeclaredMethod("addPreference", prefClass);
                        } catch (Throwable ignored) {
                        }
                        look = look.getSuperclass();
                    }
                    if (add != null) {
                        add.setAccessible(true);
                        add.invoke(root, pref);
                    }
                }
            } catch (Throwable ignored) {
            }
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
