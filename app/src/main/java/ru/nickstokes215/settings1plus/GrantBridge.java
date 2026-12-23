package ru.nickstokes215.settings1plus;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.UserHandle;
import android.provider.Settings;

import java.lang.reflect.Method;
import java.util.HashSet;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Слушает запрос из настроек и ставит специальный доступ уже из системного процесса.
 * OxygenOS часто игнорирует ту же команду, если она пришла от root, а не от системы.
 */
public final class GrantBridge {

    private static boolean started;
    /** uid:код. Пока процесс системы жив, чужой откат этого режима обратно не проходит. */
    private static final HashSet<String> HOLD = new HashSet<String>();
    private static boolean hookedRevert;

    private GrantBridge() {
    }

    public static void install() {
        if (started || android.os.Process.myUid() != 1000) {
            return;
        }
        started = true;
        try {
            HandlerThread thread = new HandlerThread("s1p-grant");
            thread.start();
            Handler handler = new Handler(thread.getLooper());
            handler.post(() -> arm(handler));
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: мост прав не встал: " + t));
        }
    }

    private static int waits;

    private static void arm(Handler handler) {
        try {
            Context context = app();
            if (context == null) {
                if (waits++ < 30) {
                    handler.postDelayed(() -> arm(handler), 1000L);
                }
                return;
            }
            Settings.Global.putString(context.getContentResolver(), "s1p_grant", "");
            context.getContentResolver().registerContentObserver(
                    Settings.Global.getUriFor("s1p_grant"),
                    false,
                    new android.database.ContentObserver(handler) {
                        @Override
                        public void onChange(boolean selfChange) {
                            take(context);
                        }
                    });
            XposedBridge.log((String) "SettingsPlus: мост прав слушает");
            restore(context);
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: мост прав: " + t));
        }
    }

    private static void take(Context context) {
        try {
            String raw = Settings.Global.getString(context.getContentResolver(), "s1p_grant");
            if (raw == null || raw.length() == 0) {
                return;
            }
            Settings.Global.putString(context.getContentResolver(), "s1p_grant", "");
            String[] part = raw.trim().split(" ");
            if (part.length < 4 || !digits(part[part.length - 1])) {
                reply(context, "ERR формат");
                return;
            }
            String seq = part[part.length - 1];
            String modeWord = part[part.length - 2];
            if (!"allow".equals(modeWord) && !"ignore".equals(modeWord)) {
                reply(context, "ERR режим");
                return;
            }
            for (int i = 1; i < part.length - 2; i++) {
                if (!token(part[i])) {
                    reply(context, "ERR имя");
                    return;
                }
            }
            long token = Binder.clearCallingIdentity();
            try {
                if ("PING".equals(part[0])) {
                    reply(context, "OK PING " + seq);
                } else if ("SET".equals(part[0]) && part.length >= 5) {
                    setMany(context, part[1], part, 2, part.length - 2, "allow".equals(modeWord));
                    reply(context, "OK SET " + part[1] + " " + seq);
                } else if ("GRANT".equals(part[0]) && part.length >= 5) {
                    grant(context, part[1], part[2]);
                    reply(context, "OK GRANT " + part[1] + " " + part[2] + " " + seq);
                } else {
                    reply(context, "ERR команда");
                }
            } finally {
                Binder.restoreCallingIdentity(token);
            }
        } catch (Throwable t) {
            reply(context, "ERR " + t.getClass().getSimpleName() + " " + t.getMessage());
        }
    }

    /** Короткое имя, длинное имя и разрешение. Закрепилось — только если чтение режима даёт allow. */
    private static void setMany(Context context, String pkg, String[] part, int from, int to, boolean allow)
            throws Exception {
        int uid = context.getPackageManager().getPackageUid(pkg, 0);
        int mode = allow ? AppOpsManager.MODE_ALLOWED : AppOpsManager.MODE_IGNORED;
        if (allow) {
            holdAll(uid, part, from, to);
            remember(context, pkg);
        }
        Object ops = context.getSystemService(Context.APP_OPS_SERVICE);
        Class<?> clazz = ops.getClass();
        boolean called = false;
        for (int i = from; i < to; i++) {
            String name = part[i];
            if (name == null || "-".equals(name)) {
                continue;
            }
            if (name.startsWith("android.permission.")) {
                String pub = null;
                try {
                    pub = AppOpsManager.permissionToOp(name);
                } catch (Throwable ignored) {
                }
                if (pub != null) {
                    called |= applyName(clazz, ops, uid, pkg, pub, mode);
                    called |= applyCode(clazz, ops, uid, pkg, codeOf(pub), mode);
                }
                try {
                    grant(context, pkg, name, uid);
                    called = true;
                } catch (Throwable ignored) {
                }
                continue;
            }
            called |= applyName(clazz, ops, uid, pkg, name, mode);
            called |= applyCode(clazz, ops, uid, pkg, codeOf(name), mode);
        }
        called |= serviceSet(uid, pkg, part, from, to, mode);
        called |= localSet(uid, pkg, part, from, to, mode);
        try {
            Thread.sleep(180L);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        applyAll(clazz, ops, uid, pkg, part, from, to, mode);
        localSet(uid, pkg, part, from, to, mode);
        if (!called) {
            throw new IllegalStateException("setMode");
        }
        if (!stuck(ops, uid, pkg, part, from, to)) {
            throw new IllegalStateException("не закрепилось");
        }
    }

    /** Повтор той же установки. OxygenOS часто стирает режим сразу после первого вызова. */
    private static void applyAll(Class<?> clazz, Object ops, int uid, String pkg, String[] part, int from, int to, int mode) {
        for (int i = from; i < to; i++) {
            String name = part[i];
            if (name == null || "-".equals(name)) {
                continue;
            }
            if (name.startsWith("android.permission.")) {
                continue;
            }
            applyName(clazz, ops, uid, pkg, name, mode);
            applyCode(clazz, ops, uid, pkg, codeOf(name), mode);
        }
    }

    private static final String[] KEEP = {
            "android:write_settings",
            "android:get_usage_stats",
            "android:system_alert_window",
            "android:request_install_packages",
            "android:access_notifications",
            "android:sms_financial_transactions",
            "android:start_foreground",
            "android:picture_in_picture",
            "android:change_wifi_state",
            "android:manage_external_storage",
            "android:schedule_exact_alarm",
            "android:use_full_screen_intent",
            "android:turn_screen_on",
            "android:manage_media",
            "android:interact_across_profiles",
            "android:system_exempt_from_activity_bg_start_restriction",
            "android:run_in_background",
            "android:run_any_in_background"
    };

    private static void remember(Context context, String pkg) {
        try {
            String now = Settings.Global.getString(context.getContentResolver(), "s1p_hold");
            if (now == null || now.length() == 0) {
                now = pkg;
            } else if (!("," + now + ",").contains("," + pkg + ",")) {
                now = now + "," + pkg;
            }
            Settings.Global.putString(context.getContentResolver(), "s1p_hold", now);
        } catch (Throwable ignored) {
        }
    }

    /** После перезагрузки снова отвечаем allow на уже выданные режимы, даже если запись откатилась. */
    private static void restore(Context context) {
        try {
            String now = Settings.Global.getString(context.getContentResolver(), "s1p_hold");
            if (now == null || now.length() == 0) {
                return;
            }
            String[] pkgs = now.split(",");
            for (int i = 0; i < pkgs.length; i++) {
                String pkg = pkgs[i].trim();
                if (pkg.length() == 0) {
                    continue;
                }
                int uid = context.getPackageManager().getPackageUid(pkg, 0);
                for (int n = 0; n < KEEP.length; n++) {
                    hold(uid, codeOf(KEEP[n]));
                }
            }
            ensureHook();
            XposedBridge.log((String) "SettingsPlus: удержанные пакеты: " + now);
        } catch (Throwable ignored) {
        }
    }

    private static void holdAll(int uid, String[] part, int from, int to) {
        for (int i = from; i < to; i++) {
            String name = part[i];
            if (name == null || "-".equals(name)) {
                continue;
            }
            if (name.startsWith("android.permission.")) {
                try {
                    String pub = AppOpsManager.permissionToOp(name);
                    if (pub != null) {
                        hold(uid, codeOf(pub));
                    }
                } catch (Throwable ignored) {
                }
                continue;
            }
            hold(uid, codeOf(name));
        }
        ensureHook();
    }

    private static void hold(int uid, int code) {
        if (uid > 0 && code >= 0) {
            HOLD.add(uid + ":" + code);
        }
    }

    /** Откат режима на default/ignore для уже выданного права не проходит. */
    private static void ensureHook() {
        if (hookedRevert) {
            return;
        }
        hookedRevert = true;
        try {
            Class<?> clazz = null;
            try {
                Class<?> locals = Class.forName("com.android.server.LocalServices");
                Class<?> internal = Class.forName("android.app.AppOpsManagerInternal");
                Object svc = locals.getMethod("getService", Class.class).invoke(null, internal);
                if (svc != null) {
                    clazz = svc.getClass();
                }
            } catch (Throwable ignored) {
            }
            if (clazz == null) {
                clazz = Class.forName("com.android.server.appop.AppOpsService");
            }
            XC_MethodHook guard = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Object[] args = param.args;
                        if (args == null || args.length < 3 || !(args[args.length - 1] instanceof Integer)) {
                            return;
                        }
                        if (!((args[0] instanceof Integer || args[0] instanceof String) && args[1] instanceof Integer)) {
                            return;
                        }
                        int code = args[0] instanceof Integer
                                ? ((Integer) args[0]).intValue()
                                : codeOf((String) args[0]);
                        int uid = ((Integer) args[1]).intValue();
                        if (code < 0 || !HOLD.contains(uid + ":" + code)) {
                            return;
                        }
                        if (((Integer) args[args.length - 1]).intValue() != AppOpsManager.MODE_ALLOWED) {
                            args[args.length - 1] = Integer.valueOf(AppOpsManager.MODE_ALLOWED);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XC_MethodHook answer = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.method instanceof Method)) {
                            return;
                        }
                        if (((Method) param.method).getReturnType() != int.class) {
                            return;
                        }
                        Object[] args = param.args;
                        if (args == null || args.length < 2
                                || !(args[0] instanceof Integer) || !(args[1] instanceof Integer)) {
                            return;
                        }
                        int code = ((Integer) args[0]).intValue();
                        int uid = ((Integer) args[1]).intValue();
                        if (HOLD.contains(uid + ":" + code)) {
                            param.setResult(Integer.valueOf(AppOpsManager.MODE_ALLOWED));
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            Class<?> cursor = clazz;
            while (cursor != null && cursor != Object.class) {
                try {
                    XposedBridge.hookAllMethods(cursor, "setUidMode", guard);
                } catch (Throwable ignored) {
                }
                try {
                    XposedBridge.hookAllMethods(cursor, "setMode", guard);
                } catch (Throwable ignored) {
                }
                try {
                    XposedBridge.hookAllMethods(cursor, "checkOperation", answer);
                } catch (Throwable ignored) {
                }
                try {
                    XposedBridge.hookAllMethods(cursor, "checkOperationRaw", answer);
                } catch (Throwable ignored) {
                }
                cursor = cursor.getSuperclass();
            }
            XposedBridge.log((String) "SettingsPlus: откат спецдоступа держится");
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: удержание прав не встало: " + t));
        }
    }

    /** Прямой вызов службы внутри system_server. Binder от root OxygenOS часто игнорирует. */
    private static boolean localSet(int uid, String pkg, String[] part, int from, int to, int mode) {
        try {
            Class<?> locals = Class.forName("com.android.server.LocalServices");
            Class<?> internal = Class.forName("android.app.AppOpsManagerInternal");
            Object svc = locals.getMethod("getService", Class.class).invoke(null, internal);
            if (svc == null) {
                return false;
            }
            boolean done = false;
            for (int i = from; i < to; i++) {
                String name = part[i];
                if (name == null || "-".equals(name)) {
                    continue;
                }
                if (name.startsWith("android.permission.")) {
                    String pub = null;
                    try {
                        pub = AppOpsManager.permissionToOp(name);
                    } catch (Throwable ignored) {
                    }
                    if (pub != null) {
                        done |= applyName(svc.getClass(), svc, uid, pkg, pub, mode);
                        done |= applyCode(svc.getClass(), svc, uid, pkg, codeOf(pub), mode);
                    }
                    continue;
                }
                done |= applyName(svc.getClass(), svc, uid, pkg, name, mode);
                done |= applyCode(svc.getClass(), svc, uid, pkg, codeOf(name), mode);
            }
            return done;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean applyName(Class<?> clazz, Object ops, int uid, String pkg, String name, int mode) {
        boolean done = false;
        done |= call(clazz, ops, "setMode", new Class<?>[] {
                String.class, int.class, String.class, int.class
        }, new Object[] {name, Integer.valueOf(uid), pkg, Integer.valueOf(mode)});
        done |= call(clazz, ops, "setUidMode", new Class<?>[] {
                String.class, int.class, int.class
        }, new Object[] {name, Integer.valueOf(uid), Integer.valueOf(mode)});
        return done;
    }

    private static boolean applyCode(Class<?> clazz, Object ops, int uid, String pkg, int code, int mode) {
        if (code < 0) {
            return false;
        }
        boolean done = false;
        done |= call(clazz, ops, "setMode", new Class<?>[] {
                int.class, int.class, String.class, int.class
        }, new Object[] {Integer.valueOf(code), Integer.valueOf(uid), pkg, Integer.valueOf(mode)});
        done |= call(clazz, ops, "setUidMode", new Class<?>[] {
                int.class, int.class, int.class
        }, new Object[] {Integer.valueOf(code), Integer.valueOf(uid), Integer.valueOf(mode)});
        return done;
    }

    private static boolean stuck(Object ops, int uid, String pkg, String[] part, int from, int to) {
        if (!(ops instanceof AppOpsManager)) {
            return false;
        }
        AppOpsManager manager = (AppOpsManager) ops;
        boolean saw = false;
        for (int i = from; i < to; i++) {
            String name = part[i];
            if (name == null || "-".equals(name) || name.startsWith("android.permission.")) {
                continue;
            }
            int code = codeOf(name);
            if (code < 0) {
                continue;
            }
            saw = true;
            if (!explicitAllow(manager, uid, pkg, code)) {
                return false;
            }
        }
        return saw;
    }

    /** Явный allow в списке пакета. Проверка от имени системы на OxygenOS врёт и отвечает allow. */
    private static boolean explicitAllow(AppOpsManager manager, int uid, String pkg, int code) {
        try {
            Method method = AppOpsManager.class.getMethod("getOpsForPackage", int.class, String.class, int[].class);
            Object raw = method.invoke(manager, Integer.valueOf(uid), pkg, new int[] {code});
            if (!(raw instanceof java.util.List)) {
                return false;
            }
            java.util.List<?> packs = (java.util.List<?>) raw;
            for (int i = 0; i < packs.size(); i++) {
                Object pack = packs.get(i);
                Object listed = pack.getClass().getMethod("getOps").invoke(pack);
                if (!(listed instanceof java.util.List)) {
                    continue;
                }
                java.util.List<?> entries = (java.util.List<?>) listed;
                for (int j = 0; j < entries.size(); j++) {
                    if (modeOf(entries.get(j)) == AppOpsManager.MODE_ALLOWED) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static int modeOf(Object entry) {
        try {
            Object value = entry.getClass().getMethod("getMode").invoke(entry);
            if (value instanceof Integer) {
                return ((Integer) value).intValue();
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field field = entry.getClass().getDeclaredField("mMode");
            field.setAccessible(true);
            return field.getInt(entry);
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static int codeOf(String name) {
        try {
            Method method = AppOpsManager.class.getDeclaredMethod("strOpToOp", String.class);
            method.setAccessible(true);
            Object value = method.invoke(null, name);
            if (value instanceof Integer) {
                return ((Integer) value).intValue();
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /** Прямой вызов службы appops. На OxygenOS команда от root часто пустая, а служба — нет. */
    private static boolean serviceSet(int uid, String pkg, String[] part, int from, int to, int mode) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Object binder = sm.getMethod("getService", String.class).invoke(null, "appops");
            if (!(binder instanceof android.os.IBinder)) {
                return false;
            }
            Class<?> stub = Class.forName("com.android.internal.app.IAppOpsService$Stub");
            Object svc = stub.getMethod("asInterface", android.os.IBinder.class).invoke(null, binder);
            boolean done = false;
            for (int i = from; i < to; i++) {
                int code = codeOf(part[i]);
                if (code < 0) {
                    continue;
                }
                done |= call(svc.getClass(), svc, "setMode", new Class<?>[] {
                        int.class, int.class, String.class, int.class
                }, new Object[] {Integer.valueOf(code), Integer.valueOf(uid), pkg, Integer.valueOf(mode)});
                done |= call(svc.getClass(), svc, "setUidMode", new Class<?>[] {
                        int.class, int.class, int.class
                }, new Object[] {Integer.valueOf(code), Integer.valueOf(uid), Integer.valueOf(mode)});
            }
            return done;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void grant(Context context, String pkg, String perm) throws Exception {
        grant(context, pkg, perm, 0);
    }

    private static void grant(Context context, String pkg, String perm, int uid) throws Exception {
        Object pm = context.getPackageManager();
        Method method = find(pm.getClass(), "grantRuntimePermission",
                String.class, String.class, UserHandle.class);
        if (method == null) {
            throw new NoSuchMethodException("grantRuntimePermission");
        }
        method.setAccessible(true);
        int userUid = uid > 0 ? uid : context.getPackageManager().getPackageUid(pkg, 0);
        method.invoke(pm, pkg, perm, UserHandle.getUserHandleForUid(userUid));
    }

    private static boolean call(Class<?> clazz, Object host, String name, Class<?>[] types, Object[] args) {
        try {
            Method method = find(clazz, name, types);
            if (method == null) {
                return false;
            }
            method.setAccessible(true);
            method.invoke(host, args);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Method find(Class<?> clazz, String name, Class<?>... types) {
        Class<?> cursor = clazz;
        while (cursor != null) {
            try {
                return cursor.getDeclaredMethod(name, types);
            } catch (NoSuchMethodException ignored) {
                cursor = cursor.getSuperclass();
            }
        }
        return findIface(clazz, name, types);
    }

    private static Method findIface(Class<?> clazz, String name, Class<?>... types) {
        if (clazz == null) {
            return null;
        }
        Class<?>[] faces = clazz.getInterfaces();
        for (int i = 0; i < faces.length; i++) {
            try {
                return faces[i].getDeclaredMethod(name, types);
            } catch (NoSuchMethodException ignored) {
                Method nested = findIface(faces[i], name, types);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static void reply(Context context, String text) {
        try {
            String safe = text == null ? "ERR" : text.replace('\n', ' ');
            if (safe.length() > 180) {
                safe = safe.substring(0, 180);
            }
            Settings.Global.putString(context.getContentResolver(), "s1p_grant_out", safe);
        } catch (Throwable ignored) {
        }
    }

    private static boolean token(String value) {
        if (value == null || value.length() == 0 || value.length() > 180) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == ':' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static boolean digits(String value) {
        if (value == null || value.length() == 0 || value.length() > 8) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static Context app() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object host = thread.getMethod("currentApplication").invoke(null);
            if (host instanceof Context) {
                return (Context) host;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
