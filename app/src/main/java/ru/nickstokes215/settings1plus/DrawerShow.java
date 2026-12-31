package ru.nickstokes215.settings1plus;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;

import java.io.File;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * OxygenOS не кладёт этот пакет в меню, хотя вход в манифесте есть.
 * Здесь список меню дополняется самими, пока тумблер не выключен.
 */
public final class DrawerShow {

    private static final String PKG = "ru.nickstokes215.settings1plus";
    private static final String ACTIVITY = PKG + ".MenuActivity";
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<>();
    private static Object CACHED;
    private static boolean LOGGED;

    private static boolean enter() {
        if (Boolean.TRUE.equals(BUSY.get())) {
            return false;
        }
        BUSY.set(Boolean.TRUE);
        return true;
    }

    private static void leave() {
        BUSY.set(Boolean.FALSE);
    }

    private DrawerShow() {
    }

    public static void install(ClassLoader loader) {
        hookFilters(loader);
        hookActivityList(loader);
        hookQuery(loader);
        hookUnhide(loader);
    }

    private static void hookFilters(ClassLoader loader) {
        String[] names = {
                "com.android.launcher3.AppFilter",
                "com.android.launcher3.OplusAppFilter",
                "com.android.launcher.filter.AppFilter",
                "com.oplus.launcher.AppFilter",
                "com.android.launcher3.allapps.OplusLauncherAppFilter"
        };
        for (int i = 0; i < names.length; i++) {
            final String name = names[i];
            try {
                Class<?> type = XposedHelpers.findClass(name, loader);
                XposedBridge.hookAllMethods(type, "shouldShowApp", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!wanted()) {
                            return;
                        }
                        if (ours(param.args)) {
                            param.setResult(Boolean.TRUE);
                        }
                    }
                });
                XposedBridge.log("SettingsPlus: фильтр меню " + name);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void hookActivityList(ClassLoader loader) {
        try {
            Class<?> type = XposedHelpers.findClass("android.content.pm.LauncherApps", loader);
            XposedBridge.hookAllMethods(type, "getActivityList", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!enter()) {
                        return;
                    }
                    try {
                        if (!wanted() || !(param.getResult() instanceof List)) {
                            return;
                        }
                        if (!asksUs(param.args)) {
                            return;
                        }
                        List<?> list = (List<?>) param.getResult();
                        if (contains(list)) {
                            return;
                        }
                        Object activity = activity(param.thisObject);
                        if (activity == null) {
                            return;
                        }
                        ArrayList<Object> copy = new ArrayList<>(list);
                        copy.add(activity);
                        param.setResult(copy);
                        if (!LOGGED) {
                            LOGGED = true;
                            XposedBridge.log("SettingsPlus: значок добавлен в меню");
                        }
                    } finally {
                        leave();
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: список меню не перехвачен");
        }
    }

    private static void hookQuery(ClassLoader loader) {
        try {
            Class<?> type = XposedHelpers.findClass("android.app.ApplicationPackageManager", loader);
            XposedBridge.hookAllMethods(type, "queryIntentActivities", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!enter()) {
                        return;
                    }
                    try {
                        if (!wanted() || !(param.getResult() instanceof List) || param.args.length == 0) {
                            return;
                        }
                        if (!(param.args[0] instanceof Intent)) {
                            return;
                        }
                        Intent intent = (Intent) param.args[0];
                        if (!Intent.ACTION_MAIN.equals(intent.getAction())) {
                            return;
                        }
                        if (!intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
                            return;
                        }
                        String pkg = intent.getPackage();
                        if (pkg != null && !PKG.equals(pkg)) {
                            return;
                        }
                        List<?> list = (List<?>) param.getResult();
                        for (int i = 0; i < list.size(); i++) {
                            Object item = list.get(i);
                            if (item instanceof ResolveInfo
                                    && ((ResolveInfo) item).activityInfo != null
                                    && PKG.equals(((ResolveInfo) item).activityInfo.packageName)) {
                                return;
                            }
                        }
                        ResolveInfo info = resolve(param.thisObject);
                        if (info == null) {
                            return;
                        }
                        ArrayList<Object> copy = new ArrayList<>(list);
                        copy.add(info);
                        param.setResult(copy);
                    } finally {
                        leave();
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Убирает пакет из списков «скрытые», если лаунчер запомнил его без значка. */
    private static void hookUnhide(ClassLoader loader) {
        try {
            XposedBridge.hookAllMethods(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Context)) {
                        return;
                    }
                    Context context = (Context) param.thisObject;
                    if (!"com.android.launcher".equals(context.getPackageName())
                            && !"com.oplus.launcher".equals(context.getPackageName())) {
                        return;
                    }
                    unhide(context);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void unhide(Context context) {
        Tr.attach(context);
        try {
            File dir = new File(context.getApplicationInfo().dataDir, "shared_prefs");
            File[] files = dir.listFiles();
            if (files == null) {
                return;
            }
            for (int i = 0; i < files.length; i++) {
                String name = files[i].getName();
                if (!name.endsWith(".xml")) {
                    continue;
                }
                String pref = name.substring(0, name.length() - 4);
                SharedPreferences store = context.getSharedPreferences(pref, Context.MODE_PRIVATE);
                Map<String, ?> all = store.getAll();
                SharedPreferences.Editor editor = null;
                for (Map.Entry<String, ?> entry : all.entrySet()) {
                    String key = entry.getKey();
                    if (key == null) {
                        continue;
                    }
                    String low = key.toLowerCase();
                    if (!low.contains("hide") && !low.contains("hidden")
                            && !low.contains("privacy") && !low.contains("black")) {
                        continue;
                    }
                    Object value = entry.getValue();
                    if (value instanceof Set) {
                        Set<?> set = (Set<?>) value;
                        if (!set.contains(PKG)) {
                            continue;
                        }
                        HashSet<String> copy = new HashSet<>();
                        for (Object item : set) {
                            if (item instanceof String && !PKG.equals(item)) {
                                copy.add((String) item);
                            }
                        }
                        if (editor == null) {
                            editor = store.edit();
                        }
                        editor.putStringSet(key, copy);
                    }
                }
                if (editor != null) {
                    editor.commit();
                    XposedBridge.log("SettingsPlus: пакет убран из скрытых, файл " + pref);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean asksUs(Object[] args) {
        if (args == null || args.length == 0 || args[0] == null) {
            return true;
        }
        return args[0] instanceof String && (PKG.equals(args[0]) || ((String) args[0]).length() == 0);
    }

    private static boolean contains(List<?> list) {
        for (int i = 0; i < list.size(); i++) {
            Object item = list.get(i);
            try {
                Object name = XposedHelpers.callMethod(item, "getComponentName");
                if (name instanceof ComponentName && PKG.equals(((ComponentName) name).getPackageName())) {
                    return true;
                }
            } catch (Throwable ignored) {
                if (String.valueOf(item).contains(PKG)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Object activity(Object launcherApps) {
        if (CACHED != null) {
            return CACHED;
        }
        try {
            Context context = contextOf(launcherApps);
            if (context == null) {
                return null;
            }
            ActivityInfo info = activityInfo(context.getPackageManager());
            if (info == null) {
                return null;
            }
            ClassLoader loader = launcherApps.getClass().getClassLoader();
            Class<?> internalType = XposedHelpers.findClass("android.content.pm.LauncherActivityInfoInternal", loader);
            Object internal = null;
            Constructor<?>[] constructors = internalType.getDeclaredConstructors();
            for (int i = 0; i < constructors.length && internal == null; i++) {
                Constructor<?> constructor = constructors[i];
                constructor.setAccessible(true);
                Class<?>[] types = constructor.getParameterTypes();
                Object[] values = new Object[types.length];
                boolean ok = true;
                for (int n = 0; n < types.length; n++) {
                    if (ActivityInfo.class.isAssignableFrom(types[n])) {
                        values[n] = info;
                    } else if ("android.os.UserHandle".equals(types[n].getName())) {
                        values[n] = Process.myUserHandle();
                    } else if (types[n] == boolean.class) {
                        values[n] = Boolean.FALSE;
                    } else if (types[n] == int.class) {
                        values[n] = 0;
                    } else if (!types[n].isPrimitive()) {
                        values[n] = null;
                    } else {
                        ok = false;
                        break;
                    }
                }
                if (!ok) {
                    continue;
                }
                try {
                    internal = constructor.newInstance(values);
                } catch (Throwable ignored) {
                }
            }
            if (internal == null) {
                return null;
            }
            Class<?> face = XposedHelpers.findClass("android.content.pm.LauncherActivityInfo", loader);
            Constructor<?> made = null;
            Constructor<?>[] faces = face.getDeclaredConstructors();
            for (int i = 0; i < faces.length; i++) {
                if (faces[i].getParameterTypes().length == 2) {
                    made = faces[i];
                    break;
                }
            }
            if (made == null) {
                return null;
            }
            made.setAccessible(true);
            Object activity = made.newInstance(context, internal);
            Object name = XposedHelpers.callMethod(activity, "getComponentName");
            if (!(name instanceof ComponentName) || !PKG.equals(((ComponentName) name).getPackageName())) {
                return null;
            }
            try {
                XposedHelpers.callMethod(activity, "getLabel");
            } catch (Throwable t) {
                return null;
            }
            CACHED = activity;
            return activity;
        } catch (Throwable t) {
            if (!LOGGED) {
                LOGGED = true;
                XposedBridge.log("SettingsPlus: значок в меню не собрался");
            }
            return null;
        }
    }

    private static Context contextOf(Object launcherApps) {
        String[] fields = {"mContext", "mPmContext", "mServiceContext"};
        for (int i = 0; i < fields.length; i++) {
            try {
                Object value = XposedHelpers.getObjectField(launcherApps, fields[i]);
                if (value instanceof Context) {
                    return (Context) value;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Object app = XposedHelpers.callStaticMethod(
                    XposedHelpers.findClass("android.app.AndroidAppHelper", null),
                    "currentApplication");
            if (app instanceof Context) {
                return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static ActivityInfo activityInfo(PackageManager pm) {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setPackage(PKG);
            List<ResolveInfo> list = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL);
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    ActivityInfo info = list.get(i).activityInfo;
                    if (info != null && ACTIVITY.equals(info.name)) {
                        return info;
                    }
                }
                if (!list.isEmpty() && list.get(0).activityInfo != null) {
                    return list.get(0).activityInfo;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            android.content.pm.PackageInfo pkg = pm.getPackageInfo(PKG, PackageManager.GET_ACTIVITIES);
            if (pkg.activities == null) {
                return null;
            }
            for (int i = 0; i < pkg.activities.length; i++) {
                if (ACTIVITY.equals(pkg.activities[i].name)) {
                    return pkg.activities[i];
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static ResolveInfo resolve(Object pm) {
        try {
            Context context = contextOf(pm);
            PackageManager manager = context == null ? null : context.getPackageManager();
            if (manager == null && pm instanceof PackageManager) {
                manager = (PackageManager) pm;
            }
            if (manager == null) {
                return null;
            }
            ActivityInfo info = activityInfo(manager);
            if (info == null) {
                return null;
            }
            ResolveInfo resolve = new ResolveInfo();
            resolve.activityInfo = info;
            resolve.nonLocalizedLabel = Tr.t("Настройки 1+");
            return resolve;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean ours(Object[] args) {
        if (args == null) {
            return false;
        }
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof ComponentName && PKG.equals(((ComponentName) arg).getPackageName())) {
                return true;
            }
            if (arg instanceof String && PKG.equals(arg)) {
                return true;
            }
        }
        return false;
    }

    /** Тумблер «Иконка модуля». Пустое значение — показывать. */
    private static boolean wanted() {
        String value = read("drawer_icon");
        return value == null || value.length() == 0 || !"0".equals(value);
    }

    private static String read(String key) {
        try {
            Class<?> clazz = XposedHelpers.findClass("de.robv.android.xposed.XSharedPreferences", null);
            Object prefs = XposedHelpers.newInstance(clazz, PKG, "targets");
            try {
                XposedHelpers.callMethod(prefs, "reload");
            } catch (Throwable ignored) {
            }
            Object value = XposedHelpers.callMethod(prefs, "getString", key, "");
            if (value instanceof String) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
