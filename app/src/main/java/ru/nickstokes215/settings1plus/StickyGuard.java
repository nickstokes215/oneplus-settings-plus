package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Белый список уведомлений, которые нельзя смахнуть.
 * Дерево шторки не меняется: хук только отвечает «смахнуть нельзя».
 * Пока тумблер выключен, шторка живёт как была.
 */
public final class StickyGuard {

    static final String KEY_ON = "sticky_on";
    static final String KEY_LIST = "sticky_list";
    static final String KEY_SEEN = "sticky_seen";
    private static final char SEP = '\u001f';

    private static final ArrayList<WeakReference<View>> ROWS = new ArrayList<WeakReference<View>>();
    private static final Runnable PUSH = new Runnable() {
        @Override
        public void run() {
            try {
                push();
            } catch (Throwable ignored) {
            }
        }
    };

    private static View poster;
    private static String lastPushed = "";
    private static long lastLog;
    private static boolean receiverOn;

    private StickyGuard() {
    }

    public static void install(ClassLoader loader) {
        String[] rows = {
                "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow",
                "com.oplus.systemui.statusbar.notification.row.OplusExpandableNotificationRow",
                "com.oplus.systemui.notification.row.OplusExpandableNotificationRow"
        };
        for (int i = 0; i < rows.length; i++) {
            hookRow(loader, rows[i]);
        }
        hookClear(loader, "com.android.systemui.statusbar.notification.collection.NotificationEntry");
        hookClear(loader, "com.android.systemui.statusbar.notification.collection.PipelineEntry");
        String[] stacks = {
                "com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout",
                "com.android.systemui.statusbar.notification.stack.NotificationSwipeHelper",
                "com.android.systemui.SwipeHelper"
        };
        for (int i = 0; i < stacks.length; i++) {
            hookChild(loader, stacks[i]);
        }
    }

    private static void hookRow(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XC_MethodHook block = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!returnsBoolean(param) || !deny(param.thisObject)) {
                            return;
                        }
                        param.setResult(Boolean.FALSE);
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "canViewBeDismissed", block);
            XposedBridge.hookAllMethods(clazz, "canBeDismissed", block);
            XposedBridge.hookAllMethods(clazz, "isClearable", block);
            XC_MethodHook watch = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof View) {
                            note((View) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "onNotificationUpdated", watch);
            XposedBridge.hookAllMethods(clazz, "setEntry", watch);
            XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", watch);
            XposedBridge.log("SettingsPlus: защита смахнуть, " + name);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: защита смахнуть не встала, " + name);
        }
    }

    private static void hookClear(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "isClearable", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!returnsBoolean(param) || !deny(param.thisObject)) {
                            return;
                        }
                        param.setResult(Boolean.FALSE);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookChild(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XC_MethodHook block = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (param.args == null) {
                            return;
                        }
                        for (int i = 0; i < param.args.length; i++) {
                            if (deny(param.args[i])) {
                                if (returnsBoolean(param)) {
                                    param.setResult(Boolean.FALSE);
                                }
                                return;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "canChildBeDismissed", block);
            XposedBridge.hookAllMethods(clazz, "canChildBeDismissedInDirection", block);
        } catch (Throwable ignored) {
        }
    }

    private static boolean deny(Object host) {
        if (host == null) {
            return false;
        }
        Context context = host instanceof View ? ((View) host).getContext() : null;
        if (!"1".equals(flag(KEY_ON, "0", context))) {
            return false;
        }
        String[] parts = partsOf(host);
        if (parts == null) {
            return false;
        }
        if (!listed(parts[0], parts[1], parts[2], context)) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastLog > 4000L) {
            lastLog = now;
            XposedBridge.log("SettingsPlus: смахнуть нельзя " + parts[0] + " " + parts[2]);
        }
        return true;
    }

    private static void note(View row) {
        if (row == null) {
            return;
        }
        for (int i = ROWS.size() - 1; i >= 0; i--) {
            View has = ROWS.get(i).get();
            if (has == null) {
                ROWS.remove(i);
                continue;
            }
            if (has == row) {
                listen(row.getContext());
                schedule(row);
                return;
            }
        }
        if (ROWS.size() > 48) {
            ROWS.remove(0);
        }
        ROWS.add(new WeakReference<View>(row));
        listen(row.getContext());
        schedule(row);
    }

    private static void schedule(View row) {
        poster = row;
        row.removeCallbacks(PUSH);
        row.postDelayed(PUSH, 1200L);
    }

    private static void push() {
        View row = poster;
        if (row == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (int i = 0; i < ROWS.size() && count < 40; i++) {
            View view = ROWS.get(i).get();
            if (view == null || !view.isAttachedToWindow()) {
                continue;
            }
            String[] parts = partsOf(view);
            if (parts == null || parts[0].length() == 0) {
                continue;
            }
            String line = parts[0] + SEP + parts[1] + SEP + parts[2] + SEP + labelOf(view, parts[0]);
            if (sb.indexOf(line) >= 0) {
                continue;
            }
            if (count > 0) {
                sb.append('\n');
            }
            sb.append(line);
            count++;
        }
        String text = sb.toString();
        if (text.equals(lastPushed)) {
            return;
        }
        lastPushed = text;
        Context context = row.getContext();
        if (context == null) {
            return;
        }
        Bundle extra = new Bundle();
        extra.putString("list", text);
        context.getContentResolver().call(
                Uri.parse("content://" + TargetStore.AUTH),
                "seen",
                null,
                extra);
    }

    private static String labelOf(View view, String pkg) {
        try {
            android.content.pm.PackageManager pm = view.getContext().getPackageManager();
            CharSequence label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            if (label != null && label.length() > 0) {
                return clean(label.toString());
            }
        } catch (Throwable ignored) {
        }
        return pkg;
    }

    static String[] partsOf(Object host) {
        if (host == null) {
            return null;
        }
        Object entry = host;
        String type = host.getClass().getName();
        if (!type.contains("NotificationEntry") && !type.contains("PipelineEntry")) {
            entry = field(host, "mEntry");
            if (entry == null) {
                entry = call(host, "getEntry");
            }
        }
        if (entry == null) {
            return null;
        }
        Object sbn = call(entry, "getSbn");
        if (sbn == null) {
            sbn = field(entry, "mSbn");
        }
        if (sbn == null) {
            return null;
        }
        Object pkgObj = call(sbn, "getPackageName");
        if (!(pkgObj instanceof String) || ((String) pkgObj).length() == 0) {
            return null;
        }
        Object notif = call(sbn, "getNotification");
        String channel = "";
        String title = "";
        if (notif != null) {
            Object ch = call(notif, "getChannelId");
            if (ch instanceof String) {
                channel = (String) ch;
            }
            Object extras = field(notif, "extras");
            if (extras instanceof Bundle) {
                CharSequence raw = ((Bundle) extras).getCharSequence("android.title");
                if (raw != null) {
                    title = clean(raw.toString());
                }
            }
        }
        return new String[]{(String) pkgObj, channel, title};
    }

    private static boolean listed(String pkg, String channel, String title, Context context) {
        String raw = flag(KEY_LIST, "", context);
        if (raw.length() == 0 || pkg == null) {
            return false;
        }
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0) {
                continue;
            }
            String[] p = line.split(String.valueOf(SEP), -1);
            if (p.length == 0 || !pkg.equals(p[0])) {
                continue;
            }
            String wantChannel = p.length > 1 ? p[1] : "";
            String wantTitle = p.length > 2 ? p[2] : "";
            if (wantChannel.length() > 0 && !wantChannel.equals(channel == null ? "" : channel)) {
                continue;
            }
            if (wantTitle.length() > 0 && !wantTitle.equals(title == null ? "" : title)) {
                continue;
            }
            return true;
        }
        return false;
    }

    private static String flag(String key, String fallback, Context context) {
        String live = PrefsBus.peek(key);
        if (live != null) {
            return live;
        }
        if (context != null) {
            PrefsBus.pull(context.getApplicationContext() != null ? context.getApplicationContext() : context);
            live = PrefsBus.peek(key);
            if (live != null) {
                return live;
            }
        }
        return fallback;
    }

    private static void listen(Context context) {
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        PrefsBus.pull(app);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                try {
                    PrefsBus.take(intent);
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(QsLabels.REFRESH);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            receiverOn = true;
        } catch (Throwable ignored) {
        }
    }

    private static boolean returnsBoolean(XC_MethodHook.MethodHookParam param) {
        if (!(param.method instanceof Method)) {
            return false;
        }
        Class<?> type = ((Method) param.method).getReturnType();
        return type == boolean.class || type == Boolean.class;
    }

    private static Object field(Object target, String name) {
        try {
            return XposedHelpers.getObjectField(target, name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object call(Object target, String name) {
        try {
            return XposedHelpers.callMethod(target, name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static String clean(String value) {
        if (value == null) {
            return "";
        }
        String text = value.replace('\n', ' ').replace(SEP, ' ').trim();
        if (text.length() > 80) {
            return text.substring(0, 80);
        }
        return text;
    }
}
