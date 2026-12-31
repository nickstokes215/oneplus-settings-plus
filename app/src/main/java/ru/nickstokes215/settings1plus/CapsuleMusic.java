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
                    swap(param, true);
                }
            });
            XposedBridge.hookAllMethods(View.class, "performLongClick", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    swap(param, false);
                }
            });
            XposedBridge.log("SettingsPlus: капсула музыки слушается");
        } catch (Throwable t) {
            hooked = false;
            XposedBridge.log("SettingsPlus: хук упал CapsuleMusic " + t);
        }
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
        View cur = view;
        for (int depth = 0; depth < 7 && cur != null; depth++) {
            String blob = nameOf(cur);
            boolean media = blob.contains("media") || blob.contains("music") || blob.contains("player")
                    || blob.contains("audioseed");
            boolean capsule = blob.contains("seedling") || blob.contains("capsule") || blob.contains("fluid")
                    || blob.contains("livealert") || blob.contains("seeding");
            if (media || (capsule && cur.getWidth() >= dp(cur, 72))) {
                return true;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return false;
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

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }
}
