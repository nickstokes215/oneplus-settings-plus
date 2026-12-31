package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Две отдельные опции SystemUI.
 * Тикер только в шторке: строка над часами. Статус-бар не трогаем.
 * Трансляция: диалог «Начать» подтверждается сам, если опция включена.
 */
public final class StatusExtras {

    private static final int CHIP = 0x51a71021;
    private static final int ICON = 0x51a71022;
    private static final int LABEL = 0x51a71023;
    private static final int NOTICE = 0x51a71027;
    private static final int SONG = 0x51a71028;
    private static final int NICON = 0x51a71029;
    private static final int NROW = 0x51a7102a;
    private static final int SONG_TEXT = 0x51a7102b;

    private static View chip;
    private static View barChip;
    private static ViewGroup chipHost;
    private static View pushedRow;
    private static String shownPkg = "";
    private static String lastPkg = "";
    private static long lastPkgAt;
    private static String flashPkg = "";
    private static String flashKey = "";
    private static String flashTitle;
    private static Object listener;
    private static boolean loopOn;
    private static boolean panelOpen;
    private static final int TRAFFIC = 0x51a71031;
    private static long placeAt;
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static final int MARGIN = 0x51a71024;
    private static long prefsAt;
    private static String prefsXml = "";
    private static Object xprefs;
    private static long xprefsAt;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            try {
                refresh();
            } catch (Throwable ignored) {
            }
            if (loopOn && chip != null) {
                MAIN.postDelayed(this, 1000L);
            }
        }
    };

    private StatusExtras() {
    }

    public static void install(ClassLoader loader) {
        hookClock(loader, "com.android.systemui.statusbar.policy.Clock");
        hookClock(loader, "com.oplus.systemui.statusbar.policy.Clock");
        hookClock(loader, "com.oplus.systemui.statusbar.widget.Clock");
        hookClock(loader, "com.oplus.systemui.statusbar.widget.StatClock");
        hookClock(loader, "com.oplus.systemui.qs.widget.OplusQSClock");
        hookHeader(loader, "com.android.systemui.qs.QuickStatusBarHeader");
        hookHeader(loader, "com.oplus.systemui.qs.OplusQuickStatusBarHeader");
        hookHeader(loader, "com.oplus.systemui.qs.OplusQSContainerImpl");
        hookHeader(loader, "com.android.systemui.shade.NotificationsQuickSettingsContainer");
        hookNotices(loader);
        hookQs(loader);
        hookDate(loader);
        hookClear(loader);
        hookCast(loader);
        XposedBridge.log("SettingsPlus: тикер и трансляция слушаются");
    }

    private static void hookClock(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof View) {
                            ((View) param.thisObject).post(new Runnable() {
                                @Override
                                public void run() {
                                    place((View) param.thisObject);
                                }
                            });
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            XposedBridge.hookAllMethods(clazz, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof View) {
                            place((View) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookHeader(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof View) {
                            final View view = (View) param.thisObject;
                            view.post(new Runnable() {
                                @Override
                                public void run() {
                                    mount(view);
                                }
                            });
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "onFinishInflate", hook);
            XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", hook);
        } catch (Throwable ignored) {
        }
    }

    /** Статус-бар не трогаем. Тикер только над часами в шторке. */
    private static void place(View clock) {
        if (!(clock.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup parent = (ViewGroup) clock.getParent();
        if (isStatusClock(clock)) {
            strip(parent);
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - placeAt < 200L) {
            return;
        }
        placeAt = now;
        ViewGroup header = findHeader(clock);
        if (header != null) {
            mount(header);
        }
    }

    private static boolean isStatusClock(View clock) {
        float density = density(clock);
        if (clock instanceof TextView) {
            float sp = ((TextView) clock).getTextSize() / density;
            if (sp >= 26f) {
                return false;
            }
            if (sp > 1f) {
                return true;
            }
        }
        View parent = (View) clock.getParent();
        String name = parent.getClass().getName();
        if (name.contains("Collapsed") || name.contains("PhoneStatusBar")
                || name.contains("StatusIcon") || name.contains("StartSide")) {
            return true;
        }
        int parentHeight = parent.getHeight();
        if (parentHeight > 0 && parentHeight < Math.round(70f * density)) {
            return true;
        }
        int clockHeight = clock.getHeight();
        return clockHeight > 0 && clockHeight < Math.round(36f * density);
    }

    private static void strip(ViewGroup parent) {
        View stuck = parent.findViewById(CHIP);
        if (stuck != null && stuck.getParent() == parent) {
            parent.removeView(stuck);
            if (chip == stuck) {
                chip = null;
            }
        }
    }

    private static ViewGroup findHeader(View clock) {
        View node = clock;
        ViewGroup found = null;
        float density = density(clock);
        for (int i = 0; i < 8 && node.getParent() instanceof ViewGroup; i++) {
            ViewGroup group = (ViewGroup) node.getParent();
            String name = group.getClass().getName();
            if (name.contains("Header") || name.contains("QuickStatus") || name.contains("QSContainer")
                    || name.contains("Shade")) {
                return group;
            }
            int height = group.getHeight();
            if (height >= Math.round(80f * density) && height <= Math.round(520f * density)) {
                found = group;
            }
            node = group;
        }
        return found;
    }

    private static void mount(View host) {
        if (!(host instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) host;
        View existing = group.findViewById(CHIP);
        if (existing != null) {
            chip = existing;
            arm();
            return;
        }
        if (chip != null && chip.getParent() != null) {
            return;
        }
        float density = density(host);
        boolean wide = wide(host);
        chip = buildChip(host.getContext(), density, CHIP, 16f, 13f, wide ? 460f : 240f);
        try {
            ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Math.round((wide ? 8f : 16f) * density);
            lp.topMargin = Math.round(6f * density);
            lp.bottomMargin = Math.round(2f * density);
            group.addView(chip, 0, lp);
        } catch (Throwable first) {
            try {
                group.addView(chip, 0);
            } catch (Throwable ignored) {
                chip = null;
                return;
            }
        }
        if (!(group instanceof LinearLayout)
                || ((LinearLayout) group).getOrientation() != LinearLayout.VERTICAL) {
            pushContent(group, Math.round(32f * density));
        }
        arm();
    }

    private static void pushContent(ViewGroup group, int extra) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child.getId() == CHIP) {
                continue;
            }
            if (!(child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
                continue;
            }
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) child.getLayoutParams();
            Object saved = child.getTag(MARGIN);
            int base = saved instanceof Integer ? ((Integer) saved).intValue() : lp.topMargin;
            if (!(saved instanceof Integer)) {
                child.setTag(MARGIN, Integer.valueOf(lp.topMargin));
            }
            if (lp.topMargin != base + extra) {
                lp.topMargin = base + extra;
                child.setLayoutParams(lp);
            }
            break;
        }
    }

    private static void hookNotices(ClassLoader loader) {
        String[] names = new String[] {
                "android.service.notification.NotificationListenerService",
                "com.android.systemui.statusbar.NotificationListener",
                "com.android.systemui.statusbar.notification.NotificationListener",
                "com.oplus.systemui.statusbar.notification.NotificationListener",
                "com.android.systemui.statusbar.notification.collection.NotifCollection"
        };
        String[] methods = new String[] {
                "onNotificationPosted", "addNotification", "postNotification"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], loader);
                for (int m = 0; m < methods.length; m++) {
                    try {
                        XposedBridge.hookAllMethods(clazz, methods[m], new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    note(param.thisObject, param.args);
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        String[] gone = new String[] { "onNotificationRemoved", "removeNotification" };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], loader);
                for (int m = 0; m < gone.length; m++) {
                    try {
                        XposedBridge.hookAllMethods(clazz, gone[m], new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    gone(param.args);
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void note(Object host, Object[] args) {
        if (host != null) {
            try {
                host.getClass().getMethod("getActiveNotifications");
                listener = host;
            } catch (Throwable ignored) {
            }
        }
        if (args == null || !"1".equals(flag("ticker_app", "0"))) {
            return;
        }
        android.service.notification.StatusBarNotification sbn = null;
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof android.service.notification.StatusBarNotification) {
                sbn = (android.service.notification.StatusBarNotification) arg;
                break;
            }
            if (arg == null) {
                continue;
            }
            try {
                Object got = XposedHelpers.callMethod(arg, "getSbn");
                if (got instanceof android.service.notification.StatusBarNotification) {
                    sbn = (android.service.notification.StatusBarNotification) got;
                    break;
                }
            } catch (Throwable ignored) {
            }
        }
        if (sbn == null) {
            return;
        }
        android.app.Notification notification = sbn.getNotification();
        if (notification == null || isMedia(notification)) {
            return;
        }
        if ((notification.flags & android.app.Notification.FLAG_FOREGROUND_SERVICE) != 0) {
            return;
        }
        CharSequence title = notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE);
        if (title == null || title.length() == 0) {
            title = notification.tickerText;
        }
        if (title == null || title.length() == 0) {
            title = notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT);
        }
        if (title == null || title.length() == 0) {
            return;
        }
        flashPkg = sbn.getPackageName();
        flashKey = sbn.getKey();
        flashTitle = title.toString();
        MAIN.post(TICK);
    }

    private static void gone(Object[] args) {
        if (args == null || flashKey == null || flashKey.length() == 0) {
            return;
        }
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (!(arg instanceof android.service.notification.StatusBarNotification)) {
                continue;
            }
            android.service.notification.StatusBarNotification sbn =
                    (android.service.notification.StatusBarNotification) arg;
            if (flashKey.equals(sbn.getKey())) {
                flashTitle = null;
                flashPkg = "";
                flashKey = "";
                MAIN.post(TICK);
                return;
            }
        }
    }

    private static boolean alive(String key) {
        if (listener == null || key == null || key.length() == 0) {
            return true;
        }
        try {
            Object got = XposedHelpers.callMethod(listener, "getActiveNotifications");
            if (!(got instanceof android.service.notification.StatusBarNotification[])) {
                return true;
            }
            android.service.notification.StatusBarNotification[] all =
                    (android.service.notification.StatusBarNotification[]) got;
            for (int i = 0; i < all.length; i++) {
                if (all[i] != null && key.equals(all[i].getKey())) {
                    return true;
                }
            }
            return false;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean isMedia(android.app.Notification notification) {
        if (android.app.Notification.CATEGORY_TRANSPORT.equals(notification.category)) {
            return true;
        }
        if (notification.extras != null
                && notification.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION)) {
            return true;
        }
        if (notification.extras == null) {
            return false;
        }
        String template = notification.extras.getString(android.app.Notification.EXTRA_TEMPLATE);
        return template != null && template.contains("Media");
    }

    private static String playing(Context context) {
        Tr.attach(context);
        try {
            Object service = context.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (!(service instanceof android.media.session.MediaSessionManager)) {
                return null;
            }
            android.media.session.MediaSessionManager manager =
                    (android.media.session.MediaSessionManager) service;
            java.util.List<android.media.session.MediaController> list = null;
            ComponentName[] listeners = new ComponentName[] {
                    new ComponentName("com.android.systemui",
                            "com.android.systemui.statusbar.NotificationListener"),
                    new ComponentName("com.android.systemui",
                            "com.android.systemui.statusbar.notification.NotificationListener"),
                    null
            };
            for (int i = 0; i < listeners.length; i++) {
                try {
                    list = manager.getActiveSessions(listeners[i]);
                    if (list != null && !list.isEmpty()) {
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (list == null) {
                return null;
            }
            for (int i = 0; i < list.size(); i++) {
                android.media.session.MediaController controller = list.get(i);
                android.media.session.PlaybackState state = controller.getPlaybackState();
                if (state == null) {
                    continue;
                }
                int code = state.getState();
                if (code != android.media.session.PlaybackState.STATE_PLAYING
                        && code != android.media.session.PlaybackState.STATE_BUFFERING) {
                    continue;
                }
                android.media.MediaMetadata meta = controller.getMetadata();
                if (meta == null) {
                    continue;
                }
                CharSequence title = meta.getText(android.media.MediaMetadata.METADATA_KEY_TITLE);
                if (title == null || title.length() == 0) {
                    continue;
                }
                String line = title.toString();
                CharSequence artist = meta.getText(android.media.MediaMetadata.METADATA_KEY_ARTIST);
                if (artist == null || artist.length() == 0) {
                    artist = meta.getText(android.media.MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
                }
                if (artist != null && artist.length() > 0 && !line.equals(artist.toString())) {
                    line = line + " | " + artist.toString();
                }
                return line;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static LinearLayout buildChip(Context context, float density, int id, float iconDp, float textSp, float maxDp) {
        Tr.attach(context);
        LinearLayout box = new LinearLayout(context);
        box.setId(id);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setVisibility(View.GONE);
        box.setPadding(Math.round((widePad(context) ? 28f : 22f) * density), 3, Math.round(8f * density), 0);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(context);
        icon.setId(ICON);
        int size = Math.round(iconDp * density);
        row.addView(icon, new LinearLayout.LayoutParams(size, size));
        TextView label = new TextView(context);
        label.setId(LABEL);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setTextColor(Color.WHITE);
        label.setShadowLayer(3f, 0f, 1f, 0xCC000000);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSp * density);
        label.setMaxWidth(Math.round(maxDp * density));
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.leftMargin = Math.round(6f * density);
        row.addView(label, textLp);
        row.setPadding(0, 0, 0, 0);
        box.addView(row);
        LinearLayout noticeRow = new LinearLayout(context);
        noticeRow.setId(NROW);
        noticeRow.setOrientation(LinearLayout.HORIZONTAL);
        noticeRow.setGravity(Gravity.CENTER_VERTICAL);
        noticeRow.setVisibility(View.GONE);
        ImageView noticeIcon = new ImageView(context);
        noticeIcon.setId(NICON);
        int small = Math.round(14f * density);
        noticeRow.addView(noticeIcon, new LinearLayout.LayoutParams(small, small));
        TextView notice = new TextView(context);
        notice.setId(NOTICE);
        notice.setSingleLine(true);
        notice.setEllipsize(TextUtils.TruncateAt.END);
        notice.setTextColor(0xE6FFFFFF);
        notice.setTextSize(TypedValue.COMPLEX_UNIT_PX, 12f * density);
        notice.setMaxWidth(Math.round(maxDp * density));
        LinearLayout.LayoutParams noticeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noticeLp.leftMargin = Math.round(6f * density);
        noticeRow.addView(notice, noticeLp);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = Math.round(2f * density);
        box.addView(noticeRow, rowLp);
        LinearLayout songRow = new LinearLayout(context);
        songRow.setId(SONG);
        songRow.setOrientation(LinearLayout.HORIZONTAL);
        songRow.setGravity(Gravity.CENTER_VERTICAL);
        songRow.setVisibility(View.GONE);
        ImageView badge = new ImageView(context);
        badge.setImageDrawable(new NoteMark());
        int frame = Math.round(14f * density);
        songRow.addView(badge, new LinearLayout.LayoutParams(frame, frame));
        TextView song = new TextView(context);
        song.setId(SONG_TEXT);
        song.setSingleLine(true);
        song.setEllipsize(TextUtils.TruncateAt.END);
        song.setTextColor(0xE6FFFFFF);
        song.setTextSize(TypedValue.COMPLEX_UNIT_PX, 12f * density);
        song.setMaxWidth(Math.round(maxDp * density));
        LinearLayout.LayoutParams songTextLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        songTextLp.leftMargin = Math.round(6f * density);
        songRow.addView(song, songTextLp);
        LinearLayout.LayoutParams songLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        songLp.topMargin = Math.round(2f * density);
        box.addView(songRow, songLp);
        return box;
    }

    private static float density(View view) {
        float density = view.getResources().getDisplayMetrics().density;
        return density <= 0f ? 3f : density;
    }

    private static void arm() {
        if (loopOn) {
            return;
        }
        loopOn = true;
        MAIN.removeCallbacks(TICK);
        MAIN.post(TICK);
    }

    private static void refresh() {
        if (chip == null) {
            loopOn = false;
            return;
        }
        if (!chip.isAttachedToWindow()) {
            chip = null;
            loopOn = false;
            shownPkg = "";
            return;
        }
        View host = chip.getParent() instanceof View ? (View) chip.getParent() : chip;
        if (!host.isShown()) {
            return;
        }
        if (!"1".equals(flag("ticker_app", "0"))) {
            hide(chip);
            shownPkg = "";
            tune(chip);
            return;
        }
        Context context = chip.getContext();
        if (locked(context)) {
            hide(chip);
            return;
        }
        if (flashTitle != null && !alive(flashKey)) {
            flashTitle = null;
            flashPkg = "";
            flashKey = "";
        }
        boolean notesOn = "1".equals(flag("ticker_note", "0"));
        boolean musicOn = "1".equals(flag("ticker_music", "0"));
        boolean showNote = notesOn && flashTitle != null && flashTitle.length() > 0;
        String song = musicOn ? playing(context) : null;
        boolean showSong = song != null && song.length() > 0;
        tune(chip);
        if (showNote && showSong && !panelOpen) {
            showSong = false;
        }
        View noticeRow = chip.findViewById(NROW);
        TextView notice = chip.findViewById(NOTICE);
        ImageView noticeIcon = chip.findViewById(NICON);
        if (noticeRow != null && notice != null) {
            if (showNote) {
                notice.setText(flashTitle);
                if (noticeIcon != null && flashPkg.length() > 0) {
                    try {
                        android.content.pm.PackageManager pm = context.getPackageManager();
                        noticeIcon.setImageDrawable(pm.getApplicationIcon(flashPkg));
                    } catch (Throwable ignored) {
                        noticeIcon.setImageDrawable(null);
                    }
                }
                noticeRow.setVisibility(View.VISIBLE);
            } else {
                noticeRow.setVisibility(View.GONE);
            }
        }
        View songRow = chip.findViewById(SONG);
        TextView songText = chip.findViewById(SONG_TEXT);
        if (songRow != null && songText != null) {
            if (showSong) {
                songText.setText(song);
                songRow.setVisibility(View.VISIBLE);
            } else {
                songRow.setVisibility(View.GONE);
            }
        }
        String pkg = foreground(context);
        if (pkg == null) {
            hide(chip);
            shownPkg = "";
            return;
        }
        if (!pkg.equals(shownPkg)) {
            shownPkg = pkg;
            try {
                PackageManager pm = context.getPackageManager();
                ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                CharSequence name = launcherLabel(pkg, info.loadLabel(pm));
                fill(chip, name, info.loadIcon(pm));
            } catch (Throwable t) {
                hide(chip);
                return;
            }
        }
        chip.setVisibility(View.VISIBLE);
        fitBelow();
    }

    private static void hookQs(ClassLoader loader) {
        String[] names = new String[] {
                "com.android.systemui.shade.QuickSettingsControllerImpl",
                "com.oplus.systemui.shade.OplusQuickSettingsControllerImpl",
                "com.android.systemui.shade.NotificationPanelViewController",
                "com.oplus.systemui.shade.OplusNotificationPanelViewController",
                "com.android.systemui.statusbar.phone.NotificationPanelViewController"
        };
        String[] methods = new String[] {
                "setExpansion", "setQsExpansion", "updateExpansion", "onQsExpansionChanged"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], loader);
                for (int m = 0; m < methods.length; m++) {
                    try {
                        XposedBridge.hookAllMethods(clazz, methods[m], new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                readExpansion(param);
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void readExpansion(XC_MethodHook.MethodHookParam param) {
    }

    private static void hookDate(ClassLoader loader) {
        String[] names = new String[] {
                "com.android.systemui.statusbar.policy.DateView",
                "com.oplus.systemui.statusbar.policy.DateView",
                "com.oplus.systemui.qs.OplusQSDateView",
                "com.oplus.systemui.qs.OplusHeaderDateView"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], loader);
                XposedBridge.hookAllMethods(clazz, "updateClock", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (param.thisObject instanceof TextView) {
                                writeFullDate((TextView) param.thisObject);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static void expandDate(View from) {
        tune(from);
    }

    private static void tune(View from) {
        panelOpen = false;
        if (from == null) {
            return;
        }
        View root = from.getRootView();
        if (root == null) {
            return;
        }
        walkHeader(root, 0, new int[] {0});
    }

    private static void walkHeader(View node, int depth, int[] seen) {
        if (node == null || depth > 16 || seen[0] > 260) {
            return;
        }
        seen[0] = seen[0] + 1;
        if (node instanceof TextView && !insideChip(node)) {
            TextView text = (TextView) node;
            CharSequence raw = text.getText();
            String value = raw == null ? "" : raw.toString().trim();
            writeFullDate(text);
            if (paintTraffic(text, value)) {
                panelOpen = true;
            }
        }
        if (!(node instanceof ViewGroup) || !node.isShown()) {
            return;
        }
        ViewGroup group = (ViewGroup) node;
        int count = Math.min(group.getChildCount(), 14);
        for (int i = 0; i < count; i++) {
            walkHeader(group.getChildAt(i), depth + 1, seen);
        }
    }

    private static boolean insideChip(View view) {
        View node = view;
        while (node != null) {
            if (node.getId() == CHIP) {
                return true;
            }
            if (!(node.getParent() instanceof View)) {
                return false;
            }
            node = (View) node.getParent();
        }
        return false;
    }

    private static boolean wide(View view) {
        android.content.res.Configuration configuration = view.getResources().getConfiguration();
        return configuration.screenWidthDp >= 600 && configuration.screenHeightDp >= 500;
    }

    private static boolean widePad(Context context) {
        Tr.attach(context);
        android.content.res.Configuration configuration = context.getResources().getConfiguration();
        return configuration.screenWidthDp >= 600 && configuration.screenHeightDp >= 500;
    }

    private static boolean paintTraffic(TextView view, String value) {
        boolean hide = "hide".equals(flag("traffic_mode", "off"));
        boolean known = Integer.valueOf(1).equals(view.getTag(TRAFFIC));
        boolean traffic = value.length() >= 4 && looksTraffic(value);
        if (hide) {
            if (!traffic && !known) {
                return false;
            }
            view.setTag(TRAFFIC, Integer.valueOf(1));
            if (view.getVisibility() != View.GONE) {
                view.setVisibility(View.GONE);
            }
            return false;
        }
        if (known && view.getVisibility() != View.VISIBLE) {
            view.setVisibility(View.VISIBLE);
        }
        if (!view.isShown() || !traffic) {
            return false;
        }
        int[] point = new int[2];
        view.getLocationOnScreen(point);
        int width = view.getResources().getDisplayMetrics().widthPixels;
        int height = view.getResources().getDisplayMetrics().heightPixels;
        boolean wide = wide(view);
        boolean onPanel = wide
                ? point[0] > width * 0.42f && point[1] > 0 && point[1] < height * 0.55f
                : point[0] > width * 0.28f && point[1] > 0 && point[1] < height * 0.42f;
        if (!onPanel) {
            return false;
        }
        String mode = flag("traffic_mode", "off");
        if ("off".equals(mode)) {
            return true;
        }
        String[] parts = splitTraffic(value);
        String day = flag("traffic_day", Tr.t("Трафик. Сегодня: "));
        String month = flag("traffic_month", Tr.t("В этом месяце: "));
        String built;
        if ("day".equals(mode)) {
            built = parts[0] == null ? value : day + parts[0];
        } else if ("month".equals(mode)) {
            built = parts[1] == null ? value : month + parts[1];
        } else if ("lines".equals(mode)) {
            if (parts[0] == null && parts[1] == null) {
                return true;
            }
            String first = parts[0] == null ? "" : day + parts[0];
            String second = parts[1] == null ? "" : month + parts[1];
            built = second.length() == 0 ? first : first.length() == 0 ? second : first + "\n" + second;
            view.setSingleLine(false);
            view.setMaxLines(2);
            view.setEllipsize(null);
            view.setHorizontallyScrolling(false);
            view.setMaxWidth(Math.round((wide(view) ? 360f : 210f) * density(view)));
        } else {
            if (parts[0] == null && parts[1] == null) {
                return true;
            }
            String first = parts[0] == null ? "" : day + parts[0];
            String second = parts[1] == null ? "" : month + parts[1];
            built = second.length() == 0 ? first : first.length() == 0 ? second : first + "   " + second;
            view.setSingleLine(true);
            view.setMaxLines(1);
            view.setEllipsize(TextUtils.TruncateAt.END);
        }
        if (!built.contentEquals(view.getText())) {
            view.setText(built);
        }
        return true;
    }

    private static boolean looksTraffic(String value) {
        String lower = value.toLowerCase(java.util.Locale.US);
        if (lower.contains("/s") || lower.contains("/с") || lower.contains("kb/s") || lower.contains("кб/с")) {
            return false;
        }
        boolean unit = lower.contains("мб") || lower.contains("гб") || lower.contains("кб")
                || lower.contains("тб") || lower.contains("mb") || lower.contains("gb")
                || lower.contains("kb") || lower.contains("tb");
        if (!unit) {
            return false;
        }
        if (lower.contains("траф") || lower.contains("сегодня") || lower.contains("месяц")
                || lower.contains("traffic") || lower.contains("data") || lower.contains("использова")) {
            return true;
        }
        int amounts = 0;
        int at = 0;
        while (at >= 0 && amounts < 2) {
            int next = indexUnit(lower, at);
            if (next < 0) {
                break;
            }
            amounts = amounts + 1;
            at = next + 2;
        }
        return amounts >= 2;
    }

    private static int indexUnit(String lower, int from) {
        String[] units = new String[] {"мб", "гб", "кб", "тб", "mb", "gb", "kb", "tb"};
        int best = -1;
        for (int i = 0; i < units.length; i++) {
            int at = lower.indexOf(units[i], from);
            if (at >= 0 && (best < 0 || at < best)) {
                best = at;
            }
        }
        return best;
    }

    private static String[] splitTraffic(String raw) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                "(\\d+(?:[\\s\\u00A0]\\d{3})*(?:[.,]\\d+)?)\\s*(кб|мб|гб|тб|kb|mb|gb|tb)",
                java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE)
                .matcher(raw);
        java.util.ArrayList<String> hits = new java.util.ArrayList<String>();
        while (matcher.find() && hits.size() < 4) {
            hits.add(matcher.group(1).replace('\u00A0', ' ').trim() + " " + matcher.group(2));
        }
        String lower = raw.toLowerCase(java.util.Locale.US);
        int dayAt = lower.indexOf("сегодня");
        if (dayAt < 0) {
            dayAt = lower.indexOf("today");
        }
        int monthAt = lower.indexOf("месяц");
        if (monthAt < 0) {
            monthAt = lower.indexOf("month");
        }
        String today = null;
        String month = null;
        if (hits.size() >= 2) {
            if (monthAt >= 0 && dayAt >= 0 && monthAt < dayAt) {
                month = hits.get(0);
                today = hits.get(1);
            } else {
                today = hits.get(0);
                month = hits.get(1);
            }
        } else if (hits.size() == 1) {
            if (monthAt >= 0 && dayAt < 0) {
                month = hits.get(0);
            } else {
                today = hits.get(0);
            }
        }
        return new String[] {today, month};
    }

    private static void writeFullDate(TextView view) {
        if (!"1".equals(flag("shade_date", "0"))) {
            return;
        }
        CharSequence text = view.getText();
        boolean ours = Integer.valueOf(1).equals(view.getTag(DATE_MARK));
        if (!ours && !isShortDate(text)) {
            return;
        }
        String full = formatDate();
        if (full == null || full.length() == 0 || (text != null && full.contentEquals(text))) {
            return;
        }
        view.setTag(DATE_MARK, Integer.valueOf(1));
        view.setEllipsize(null);
        view.setSingleLine(true);
        float fraction = wide(view) ? 0.42f : 0.72f;
        view.setMaxWidth(Math.round(view.getResources().getDisplayMetrics().widthPixels * fraction));
        view.setText(full);
    }

    private static final int DATE_MARK = 0x51a71032;

    private static String formatDate() {
        String pattern = flag("shade_date_pat", "EEEE, d MMMM");
        if (pattern == null || pattern.trim().length() == 0) {
            pattern = "EEEE, d MMMM";
        }
        try {
            return new java.text.SimpleDateFormat(pattern.trim(), java.util.Locale.getDefault())
                    .format(new java.util.Date());
        } catch (Throwable ignored) {
            try {
                return new java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.getDefault())
                        .format(new java.util.Date());
            } catch (Throwable again) {
                return null;
            }
        }
    }

    private static boolean isShortDate(CharSequence text) {
        if (text == null) {
            return false;
        }
        String value = text.toString().trim();
        if (value.length() < 6 || value.length() > 22) {
            return false;
        }
        return value.matches("(?iu)[\\p{L}]{2,4},\\s*\\d{1,2}\\s+[\\p{L}]{2,5}\\.?");
    }

    private static void fitBelow() {
        if (chip == null || !(chip.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) chip.getParent();
        if (group instanceof LinearLayout
                && ((LinearLayout) group).getOrientation() == LinearLayout.VERTICAL) {
            return;
        }
        chip.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int height = chip.getMeasuredHeight();
        if (height <= 0) {
            return;
        }
        pushContent(group, height + Math.round(4f * density(chip)));
    }

    private static boolean qsExpanded(View from) {
        return panelOpen;
    }

    private static boolean findQs(View node, int depth, int[] seen) {
        return false;
    }

    private static boolean qsPanel(View node) {
        return false;
    }

    private static String foreground(Context context) {
        Tr.attach(context);
        ComponentName top = top(context);
        if (top != null && !skip(top.getPackageName())) {
            lastPkg = top.getPackageName();
            lastPkgAt = SystemClock.uptimeMillis();
            return lastPkg;
        }
        if (lastPkg.length() > 0 && SystemClock.uptimeMillis() - lastPkgAt < 20000L) {
            return lastPkg;
        }
        return null;
    }

    private static void fill(View row, CharSequence name, Drawable drawable) {
        if (!(row instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) row;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            int childId = child.getId();
            if (childId == NOTICE || childId == SONG || childId == NROW
                    || childId == SONG_TEXT || childId == NICON) {
                continue;
            }
            if (child instanceof ImageView) {
                ((ImageView) child).setImageDrawable(drawable);
            } else if (child instanceof TextView) {
                ((TextView) child).setText(name == null ? "" : name.toString());
            } else if (child instanceof ViewGroup) {
                fill(child, name, drawable);
            }
        }
    }

    /** Светлая нота без эмодзи: чёрная картинка в белом квадрате выглядела чужой. */
    private static final class NoteMark extends Drawable {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        NoteMark() {
            paint.setColor(Color.WHITE);
            paint.setStyle(android.graphics.Paint.Style.FILL);
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect bounds = getBounds();
            float side = Math.min(bounds.width(), bounds.height());
            if (side <= 0f) {
                return;
            }
            float unit = side / 24f;
            android.graphics.Path path = new android.graphics.Path();
            path.moveTo(12f * unit, 3f * unit);
            path.lineTo(12f * unit, 13.55f * unit);
            path.cubicTo(11.41f * unit, 13.21f * unit, 10.73f * unit, 13f * unit, 10f * unit, 13f * unit);
            path.cubicTo(7.79f * unit, 13f * unit, 6f * unit, 14.79f * unit, 6f * unit, 17f * unit);
            path.cubicTo(6f * unit, 19.21f * unit, 7.79f * unit, 21f * unit, 10f * unit, 21f * unit);
            path.cubicTo(12.21f * unit, 21f * unit, 14f * unit, 19.21f * unit, 14f * unit, 17f * unit);
            path.lineTo(14f * unit, 7f * unit);
            path.lineTo(18f * unit, 7f * unit);
            path.lineTo(18f * unit, 3f * unit);
            path.close();
            canvas.save();
            canvas.translate(bounds.left + (bounds.width() - side) / 2f, bounds.top + (bounds.height() - side) / 2f);
            canvas.drawPath(path, paint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter filter) {
            paint.setColorFilter(filter);
        }

        @Override
        public int getIntrinsicWidth() {
            return 64;
        }

        @Override
        public int getIntrinsicHeight() {
            return 64;
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    private static void hide(View row) {
        if (row != null) {
            row.setVisibility(View.GONE);
        }
    }

    private static void restoreClock() {
        View row = pushedRow;
        if (row == null) {
            return;
        }
        Object saved = row.getTag(MARGIN);
        if (!(saved instanceof Integer)) {
            return;
        }
        int base = ((Integer) saved).intValue();
        if (row.getPaddingTop() != base) {
            row.setPadding(row.getPaddingLeft(), base, row.getPaddingRight(), row.getPaddingBottom());
        }
    }

    private static boolean locked(Context context) {
        Tr.attach(context);
        try {
            KeyguardManager manager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return manager != null && manager.isKeyguardLocked();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean skip(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return true;
        }
        return pkg.equals("com.android.systemui");
    }

    private static CharSequence launcherLabel(String pkg, CharSequence label) {
        String name = label == null ? "" : label.toString().trim();
        if (!systemLauncher(pkg)) {
            return name;
        }
        if (name.length() == 0 || "launcher".equalsIgnoreCase(name) || "лаунчер".equalsIgnoreCase(name)) {
            return "System Launcher";
        }
        return name;
    }

    private static boolean systemLauncher(String pkg) {
        return "com.android.launcher".equals(pkg)
                || "com.oplus.launcher".equals(pkg)
                || "com.android.launcher3".equals(pkg);
    }

    private static void hookClear(ClassLoader loader) {
        String[] names = new String[] {
                "com.android.systemui.statusbar.notification.footer.ui.view.FooterView",
                "com.android.systemui.statusbar.notification.row.FooterView",
                "com.android.systemui.statusbar.notification.row.StackScrollerDecorView",
                "com.oplus.systemui.statusbar.notification.footer.ui.view.OplusFooterView",
                "com.oplus.systemui.statusbar.notification.footer.FooterView"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], loader);
                String[] hooks = new String[] {
                        "setClearAllButtonVisible", "setSecondaryVisible", "setClearAllButtonClickListener"
                };
                for (int m = 0; m < hooks.length; m++) {
                    final boolean click = "setClearAllButtonClickListener".equals(hooks[m]);
                    try {
                        XposedBridge.hookAllMethods(clazz, hooks[m], new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (param.args == null || param.args.length == 0) {
                                    return;
                                }
                                if (click) {
                                    if (param.args[0] == null) {
                                        param.setResult(null);
                                    }
                                    return;
                                }
                                if (param.args[0] instanceof Boolean) {
                                    param.args[0] = Boolean.TRUE;
                                }
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static ComponentName top(Context context) {
        Tr.attach(context);
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) {
                return null;
            }
            java.util.List<ActivityManager.RunningTaskInfo> tasks = manager.getRunningTasks(1);
            if (tasks != null && !tasks.isEmpty() && tasks.get(0) != null) {
                return tasks.get(0).topActivity;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> atm = Class.forName("android.app.ActivityTaskManager");
            Object service = atm.getMethod("getService").invoke(null);
            Object info = service.getClass().getMethod("getFocusedRootTaskInfo").invoke(service);
            if (info == null) {
                return null;
            }
            Object value = info.getClass().getField("topActivity").get(info);
            if (value instanceof ComponentName) {
                return (ComponentName) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Диалог согласия на показ экрана. На Android 15 кнопка «Начать» сама уже не нажимается. */
    private static void hookCast(ClassLoader loader) {
        try {
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof Activity)) {
                            return;
                        }
                        Activity activity = (Activity) param.thisObject;
                        String name = activity.getClass().getName();
                        if (name.indexOf("MediaProjection") < 0
                                && name.indexOf("ScreenRecord") < 0
                                && name.indexOf("ScreenShare") < 0
                                && name.indexOf("CastPermission") < 0) {
                            return;
                        }
                        if (!"1".equals(flag("cast_auto", "0"))) {
                            return;
                        }
                        activity.getWindow().getDecorView().postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                accept(activity);
                            }
                        }, 350L);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: трансляция не хукается");
        }
    }

    private static void accept(Activity activity) {
        Tr.attach(activity);
        try {
            if (activity.isFinishing()) {
                return;
            }
            if (!"1".equals(flag("cast_auto", "0"))) {
                return;
            }
            if (grant(activity)) {
                return;
            }
            View root = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (root == null) {
                return;
            }
            clickMatch(root, true);
            root.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        clickMatch(root, false);
                    } catch (Throwable ignored) {
                    }
                }
            }, 220L);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: трансляция не подтвердилась");
        }
    }

    /** ENTIRE_SCREEN в Android 14/15 равен 1. Выдаём весь экран, не одно приложение. */
    private static boolean grant(Activity activity) {
        Tr.attach(activity);
        Class<?> type = activity.getClass();
        while (type != null && type != Object.class) {
            Method[] methods;
            try {
                methods = type.getDeclaredMethods();
            } catch (Throwable t) {
                type = type.getSuperclass();
                continue;
            }
            for (int i = 0; i < methods.length; i++) {
                Method method = methods[i];
                if (!"grantMediaProjectionPermission".equals(method.getName())) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 0 || params[0] != int.class) {
                    continue;
                }
                try {
                    Object[] args = new Object[params.length];
                    args[0] = Integer.valueOf(1);
                    for (int p = 1; p < params.length; p++) {
                        if (params[p] == boolean.class) {
                            args[p] = Boolean.FALSE;
                        } else if (params[p] == int.class) {
                            args[p] = Integer.valueOf(0);
                        } else {
                            args[p] = null;
                        }
                    }
                    method.setAccessible(true);
                    method.invoke(activity, args);
                    XposedBridge.log("SettingsPlus: трансляция всего экрана выдана");
                    return true;
                } catch (Throwable t) {
                    XposedBridge.log("SettingsPlus: выдача трансляции не прошла, жму кнопку");
                }
            }
            type = type.getSuperclass();
        }
        return false;
    }

    private static void clickMatch(View view, boolean entire) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && hit(text.toString(), entire)) {
                press(view);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child != null) {
                    clickMatch(child, entire);
                }
            }
        }
    }

    private static boolean hit(String raw, boolean entire) {
        String text = raw.toLowerCase().trim();
        if (text.length() == 0 || text.length() > 36) {
            return false;
        }
        if (entire) {
            return text.contains("весь экран")
                    || text.contains("полный экран")
                    || text.contains("entire screen")
                    || text.contains("full screen");
        }
        if (text.contains("отмена") || text.contains("cancel") || text.contains("одно приложение")
                || text.contains("single app")) {
            return false;
        }
        return text.contains("начать")
                || text.contains("start")
                || text.contains("продолж")
                || text.contains("share")
                || text.contains("поделиться")
                || text.contains("разрешить")
                || text.contains("allow");
    }

    private static void press(View view) {
        View target = view;
        for (int i = 0; i < 5 && target != null && !target.isClickable(); i++) {
            if (!(target.getParent() instanceof View)) {
                break;
            }
            target = (View) target.getParent();
        }
        if (target != null && target.isShown()) {
            target.performClick();
        }
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        String fromXposed = xposedFlag(key);
        if (fromXposed != null) {
            return fromXposed;
        }
        String xml = prefs();
        if (xml == null || xml.length() == 0) {
            return fallback;
        }
        String needle = "name=\"" + key + "\">";
        int at = xml.indexOf(needle);
        if (at < 0) {
            return fallback;
        }
        int start = at + needle.length();
        int end = xml.indexOf('<', start);
        if (end <= start) {
            return fallback;
        }
        return xml.substring(start, end).trim();
    }

    private static String xposedFlag(String key) {
        try {
            long now = SystemClock.uptimeMillis();
            if (xprefs == null || now - xprefsAt > 500L) {
                xprefsAt = now;
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                Object prefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("reload").invoke(prefs);
                } catch (Throwable ignored) {
                }
                xprefs = prefs;
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String prefs() {
        long now = SystemClock.uptimeMillis();
        if (now - prefsAt < 800L && prefsXml != null) {
            return prefsXml;
        }
        prefsAt = now;
        String[] paths = {
                "/data/user/0/ru.nickstokes215.settings1plus/shared_prefs/targets.xml",
                "/data/data/ru.nickstokes215.settings1plus/shared_prefs/targets.xml"
        };
        for (int i = 0; i < paths.length; i++) {
            String text = read(paths[i]);
            if (text != null) {
                prefsXml = text;
                return text;
            }
        }
        prefsXml = "";
        return "";
    }

    private static String read(String path) {
        FileInputStream in = null;
        try {
            File file = new File(path);
            if (!file.isFile() || file.length() > 200000L) {
                return null;
            }
            in = new FileInputStream(file);
            byte[] data = new byte[(int) file.length()];
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
            return new String(data, 0, off, "UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
