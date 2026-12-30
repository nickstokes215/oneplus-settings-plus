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

    public static void install(ClassLoader loader) {
        if (hooked || loader == null) {
            return;
        }
        hooked = true;
        String[] names = {
                "com.android.settings.applications.AppStorageSettings",
                "com.oplus.settings.feature.storage.apps.OplusAppStorageSettings",
                "com.oplus.settings.feature.appmanager.details.OplusAppStorageSettings",
                "com.coloros.settings.feature.storage.apps.ColorAppStorageSettings"
        };
        for (int i = 0; i < names.length; i++) {
            hook(loader, names[i]);
        }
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
