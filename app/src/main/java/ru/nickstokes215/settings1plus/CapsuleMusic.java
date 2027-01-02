package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.view.View;
import android.view.ViewGroup;

import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Музыкальная капсула OxygenOS: короткий тап открывает приложение, удержание — плавающее окно.
 * Тумблер меняет их местами. Чужие капсулы (запись экрана, заряд) не трогаются, пока нет играющей сессии.
 */
public final class CapsuleMusic {

    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static boolean hooked;
    private static volatile long lastZoneTap;
    private static volatile long lastGestureLog;

    private CapsuleMusic() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XposedBridge.hookAllMethods(View.class, "performClick", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (wrapped(param.thisObject)) {
                        return;
                    }
                    swap(param, true);
                }
            });
            XposedBridge.hookAllMethods(View.class, "performLongClick", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (wrapped(param.thisObject)) {
                        return;
                    }
                    swap(param, false);
                }
            });
            XposedBridge.hookAllMethods(View.class, "setOnClickListener", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        rewire((View) param.thisObject);
                    }
                }
            });
            XposedBridge.hookAllMethods(View.class, "setOnLongClickListener", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        rewire((View) param.thisObject);
                    }
                }
            });
            XposedBridge.hookAllMethods(View.class, "dispatchTouchEvent", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
                        return;
                    }
                    if (!(param.args[0] instanceof android.view.MotionEvent)) {
                        return;
                    }
                    View view = (View) param.thisObject;
                    android.view.MotionEvent event = (android.view.MotionEvent) param.args[0];
                    if (zoneAt(view, event.getRawX())) {
                        int act = event.getActionMasked();
                        if (act == android.view.MotionEvent.ACTION_DOWN) {
                            lastZoneTap = android.os.SystemClock.uptimeMillis();
                            gesture("зона " + view.getClass().getSimpleName());
                        }
                    }
                    if (!target(view)) {
                        return;
                    }
                    rewire(view);
                }
            });
            hookLaunch(loader);
            hookSend(loader);
            XposedBridge.log("SettingsPlus: капсула музыки слушается");
        } catch (Throwable t) {
            hooked = false;
            XposedBridge.log("SettingsPlus: хук упал CapsuleMusic " + t);
        }
    }

    private static boolean wrapped(Object view) {
        return view instanceof View && "1".equals(((View) view).getTag(0x51a71071));
    }

    /** click=true — сейчас короткий тап, его надо превратить в удержание, и наоборот. */
    private static void swap(XC_MethodHook.MethodHookParam param, boolean click) {
        if (Boolean.TRUE.equals(BUSY.get()) || !(param.thisObject instanceof View)) {
            return;
        }
        View view = (View) param.thisObject;
        if (!target(view)) {
            return;
        }
        BUSY.set(Boolean.TRUE);
        try {
            boolean eaten = click ? view.performLongClick() : view.performClick();
            if (eaten || !click) {
                param.setResult(Boolean.TRUE);
            }
            gesture((click ? "тап " : "удержание ") + view.getClass().getSimpleName());
            StatusBarPlus.islandSeen();
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: хук упал CapsuleMusic.swap " + t.getClass().getSimpleName());
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    private static boolean target(View view) {
        if (!"1".equals(LiveFlag.get("cap_music_swap", "0"))) {
            return false;
        }
        if (!playing(view.getContext())) {
            return false;
        }
        if (zone(view)) {
            return true;
        }
        boolean capsule = false;
        boolean media = false;
        boolean foreign = false;
        boolean clickable = view.isClickable() || view.isLongClickable();
        View cur = view;
        for (int depth = 0; depth < 10 && cur != null; depth++) {
            String blob = nameOf(cur);
            if (mediaWord(blob)) {
                media = true;
            }
            if (capsuleWord(blob)) {
                capsule = true;
                if (foreignWord(blob)) {
                    foreign = true;
                }
            }
            if (cur.isClickable() || cur.isLongClickable()) {
                clickable = true;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        if (foreign && !media) {
            return false;
        }
        if (media && (capsule || clickable)) {
            return true;
        }
        // Имя капсулы часто без слова music. Пока сессия играет и это не зарядка и не запись — это она.
        return capsule && clickable && mediaPackage(view.getContext()).length() > 0 && !foreign;
    }

    /**
     * Короткий тап системы — обычный startActivity, удержание — зум-окно Oxygen.
     * Тумблер меняет эти два пути местами, даже если слушателя на View нет.
     */
    private static void hookLaunch(ClassLoader loader) {
        try {
            Class<?> ctxClass = Class.forName("android.app.ContextImpl", false, loader);
            XC_MethodHook swapLaunch = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    swapLaunch(param);
                }
            };
            XposedBridge.hookAllMethods(ctxClass, "startActivity", swapLaunch);
            XposedBridge.hookAllMethods(ctxClass, "startActivityAsUser", swapLaunch);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: капсула startActivity " + t.getClass().getSimpleName());
        }
        String[] zoomNames = {
                "com.oplus.zoomwindow.OplusZoomWindowManager",
                "com.oplus.zoomwindow.OplusZoomWindowManagerInternal"
        };
        for (int i = 0; i < zoomNames.length; i++) {
            try {
                Class<?> clazz = Class.forName(zoomNames[i], false, loader);
                java.lang.reflect.Method[] methods = clazz.getDeclaredMethods();
                for (int m = 0; m < methods.length; m++) {
                    String name = methods[m].getName().toLowerCase(java.util.Locale.ROOT);
                    if (!name.contains("zoom") || (!name.contains("start") && !name.contains("launch") && !name.contains("open"))) {
                        continue;
                    }
                    XposedBridge.hookMethod(methods[m], new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            swapZoom(param);
                        }
                    });
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void swapLaunch(XC_MethodHook.MethodHookParam param) {
        if (Boolean.TRUE.equals(BUSY.get()) || !"1".equals(LiveFlag.get("cap_music_swap", "0"))) {
            return;
        }
        if (!(param.thisObject instanceof Context) || param.args == null) {
            return;
        }
        Context ctx = (Context) param.thisObject;
        if ((!stackCapsule() && !freshZone()) || !playing(ctx)) {
            return;
        }
        android.content.Intent intent = intentOf(param.args);
        if (!musicLaunch(ctx, intent)) {
            return;
        }
        if (hasZoom(param.args)) {
            for (int i = 0; i < param.args.length; i++) {
                if (param.args[i] instanceof android.os.Bundle) {
                    param.args[i] = new android.os.Bundle();
                }
            }
            return;
        }
        BUSY.set(Boolean.TRUE);
        try {
            if (openZoom(ctx, intent)) {
                param.setResult(null);
                return;
            }
            ctx.startActivity(intent, zoomOptions());
            param.setResult(null);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: капсула окно " + t.getClass().getSimpleName());
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    /** Удержание сейчас зовёт зум. С тумблером это должен быть обычный запуск приложения. */
    private static void swapZoom(XC_MethodHook.MethodHookParam param) {
        if (Boolean.TRUE.equals(BUSY.get()) || !"1".equals(LiveFlag.get("cap_music_swap", "0"))) {
            return;
        }
        if (param.args == null) {
            return;
        }
        android.content.Intent intent = intentOf(param.args);
        Context ctx = param.thisObject instanceof Context ? (Context) param.thisObject : appContext();
        if (ctx == null || intent == null || !playing(ctx) || (!stackCapsule() && !freshZone()) || !musicLaunch(ctx, intent)) {
            return;
        }
        BUSY.set(Boolean.TRUE);
        try {
            ctx.startActivity(intent);
            Class<?> ret = param.method instanceof java.lang.reflect.Method
                    ? ((java.lang.reflect.Method) param.method).getReturnType() : void.class;
            if (ret == boolean.class) {
                param.setResult(Boolean.TRUE);
            } else if (ret == int.class) {
                param.setResult(Integer.valueOf(0));
            } else {
                param.setResult(null);
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: капсула приложение " + t.getClass().getSimpleName());
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    private static android.content.Intent intentOf(Object[] args) {
        if (args == null) {
            return null;
        }
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof android.content.Intent) {
                return (android.content.Intent) args[i];
            }
        }
        return null;
    }

    private static boolean hasZoom(Object[] args) {
        if (args == null) {
            return false;
        }
        for (int i = 0; i < args.length; i++) {
            if (!(args[i] instanceof android.os.Bundle)) {
                continue;
            }
            android.os.Bundle bundle = (android.os.Bundle) args[i];
            int mode = bundle.getInt("android.activity.windowingMode", 0);
            if (mode >= 100 || mode == 5) {
                return true;
            }
            for (String key : bundle.keySet()) {
                if (key != null && key.toLowerCase(java.util.Locale.ROOT).contains("zoom")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static android.os.Bundle zoomOptions() {
        try {
            android.app.ActivityOptions opts = android.app.ActivityOptions.makeBasic();
            java.lang.reflect.Method method = android.app.ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
            method.invoke(opts, Integer.valueOf(100));
            return opts.toBundle();
        } catch (Throwable ignored) {
            android.os.Bundle bundle = new android.os.Bundle();
            bundle.putInt("android.activity.windowingMode", 100);
            return bundle;
        }
    }

    private static boolean openZoom(Context ctx, android.content.Intent intent) {
        try {
            Class<?> clazz = Class.forName("com.oplus.zoomwindow.OplusZoomWindowManager");
            Object inst = clazz.getMethod("getInstance").invoke(null);
            if (inst == null) {
                return false;
            }
            java.lang.reflect.Method[] methods = clazz.getMethods();
            for (int i = 0; i < methods.length; i++) {
                String name = methods[i].getName().toLowerCase(java.util.Locale.ROOT);
                if (!name.contains("start") || !name.contains("zoom")) {
                    continue;
                }
                Class<?>[] types = methods[i].getParameterTypes();
                Object[] args = new Object[types.length];
                boolean used = false;
                boolean ok = true;
                for (int p = 0; p < types.length; p++) {
                    if (!used && types[p].isAssignableFrom(android.content.Intent.class)) {
                        args[p] = intent;
                        used = true;
                    } else if (types[p] == int.class) {
                        args[p] = Integer.valueOf(0);
                    } else if (types[p] == boolean.class) {
                        args[p] = Boolean.FALSE;
                    } else if (types[p] == String.class) {
                        args[p] = "music";
                    } else if (android.os.Bundle.class.isAssignableFrom(types[p])) {
                        args[p] = new android.os.Bundle();
                    } else if (types[p] == android.os.UserHandle.class) {
                        args[p] = android.os.Process.myUserHandle();
                    } else {
                        ok = false;
                        break;
                    }
                }
                if (!ok || !used) {
                    continue;
                }
                methods[i].invoke(inst, args);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static Context appContext() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object current = thread.getMethod("currentActivityThread").invoke(null);
            Object app = thread.getMethod("getApplication").invoke(current);
            if (app instanceof Context) {
                return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean stackCapsule() {
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        int limit = Math.min(stack.length, 36);
        for (int i = 0; i < limit; i++) {
            String cls = stack[i].getClassName().toLowerCase(java.util.Locale.ROOT);
            String method = stack[i].getMethodName().toLowerCase(java.util.Locale.ROOT);
            if (!capsuleWord(cls) || foreignWord(cls)) {
                continue;
            }
            if (method.contains("click") || method.contains("long") || method.contains("tap")
                    || method.contains("press") || method.contains("touch") || method.contains("perform")
                    || method.contains("invoke") || method.contains("send") || method.contains("call")) {
                return true;
            }
        }
        return false;
    }

    private static boolean musicLaunch(Context ctx, android.content.Intent intent) {
        if (intent == null) {
            return false;
        }
        android.content.ComponentName component = intent.getComponent();
        String pkg = component != null ? component.getPackageName() : intent.getPackage();
        String want = mediaPackage(ctx);
        if (want.length() > 0) {
            return want.equals(pkg);
        }
        if (pkg == null) {
            return false;
        }
        String low = pkg.toLowerCase(java.util.Locale.ROOT);
        if (low.contains("systemui") || low.contains("settings") || low.contains("battery")
                || low.contains("launcher") || low.contains("screenshot")) {
            return false;
        }
        return mediaWord(low);
    }

    private static boolean mediaWord(String blob) {
        return blob.contains("media") || blob.contains("music") || blob.contains("player")
                || blob.contains("audioseed") || blob.contains("playback") || blob.contains("audio")
                || blob.contains("song") || blob.contains("spotify") || blob.contains("soundcloud");
    }

    private static boolean capsuleWord(String blob) {
        if (blob.contains("pantanal") && !blob.contains("capsule") && !blob.contains("seed") && !blob.contains("fluid")) {
            return false;
        }
        return blob.contains("seedling") || blob.contains("capsule") || blob.contains("fluidcloud")
                || blob.contains("seeding") || blob.contains("fluid");
    }

    private static boolean foreignWord(String blob) {
        return blob.contains("record") || blob.contains("screenshot") || blob.contains("charge")
                || blob.contains("battery") || blob.contains("timer") || blob.contains("flashlight");
    }

    private static String mediaPackage(Context ctx) {
        if (ctx == null) {
            return "";
        }
        try {
            android.media.session.MediaSessionManager manager =
                    (android.media.session.MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (manager != null) {
                java.util.List<android.media.session.MediaController> list = manager.getActiveSessions(null);
                if (list != null) {
                    for (int i = 0; i < list.size(); i++) {
                        android.media.session.PlaybackState state = list.get(i).getPlaybackState();
                        if (state == null) {
                            continue;
                        }
                        int code = state.getState();
                        if (code != android.media.session.PlaybackState.STATE_PLAYING
                                && code != android.media.session.PlaybackState.STATE_BUFFERING) {
                            continue;
                        }
                        String pkg = list.get(i).getPackageName();
                        if (pkg != null && pkg.length() > 0) {
                            return pkg;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            AudioManager audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (audio == null) {
                return "";
            }
            java.lang.reflect.Method method = AudioManager.class.getMethod("getActivePlaybackConfigurations");
            Object raw = method.invoke(audio);
            if (!(raw instanceof java.util.List)) {
                return "";
            }
            java.util.List<?> list = (java.util.List<?>) raw;
            for (int i = 0; i < list.size(); i++) {
                Object item = list.get(i);
                if (item == null) {
                    continue;
                }
                int state = ((Integer) item.getClass().getMethod("getPlayerState").invoke(item)).intValue();
                if (state != 2) {
                    continue;
                }
                Object pkg = item.getClass().getMethod("getClientPackageName").invoke(item);
                if (pkg instanceof String && ((String) pkg).length() > 0) {
                    return (String) pkg;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    /** Короткий тап и удержание на Oxygen часто сидят в слушателях, а не в performClick. Меняем сами слушатели. */
    private static void rewire(View view) {
        if (view == null || !target(view) || "1".equals(view.getTag(0x51a71071))) {
            return;
        }
        try {
            java.lang.reflect.Field infoField = View.class.getDeclaredField("mListenerInfo");
            infoField.setAccessible(true);
            Object info = infoField.get(view);
            if (info == null) {
                return;
            }
            java.lang.reflect.Field clickField = info.getClass().getDeclaredField("mOnClickListener");
            java.lang.reflect.Field longField = info.getClass().getDeclaredField("mOnLongClickListener");
            clickField.setAccessible(true);
            longField.setAccessible(true);
            final View.OnClickListener click = (View.OnClickListener) clickField.get(info);
            final View.OnLongClickListener hold = (View.OnLongClickListener) longField.get(info);
            if (click == null && hold == null) {
                return;
            }
            view.setTag(0x51a71071, "1");
            if (click != null) {
                clickField.set(info, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (Boolean.TRUE.equals(BUSY.get()) || !"1".equals(LiveFlag.get("cap_music_swap", "0"))) {
                            click.onClick(v);
                            return;
                        }
                        BUSY.set(Boolean.TRUE);
                        try {
                            if (hold != null) {
                                hold.onLongClick(v);
                            } else {
                                v.performLongClick();
                            }
                        } finally {
                            BUSY.set(Boolean.FALSE);
                        }
                    }
                });
            }
            if (hold != null) {
                longField.set(info, new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        if (Boolean.TRUE.equals(BUSY.get()) || !"1".equals(LiveFlag.get("cap_music_swap", "0"))) {
                            return hold.onLongClick(v);
                        }
                        BUSY.set(Boolean.TRUE);
                        try {
                            if (click != null) {
                                click.onClick(v);
                            } else {
                                v.performClick();
                            }
                            return true;
                        } finally {
                            BUSY.set(Boolean.FALSE);
                        }
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean playing(Context ctx) {
        if (ctx == null) {
            return false;
        }
        try {
            AudioManager audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (audio != null && audio.isMusicActive()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        try {
            MediaSessionManager manager = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (manager == null) {
                return false;
            }
            List<MediaController> list = manager.getActiveSessions(null);
            if (list == null) {
                return false;
            }
            for (int i = 0; i < list.size(); i++) {
                PlaybackState state = list.get(i).getPlaybackState();
                if (state == null) {
                    continue;
                }
                int code = state.getState();
                if (code == PlaybackState.STATE_PLAYING || code == PlaybackState.STATE_BUFFERING) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String nameOf(View view) {
        String low = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        String entry = "";
        try {
            if (view.getId() != View.NO_ID) {
                entry = view.getResources().getResourceEntryName(view.getId()).toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        CharSequence desc = view.getContentDescription();
        return low + " " + entry + " " + (desc == null ? "" : desc.toString().toLowerCase(java.util.Locale.ROOT));
    }

    /** Капсула — узкая плашка по центру верхней полосы. Класс Oxygen часто без слова music. */
    private static boolean zone(View view) {
        if (view == null || !"1".equals(LiveFlag.get("cap_music_swap", "0")) || !playing(view.getContext())) {
            return false;
        }
        String blob = nameOf(view);
        if (foreignWord(blob) && !mediaWord(blob)) {
            return false;
        }
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        int w = view.getWidth();
        int h = view.getHeight();
        if (w < 8 || h < 8 || h > dp(view, 200)) {
            return false;
        }
        android.util.DisplayMetrics dm = view.getResources().getDisplayMetrics();
        if (loc[1] > dp(view, 180)) {
            return false;
        }
        int cx = loc[0] + w / 2;
        int mid = dm.widthPixels / 2;
        if (Math.abs(cx - mid) > dm.widthPixels / 4) {
            return false;
        }
        return w < dm.widthPixels * 8 / 10;
    }

    /** Полная ширина полосы: только палец в центре, не весь статус-бар. */
    private static boolean zoneAt(View view, float rawX) {
        if (zone(view)) {
            return true;
        }
        if (view == null || !"1".equals(LiveFlag.get("cap_music_swap", "0")) || !playing(view.getContext())) {
            return false;
        }
        String blob = nameOf(view);
        if (foreignWord(blob) && !mediaWord(blob) && !capsuleWord(blob)) {
            return false;
        }
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        int w = view.getWidth();
        int h = view.getHeight();
        if (w < 8 || h < 8 || h > dp(view, 200)) {
            return false;
        }
        android.util.DisplayMetrics dm = view.getResources().getDisplayMetrics();
        if (loc[1] > dp(view, 180)) {
            return false;
        }
        int mid = dm.widthPixels / 2;
        return Math.abs(rawX - mid) <= dm.widthPixels / 5f;
    }

    private static void hookSend(ClassLoader loader) {
        try {
            Class<?> pi = Class.forName("android.app.PendingIntent", false, loader);
            XposedBridge.hookAllMethods(pi, "send", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!"1".equals(LiveFlag.get("cap_music_swap", "0")) || !stackCapsule()) {
                        return;
                    }
                    Context ctx = appContext();
                    if (ctx == null || !playing(ctx)) {
                        return;
                    }
                    lastZoneTap = android.os.SystemClock.uptimeMillis();
                    String cls = "PendingIntent";
                    StackTraceElement[] stack = Thread.currentThread().getStackTrace();
                    int limit = Math.min(stack.length, 24);
                    for (int i = 0; i < limit; i++) {
                        String name = stack[i].getClassName().toLowerCase(java.util.Locale.ROOT);
                        if (capsuleWord(name) && !foreignWord(name)) {
                            cls = stack[i].getClassName();
                            int dot = cls.lastIndexOf('.');
                            if (dot >= 0 && dot + 1 < cls.length()) {
                                cls = cls.substring(dot + 1);
                            }
                            break;
                        }
                    }
                    gesture(cls);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: капсула PendingIntent " + t.getClass().getSimpleName());
        }
    }

    private static void gesture(String cls) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastGestureLog < 800L) {
            return;
        }
        lastGestureLog = now;
        XposedBridge.log("SettingsPlus: капсула жест " + cls);
    }

    private static boolean freshZone() {
        return android.os.SystemClock.uptimeMillis() - lastZoneTap < 1600L;
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }
}
