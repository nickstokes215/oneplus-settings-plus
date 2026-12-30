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
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.getResult() instanceof Class)) {
                        return;
                    }
                    Class<?> clazz = (Class<?>) param.getResult();
                    String name = clazz.getName();
                    if (name != null && name.contains("StorageSettings")) {
                        hookClass(clazz);
                    }
                }
            });
        } catch (Throwable ignored) {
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
}
