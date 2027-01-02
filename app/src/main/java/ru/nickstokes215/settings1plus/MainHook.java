/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  android.app.Activity
 *  android.content.ContentProvider
 *  android.content.Context
 *  android.content.ContextWrapper
 *  android.content.Intent
 *  android.content.pm.ActivityInfo
 *  android.content.pm.PackageManager
 *  android.content.pm.ResolveInfo
 *  android.database.Cursor
 *  android.database.MatrixCursor
 *  android.database.MergeCursor
 *  android.graphics.Bitmap
 *  android.graphics.Bitmap$Config
 *  android.graphics.BitmapFactory
 *  android.graphics.BitmapFactory$Options
 *  android.graphics.Canvas
 *  android.graphics.Color
 *  android.graphics.ColorFilter
 *  android.graphics.Paint
 *  android.graphics.PorterDuff$Mode
 *  android.graphics.PorterDuffColorFilter
 *  android.graphics.drawable.BitmapDrawable
 *  android.graphics.drawable.Drawable
 *  android.net.Uri
 *  android.os.Bundle
 *  android.os.Handler
 *  android.os.Looper
 *  android.view.View
 *  android.view.ViewGroup
 *  android.view.ViewGroup$LayoutParams
 *  android.view.ViewGroup$MarginLayoutParams
 *  android.widget.ImageView
 *  android.widget.ImageView$ScaleType
 *  android.widget.TextView
 *  android.widget.Toast
 *  de.robv.android.xposed.IXposedHookLoadPackage
 *  de.robv.android.xposed.IXposedHookZygoteInit
 *  de.robv.android.xposed.IXposedHookZygoteInit$StartupParam
 *  de.robv.android.xposed.XC_MethodHook
 *  de.robv.android.xposed.XC_MethodHook$MethodHookParam
 *  de.robv.android.xposed.XposedBridge
 *  de.robv.android.xposed.XposedHelpers
 *  de.robv.android.xposed.callbacks.XC_LoadPackage$LoadPackageParam
 */
package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.ContentProvider;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.MergeCursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import ru.nickstokes215.settings1plus.HomeOrder;
import ru.nickstokes215.settings1plus.IconPack;
import ru.nickstokes215.settings1plus.UserApps;

public class MainHook
implements IXposedHookLoadPackage,
IXposedHookZygoteInit {
    private static final String TAG = "SettingsPlus";
    private static final Entry[] ENTRIES = new Entry[]{new Entry("developer", "\u041f\u0430\u0440\u0430\u043c\u0435\u0442\u0440\u044b \u0440\u0430\u0437\u0440\u0430\u0431\u043e\u0442\u0447\u0438\u043a\u0430", null, "", "assets/ic_dev.png", "assets/ic_dev_alt.png", "assets/ic_dev_alt2.png")};
    private static final Map<Object, Boolean> PENDING = new WeakHashMap<Object, Boolean>();
    private static final Map<Object, Boolean> QUIET_PIN = new WeakHashMap<Object, Boolean>();
    private static final Set<String> HOOKED_BIND = new HashSet<String>();
    private static volatile boolean sDumpedTitles;
    private static String sModulePath;
    private static final Map<String, Bitmap> ICON_BITMAPS;
    private static final ThreadLocal<Boolean> IN_RENAME;
    private static final Map<String, String> KEY_TO_ID;
    private static final Map<Object, Integer> GROUP_SP;
    private static final Map<String, Integer> TITLE_SP;
    private static final Set<String> HOOKED_STYLE;
    private static volatile long OTA_READ_AT;
    private static volatile String OTA_HIDE = "";
    private static volatile String OTA_NEVER = "";
    private static final Map<String, String> TEXT_CACHE;
    private static final Map<String, Bitmap> CUSTOM_ICONS;
    private static volatile boolean sApplyingOrder;
    private static final Set<String> SOFT_GAPS;
    private static final float ICON_DP = 24.0f;
    private static final Set<View> ICON_POSTED;

    public void initZygote(IXposedHookZygoteInit.StartupParam startupParam) {
        sModulePath = startupParam.modulePath;
        try {
            IslandLabels.install(null);
        } catch (Throwable ignored) {
        }
        try {
            AppAlias.install();
        } catch (Throwable ignored) {
        }
    }

    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam loadPackageParam) {
        try {
            Diag.install();
        } catch (Throwable ignored) {
        }
        try {
            AppAlias.install();
        } catch (Throwable ignored) {
        }
        boolean bl;
        String string = loadPackageParam.packageName;
        try {
            NetworkWatchdogHook.install(loadPackageParam);
        } catch (Throwable ignored) {
        }
        try {
            PlayProtectHook.install(loadPackageParam);
        } catch (Throwable ignored) {
        }
        if ("android".equals(string)) {
            XposedBridge.log("SettingsPlus: LSPosed подключил android (system_server)");
        } else if ("com.android.settings".equals(string)) {
            XposedBridge.log("SettingsPlus: LSPosed подключил Settings (com.android.settings)");
        } else if ("com.android.systemui".equals(string) || "com.oplus.systemui".equals(string)) {
            XposedBridge.log("SettingsPlus: LSPosed подключил SystemUI (" + string + ")");
        } else if ("com.android.launcher".equals(string) || "com.oplus.launcher".equals(string)) {
            XposedBridge.log("SettingsPlus: LSPosed подключил Launcher (" + string + ")");
        }
        boolean bl2 = "com.android.settings".equals(string);
        boolean bl3 = "com.android.settings.intelligence".equals(string);
        // Экран Wi-Fi на OxygenOS — это отдельное приложение, не com.android.settings.
        boolean wireless = "com.oplus.wirelesssettings".equals(string);
        // «Живые оповещения» и «Другие настройки уведомлений» на OxygenOS часто в этом пакете.
        // Уже установленный модуль новую галочку сам не ставит.
        boolean notes = "com.oplus.notificationmanager".equals(string);
        // Кнопка и подписи шторки. Галочку на SystemUI ставят руками, даже если пакет уже в области.
        boolean systemui = "com.android.systemui".equals(string);
        // Пакета com.android.launcher3 на OnePlus Open нет. Хук на него не вешается.
        // Экран «Мобильная сеть» не хукаем. Телефон нужен только для знака пропущенного вызова.
        boolean battery = "com.oplus.battery".equals(string)
                || "com.oplus.powermanager".equals(string)
                || "com.coloros.oppoguardelf".equals(string);
        // «Обои и стиль» и AOD живут не в Настройках. Галочки LSPosed сами не ставятся.
        boolean walls = "com.oplus.wallpapers".equals(string) || "com.oplus.aod".equals(string);
        // Капсула сверху на OxygenOS часто рисуется не в SystemUI, а в службе острова.
        boolean island = "com.oplus.pantanal.ums".equals(string)
                || "com.oplus.exsystemservice".equals(string)
                || "com.oplus.metis".equals(string)
                || "com.oplus.deepthinker".equals(string)
                || "com.oplus.systemui".equals(string)
                || "com.oplus.seedling".equals(string);
        boolean bl4 = bl = "com.android.launcher".equals(string)
                || "com.oplus.launcher".equals(string)
                || "com.oplus.uxdesign".equals(string);
        boolean perms = "com.google.android.permissioncontroller".equals(string)
                || "com.android.permissioncontroller".equals(string)
                || "com.oplus.securitypermission".equals(string)
                || "com.coloros.securitypermission".equals(string);
        boolean safeCenter = "com.oplus.safecenter".equals(string)
                || "com.coloros.safecenter".equals(string);
        if (bl2 || perms || battery || safeCenter) {
            try {
                IdleDup.install(loadPackageParam.classLoader);
            } catch (Throwable ignored) {
            }
        }
        if (bl2 || bl3 || bl || systemui
                || "com.coloros.smartsidebar".equals(string)
                || "com.oplus.smartsidebar".equals(string)) {
            try {
                AppAlias.watchLabels();
            } catch (Throwable ignored) {
            }
        }
        if (island) {
            XposedBridge.log((String)("SettingsPlus: \u043e\u0441\u0442\u0440\u043e\u0432 \u0432 " + string));
            IslandLabels.install(loadPackageParam.classLoader);
            try {
                CapsuleMusic.install(loadPackageParam.classLoader);
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: хук упал CapsuleMusic " + t.getClass().getSimpleName());
            }
            if ("com.oplus.systemui".equals(string)) {
                AodFace.install(loadPackageParam.classLoader);
                AvatarPower.install(loadPackageParam.classLoader);
                DevHold.install(loadPackageParam.classLoader);
                DeskTap.installSystemUi(loadPackageParam.classLoader);
                StatusBarPlus.install(loadPackageParam.classLoader);
                NavKeys.install(loadPackageParam.classLoader);
                LockFace.install(loadPackageParam.classLoader);
                try {
                    KillBack.installBars(loadPackageParam.classLoader);
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        if (battery) {
            XposedBridge.log((String)("SettingsPlus: \u0437\u0430\u0433\u0440\u0443\u0436\u0435\u043d \u0432 " + string));
            IslandLabels.install(loadPackageParam.classLoader);
            this.hookRename(loadPackageParam.classLoader);
            this.hookAddPreference(loadPackageParam.classLoader, "androidx.preference.PreferenceGroup");
            this.hookAddPreference(loadPackageParam.classLoader, "android.support.v7.preference.PreferenceGroup");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.Preference");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "android.support.v7.preference.Preference");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.PreferenceCategory");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "com.coui.appcompat.preference.COUIPreferenceCategory");
            SectionHook.installBind(loadPackageParam.classLoader);
            return;
        }
        if (walls) {
            XposedBridge.log((String)("SettingsPlus: обои в " + string));
            this.hookAddPreference(loadPackageParam.classLoader, "androidx.preference.PreferenceGroup");
            this.hookAddPreference(loadPackageParam.classLoader, "android.support.v7.preference.PreferenceGroup");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.Preference");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "android.support.v7.preference.Preference");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.PreferenceCategory");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "com.coui.appcompat.preference.COUIPreferenceCategory");
            SectionHook.installBind(loadPackageParam.classLoader);
            WallPaint.install(loadPackageParam.classLoader);
            if ("com.oplus.aod".equals(string)) {
                try {
                    AodFace.install(loadPackageParam.classLoader);
                } catch (Throwable t) {
                    XposedBridge.log("SettingsPlus: хук упал AodFace " + t.getClass().getSimpleName());
                }
            }
            return;
        }
        if (perms || safeCenter) {
            XposedBridge.log((String) ("SettingsPlus: простой в " + string));
            return;
        }
        if ("android".equals(string)) {
            XposedBridge.log("SettingsPlus: закрытие кнопкой Назад в android");
            try {
                KillBack.installSystem(loadPackageParam.classLoader);
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: хук упал KillBack " + t.getClass().getSimpleName());
            }
            try {
                VolumeOrient.install(loadPackageParam.classLoader);
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: хук упал VolumeOrient " + t.getClass().getSimpleName());
            }
            return;
        }
        if (!(bl2 || bl3 || bl || wireless || notes || systemui)) {
            if (dialerPackage(string)) {
                XposedBridge.log((String)("SettingsPlus: телефон в " + string));
                CallWatch.install(loadPackageParam.classLoader);
                return;
            }
            if (messagePackage(string)) {
                XposedBridge.log("SettingsPlus: сообщения в " + string);
                SmsWatch.install(loadPackageParam.classLoader);
                return;
            }
            if (mailPackage(string)) {
                XposedBridge.log("SettingsPlus: почта в " + string);
                MailWatch.install(loadPackageParam.classLoader);
                return;
            }
            if (nfcPackage(string)) {
                XposedBridge.log((String)("SettingsPlus: nfc в " + string));
                AirplaneGuard.watch(loadPackageParam.classLoader);
            }
            if (sidePackage(string)) {
                XposedBridge.log((String)("SettingsPlus: боковая панель в " + string));
                SideAll.install(loadPackageParam.classLoader);
            }
            return;
        }
        XposedBridge.log((String)("SettingsPlus: \u0437\u0430\u0433\u0440\u0443\u0436\u0435\u043d \u0432 " + string));
        if (bl) {
            DrawerShow.install(loadPackageParam.classLoader);
            AppAlias.installSort(loadPackageParam.classLoader);
            DeskTap.installLauncher(loadPackageParam.classLoader);
            if ("com.android.launcher".equals(string) || "com.oplus.launcher".equals(string)) {
                try {
                    KillBack.installBars(loadPackageParam.classLoader);
                } catch (Throwable ignored) {
                }
                try {
                    NavKeys.install(loadPackageParam.classLoader);
                } catch (Throwable ignored) {
                }
            }
            if ("com.oplus.uxdesign".equals(string)) {
                WallPaint.install(loadPackageParam.classLoader);
            }
        }
        if (systemui) {
            QsLabels.install(loadPackageParam.classLoader);
            IslandLabels.install(loadPackageParam.classLoader);
            SliderPercent.install(loadPackageParam.classLoader);
            StickyGuard.install(loadPackageParam.classLoader);
            ActionSize.install(loadPackageParam.classLoader);
            StatusExtras.install(loadPackageParam.classLoader);
            AirplaneGuard.watch(loadPackageParam.classLoader);
            AodFace.install(loadPackageParam.classLoader);
            AvatarPower.install(loadPackageParam.classLoader);
            DevHold.install(loadPackageParam.classLoader);
            DeskTap.installSystemUi(loadPackageParam.classLoader);
            StatusBarPlus.install(loadPackageParam.classLoader);
            NavKeys.install(loadPackageParam.classLoader);
            LockFace.install(loadPackageParam.classLoader);
            try {
                KillBack.installBars(loadPackageParam.classLoader);
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: хук упал KillBack.bars " + t.getClass().getSimpleName());
            }
            try {
                CapsuleMusic.install(loadPackageParam.classLoader);
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: хук упал CapsuleMusic " + t.getClass().getSimpleName());
            }
            return;
        }
        if (bl2) {
            DevHold.install(loadPackageParam.classLoader);
            try {
                StorageGuard.install(loadPackageParam.classLoader);
            } catch (Throwable ignored) {
            }
            try {
                AppRestart.install(loadPackageParam);
            } catch (Throwable ignored) {
            }
        }
        if (bl2 || bl3) {
            this.hookSearch(loadPackageParam.classLoader);
        }
        if (!bl2 && !bl && !wireless && !notes) {
            return;
        }
        if (bl2 || wireless || notes) {
            this.hookRename(loadPackageParam.classLoader);
        } else if (bl) {
            this.hookRename(loadPackageParam.classLoader);
        }
        if (notes) {
            this.hookAddPreference(loadPackageParam.classLoader, "androidx.preference.PreferenceGroup");
            this.hookAddPreference(loadPackageParam.classLoader, "android.support.v7.preference.PreferenceGroup");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.Preference");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "android.support.v7.preference.Preference");
            MainHook.hookSoftGap(loadPackageParam.classLoader, "com.coui.appcompat.preference.COUIPreferenceCategory");
            SectionHook.installBind(loadPackageParam.classLoader);
            return;
        }
        if (!bl2 && !wireless) {
            // «Главный экран и экран блокировки» на OxygenOS часто открывается процессом лаунчера.
            if (bl) {
                this.hookAddPreference(loadPackageParam.classLoader, "androidx.preference.PreferenceGroup");
                this.hookAddPreference(loadPackageParam.classLoader, "android.support.v7.preference.PreferenceGroup");
                MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.Preference");
                MainHook.hookSoftGap(loadPackageParam.classLoader, "android.support.v7.preference.Preference");
                MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.PreferenceCategory");
                MainHook.hookSoftGap(loadPackageParam.classLoader, "com.coui.appcompat.preference.COUIPreferenceCategory");
                SectionHook.installBind(loadPackageParam.classLoader);
            }
            return;
        }
        this.hookAddPreference(loadPackageParam.classLoader, "androidx.preference.PreferenceGroup");
        this.hookAddPreference(loadPackageParam.classLoader, "android.support.v7.preference.PreferenceGroup");
        if (bl2) {
            this.hookAccountSummary(loadPackageParam.classLoader);
        }
        MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.Preference");
        MainHook.hookSoftGap(loadPackageParam.classLoader, "android.support.v7.preference.Preference");
        MainHook.hookSoftGap(loadPackageParam.classLoader, "androidx.preference.PreferenceCategory");
        MainHook.hookSoftGap(loadPackageParam.classLoader, "com.coui.appcompat.preference.COUIPreferenceCategory");
        if (bl2) {
            SectionHook.installThemeLabels(loadPackageParam.classLoader);
            CutoutApps.install(loadPackageParam.classLoader);
        }
        if (bl2 || wireless) {
            WifiPass.install(loadPackageParam.classLoader);
        }
        if (bl2 || wireless) {
            // Геолокация в Настройках. Wi-Fi и часто Bluetooth — в беспроводных настройках.
            AirplaneGuard.install(loadPackageParam.classLoader);
            SectionHook.installBind(loadPackageParam.classLoader);
        }
        if (bl2) {
            hookOtaResume(loadPackageParam.classLoader);
            hookOtaAdd(loadPackageParam.classLoader);
            hookOtaText(loadPackageParam.classLoader);
            hookOtaLock(loadPackageParam.classLoader);
        }
    }

    private static boolean mailPackage(String name) {
        return "com.google.android.gm".equals(name) || "com.lonelycatgames.PM".equals(name);
    }

    private static boolean messagePackage(String name) {
        return "com.google.android.apps.messaging".equals(name)
                || "com.android.mms".equals(name)
                || "com.google.android.apps.messaging".equals(name)
                || "com.oneplus.mms".equals(name)
                || "com.oplus.mms".equals(name)
                || "com.coloros.mms".equals(name);
    }

    private static boolean dialerPackage(String name) {
        return "com.google.android.dialer".equals(name)
                || "com.android.dialer".equals(name)
                || "com.android.contacts".equals(name)
                || "com.android.incallui".equals(name)
                || "com.oplus.dialer".equals(name)
                || "com.coloros.dialer".equals(name)
                || "com.google.android.contacts".equals(name)
                || "com.android.server.telecom".equals(name)
                || "com.android.phone".equals(name);
    }

    private static boolean sidePackage(String name) {
        return "com.coloros.smartsidebar".equals(name) || "com.oplus.smartsidebar".equals(name);
    }

    private static boolean nfcPackage(String name) {
        return "com.android.nfc".equals(name)
                || "com.oplus.nfc".equals(name)
                || "com.coloros.nfc".equals(name);
    }

    private static final int OTA_WATCH = 0x51a70da;
    private static final int OTA_DEAD = 0x51a70db;

    /** Прячем карточку до первого кадра, а не после. Иначе она мигает несколько секунд. */
    private static void watchOta(View decor) {
        if (decor.getTag(OTA_WATCH) != null) {
            return;
        }
        decor.setTag(OTA_WATCH, Boolean.TRUE);
        final long until = android.os.SystemClock.uptimeMillis() + 60000L;
        final long[] next = new long[] {0L};
        decor.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                long now = android.os.SystemClock.uptimeMillis();
                if (now >= next[0]) {
                    next[0] = now + 80L;
                    try {
                        MainHook.sweepOta(decor);
                    } catch (Throwable ignored) {
                    }
                }
                if (now > until) {
                    android.view.ViewTreeObserver live = decor.getViewTreeObserver();
                    if (live.isAlive()) {
                        live.removeOnPreDrawListener(this);
                    }
                    decor.setTag(OTA_WATCH, null);
                }
                return true;
            }
        });
    }

    /** Не даём карточке обновления даже добавиться в список. */
    private static void hookOtaAdd(ClassLoader loader) {
        String[] names = {
                "androidx.preference.PreferenceGroup",
                "android.support.v7.preference.PreferenceGroup"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], loader);
                XposedBridge.hookAllMethods(clazz, "addPreference", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args == null || param.args.length == 0 || param.args[0] == null) {
                            return;
                        }
                        Object pref = param.args[0];
                        Context context = null;
                        try {
                            context = (Context) MainHook.callObject(pref, "getContext", new Object[0]);
                        } catch (Throwable ignored) {
                        }
                        if (context == null) {
                            return;
                        }
                        if (!"1".equals(MainHook.liveText(context, "hide_home_ota"))
                                && !"1".equals(MainHook.liveText(context, "home_ota_never"))) {
                            return;
                        }
                        if (MainHook.systemUpdatePage(pref) || MainHook.systemAncestor(pref)) {
                            return;
                        }
                        if (!MainHook.otaBanner(pref)) {
                            return;
                        }
                        param.setResult(Boolean.FALSE);
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    /** Текст карточки ставят до показа. Гасим вид сразу, не ждём onResume. */
    private static void hookOtaText(ClassLoader loader) {
        try {
            Class<?> clazz = XposedHelpers.findClass("android.widget.TextView", loader);
            XposedBridge.hookAllMethods(clazz, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof TextView)) {
                        return;
                    }
                    TextView view = (TextView) param.thisObject;
                    CharSequence cs = view.getText();
                    if (cs == null) {
                        return;
                    }
                    String text = cs.toString().toLowerCase(Locale.ROOT).trim();
                    if (!(text.startsWith("обновление программного")
                            || text.startsWith("software update")
                            || text.startsWith("system update")
                            || text.startsWith("чтобы воспользоваться новыми функциями"))) {
                        return;
                    }
                    Context context = view.getContext();
                    if (context == null) {
                        return;
                    }
                    if (!"1".equals(MainHook.liveText(context, "hide_home_ota"))
                            && !"1".equals(MainHook.liveText(context, "home_ota_never"))) {
                        return;
                    }
                    Activity host = MainHook.activityOf(context);
                    if (host != null) {
                        CharSequence title = host.getTitle();
                        if (title != null && title.toString().toLowerCase(Locale.ROOT).startsWith("система и обнов")) {
                            return;
                        }
                    }
                    MainHook.hideCard(view);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void hookOtaResume(ClassLoader loader) {
        String[] methods = new String[] {"onStart", "onResume"};
        for (int m = 0; m < methods.length; m++) {
            try {
                Class<?> clazz = XposedHelpers.findClass("android.app.Activity", loader);
                XposedBridge.hookAllMethods(clazz, methods[m], new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!(param.thisObject instanceof Activity)) {
                            return;
                        }
                        Activity activity = (Activity) param.thisObject;
                        if (!"1".equals(MainHook.liveText(activity, "hide_home_ota"))
                                && !"1".equals(MainHook.liveText(activity, "home_ota_never"))) {
                            return;
                        }
                        CharSequence title = activity.getTitle();
                        if (title != null && title.toString().toLowerCase(Locale.ROOT).startsWith("система и обнов")) {
                            return;
                        }
                        View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
                        if (decor == null) {
                            return;
                        }
                        MainHook.watchOta(decor);
                        decor.post(() -> MainHook.sweepOta(decor));
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    /** Карточку, которую уже поймали, система не имеет права показать снова. */
    private static void hookOtaLock(ClassLoader loader) {
        try {
            Class<?> viewClass = XposedHelpers.findClass("android.view.View", loader);
            XposedBridge.hookAllMethods(viewClass, "setVisibility", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
                        return;
                    }
                    if (((View) param.thisObject).getTag(OTA_DEAD) == null) {
                        return;
                    }
                    param.args[0] = Integer.valueOf(View.GONE);
                }
            });
        } catch (Throwable ignored) {
        }
        String[] prefs = new String[] {
                "androidx.preference.Preference",
                "android.support.v7.preference.Preference"
        };
        for (int i = 0; i < prefs.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(prefs[i], loader);
                XposedBridge.hookAllMethods(clazz, "setVisible", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args == null || param.args.length == 0 || !Boolean.TRUE.equals(param.args[0])) {
                            return;
                        }
                        if (MainHook.systemUpdatePage(param.thisObject) || MainHook.systemAncestor(param.thisObject)) {
                            return;
                        }
                        Context context = null;
                        try {
                            context = (Context) MainHook.callObject(param.thisObject, "getContext", new Object[0]);
                        } catch (Throwable ignored) {
                        }
                        if (context == null) {
                            return;
                        }
                        if (!"1".equals(MainHook.liveText(context, "hide_home_ota"))
                                && !"1".equals(MainHook.liveText(context, "home_ota_never"))) {
                            return;
                        }
                        if (MainHook.otaBanner(param.thisObject)) {
                            param.args[0] = Boolean.FALSE;
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
        try {
            Class<?> group = XposedHelpers.findClass("android.view.ViewGroup", loader);
            XposedBridge.hookAllMethods(group, "addView", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof View)) {
                        return;
                    }
                    View child = (View) param.args[0];
                    Context context = child.getContext();
                    if (context == null) {
                        return;
                    }
                    if (!"1".equals(MainHook.liveText(context, "hide_home_ota"))
                            && !"1".equals(MainHook.liveText(context, "home_ota_never"))) {
                        return;
                    }
                    Activity host = MainHook.activityOf(context);
                    if (host != null) {
                        CharSequence title = host.getTitle();
                        if (title != null && title.toString().toLowerCase(Locale.ROOT).startsWith("система и обнов")) {
                            return;
                        }
                    }
                    if (child instanceof TextView || (child instanceof ViewGroup && ((ViewGroup) child).getChildCount() <= 8)) {
                        if (MainHook.viewSaysOta(child)) {
                            MainHook.hideCard(child);
                        }
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void hookAddPreference(ClassLoader classLoader, String string) {
        Class clazz;
        try {
            clazz = XposedHelpers.findClass((String)string, (ClassLoader)classLoader);
        }
        catch (Throwable throwable) {
            XposedBridge.log((String)("SettingsPlus: \u043d\u0435\u0442 \u043a\u043b\u0430\u0441\u0441\u0430 " + string));
            return;
        }
        try {
            XposedBridge.hookAllMethods((Class)clazz, (String)"addPreference", (XC_MethodHook)new XC_MethodHook(){

                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (sApplyingOrder) {
                        if (methodHookParam.args != null && methodHookParam.args.length > 0 && methodHookParam.args[0] != null && MainHook.isAccountPref(methodHookParam.args[0])) {
                            MainHook.scheduleQuietPin(MainHook.climbToRoot(methodHookParam.args[0]));
                        }
                        return;
                    }
                    if (methodHookParam.args == null || methodHookParam.args.length == 0 || methodHookParam.args[0] == null) {
                        return;
                    }
                    Object object = methodHookParam.args[0];
                    String string = MainHook.callString(object, "getKey");
                    if (string != null && string.startsWith("settings_plus_")) {
                        return;
                    }
                    Object object2 = MainHook.climbToRoot(object);
                    if (object2 != null && MainHook.isAccountPref(object)) {
                        Context context = (Context)MainHook.callObject(object, "getContext", new Object[0]);
                        MainHook.rememberAccountLaunch(object);
                        try {
                            sApplyingOrder = true;
                            MainHook.pinAccountOnly(object2, context, null);
                        } catch (Throwable ignored) {
                        } finally {
                            sApplyingOrder = false;
                        }
                        MainHook.scheduleQuietPin(object2);
                    }
                    if (object2 != null) {
                        MainHook.scheduleInject(object2);
                    }
                }
            });
            XposedBridge.log((String)("SettingsPlus: \u0445\u0443\u043a addPreference \u043d\u0430 " + string));
        }
        catch (Throwable throwable) {
            XposedBridge.log((String)("SettingsPlus: \u043d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0445\u0443\u043a\u043d\u0443\u0442\u044c " + string));
            XposedBridge.log((Throwable)throwable);
        }
    }

    /** Только слово «Энергосбережение». Остальные заголовки этого пакета не трогаем. */
    private void hookPowerWord(ClassLoader classLoader) {
        try {
            Class<?> clazz = XposedHelpers.findClass("android.widget.TextView", classLoader);
            XposedBridge.hookAllMethods(clazz, "setText", new de.robv.android.xposed.XC_MethodHook() {
                @Override
                protected void afterHookedMethod(de.robv.android.xposed.XC_MethodHook.MethodHookParam param) {
                    if (Boolean.TRUE.equals(IN_RENAME.get())) {
                        return;
                    }
                    if (!(param.thisObject instanceof TextView)) {
                        return;
                    }
                    TextView view = (TextView) param.thisObject;
                    CharSequence text = view.getText();
                    if (text == null) {
                        return;
                    }
                    MainHook.fitPowerWord(view, text.toString().trim());
                }
            });
            XposedBridge.hookAllMethods(clazz, "setHyphenationFrequency", new de.robv.android.xposed.XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(de.robv.android.xposed.XC_MethodHook.MethodHookParam param) {
                    if (!(param.thisObject instanceof TextView) || param.args == null || param.args.length == 0) {
                        return;
                    }
                    TextView view = (TextView) param.thisObject;
                    CharSequence text = view.getText();
                    if (text != null && MainHook.isPowerWord(text.toString().trim())) {
                        param.args[0] = Integer.valueOf(0);
                    }
                }
            });
            XposedBridge.hookAllMethods(clazz, "onLayout", new de.robv.android.xposed.XC_MethodHook() {
                @Override
                protected void afterHookedMethod(de.robv.android.xposed.XC_MethodHook.MethodHookParam param) {
                    if (Boolean.TRUE.equals(IN_RENAME.get()) || !(param.thisObject instanceof TextView)) {
                        return;
                    }
                    TextView view = (TextView) param.thisObject;
                    CharSequence text = view.getText();
                    if (text == null) {
                        return;
                    }
                    String shown = text.toString().trim();
                    if (!MainHook.isPowerWord(shown)) {
                        return;
                    }
                    MainHook.fitPowerWord(view, shown);
                }
            });
            XposedBridge.log("SettingsPlus: энергосбережение, только заголовок");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: заголовок энергосбережения не зацепился");
            XposedBridge.log(t);
        }
    }

    private void hookRename(ClassLoader classLoader) {
        this.hookPowerWord(classLoader);
        this.hookTitleSetter(classLoader, "androidx.preference.Preference");
        this.hookTitleSetter(classLoader, "android.support.v7.preference.Preference");
        try {
            Class clazz = XposedHelpers.findClass((String)"android.widget.TextView", (ClassLoader)classLoader);
            XposedBridge.hookAllMethods((Class)clazz, (String)"setText", (XC_MethodHook)new XC_MethodHook(){

                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (Boolean.TRUE.equals(IN_RENAME.get())) {
                        return;
                    }
                    Context context = null;
                    boolean bl = false;
                    if (methodHookParam.thisObject instanceof TextView) {
                        TextView textView = (TextView)methodHookParam.thisObject;
                        context = textView.getContext();
                        bl = MainHook.isTitleBar(textView);
                    }
                    MainHook.rememberAndRename(null, methodHookParam.args, context, bl);
                }

                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (!(methodHookParam.thisObject instanceof TextView)) {
                        return;
                    }
                    MainHook.rewriteText((TextView)methodHookParam.thisObject);
                }
            });
            XposedBridge.log((String)"SettingsPlus: \u0445\u0443\u043a \u043f\u0435\u0440\u0435\u0438\u043c\u0435\u043d\u043e\u0432\u0430\u043d\u0438\u044f \u0437\u0430\u0433\u043e\u043b\u043e\u0432\u043a\u043e\u0432");
        }
        catch (Throwable throwable) {
            XposedBridge.log((String)"SettingsPlus: \u043d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0445\u0443\u043a\u043d\u0443\u0442\u044c \u0437\u0430\u0433\u043e\u043b\u043e\u0432\u043e\u043a");
            XposedBridge.log((Throwable)throwable);
        }
        this.hookPlainTitle(classLoader, "android.app.Activity");
        this.hookPlainTitle(classLoader, "android.widget.Toolbar");
        this.hookPlainTitle(classLoader, "androidx.appcompat.widget.Toolbar");
        this.hookPlainTitle(classLoader, "com.coui.appcompat.toolbar.COUIToolbar");
        this.hookPlainTitle(classLoader, "com.google.android.material.appbar.CollapsingToolbarLayout");
    }

    private void hookPlainTitle(ClassLoader classLoader, String string) {
        try {
            Class clazz = XposedHelpers.findClass((String)string, (ClassLoader)classLoader);
            XposedBridge.hookAllMethods((Class)clazz, (String)"setTitle", (XC_MethodHook)new XC_MethodHook(){

                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (Boolean.TRUE.equals(IN_RENAME.get())) {
                        return;
                    }
                    Context context = MainHook.titleContext(methodHookParam.thisObject);
                    MainHook.rememberAndRename(null, methodHookParam.args, context, true);
                }

                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    MainHook.applyScreenTitle(methodHookParam.thisObject, MainHook.titleContext(methodHookParam.thisObject));
                }
            });
            if ("android.app.Activity".equals(string)) {
                XposedBridge.hookAllMethods((Class)clazz, (String)"onResume", (XC_MethodHook)new XC_MethodHook(){

                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                        Activity activity;
                        MainHook.applyScreenTitle(methodHookParam.thisObject, MainHook.titleContext(methodHookParam.thisObject));
                        if (methodHookParam.thisObject instanceof Activity && (activity = (Activity)methodHookParam.thisObject).getWindow() != null) {
                            MainHook.rewriteTree(activity.getWindow().getDecorView());
                            NotifyPatch.sweep(activity);
                        }
                    }
                });
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private void hookTitleSetter(ClassLoader classLoader, String string) {
        try {
            Class clazz = XposedHelpers.findClass((String)string, (ClassLoader)classLoader);
            XposedBridge.hookAllMethods((Class)clazz, (String)"setTitle", (XC_MethodHook)new XC_MethodHook(){

                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    MainHook.rememberAndRename(methodHookParam.thisObject, methodHookParam.args, (Context)MainHook.callObject(methodHookParam.thisObject, "getContext", new Object[0]), false);
                }
            });
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private static boolean hookedHost(Context context) {
        Tr.attach(context);
        if (context == null) {
            return false;
        }
        String pkg;
        try {
            pkg = context.getPackageName();
        } catch (Throwable t) {
            return false;
        }
        return "com.android.settings".equals(pkg) || "com.oplus.notificationmanager".equals(pkg);
    }

    private static Context titleContext(Object object) {
        if (object instanceof Context) {
            return (Context)object;
        }
        if (object instanceof View) {
            return ((View)object).getContext();
        }
        return null;
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private static void rewriteText(TextView textView) {
        String string;
        if (Boolean.TRUE.equals(IN_RENAME.get()) || textView == null) {
            return;
        }
        CharSequence charSequence = textView.getText();
        if (charSequence == null) {
            return;
        }
        String string2 = charSequence.toString().trim();
        String stripped = MainHook.stripBeta(string2);
        if (!stripped.equals(string2)) {
            try {
                IN_RENAME.set(Boolean.TRUE);
                textView.setText((CharSequence) stripped);
            } catch (Throwable ignored) {
            } finally {
                IN_RENAME.set(Boolean.FALSE);
            }
            string2 = stripped;
        }
        if (string2.length() == 0) {
            return;
        }
        if (MainHook.fitPowerWord(textView, string2)) {
            return;
        }
        if (MainHook.hookedHost(textView.getContext())) {
            if (NotifyPatch.dimmingTitle(string2)) {
                try {
                    IN_RENAME.set(Boolean.TRUE);
                    NotifyPatch.blankCounts(textView);
                } catch (Throwable ignored) {
                } finally {
                    IN_RENAME.set(Boolean.FALSE);
                }
            }
            int act = NotifyPatch.onText(textView, string2);
            if (act == NotifyPatch.HIDE) {
                NotifyPatch.hideLater(textView);
                return;
            }
            if (act == NotifyPatch.CLEAR) {
                try {
                    IN_RENAME.set(Boolean.TRUE);
                    textView.setText("");
                    textView.setVisibility(View.GONE);
                } catch (Throwable ignored) {
                } finally {
                    IN_RENAME.set(Boolean.FALSE);
                }
                return;
            }
            if (act == NotifyPatch.RENAME) {
                String next = NotifyPatch.renameTo();
                if (next != null && next.length() > 0 && !next.equals(string2)) {
                    try {
                        IN_RENAME.set(Boolean.TRUE);
                        textView.setText((CharSequence) next);
                    } catch (Throwable ignored) {
                    } finally {
                        IN_RENAME.set(Boolean.FALSE);
                    }
                    return;
                }
            }
        }
        boolean bl = MainHook.isTitleBar(textView);
        String string3 = string = bl ? HomeOrder.idForScreen(string2) : HomeOrder.idForTitle(string2);
        if (!(bl || string != null && string2.length() >= 16)) {
            return;
        }
        if (string == null) {
            return;
        }
        Context context = textView.getContext();
        String string4 = MainHook.customTitle(context, string);
        if (string4.length() == 0 || string4.equals(string2)) {
            return;
        }
        try {
            IN_RENAME.set(Boolean.TRUE);
            textView.setText((CharSequence)string4);
        }
        catch (Throwable throwable) {
        }
        finally {
            IN_RENAME.set(Boolean.FALSE);
        }
    }

    /**
     * Заголовок «Энергосбережение» на экране энергосбережения рвётся как «Энергосбе- режение».
     * Пишем слово целиком, без переноса и без дефиса.
     */
    private static boolean isPowerWord(String shown) {
        if (shown == null || shown.length() == 0) {
            return false;
        }
        String bare = shown.replace("\u00AD", "").replace("-", "").replace("\n", "").replace("\r", "")
                .replace(" ", "").replace("\u00A0", "");
        return "Энергосбережение".equals(bare) && shown.length() <= bare.length() + 8;
    }

    private static boolean fitPowerWord(TextView view, String shown) {
        if (Boolean.TRUE.equals(IN_RENAME.get()) || !isPowerWord(shown)) {
            return false;
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                if (view.getHyphenationFrequency() != 0) {
                    view.setHyphenationFrequency(0);
                }
                if (view.getBreakStrategy() != 0) {
                    view.setBreakStrategy(0);
                }
            }
            if (view.getMaxLines() != 1) {
                view.setMaxLines(1);
            }
            if (view.getEllipsize() != null) {
                view.setEllipsize(null);
            }
            if (!"Энергосбережение".equals(shown)) {
                IN_RENAME.set(Boolean.TRUE);
                view.setText(Tr.t("Энергосбережение"));
                IN_RENAME.set(Boolean.FALSE);
            }
            view.post(() -> MainHook.shrinkPowerWord(view, 0));
        } catch (Throwable ignored) {
            IN_RENAME.set(Boolean.FALSE);
        }
        return true;
    }

    private static void shrinkPowerWord(TextView view, int attempt) {
        try {
            if (view == null || !"Энергосбережение".equals(String.valueOf(view.getText()).trim())) {
                return;
            }
            int width = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
            if (width <= 0) {
                if (attempt < 8) {
                    view.post(() -> MainHook.shrinkPowerWord(view, attempt + 1));
                }
                return;
            }
            android.text.TextPaint paint = view.getPaint();
            float need = paint.measureText(Tr.t("Энергосбережение"));
            if (need <= width) {
                return;
            }
            float next = view.getTextSize() * (width / need) * 0.96f;
            float min = android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_SP, 13f, view.getResources().getDisplayMetrics());
            if (next < min) {
                next = min;
            }
            if (Math.abs(view.getTextSize() - next) > 0.5f) {
                view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, next);
                return;
            }
            float scale = (width / Math.max(need, 1f)) * 0.96f;
            if (scale < 0.72f) {
                scale = 0.72f;
            }
            if (Math.abs(view.getTextScaleX() - scale) > 0.02f) {
                view.setTextScaleX(scale);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void rewriteTree(View view) {
        if (view instanceof TextView) {
            MainHook.rewriteText((TextView)view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup)view;
            for (int i = 0; i < viewGroup.getChildCount(); ++i) {
                MainHook.rewriteTree(viewGroup.getChildAt(i));
            }
        }
    }

    private static boolean isTitleBar(TextView textView) {
        if (textView.getId() == 16908310) {
            return true;
        }
        try {
            int n = textView.getId();
            if (n == 0) {
                return false;
            }
            String string = textView.getResources().getResourceEntryName(n).toLowerCase(Locale.ROOT);
            return string.contains("toolbar") || string.contains("collaps") || string.contains("action_bar");
        }
        catch (Throwable throwable) {
            return false;
        }
    }

    private static void rememberAndRename(Object object, Object[] objectArray, Context context, boolean bl) {
        Tr.attach(context);
        String string;
        String string2;
        if (Boolean.TRUE.equals(IN_RENAME.get())) {
            return;
        }
        if (objectArray == null || context == null) {
            return;
        }
        int n = -1;
        for (int i = 0; i < objectArray.length; ++i) {
            if (!(objectArray[i] instanceof CharSequence)) continue;
            n = i;
            break;
        }
        if (n < 0) {
            return;
        }
        if (object != null && MainHook.isAccountPref(object)) {
            return;
        }
        String string3 = objectArray[n].toString().trim();
        String stripped = MainHook.stripBeta(string3);
        if (!stripped.equals(string3)) {
            objectArray[n] = stripped;
            string3 = stripped;
        }
        if (MainHook.hookedHost(context)) {
            String bubble = NotifyPatch.bubbleRename(string3);
            if (bubble.length() > 0) {
                objectArray[n] = bubble;
                return;
            }
        }
        if (object != null && MainHook.isGroup(object) && HomeOrder.idForTitle(string3) == null) {
            return;
        }
        String string4 = null;
        String string5 = string2 = object == null ? null : MainHook.callString(object, "getKey");
        if (string2 != null && string2.startsWith("settings_plus_header_")) {
            return;
        }
        if (string2 != null && KEY_TO_ID.containsKey(string2)) {
            string4 = KEY_TO_ID.get(string2);
        }
        if (string4 == null) {
            String string6 = string4 = bl ? HomeOrder.idForScreen(string3) : HomeOrder.idForTitle(string3);
        }
        if (string4 == null && string2 != null && (string2.startsWith("settings_plus_app_")
                || string2.startsWith("settings_plus_folder_"))) {
            string4 = string2.substring("settings_plus_".length());
        }
        if (string4 == null && object != null) {
            string4 = HomeOrder.idForTitle(MainHook.titleOf(object));
        }
        if (string4 == null || "account".equals(string4)) {
            return;
        }
        if (string2 != null && !string2.startsWith("settings_plus_")) {
            KEY_TO_ID.put(string2, string4);
        }
        if ((string = MainHook.customTitle(context, string4)).length() > 0 && !string3.equals(string)) {
            objectArray[n] = string;
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private static void applyScreenTitle(Object object, Context context) {
        Tr.attach(context);
        CharSequence charSequence;
        if (Boolean.TRUE.equals(IN_RENAME.get()) || object == null || context == null) {
            return;
        }
        try {
            charSequence = (CharSequence)XposedHelpers.callMethod((Object)object, (String)"getTitle", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        if (charSequence == null) {
            return;
        }
        String string = HomeOrder.idForScreen(charSequence.toString());
        if (string == null) {
            return;
        }
        String string2 = MainHook.customTitle(context, string);
        if (string2.length() == 0 || string2.contentEquals(charSequence)) {
            return;
        }
        try {
            IN_RENAME.set(Boolean.TRUE);
            XposedHelpers.callMethod((Object)object, (String)"setTitle", (Object[])new Object[]{string2});
        }
        catch (Throwable throwable) {
        }
        finally {
            IN_RENAME.set(Boolean.FALSE);
        }
    }

    private static String customTitle(Context context, String string) {
        Tr.attach(context);
        String string2 = MainHook.cachedText(context, "title_" + string, "");
        return string2;
    }

    private static String resolveTitle(Context context, Entry entry) {
        Tr.attach(context);
        return MainHook.cachedText(context, "title_" + entry.id, entry.title);
    }

    private static String cachedText(Context context, String string, String string2) {
        Tr.attach(context);
        if (TEXT_CACHE.containsKey(string)) {
            String string3 = TEXT_CACHE.get(string);
            return string3 == null || string3.length() == 0 ? string2 : string3;
        }
        String string4 = MainHook.readProvider(context, string);
        if (string4 == null) {
            string4 = MainHook.readXposedPrefs(string);
        }
        TEXT_CACHE.put(string, string4 == null ? "" : string4.trim());
        String string5 = TEXT_CACHE.get(string);
        return string5 == null || string5.length() == 0 ? string2 : string5;
    }

    private static void touchExisting(Object object, Context context) {
        Tr.attach(context);
        for (Entry entry : ENTRIES) {
            Object object2 = MainHook.callObject(object, "findPreference", entry.key);
            if (object2 == null) continue;
            MainHook.armTile(object2, context, entry);
        }
    }

    private static void armAll(Object object, Context context, Object object2) {
        Tr.attach(context);
        MainHook.touchExisting(object, context);
        MainHook.ensureUserApps(object, context, object2);
        MainHook.ensureFolders(object, context, object2);
        MainHook.ensureAccountTile(object, context, object2);
        MainHook.applyHomeOrder(object, context);
    }

    private static void armOxygen(Object object, Context context) {
        Tr.attach(context);
        int n;
        int n2;
        try {
            n2 = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        Entry entry = null;
        for (n = 0; n < ENTRIES.length; ++n) {
            if (!"oxygen".equals(MainHook.ENTRIES[n].id)) continue;
            entry = ENTRIES[n];
            break;
        }
        if (entry == null) {
            return;
        }
        for (n = 0; n < n2; ++n) {
            Object object2 = MainHook.callObject(object, "getPreference", n);
            if (object2 == null) continue;
            if (MainHook.isGroup(object2)) {
                MainHook.armOxygen(object2, context);
                continue;
            }
            if (!"oxygen".equals(MainHook.homeId(object2))) continue;
            MainHook.armTile(object2, context, entry);
        }
    }

    private static void armTile(Object object, Context context, Entry entry) {
        Tr.attach(context);
        try {
            XposedHelpers.callMethod((Object)object, (String)"setTitle", (Object[])new Object[]{MainHook.resolveTitle(context, entry)});
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        try {
            XposedHelpers.callMethod((Object)object, (String)"setFragment", (Object[])new Object[]{null});
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        try {
            XposedHelpers.callMethod((Object)object, (String)"setOnPreferenceClickListener", (Object[])new Object[]{MainHook.clickListener(object.getClass().getClassLoader(), entry)});
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        try {
            Intent intent;
            Intent intent2 = intent = "developer".equals(entry.id) ? MainHook.developerIntent() : MainHook.launchIntent(context, MainHook.resolvePackage(context, entry));
            if (intent != null) {
                XposedHelpers.callMethod((Object)object, (String)"setIntent", (Object[])new Object[]{intent});
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        MainHook.applyEntryIcon(object, context);
    }

    private static void ensureUserApps(Object object, Context context, Object object2) {
        Tr.attach(context);
        if (object2 == null || context == null) {
            return;
        }
        ArrayList<UserApps> arrayList = UserApps.parse(MainHook.cachedText(context, "user_apps", ""));
        for (int i = 0; i < arrayList.size(); ++i) {
            Object object3;
            UserApps userApps = arrayList.get(i);
            String string = "settings_plus_" + userApps.id;
            if (MainHook.callObject(object, "findPreference", string) != null) {
                object3 = MainHook.callObject(object, "findPreference", string);
                MainHook.armUser(object3, context, userApps);
                continue;
            }
            object3 = MainHook.newPreferenceLike(object2, context);
            if (object3 == null) continue;
            try {
                XposedHelpers.callMethod((Object)object3, (String)"setKey", (Object[])new Object[]{string});
                XposedHelpers.callMethod((Object)object3, (String)"setPersistent", (Object[])new Object[]{false});
                XposedHelpers.callMethod((Object)object3, (String)"setSelectable", (Object[])new Object[]{true});
                XposedHelpers.callMethod((Object)object3, (String)"setVisible", (Object[])new Object[]{true});
                int n = (Integer)XposedHelpers.callMethod((Object)object2, (String)"getLayoutResource", (Object[])new Object[0]);
                if (n != 0) {
                    XposedHelpers.callMethod((Object)object3, (String)"setLayoutResource", (Object[])new Object[]{n});
                }
            }
            catch (Throwable throwable) {
                // empty catch block
            }
            MainHook.armUser(object3, context, userApps);
            Object object4 = MainHook.callObject(object2, "getParent", new Object[0]);
            if (object4 == null) {
                object4 = object;
            }
            try {
                XposedHelpers.callMethod((Object)object4, (String)"addPreference", (Object[])new Object[]{object3});
                continue;
            }
            catch (Throwable throwable) {
                XposedBridge.log((String)"SettingsPlus: \u043d\u0435 \u0434\u043e\u0431\u0430\u0432\u0438\u0442\u044c \u0441\u0432\u043e\u0439 \u043f\u0443\u043d\u043a\u0442");
                XposedBridge.log((Throwable)throwable);
            }
        }
    }

    private static void ensureFolders(Object object, Context context, Object object2) {
        Tr.attach(context);
        if (object2 == null || context == null) {
            return;
        }
        ArrayList<UserFolders> folders = UserFolders.parse(MainHook.cachedText(context, UserFolders.KEY, ""));
        for (int i = 0; i < folders.size(); i++) {
            UserFolders folder = folders.get(i);
            String key = "settings_plus_" + folder.id;
            Object pref = MainHook.callObject(object, "findPreference", key);
            if (pref != null) {
                MainHook.armFolder(pref, context, folder);
                continue;
            }
            pref = MainHook.newPreferenceLike(object2, context);
            if (pref == null) {
                continue;
            }
            try {
                XposedHelpers.callMethod(pref, "setKey", key);
                XposedHelpers.callMethod(pref, "setPersistent", Boolean.FALSE);
                XposedHelpers.callMethod(pref, "setSelectable", Boolean.TRUE);
                XposedHelpers.callMethod(pref, "setVisible", Boolean.TRUE);
                int layout = (Integer) XposedHelpers.callMethod(object2, "getLayoutResource");
                if (layout != 0) {
                    XposedHelpers.callMethod(pref, "setLayoutResource", Integer.valueOf(layout));
                }
            } catch (Throwable ignored) {
            }
            MainHook.armFolder(pref, context, folder);
            Object parent = MainHook.callObject(object2, "getParent");
            if (parent == null) {
                parent = object;
            }
            try {
                XposedHelpers.callMethod(parent, "addPreference", pref);
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: не добавить раздел");
                XposedBridge.log(t);
            }
        }
    }

    private static void armFolder(Object pref, Context context, UserFolders folder) {
        Tr.attach(context);
        String title = MainHook.cachedText(context, "title_" + folder.id, "");
        if (title.length() == 0) {
            title = folder.title;
        }
        try {
            XposedHelpers.callMethod(pref, "setTitle", title);
            XposedHelpers.callMethod(pref, "setSummary", Tr.t("Свой раздел"));
            XposedHelpers.callMethod(pref, "setFragment", (Object) null);
            XposedHelpers.callMethod(pref, "setOnPreferenceClickListener",
                    MainHook.clickFolder(pref.getClass().getClassLoader(), folder.id));
            Intent intent = new Intent();
            intent.setClassName("ru.nickstokes215.settings1plus", "ru.nickstokes215.settings1plus.FolderActivity");
            intent.putExtra("section", folder.id);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
            XposedHelpers.callMethod(pref, "setIntent", intent);
        } catch (Throwable ignored) {
        }
        try {
            Drawable drawable = MainHook.iconForId(context, folder.id);
            if (drawable == null) {
                drawable = MainHook.entryIcon(context, folder.icon, folder.id);
            }
            if (drawable != null) {
                XposedHelpers.callMethod(pref, "setIcon", drawable);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object clickFolder(ClassLoader classLoader, String id) {
        Class<?> clazz;
        try {
            clazz = XposedHelpers.findClass("androidx.preference.Preference$OnPreferenceClickListener", classLoader);
        } catch (Throwable throwable) {
            clazz = XposedHelpers.findClass("android.support.v7.preference.Preference$OnPreferenceClickListener", classLoader);
        }
        return Proxy.newProxyInstance(classLoader, new Class[]{clazz}, (proxy, method, args) -> {
            if ("onPreferenceClick".equals(method.getName()) && args != null && args.length > 0) {
                Context context = (Context) MainHook.callObject(args[0], "getContext");
                if (context != null) {
                    Intent intent = new Intent();
                    intent.setClassName("ru.nickstokes215.settings1plus", "ru.nickstokes215.settings1plus.FolderActivity");
                    intent.putExtra("section", id);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
                    try {
                        context.startActivity(intent);
                    } catch (Throwable t) {
                        XposedBridge.log("SettingsPlus: раздел не открылся");
                    }
                }
                return Boolean.TRUE;
            }
            return false;
        });
    }

    /** Снимает пометку «бета» только у строки стороннего режима затемнения. */
    private static String stripBeta(String text) {
        if (text == null || text.length() == 0) {
            return "";
        }
        String low = text.toLowerCase(Locale.ROOT);
        if (!low.contains("затемнен") || !low.contains("сторонн")) {
            return text;
        }
        return text.replaceAll("(?i)\\s*\\(\\s*(бета|beta)\\s*\\)", "").trim();
    }

    private static void armUser(Object object, Context context, UserApps userApps) {
        Tr.attach(context);
        Drawable drawable;
        String string = MainHook.cachedText(context, "title_" + userApps.id, "");
        if (string.length() == 0) {
            string = userApps.title;
        }
        try {
            boolean gray = UserApps.isGray(userApps.pkg);
            boolean link = UserApps.isLink(userApps.pkg);
            XposedHelpers.callMethod((Object)object, (String)"setTitle", (Object[])new Object[]{string});
            XposedHelpers.callMethod((Object)object, (String)"setFragment", (Object[])new Object[]{null});
            XposedHelpers.callMethod((Object)object, (String)"setEnabled", (Object[])new Object[]{Boolean.valueOf(!gray)});
            XposedHelpers.callMethod((Object)object, (String)"setSelectable", (Object[])new Object[]{Boolean.valueOf(!gray)});
            if (gray) {
                XposedHelpers.callMethod((Object)object, (String)"setIntent", (Object[])new Object[]{null});
                XposedHelpers.callMethod((Object)object, (String)"setOnPreferenceClickListener", (Object[])new Object[]{null});
            } else {
                XposedHelpers.callMethod((Object)object, (String)"setOnPreferenceClickListener", (Object[])new Object[]{MainHook.clickPackage(object.getClass().getClassLoader(), userApps.pkg, userApps.title)});
                Intent intent = link ? MainHook.linkIntent(userApps.pkg) : MainHook.launchIntent(context, userApps.pkg);
                if (intent != null) {
                    XposedHelpers.callMethod((Object)object, (String)"setIntent", (Object[])new Object[]{intent});
                }
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        try {
            drawable = MainHook.iconForId(context, userApps.id);
            if (drawable == null) {
                drawable = MainHook.entryIcon(context, userApps.icon, userApps.id);
            }
            if (drawable != null) {
                XposedHelpers.callMethod((Object)object, (String)"setIcon", (Object[])new Object[]{drawable});
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        MainHook.hookIconBind(object.getClass());
    }

    private static void removeStale(Object object) {
        ArrayList<String> arrayList = new ArrayList<String>();
        MainHook.collectStale(object, arrayList);
        for (int i = 0; i < arrayList.size(); ++i) {
            Object object2;
            Object object3 = MainHook.callObject(object, "findPreference", arrayList.get(i));
            if (object3 == null || (object2 = MainHook.callObject(object3, "getParent", new Object[0])) == null) continue;
            try {
                XposedHelpers.callMethod((Object)object2, (String)"removePreference", (Object[])new Object[]{object3});
                continue;
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
    }

    private static void collectStale(Object object, ArrayList<String> arrayList) {
        int n;
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        for (int i = 0; i < n; ++i) {
            Object object2 = MainHook.callObject(object, "getPreference", i);
            if (object2 == null) continue;
            String string = MainHook.callString(object2, "getKey");
            if (string != null && string.startsWith("settings_plus_") && MainHook.entryForKey(string) == null) {
                arrayList.add(string);
            }
            if (!MainHook.isGroup(object2)) continue;
            MainHook.collectStale(object2, arrayList);
        }
    }

    private static Object climbToRoot(Object object) {
        Object object2 = object;
        try {
            while (object2 != null) {
                Object object3 = XposedHelpers.callMethod((Object)object2, (String)"getParent", (Object[])new Object[0]);
                if (object3 == null) {
                    return object2;
                }
                object2 = object3;
            }
        }
        catch (Throwable throwable) {
            XposedBridge.log((Throwable)throwable);
        }
        return object2;
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private static void scheduleInject(Object object) {
        Map<Object, Boolean> map = PENDING;
        synchronized (map) {
            if (PENDING.containsKey(object)) {
                return;
            }
            PENDING.put(object, Boolean.TRUE);
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            synchronized (PENDING) {
                PENDING.remove(object);
            }
            try {
                MainHook.inject(object);
            }
            catch (Throwable throwable) {
                XposedBridge.log((String)"SettingsPlus: \u043e\u0448\u0438\u0431\u043a\u0430 \u0432\u0441\u0442\u0430\u0432\u043a\u0438");
                XposedBridge.log((Throwable)throwable);
            }
        }, 60L);
        // Заголовок и фрагмент мобильной сети часто появляются позже первой вставки.
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                MainHook.inject(object);
            }
            catch (Throwable throwable) {
                XposedBridge.log((Throwable)throwable);
            }
        }, 450L);
    }

    /*
     * WARNING - void declaration
     */
    static void markApplying(boolean on) {
        sApplyingOrder = on;
    }

    private static final ThreadLocal<Boolean> DEV_READY = new ThreadLocal<Boolean>();
    private static final java.util.WeakHashMap<Object, Runnable> DEV_TASK = new java.util.WeakHashMap<Object, Runnable>();

    /** Экран разработчика по классу активности, фрагмента или заголовку. Список пунктов здесь не читаем. */
    private static boolean developerActivity(Context context) {
        Tr.attach(context);
        Activity activity = activityOf(context);
        if (activity == null) {
            return false;
        }
        StringBuilder blob = new StringBuilder();
        blob.append(activity.getClass().getName().toLowerCase(Locale.ROOT));
        CharSequence title = activity.getTitle();
        if (title != null) {
            blob.append(' ').append(title.toString().toLowerCase(Locale.ROOT));
        }
        try {
            android.content.Intent intent = activity.getIntent();
            android.os.Bundle extras = intent == null ? null : intent.getExtras();
            if (extras != null) {
                for (String key : extras.keySet()) {
                    Object value = extras.get(key);
                    if (value != null) {
                        blob.append(' ').append(String.valueOf(value).toLowerCase(Locale.ROOT));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        appendFragNames(activity, blob, 0);
        String name = blob.toString();
        return name.contains("developmentsettings")
                || name.contains("development_settings")
                || name.contains("разработчик");
    }

    private static void appendFragNames(Object host, StringBuilder blob, int depth) {
        if (host == null || depth > 3) {
            return;
        }
        String[] methods = {"getSupportFragmentManager", "getFragmentManager", "getChildFragmentManager"};
        for (int i = 0; i < methods.length; i++) {
            try {
                Object manager = de.robv.android.xposed.XposedHelpers.callMethod(host, methods[i]);
                Object raw = de.robv.android.xposed.XposedHelpers.callMethod(manager, "getFragments");
                if (!(raw instanceof java.util.List)) {
                    continue;
                }
                java.util.List<?> list = (java.util.List<?>) raw;
                for (int n = 0; n < list.size(); n++) {
                    Object fragment = list.get(n);
                    if (fragment == null) {
                        continue;
                    }
                    blob.append(' ').append(fragment.getClass().getName().toLowerCase(Locale.ROOT));
                    appendFragNames(fragment, blob, depth + 1);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void inject(Object object) {
        String self = object == null ? "" : object.getClass().getName().toLowerCase(Locale.ROOT);
        if (self.contains("developmentsettings") || self.contains("development_settings")) {
            return;
        }
        Context early = (Context) MainHook.callObject(object, "getContext", new Object[0]);
        if (early != null && developerActivity(early)) {
            // Карту этого экрана не применяем. Любое чтение списка роняет Oxygen, даже с задержкой.
            return;
        }
        if (early != null && "com.oplus.notificationmanager".equals(early.getPackageName())) {
            if (SectionHook.owns(object, early)) {
                SectionHook.apply(object, early);
            } else if (NotifyPatch.owns(object, early)) {
                NotifyPatch.apply(object, early);
            }
            return;
        }
        if (WifiPass.owns(early)) {
            WifiPass.apply(object, early);
            return;
        }
        if (SectionHook.owns(object, early)) {
            SectionHook.apply(object, early);
            return;
        }
        if (NotifyPatch.owns(object, early)) {
            NotifyPatch.apply(object, early);
            return;
        }
        MainHook.scheduleQuietPin(object);
        int added = 0;
        Object object2;
        int n;
        int n2;
        Context context;
        Object object3 = MainHook.findAnchor(object);
        if (object3 == null) {
            MainHook.dumpOnce(object);
            return;
        }
        Object object4 = MainHook.callObject(object3, "getParent", new Object[0]);
        if (object4 == null) {
            object4 = object;
        }
        if ((context = (Context)MainHook.callObject(object3, "getContext", new Object[0])) == null) {
            return;
        }
        if (developerActivity(context)) {
            return;
        }
        MainHook.removeStale(object);
        boolean bl = false;
        for (Entry object5 : ENTRIES) {
            if (MainHook.callObject(object, "findPreference", object5.key) != null) continue;
            bl = true;
            break;
        }
        if (!bl) {
            MainHook.armAll(object, context, object3);
            return;
        }
        int n3 = (Integer)XposedHelpers.callMethod((Object)object4, (String)"getPreferenceCount", (Object[])new Object[0]);
        int n4 = -1;
        for (n2 = 0; n2 < n3; ++n2) {
            Object object5 = MainHook.callObject(object4, "getPreference", n2);
            XposedHelpers.callMethod((Object)object5, (String)"setOrder", (Object[])new Object[]{n2 * 10});
            if (object5 != object3) continue;
            n4 = n2;
        }
        n2 = n4 < 0 ? n3 * 10 : n4 * 10;
        boolean bl2 = false;
        for (n = 0; n < ENTRIES.length; ++n) {
            Entry entry = ENTRIES[n];
            if (MainHook.callObject(object, "findPreference", entry.key) != null || "oxygen".equals(entry.id) && MainHook.treeHasId(object, "oxygen") || (object2 = MainHook.newPreferenceLike(object3, context)) == null) continue;
            XposedHelpers.callMethod((Object)object2, (String)"setKey", (Object[])new Object[]{entry.key});
            XposedHelpers.callMethod((Object)object2, (String)"setTitle", (Object[])new Object[]{MainHook.resolveTitle(context, entry)});
            if (entry.summary != null && entry.summary.length() > 0) {
                XposedHelpers.callMethod((Object)object2, (String)"setSummary", (Object[])new Object[]{entry.summary});
            }
            XposedHelpers.callMethod((Object)object2, (String)"setPersistent", (Object[])new Object[]{false});
            XposedHelpers.callMethod((Object)object2, (String)"setSelectable", (Object[])new Object[]{true});
            XposedHelpers.callMethod((Object)object2, (String)"setVisible", (Object[])new Object[]{true});
            XposedHelpers.callMethod((Object)object2, (String)"setOrder", (Object[])new Object[]{n2 + n + 1});
            try {
                int n5 = (Integer)XposedHelpers.callMethod((Object)object3, (String)"getLayoutResource", (Object[])new Object[0]);
                if (n5 != 0) {
                    XposedHelpers.callMethod((Object)object2, (String)"setLayoutResource", (Object[])new Object[]{n5});
                }
            }
            catch (Throwable throwable) {
                // empty catch block
            }
            MainHook.hookIconBind(object3.getClass());
            MainHook.applyEntryIcon(object2, context);
            Entry entry2 = entry;
            XposedHelpers.callMethod((Object)object2, (String)"setOnPreferenceClickListener", (Object[])new Object[]{MainHook.clickListener(object2.getClass().getClassLoader(), entry2)});
            try {
                Intent intent = MainHook.launchIntent(context, MainHook.resolvePackage(context, entry2));
                if (intent != null) {
                    XposedHelpers.callMethod((Object)object2, (String)"setIntent", (Object[])new Object[]{intent});
                }
            }
            catch (Throwable throwable) {
                // empty catch block
            }
            XposedHelpers.callMethod((Object)object4, (String)"addPreference", (Object[])new Object[]{object2});
            ++added;
        }
        if (added > 0) {
            XposedBridge.log((String)("SettingsPlus: добавлено " + added + " после «" + MainHook.titleOf(object3) + "»"));
        }
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object3, (String)"getOrder", (Object[])new Object[0]);
            for (int i = 0; i < ENTRIES.length; ++i) {
                object2 = MainHook.callObject(object, "findPreference", MainHook.ENTRIES[i].key);
                if (object2 == null) continue;
                XposedHelpers.callMethod((Object)object2, (String)"setOrder", (Object[])new Object[]{n + i + 1});
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        MainHook.armAll(object, context, object3);
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private static void applyHomeOrder(Object object, Context context) {
        Tr.attach(context);
        MainHook.concealOtaBanner(object, context);
        if (sApplyingOrder) {
            return;
        }
        if (!"1".equals(MainHook.cachedText(context, "home_custom", ""))) {
            return;
        }
        try {
            Object object2;
            int n;
            Object v;
            Object object3;
            ArrayList<String> arrayList;
            sApplyingOrder = true;
            MainHook.removeHeaders(object);
            ArrayList<Object> arrayList2 = new ArrayList<Object>();
            ArrayList<ArrayList<Object>> arrayList3 = new ArrayList<ArrayList<Object>>();
            MainHook.collectHome(object, arrayList2, arrayList3);
            int n2 = 0;
            for (int i = 0; i < arrayList3.size(); ++i) {
                n2 += arrayList3.get(i).size();
            }
            if (n2 < 8 || arrayList2.isEmpty()) {
                MainHook.pinAccountOnly(object, context, null);
                return;
            }
            ArrayList<String> arrayList4 = HomeOrder.parseLayout(MainHook.cachedText(context, "home_layout", ""));
            HashMap hashMap = new HashMap();
            for (int i = 0; i < arrayList3.size(); ++i) {
                ArrayList<Object> chunk = arrayList3.get(i);
                for (int j = 0; j < chunk.size(); ++j) {
                    object3 = MainHook.homeId(chunk.get(j));
                    if (object3 == null || hashMap.containsKey(object3)) continue;
                    hashMap.put(object3, chunk.get(j));
                }
            }
            ArrayList<ArrayList<Object>> arrayList5 = new ArrayList<ArrayList<Object>>();
            arrayList = new ArrayList<String>();
            ArrayList<Integer> arrayList6 = new ArrayList<Integer>();
            object3 = new ArrayList();
            ArrayList<String> arrayList7 = new ArrayList<String>();
            String string = MainHook.cachedText(context, "home_head", "");
            int n3 = HomeOrder.clampSize(MainHook.cachedText(context, "home_head_size", "14"));
            for (int i = 0; i < arrayList4.size(); ++i) {
                String string2 = arrayList4.get(i);
                if (HomeOrder.isGap(string2)) {
                    if (!((ArrayList)object3).isEmpty()) {
                        arrayList5.add((ArrayList<Object>)object3);
                        arrayList.add(string);
                        arrayList6.add(n3);
                        object3 = new ArrayList();
                    }
                    string = HomeOrder.gapTitle(string2);
                    n3 = HomeOrder.gapSize(string2);
                    continue;
                }
                if (string2.equals("sep") || string2.startsWith("sep:")) {
                    Object sample = null;
                    java.util.Iterator it = hashMap.values().iterator();
                    if (it.hasNext()) {
                        sample = it.next();
                    }
                    Object sep = sample == null ? null : MainHook.newPreferenceLike(sample, context);
                    if (sep != null) {
                        String sepTitle = "";
                        if (string2.startsWith("sep:")) {
                            try {
                                sepTitle = java.net.URLDecoder.decode(string2.substring(4), "UTF-8");
                            } catch (Throwable ignored) {
                                sepTitle = "";
                            }
                        }
                        try {
                            XposedHelpers.callMethod(sep, "setTitle", sepTitle.length() == 0 ? " " : sepTitle);
                        } catch (Throwable ignored) {
                        }
                        try {
                            XposedHelpers.callMethod(sep, "setSelectable", Boolean.FALSE);
                        } catch (Throwable ignored) {
                        }
                        try {
                            XposedHelpers.callMethod(sep, "setKey", "s1p_home_sep_" + i);
                        } catch (Throwable ignored) {
                        }
                        ((ArrayList)object3).add(sep);
                    }
                    continue;
                }
                v = hashMap.remove(string2);
                if (v == null) continue;
                if (MainHook.isHidden(context, string2)) {
                    MainHook.conceal(v);
                    continue;
                }
                ((ArrayList)object3).add(v);
            }
            if (!((ArrayList)object3).isEmpty()) {
                arrayList5.add((ArrayList<Object>)object3);
                arrayList.add(string);
                arrayList6.add(n3);
            }
            ArrayList arrayList8 = new ArrayList(hashMap.values());
            for (n = 0; n < arrayList8.size(); ++n) {
                v = arrayList8.get(n);
                object2 = MainHook.homeId(v);
                if (object2 != null && MainHook.isHidden(context, (String)object2)) {
                    MainHook.conceal(v);
                    continue;
                }
                if (arrayList5.isEmpty()) {
                    arrayList5.add(new ArrayList());
                    arrayList.add(string);
                    arrayList6.add(n3);
                }
                arrayList5.get(arrayList5.size() - 1).add(v);
            }
            n = MainHook.sameChunks(arrayList3, arrayList5) && MainHook.sameSoft(arrayList7) ? 1 : 0;
            boolean bl = false;
            if (n == 0) {
                ArrayList<Object> arrayList9;
                Object object4;
                int n4;
                for (int i = 0; i < arrayList2.size(); ++i) {
                    MainHook.hookSoftGap(arrayList2.get(i).getClass().getClassLoader(), arrayList2.get(i).getClass().getName());
                }
                MainHook.ensureGroups(object, arrayList2, arrayList5.size(), context);
                MainHook.applyGroupTitles(arrayList2, arrayList, arrayList6);
                MainHook.pinHeaders(object, arrayList2);
                SOFT_GAPS.clear();
                SOFT_GAPS.addAll(arrayList7);
                object2 = new ArrayList();
                for (n4 = 0; n4 < arrayList5.size(); ++n4) {
                    ((ArrayList)object2).addAll((Collection)arrayList5.get(n4));
                }
                for (n4 = 0; n4 < ((ArrayList)object2).size(); ++n4) {
                    object4 = ((ArrayList)object2).get(n4);
                    Object parent = MainHook.callObject(object4, "getParent", new Object[0]);
                    if (parent == null) continue;
                    try {
                        XposedHelpers.callMethod(parent, (String)"removePreference", (Object[])new Object[]{object4});
                        continue;
                    }
                    catch (Throwable throwable) {
                        // empty catch block
                    }
                }
                for (n4 = 0; n4 < arrayList2.size(); ++n4) {
                    object4 = arrayList2.get(n4);
                    ArrayList<Object> arrayList10 = arrayList9 = n4 < arrayList5.size() ? arrayList5.get(n4) : new ArrayList();
                    if (arrayList9.isEmpty()) {
                        MainHook.hideIfEmpty(object4);
                        continue;
                    }
                    try {
                        XposedHelpers.callMethod(object4, (String)"setVisible", (Object[])new Object[]{true});
                        XposedHelpers.callMethod(object4, (String)"setOrder", (Object[])new Object[]{n4});
                    }
                    catch (Throwable throwable) {
                        // empty catch block
                    }
                    for (int i = 0; i < arrayList9.size(); ++i) {
                        try {
                            XposedHelpers.callMethod(object4, (String)"addPreference", (Object[])new Object[]{arrayList9.get(i)});
                            XposedHelpers.callMethod((Object)arrayList9.get(i), (String)"setOrder", (Object[])new Object[]{i});
                            continue;
                        }
                        catch (Throwable throwable) {
                            XposedBridge.log((String)"SettingsPlus: \u043d\u0435 \u043f\u0435\u0440\u0435\u0441\u0442\u0430\u0432\u0438\u0442\u044c \u043f\u0443\u043d\u043a\u0442");
                            XposedBridge.log((Throwable)throwable);
                        }
                    }
                    String string3 = n4 < arrayList.size() ? (String)arrayList.get(n4) : "";
                    int n5 = n4 < arrayList6.size() ? arrayList6.get(n4) : 14;
                    MainHook.nameGroup(object4, string3, n5);
                }
                MainHook.pinHeaders(object, arrayList2);
                bl = true;
            }
            boolean bl2 = MainHook.pinAccountOnly(object, context, arrayList2);
            if (bl || bl2) {
                MainHook.stickToTop(context);
            }
            XposedBridge.log((String)"SettingsPlus: \u043f\u043e\u0440\u044f\u0434\u043e\u043a \u0433\u043b\u0430\u0432\u043d\u043e\u0439 \u043e\u0431\u043d\u043e\u0432\u043b\u0451\u043d");
        }
        catch (Throwable throwable) {
            XposedBridge.log((String)"SettingsPlus: \u043f\u043e\u0440\u044f\u0434\u043e\u043a \u0433\u043b\u0430\u0432\u043d\u043e\u0439 \u043d\u0435 \u043f\u0440\u0438\u043c\u0435\u043d\u0451\u043d");
            XposedBridge.log((Throwable)throwable);
        }
        finally {
            sApplyingOrder = false;
        }
    }

    private static void pinHeaders(Object object, ArrayList<Object> arrayList) {
        int n;
        Object object2;
        Object object3 = object2 = arrayList == null || arrayList.isEmpty() ? object : MainHook.callObject(arrayList.get(0), "getParent", new Object[0]);
        if (object2 == null) {
            object2 = object;
        }
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object2, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        int n2 = -2000;
        for (int i = 0; i < n; ++i) {
            Object object4 = MainHook.callObject(object2, "getPreference", i);
            if (object4 == null || MainHook.isGroup(object4) || MainHook.homeId(object4) != null || MainHook.isAccountPref(object4)) continue;
            try {
                XposedHelpers.callMethod((Object)object4, (String)"setOrder", (Object[])new Object[]{n2});
                ++n2;
                continue;
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
    }

    private static void placeAccount(Object object, ArrayList<Object> arrayList, ArrayList<String> arrayList2, Context context) {
        Tr.attach(context);
        MainHook.pinAccountOnly(object, context, arrayList);
    }

    private static void scheduleQuietPin(Object object) {
        if (object == null) {
            return;
        }
        Map<Object, Boolean> map = QUIET_PIN;
        synchronized (map) {
            if (QUIET_PIN.containsKey(object)) {
                return;
            }
            QUIET_PIN.put(object, Boolean.TRUE);
        }
        Handler handler = new Handler(Looper.getMainLooper());
        long[] delays = new long[]{80L, 350L, 900L};
        for (int i = 0; i < delays.length; ++i) {
            handler.postDelayed(() -> {
                if (sApplyingOrder) {
                    return;
                }
                try {
                    sApplyingOrder = true;
                    Context context = (Context)MainHook.callObject(object, "getContext", new Object[0]);
                    if (context != null) {
                        MainHook.pinAccountOnly(object, context, null);
                    }
                }
                catch (Throwable throwable) {
                    // тихий прижим карточки, без прокрутки списка
                }
                finally {
                    sApplyingOrder = false;
                }
            }, delays[i]);
        }
        handler.postDelayed(() -> {
            Map<Object, Boolean> done = QUIET_PIN;
            synchronized (done) {
                QUIET_PIN.remove(object);
            }
        }, 1100L);
    }

    private void hookAccountSummary(ClassLoader classLoader) {
        String[] names = new String[]{"androidx.preference.Preference", "android.support.v7.preference.Preference"};
        for (int i = 0; i < names.length; ++i) {
            Class clazz;
            try {
                clazz = XposedHelpers.findClass((String)names[i], (ClassLoader)classLoader);
            }
            catch (Throwable throwable) {
                continue;
            }
            try {
                XposedBridge.hookAllMethods((Class)clazz, (String)"setSummary", (XC_MethodHook)new XC_MethodHook(){

                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                        if (sApplyingOrder || methodHookParam.thisObject == null) {
                            return;
                        }
                        if (!MainHook.isAccountPref(methodHookParam.thisObject)) {
                            return;
                        }
                        MainHook.rememberAccountLaunch(methodHookParam.thisObject);
                        Object object = MainHook.climbToRoot(methodHookParam.thisObject);
                        if (object == null) {
                            return;
                        }
                        Context context = (Context)MainHook.callObject(methodHookParam.thisObject, "getContext", new Object[0]);
                        try {
                            sApplyingOrder = true;
                            MainHook.pinAccountOnly(object, context, null);
                        }
                        catch (Throwable throwable) {
                        }
                        finally {
                            sApplyingOrder = false;
                        }
                        MainHook.scheduleQuietPin(object);
                    }
                });
            }
            catch (Throwable throwable) {
                XposedBridge.log((String)"SettingsPlus: не хукнуть setSummary");
            }
        }
    }

    private static boolean pinAccountOnly(Object object, Context context, ArrayList<Object> arrayList) {
        Tr.attach(context);
        Object object2;
        if (object == null) {
            return false;
        }
        Object object3 = MainHook.findAccount(object);
        if (object3 == null) {
            return false;
        }
        Object object4 = MainHook.callObject(object3, "getParent", new Object[0]);
        Object object5 = object3;
        while (object4 != null && (object2 = MainHook.callObject(object4, "getParent", new Object[0])) != null) {
            object5 = object4;
            object4 = object2;
        }
        if (object4 == null) {
            object4 = object;
        }
        boolean bl = MainHook.undoAccountHeader(object4, object3);
        if (MainHook.isHidden(context, "account")) {
            MainHook.conceal(object3);
            return true;
        }
        Object object6 = MainHook.callObject(object3, "getParent", new Object[0]);
        int siblings = 0;
        if (object6 != null) {
            try {
                siblings = (Integer)XposedHelpers.callMethod((Object)object6, (String)"getPreferenceCount", (Object[])new Object[0]);
            }
            catch (Throwable throwable) {
                siblings = 0;
            }
        }
        if (object6 != null && object6 != object4 && MainHook.isGroup(object6) && (MainHook.groupHasHomeItems(object6, object3) || siblings >= 3)) {
            try {
                XposedHelpers.callMethod((Object)object6, (String)"removePreference", (Object[])new Object[]{object3});
                XposedHelpers.callMethod((Object)object4, (String)"addPreference", (Object[])new Object[]{object3});
                XposedHelpers.callMethod((Object)object3, (String)"setOrder", (Object[])new Object[]{-1});
                object5 = object3;
                bl = true;
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
        try {
            int n;
            if (Boolean.FALSE.equals(XposedHelpers.callMethod((Object)object5, (String)"isVisible", (Object[])new Object[0]))) {
                XposedHelpers.callMethod((Object)object5, (String)"setVisible", (Object[])new Object[]{true});
                bl = true;
            }
            if ((n = ((Integer)XposedHelpers.callMethod((Object)object5, (String)"getOrder", (Object[])new Object[0])).intValue()) != -1) {
                XposedHelpers.callMethod((Object)object5, (String)"setOrder", (Object[])new Object[]{-1});
                bl = true;
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        String string = MainHook.cachedText(context, "title_account", "");
        int n = HomeOrder.clampSize(MainHook.cachedText(context, "title_account_size", "14"));
        object6 = MainHook.callObject(object3, "getParent", new Object[0]);
        if (string.length() > 0 && object6 != null && object6 != object4 && MainHook.isGroup(object6) && !MainHook.groupHasHomeItems(object6, object3)) {
            MainHook.nameGroup(object6, string, n);
        }
        if (arrayList != null) {
            for (int i = 0; i < arrayList.size(); ++i) {
                if (arrayList.get(i) == object5) continue;
                try {
                    int n2 = (Integer)XposedHelpers.callMethod((Object)arrayList.get(i), (String)"getOrder", (Object[])new Object[0]);
                    if (n2 == i) continue;
                    XposedHelpers.callMethod((Object)arrayList.get(i), (String)"setOrder", (Object[])new Object[]{i});
                    bl = true;
                    continue;
                }
                catch (Throwable throwable) {
                    // empty catch block
                }
            }
        }
        return bl;
    }

    /** Карточка «Обновление программного обеспечения» над аккаунтом. Пункт «Система и обновления» не трогаем. */
    private static void concealOtaBanner(Object object, Context context) {
        Tr.attach(context);
        if (object == null || context == null) {
            return;
        }
        boolean hide = "1".equals(MainHook.liveText(context, "hide_home_ota"));
        boolean never = "1".equals(MainHook.liveText(context, "home_ota_never"));
        if (!hide && !never) {
            return;
        }
        if (MainHook.systemUpdatePage(object)) {
            return;
        }
        MainHook.hideOtaNodes(object, 0);
    }

    private static boolean systemUpdatePage(Object object) {
        String title = MainHook.titleOf(object).toLowerCase(java.util.Locale.ROOT);
        return title.startsWith("система и обнов");
    }

    private static String liveText(Context context, String key) {
        Tr.attach(context);
        long now = android.os.SystemClock.uptimeMillis();
        if (now - OTA_READ_AT > 1000L) {
            OTA_HIDE = MainHook.readFresh(context, "hide_home_ota");
            OTA_NEVER = MainHook.readFresh(context, "home_ota_never");
            OTA_READ_AT = now;
        }
        if ("home_ota_never".equals(key)) {
            return OTA_NEVER;
        }
        return OTA_HIDE;
    }

    private static String readFresh(Context context, String key) {
        Tr.attach(context);
        String value = MainHook.readProvider(context, key);
        if (value == null || value.length() == 0) {
            value = MainHook.readXposedPrefs(key);
        }
        value = value == null ? "" : value.trim();
        TEXT_CACHE.put(key, value);
        return value;
    }

    private static void hideOtaBound(Object pref, Object holder) {
        try {
            Context context = (Context) MainHook.callObject(pref, "getContext", new Object[0]);
            if (context == null) {
                return;
            }
            if (!"1".equals(MainHook.liveText(context, "hide_home_ota"))
                    && !"1".equals(MainHook.liveText(context, "home_ota_never"))) {
                return;
            }
            if (MainHook.systemAncestor(pref)) {
                return;
            }
            Object item = null;
            try {
                item = XposedHelpers.getObjectField(holder, "itemView");
            } catch (Throwable ignored) {
            }
            boolean match = MainHook.otaBanner(pref) || (item instanceof View && MainHook.viewSaysOta((View) item));
            if (!match) {
                return;
            }
            MainHook.conceal(pref);
            if (item instanceof View) {
                View row = (View) item;
                row.setVisibility(View.GONE);
                ViewGroup.LayoutParams lp = row.getLayoutParams();
                if (lp != null) {
                    lp.height = 0;
                    row.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean systemAncestor(Object pref) {
        Object node = pref;
        for (int i = 0; i < 8 && node != null; i++) {
            if (MainHook.systemUpdatePage(node)) {
                return true;
            }
            try {
                node = MainHook.callObject(node, "getParent", new Object[0]);
            } catch (Throwable throwable) {
                return false;
            }
        }
        return false;
    }

    private static boolean viewSaysOta(View view) {
        if (view instanceof TextView) {
            String text = ((TextView) view).getText().toString().toLowerCase(Locale.ROOT).trim();
            if (text.startsWith("обновление программного")
                    || text.startsWith("software update")
                    || text.startsWith("system update")
                    || text.startsWith("чтобы воспользоваться новыми функциями")) {
                return true;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (MainHook.viewSaysOta(group.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void sweepOta(View view) {
        if (view instanceof TextView) {
            String text = ((TextView) view).getText().toString().toLowerCase(Locale.ROOT).trim();
            if (text.startsWith("обновление программного")
                    || text.startsWith("software update")
                    || text.startsWith("system update")
                    || text.startsWith("чтобы воспользоваться новыми функциями")) {
                MainHook.hideCard(view);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                MainHook.sweepOta(group.getChildAt(i));
            }
        }
    }

    private static void hideCard(View text) {
        float density = text.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            density = 3f;
        }
        int maxCard = Math.round(280f * density);
        View card = text;
        android.view.ViewParent parent = text.getParent();
        for (int i = 0; i < 14 && parent instanceof View; i++) {
            View next = (View) parent;
            if (next.getId() == android.R.id.content) {
                break;
            }
            String name = next.getClass().getName();
            if (name.contains("RecyclerView") || name.contains("Coordinator")
                    || name.contains("NestedScroll") || name.contains("ScrollView")) {
                break;
            }
            if (next instanceof ViewGroup && ((ViewGroup) next).getChildCount() > 8) {
                break;
            }
            if (!MainHook.onlyOta(next)) {
                break;
            }
            int height = next.getHeight();
            if (height > maxCard) {
                break;
            }
            card = next;
            parent = next.getParent();
        }
        text.setTag(OTA_DEAD, Boolean.TRUE);
        card.setTag(OTA_DEAD, Boolean.TRUE);
        if (card.getParent() instanceof ViewGroup) {
            ViewGroup holder = (ViewGroup) card.getParent();
            if (holder.getLayoutTransition() != null) {
                holder.setLayoutTransition(null);
            }
        }
        card.setAlpha(0f);
        card.setVisibility(View.GONE);
        card.setClickable(false);
        ViewGroup.LayoutParams lp = card.getLayoutParams();
        if (lp != null) {
            lp.height = 0;
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) lp).topMargin = 0;
                ((ViewGroup.MarginLayoutParams) lp).bottomMargin = 0;
            }
            card.setLayoutParams(lp);
        }
    }

    /** Родитель годится в карточку, только если в нём нет чужого текста. Аккаунт и поиск так не прячутся. */
    private static boolean onlyOta(View view) {
        String[] bag = new String[8];
        int[] count = new int[] {0};
        MainHook.collectOta(view, bag, count);
        if (count[0] == 0) {
            return false;
        }
        for (int i = 0; i < count[0]; i++) {
            if (!MainHook.otaPhrase(bag[i])) {
                return false;
            }
        }
        return true;
    }

    private static void collectOta(View view, String[] bag, int[] count) {
        if (count[0] >= bag.length || view == null) {
            return;
        }
        if (view instanceof TextView) {
            CharSequence cs = ((TextView) view).getText();
            if (cs != null) {
                String text = cs.toString().trim().toLowerCase(Locale.ROOT);
                if (text.length() >= 2 && count[0] < bag.length) {
                    bag[count[0]] = text;
                    count[0] = count[0] + 1;
                }
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int limit = Math.min(group.getChildCount(), 12);
            for (int i = 0; i < limit; i++) {
                MainHook.collectOta(group.getChildAt(i), bag, count);
                if (count[0] >= bag.length) {
                    return;
                }
            }
        }
    }

    private static boolean otaPhrase(String text) {
        return text.startsWith("обновление программного")
                || text.startsWith("software update")
                || text.startsWith("system update")
                || text.startsWith("чтобы воспользоваться новыми функциями")
                || text.equals("обновление системы");
    }

    private static boolean homeScreen(Object object, int depth) {
        if (object == null || depth > 6) {
            return false;
        }
        String title = MainHook.titleOf(object).toLowerCase(java.util.Locale.ROOT);
        if (title.startsWith("система и обнов")) {
            return true;
        }
        if (!MainHook.isGroup(object)) {
            return false;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(object, "getPreferenceCount", new Object[0]);
        } catch (Throwable throwable) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            if (MainHook.homeScreen(MainHook.callObject(object, "getPreference", i), depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static void hideOtaNodes(Object object, int depth) {
        if (object == null || depth > 6 || !MainHook.isGroup(object)) {
            return;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(object, "getPreferenceCount", new Object[0]);
        } catch (Throwable throwable) {
            return;
        }
        for (int i = count - 1; i >= 0; i--) {
            Object child = MainHook.callObject(object, "getPreference", i);
            if (child == null) {
                continue;
            }
            if (MainHook.isGroup(child)) {
                if (!MainHook.systemUpdatePage(child) && MainHook.otaBanner(child)) {
                    MainHook.conceal(child);
                }
                MainHook.hideOtaNodes(child, depth + 1);
                continue;
            }
            if (MainHook.otaBanner(child)) {
                MainHook.conceal(child);
            }
        }
    }

    private static boolean otaBanner(Object object) {
        String title = MainHook.titleOf(object).toLowerCase(java.util.Locale.ROOT);
        if (title.startsWith("система и обнов")) {
            return false;
        }
        if (title.startsWith("обновление программного") || title.startsWith("software update")
                || title.startsWith("system update") || title.equals("обновление системы")
                || title.contains("чтобы воспользоваться новыми функциями")) {
            return true;
        }
        String key = MainHook.callString(object, "getKey");
        if (key != null) {
            String lower = key.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("ota") || lower.contains("software_update") || lower.contains("rom_update")) {
                return true;
            }
        }
        try {
            Intent intent = (Intent) MainHook.callObject(object, "getIntent", new Object[0]);
            if (intent != null) {
                String pkg = intent.getPackage();
                if (pkg == null && intent.getComponent() != null) {
                    pkg = intent.getComponent().getPackageName();
                }
                if ("com.oplus.ota".equals(pkg) || "com.oplus.sau".equals(pkg)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void stickToTop(Context context) {
        Tr.attach(context);
        Activity activity = MainHook.activityOf(context);
        if (activity == null) {
            return;
        }
        View view = activity.getWindow().getDecorView();
        Handler handler = new Handler(Looper.getMainLooper());
        long[] lArray = new long[]{0L, 250L, 700L};
        for (int i = 0; i < lArray.length; ++i) {
            handler.postDelayed(() -> MainHook.revealTop(view), lArray[i]);
        }
    }

    private static Activity activityOf(Context context) {
        Tr.attach(context);
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity)context;
            }
            context = ((ContextWrapper)context).getBaseContext();
        }
        return null;
    }

    private static void revealTop(View view) {
        if (view == null) {
            return;
        }
        String string = view.getClass().getName();
        if (string.contains("RecyclerView")) {
            try {
                XposedHelpers.callMethod((Object)view, (String)"stopScroll", (Object[])new Object[0]);
                XposedHelpers.callMethod((Object)view, (String)"scrollToPosition", (Object[])new Object[]{0});
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
        if (string.contains("AppBarLayout")) {
            try {
                XposedHelpers.callMethod((Object)view, (String)"setExpanded", (Object[])new Object[]{Boolean.TRUE, Boolean.FALSE});
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup)view;
            for (int i = 0; i < viewGroup.getChildCount(); ++i) {
                MainHook.revealTop(viewGroup.getChildAt(i));
            }
        }
    }

    private static boolean undoAccountHeader(Object object, Object object2) {
        boolean bl = false;
        Object object3 = MainHook.callObject(object2, "getParent", new Object[0]);
        if (object3 != null && "settings_plus_header_account".equals(MainHook.callString(object3, "getKey"))) {
            try {
                XposedHelpers.callMethod((Object)object3, (String)"removePreference", (Object[])new Object[]{object2});
                XposedHelpers.callMethod((Object)object, (String)"addPreference", (Object[])new Object[]{object2});
                bl = true;
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
        if (MainHook.removeAccountHeader(object)) {
            bl = true;
        }
        return bl;
    }

    private static Object ensureAccountHeader(Object object, ArrayList<Object> arrayList, Context context, String string, int n) {
        Tr.attach(context);
        Object object2 = null;
        try {
            int n2 = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
            for (int i = 0; i < n2; ++i) {
                String string2;
                Object object3 = MainHook.callObject(object, "getPreference", i);
                if (object3 == null || !"settings_plus_header_account".equals(string2 = MainHook.callString(object3, "getKey"))) continue;
                object2 = object3;
                break;
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        if (object2 != null && MainHook.isPlainCategory(object2)) {
            MainHook.detachChildren(object2, object);
            try {
                XposedHelpers.callMethod((Object)object, (String)"removePreference", (Object[])new Object[]{object2});
            }
            catch (Throwable throwable) {
                // empty catch block
            }
            object2 = null;
        }
        if (object2 == null && arrayList != null && !arrayList.isEmpty()) {
            object2 = MainHook.cloneGroup(arrayList.get(0), context);
        }
        if (object2 == null) {
            object2 = MainHook.newAccountHeader(context);
        }
        if (object2 != null && MainHook.callString(object2, "getKey") == null) {
            try {
                XposedHelpers.callMethod((Object)object2, (String)"setKey", (Object[])new Object[]{"settings_plus_header_account"});
                XposedHelpers.callMethod((Object)object2, (String)"setPersistent", (Object[])new Object[]{false});
                XposedHelpers.callMethod((Object)object2, (String)"setSelectable", (Object[])new Object[]{false});
                XposedHelpers.callMethod((Object)object2, (String)"setVisible", (Object[])new Object[]{true});
                XposedHelpers.callMethod((Object)object, (String)"addPreference", (Object[])new Object[]{object2});
                MainHook.hookSoftGap(object2.getClass().getClassLoader(), object2.getClass().getName());
            }
            catch (Throwable throwable) {
                XposedBridge.log((String)"SettingsPlus: \u043d\u0435 \u0441\u043e\u0437\u0434\u0430\u0442\u044c \u0437\u0430\u0433\u043e\u043b\u043e\u0432\u043e\u043a \u0430\u043a\u043a\u0430\u0443\u043d\u0442\u0430");
                XposedBridge.log((Throwable)throwable);
                object2 = null;
            }
        } else if (object2 != null) {
            MainHook.hookSoftGap(object2.getClass().getClassLoader(), object2.getClass().getName());
        }
        if (object2 != null) {
            MainHook.nameGroup(object2, string, n);
        }
        return object2;
    }

    private static boolean isPlainCategory(Object object) {
        String string = object.getClass().getName();
        return "androidx.preference.PreferenceCategory".equals(string) || "android.support.v7.preference.PreferenceCategory".equals(string);
    }

    private static void detachChildren(Object object, Object object2) {
        Object object3;
        int n;
        int n2;
        try {
            n2 = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        ArrayList arrayList = new ArrayList();
        for (n = 0; n < n2; ++n) {
            object3 = MainHook.callObject(object, "getPreference", n);
            if (object3 == null) continue;
            arrayList.add(object3);
        }
        for (n = 0; n < arrayList.size(); ++n) {
            object3 = arrayList.get(n);
            try {
                XposedHelpers.callMethod((Object)object, (String)"removePreference", (Object[])new Object[]{object3});
                XposedHelpers.callMethod((Object)object2, (String)"addPreference", (Object[])new Object[]{object3});
                continue;
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
    }

    private static Object newAccountHeader(Context context) {
        Tr.attach(context);
        if (context == null) {
            return null;
        }
        String[] stringArray = new String[]{"com.coui.appcompat.preference.COUIPreferenceCategory", "androidx.preference.PreferenceCategory", "android.support.v7.preference.PreferenceCategory"};
        for (int i = 0; i < stringArray.length; ++i) {
            try {
                Class clazz = XposedHelpers.findClass((String)stringArray[i], (ClassLoader)context.getClassLoader());
                return XposedHelpers.newInstance((Class)clazz, (Object[])new Object[]{context});
            }
            catch (Throwable throwable) {
                continue;
            }
        }
        return null;
    }

    private static boolean removeAccountHeader(Object object) {
        try {
            int n = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
            for (int i = 0; i < n; ++i) {
                String string;
                Object object2 = MainHook.callObject(object, "getPreference", i);
                if (object2 == null || !"settings_plus_header_account".equals(string = MainHook.callString(object2, "getKey"))) continue;
                XposedHelpers.callMethod((Object)object, (String)"removePreference", (Object[])new Object[]{object2});
                return true;
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        return false;
    }

    private static Object findAccount(Object object) {
        int n;
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return null;
        }
        for (int i = 0; i < n; ++i) {
            Object object2;
            Object object3 = MainHook.callObject(object, "getPreference", i);
            if (object3 == null) continue;
            if (!MainHook.isGroup(object3) && MainHook.isAccountPref(object3)) {
                return object3;
            }
            if (!MainHook.isGroup(object3) || (object2 = MainHook.findAccount(object3)) == null) continue;
            return object2;
        }
        return null;
    }

    private static boolean groupHasHomeItems(Object object, Object object2) {
        int n;
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return false;
        }
        for (int i = 0; i < n; ++i) {
            Object object3 = MainHook.callObject(object, "getPreference", i);
            if (object3 == null || object3 == object2 || !(MainHook.isGroup(object3) ? MainHook.groupHasHomeItems(object3, object2) : MainHook.homeId(object3) != null)) continue;
            return true;
        }
        return false;
    }

    private static boolean isAccountPref(Object object) {
        String string = MainHook.summaryOf(object).toLowerCase(Locale.ROOT);
        if (string.contains("\u0441\u0432\u0435\u0434\u0435\u043d\u0438\u044f\u043c\u0438 \u043e\u0431 \u0430\u043a\u043a\u0430\u0443\u043d\u0442\u0435") || string.contains("\u043e\u0431 \u0430\u043a\u043a\u0430\u0443\u043d\u0442\u0435 \u0438 \u0435\u0433\u043e") || string.contains("account") && string.contains("security")) {
            return true;
        }
        String string2 = object.getClass().getName().toLowerCase(Locale.ROOT);
        if (string2.contains("homepage") && (string2.contains("account") || string2.contains("userinfo") || string2.contains("userheader"))) {
            return true;
        }
        String string3 = MainHook.callString(object, "getKey");
        if (string3 == null) {
            return false;
        }
        String string4 = string3.toLowerCase(Locale.ROOT);
        return string4.contains("account") && (string4.contains("header") || string4.contains("homepage") || string4.contains("top"));
    }

    private static String summaryOf(Object object) {
        try {
            Object object2 = MainHook.callObject(object, "getSummary", new Object[0]);
            return object2 == null ? "" : object2.toString();
        }
        catch (Throwable throwable) {
            return "";
        }
    }

    private static boolean isHidden(Context context, String string) {
        Tr.attach(context);
        if ("oplus_account".equals(string)) {
            return !"0".equals(MainHook.cachedText(context, "hide_oplus_account", "1"));
        }
        return "1".equals(MainHook.cachedText(context, "hide_" + string, ""));
    }

    private static Intent sAccountIntent;
    private static String sAccountFragment;

    private static void rememberAccountLaunch(Object pref) {
        if (pref == null) {
            return;
        }
        try {
            Intent intent = (Intent)MainHook.callObject(pref, "getIntent", new Object[0]);
            if (intent != null) {
                sAccountIntent = new Intent(intent);
                XposedBridge.log((String)("SettingsPlus: аккаунт открывает " + intent));
            }
        } catch (Throwable ignored) {
        }
        try {
            String fragment = MainHook.callString(pref, "getFragment");
            if (fragment != null && fragment.length() > 0) {
                sAccountFragment = fragment;
                XposedBridge.log((String)("SettingsPlus: аккаунт fragment " + fragment));
            }
        } catch (Throwable ignored) {
        }
        XposedBridge.log((String)("SettingsPlus: аккаунт класс " + pref.getClass().getName()));
    }

    private static void ensureAccountTile(Object root, Context context, Object anchor) {
        Tr.attach(context);
        if (root == null || context == null || anchor == null) {
            return;
        }
        String key = "settings_plus_oplus_account";
        Object existing = MainHook.callObject(root, "findPreference", key);
        if (MainHook.isHidden(context, "oplus_account")) {
            MainHook.conceal(existing);
            return;
        }
        Object pref = existing;
        if (pref == null) {
            pref = MainHook.newPreferenceLike(anchor, context);
            if (pref == null) {
                return;
            }
            try {
                XposedHelpers.callMethod(pref, "setKey", new Object[]{key});
                XposedHelpers.callMethod(pref, "setPersistent", new Object[]{Boolean.FALSE});
                XposedHelpers.callMethod(pref, "setSelectable", new Object[]{Boolean.TRUE});
                int layout = (Integer)XposedHelpers.callMethod(anchor, "getLayoutResource", new Object[0]);
                if (layout != 0) {
                    XposedHelpers.callMethod(pref, "setLayoutResource", new Object[]{layout});
                }
            } catch (Throwable ignored) {
            }
            Object parent = MainHook.callObject(anchor, "getParent", new Object[0]);
            if (parent == null) {
                parent = root;
            }
            try {
                sApplyingOrder = true;
                XposedHelpers.callMethod(parent, "addPreference", new Object[]{pref});
            } catch (Throwable throwable) {
                XposedBridge.log((String)"SettingsPlus: не добавить пункт аккаунта");
            } finally {
                sApplyingOrder = false;
            }
        }
        String title = MainHook.cachedText(context, "title_oplus_account", "");
        if (title.length() == 0) {
            title = "OnePlus";
        }
        Intent intent = MainHook.accountIntent();
        try {
            XposedHelpers.callMethod(pref, "setTitle", new Object[]{title});
            XposedHelpers.callMethod(pref, "setVisible", new Object[]{Boolean.TRUE});
            XposedHelpers.callMethod(pref, "setFragment", new Object[]{null});
            XposedHelpers.callMethod(pref, "setIntent", new Object[]{intent});
            XposedHelpers.callMethod(pref, "setOnPreferenceClickListener", new Object[]{MainHook.clickIntent(pref.getClass().getClassLoader(), intent)});
        } catch (Throwable ignored) {
        }
        Drawable icon = MainHook.iconForId(context, "oplus_account");
        if (icon == null) {
            icon = MainHook.entryIcon(context, "assets/ic_red_oneplus.png", "oplus_account");
        }
        MainHook.applyDrawable(pref, icon);
        MainHook.hookIconBind(pref.getClass());
    }

    private static Intent accountIntent() {
        Intent intent = new Intent();
        intent.setClassName("com.oneplus.account", "com.platform.account.market.open");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    private static Object clickIntent(ClassLoader loader, Intent intent) {
        Class<?> iface;
        try {
            iface = XposedHelpers.findClass("androidx.preference.Preference$OnPreferenceClickListener", loader);
        } catch (Throwable throwable) {
            iface = XposedHelpers.findClass("android.support.v7.preference.Preference$OnPreferenceClickListener", loader);
        }
        final Intent open = new Intent(intent);
        return Proxy.newProxyInstance(loader, new Class[]{iface}, (proxy, method, args) -> {
            if ("onPreferenceClick".equals(method.getName()) && args != null && args.length > 0) {
                Context ctx = (Context)MainHook.callObject(args[0], "getContext", new Object[0]);
                try {
                    ctx.startActivity(open);
                } catch (Throwable first) {
                    try {
                        Intent center = new Intent("com.oplus.account.action.USER_CENTER");
                        center.setPackage("com.oneplus.account");
                        center.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        ctx.startActivity(center);
                    } catch (Throwable second) {
                        try {
                            if (sAccountIntent != null) {
                                Intent copy = new Intent(sAccountIntent);
                                copy.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                ctx.startActivity(copy);
                            } else if (sAccountFragment != null && sAccountFragment.length() > 0) {
                                Intent fragmentIntent = new Intent();
                                fragmentIntent.setClassName("com.android.settings", "com.android.settings.Settings");
                                fragmentIntent.putExtra(":settings:show_fragment", sAccountFragment);
                                fragmentIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                ctx.startActivity(fragmentIntent);
                            } else {
                                throw second;
                            }
                        } catch (Throwable ignored) {
                            XposedBridge.log((String)"SettingsPlus: аккаунт не открылся");
                        }
                    }
                }
                return Boolean.TRUE;
            }
            return false;
        });
    }

    private static void conceal(Object object) {
        if (object == null) {
            return;
        }
        try {
            XposedHelpers.callMethod((Object)object, (String)"setVisible", (Object[])new Object[]{false});
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        Object object2 = MainHook.callObject(object, "getParent", new Object[0]);
        if (object2 == null) {
            return;
        }
        try {
            XposedHelpers.callMethod((Object)object2, (String)"removePreference", (Object[])new Object[]{object});
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private static void ensureGroups(Object object, ArrayList<Object> arrayList, int n, Context context) {
        Tr.attach(context);
        if (arrayList.size() >= n || arrayList.isEmpty()) {
            return;
        }
        Object object2 = MainHook.callObject(arrayList.get(0), "getParent", new Object[0]);
        if (object2 == null) {
            object2 = object;
        }
        Object object3 = arrayList.get(0);
        while (arrayList.size() < n) {
            Object object4 = MainHook.cloneGroup(object3, context);
            if (object4 == null) {
                XposedBridge.log((String)"SettingsPlus: \u043a\u0430\u0440\u0442\u043e\u0447\u043a\u0443 \u043d\u0435 \u043a\u043b\u043e\u043d\u0438\u0440\u043e\u0432\u0430\u0442\u044c, \u043e\u0442\u0441\u0442\u0443\u043f \u043e\u0441\u0442\u0430\u043d\u0435\u0442\u0441\u044f \u0432 \u043f\u0440\u0435\u0434\u044b\u0434\u0443\u0449\u0435\u0439");
                break;
            }
            try {
                int n2 = (Integer)XposedHelpers.callMethod((Object)object3, (String)"getLayoutResource", (Object[])new Object[0]);
                if (n2 != 0) {
                    XposedHelpers.callMethod((Object)object4, (String)"setLayoutResource", (Object[])new Object[]{n2});
                }
            }
            catch (Throwable throwable) {
                // empty catch block
            }
            try {
                XposedHelpers.callMethod((Object)object4, (String)"setKey", (Object[])new Object[]{"settings_plus_card_" + arrayList.size()});
                XposedHelpers.callMethod((Object)object4, (String)"setPersistent", (Object[])new Object[]{false});
                XposedHelpers.callMethod((Object)object4, (String)"setVisible", (Object[])new Object[]{true});
                XposedHelpers.callMethod((Object)object4, (String)"setOrder", (Object[])new Object[]{arrayList.size()});
                XposedHelpers.callMethod((Object)object2, (String)"addPreference", (Object[])new Object[]{object4});
            }
            catch (Throwable throwable) {
                XposedBridge.log((String)"SettingsPlus: \u043d\u0435 \u0434\u043e\u0431\u0430\u0432\u0438\u0442\u044c \u043a\u0430\u0440\u0442\u043e\u0447\u043a\u0443");
                XposedBridge.log((Throwable)throwable);
                break;
            }
            arrayList.add(object4);
            MainHook.hookSoftGap(object4.getClass().getClassLoader(), object4.getClass().getName());
        }
    }

    private static Object cloneGroup(Object object, Context context) {
        Tr.attach(context);
        try {
            return XposedHelpers.newInstance(object.getClass(), (Object[])new Object[]{context});
        }
        catch (Throwable throwable) {
            try {
                return XposedHelpers.newInstance(object.getClass(), (Object[])new Object[]{context, null});
            }
            catch (Throwable throwable2) {
                XposedBridge.log((String)"SettingsPlus: \u043a\u043e\u043d\u0441\u0442\u0440\u0443\u043a\u0442\u043e\u0440 \u043a\u0430\u0440\u0442\u043e\u0447\u043a\u0438 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u0435\u043d");
                XposedBridge.log((Throwable)throwable2);
                return null;
            }
        }
    }

    private static void applyGroupTitles(ArrayList<Object> arrayList, ArrayList<String> arrayList2, ArrayList<Integer> arrayList3) {
        for (int i = 0; i < arrayList.size(); ++i) {
            String string = i < arrayList2.size() && arrayList2.get(i) != null ? arrayList2.get(i) : "";
            int n = i < arrayList3.size() ? arrayList3.get(i) : 14;
            MainHook.nameGroup(arrayList.get(i), string, n);
        }
    }

    private static void nameGroup(Object object, String string, int n) {
        try {
            Object object2;
            String string2;
            String string3 = string == null ? "" : string.trim();
            GROUP_SP.put(object, HomeOrder.clampSize(n));
            if (string3.length() > 0) {
                TITLE_SP.put(string3, HomeOrder.clampSize(n));
            }
            String string4 = string2 = (object2 = XposedHelpers.callMethod((Object)object, (String)"getTitle", (Object[])new Object[0])) == null ? "" : object2.toString();
            if (!string2.equals(string3)) {
                XposedHelpers.callMethod((Object)object, (String)"setTitle", (Object[])new Object[]{string3});
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    /**
     * Подпись категории на экране раздела и размер её шрифта.
     * title == null или пустой — заголовок не затирать. sp <= 0 — размер не трогать.
     */
    public static void styleSectionTitle(Object group, String title, int sp) {
        if (group == null) {
            return;
        }
        if (sp > 0) {
            String shown = title == null ? "" : title.trim();
            if (shown.length() == 0) {
                try {
                    Object cur = XposedHelpers.callMethod((Object) group, (String) "getTitle", (Object[]) new Object[0]);
                    shown = cur == null ? "" : cur.toString();
                } catch (Throwable ignored) {
                    shown = "";
                }
            }
            nameGroup(group, shown, sp);
            poke(group);
            return;
        }
        if (title != null && title.trim().length() > 0) {
            try {
                XposedHelpers.callMethod((Object) group, (String) "setTitle", (Object[]) new Object[]{title.trim()});
            } catch (Throwable ignored) {
            }
        }
    }

    /** Preference.notifyChanged защищённый. Без тычка размер шрифта ждёт повторной привязки строки. */
    private static void poke(Object pref) {
        Class<?> type = pref.getClass();
        while (type != null) {
            try {
                java.lang.reflect.Method method = type.getDeclaredMethod("notifyChanged");
                method.setAccessible(true);
                method.invoke(pref);
                return;
            } catch (NoSuchMethodException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return;
            }
        }
    }

    private static void removeHeaders(Object object) {
        int n;
        int n2;
        try {
            n2 = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        ArrayList<Object> arrayList = new ArrayList<Object>();
        for (n = 0; n < n2; ++n) {
            Object object2 = MainHook.callObject(object, "getPreference", n);
            if (object2 == null) continue;
            String string = MainHook.callString(object2, "getKey");
            if (string != null && string.startsWith("settings_plus_header_") && !"settings_plus_header_account".equals(string)) {
                arrayList.add(object2);
                continue;
            }
            if (!MainHook.isGroup(object2)) continue;
            MainHook.removeHeaders(object2);
        }
        for (n = 0; n < arrayList.size(); ++n) {
            try {
                XposedHelpers.callMethod((Object)object, (String)"removePreference", (Object[])new Object[]{arrayList.get(n)});
                continue;
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
    }

    private static boolean sameSoft(ArrayList<String> arrayList) {
        if (arrayList.size() != SOFT_GAPS.size()) {
            return false;
        }
        for (int i = 0; i < arrayList.size(); ++i) {
            if (SOFT_GAPS.contains(arrayList.get(i))) continue;
            return false;
        }
        return true;
    }

    private static boolean sameChunks(ArrayList<ArrayList<Object>> arrayList, ArrayList<ArrayList<Object>> arrayList2) {
        if (arrayList.size() != arrayList2.size()) {
            return false;
        }
        for (int i = 0; i < arrayList.size(); ++i) {
            ArrayList<Object> arrayList3 = arrayList.get(i);
            ArrayList<Object> arrayList4 = arrayList2.get(i);
            if (arrayList3.size() != arrayList4.size()) {
                return false;
            }
            for (int j = 0; j < arrayList3.size(); ++j) {
                if (arrayList3.get(j) == arrayList4.get(j)) continue;
                return false;
            }
        }
        return true;
    }

    private static void hideIfEmpty(Object object) {
        int n;
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        if (n > 0) {
            return;
        }
        try {
            XposedHelpers.callMethod((Object)object, (String)"setVisible", (Object[])new Object[]{false});
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private static void styleCategoryTitle(Object object, Object object2) {
        try {
            TextView textView;
            String string;
            if (!MainHook.isGroup(object)) {
                return;
            }
            Integer n = GROUP_SP.get(object);
            Object object3 = XposedHelpers.callMethod((Object)object, (String)"getTitle", (Object[])new Object[0]);
            String string2 = string = object3 == null ? "" : object3.toString().trim();
            if (n == null && string.length() > 0) {
                n = TITLE_SP.get(string);
            }
            if (n == null) {
                return;
            }
            Object object4 = XposedHelpers.getObjectField((Object)object2, (String)"itemView");
            if (!(object4 instanceof View)) {
                return;
            }
            if (!MainHook.paintTitle((View)object4, string, n) && (textView = MainHook.firstText((View)object4)) != null) {
                MainHook.applySize(textView, n);
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private static boolean paintTitle(View view, String string, int n) {
        int n2;
        TextView textView;
        boolean bl = false;
        if (view instanceof TextView) {
            boolean bl2;
            textView = (TextView)view;
            n2 = textView.getId() == 16908310 ? 1 : 0;
            boolean bl3 = bl2 = string.length() > 0 && textView.getText() != null && string.contentEquals(textView.getText());
            if (n2 != 0 || bl2) {
                textView.setVisibility(0);
                MainHook.applySize(textView, n);
                bl = true;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); ++i) {
                if (!MainHook.paintTitle(group.getChildAt(i), string, n)) continue;
                bl = true;
            }
        }
        return bl;
    }

    private static void applySize(TextView textView, int n) {
        textView.setTextSize(2, (float)n);
        textView.post(() -> textView.setTextSize(2, (float)n));
    }

    private static TextView firstText(View view) {
        if (view instanceof TextView) {
            return (TextView)view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup)view;
            for (int i = 0; i < viewGroup.getChildCount(); ++i) {
                TextView textView = MainHook.firstText(viewGroup.getChildAt(i));
                if (textView == null) continue;
                return textView;
            }
        }
        return null;
    }

    private static void hookSoftGap(ClassLoader classLoader, String string) {
        Class clazz;
        if (string == null || !HOOKED_STYLE.add(string)) {
            return;
        }
        try {
            clazz = XposedHelpers.findClass((String)string, (ClassLoader)classLoader);
        }
        catch (Throwable throwable) {
            return;
        }
        try {
            XposedBridge.hookAllMethods((Class)clazz, (String)"onBindViewHolder", (XC_MethodHook)new XC_MethodHook(){

                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (methodHookParam.args == null || methodHookParam.args.length == 0) {
                        return;
                    }
                    SectionHook.fitRow(methodHookParam.thisObject, methodHookParam.args[0]);
                    MainHook.styleCategoryTitle(methodHookParam.thisObject, methodHookParam.args[0]);
                    MainHook.paintChosenIcon(methodHookParam.thisObject, methodHookParam.args[0]);
                    MainHook.hideOtaBound(methodHookParam.thisObject, methodHookParam.args[0]);
                    if (SOFT_GAPS.isEmpty()) {
                        return;
                    }
                    String string = MainHook.homeId(methodHookParam.thisObject);
                    if (string == null || !SOFT_GAPS.contains(string)) {
                        return;
                    }
                    try {
                        Object object = XposedHelpers.getObjectField((Object)methodHookParam.args[0], (String)"itemView");
                        if (!(object instanceof View)) {
                            return;
                        }
                        View view = (View)object;
                        ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
                        if (!(layoutParams instanceof ViewGroup.MarginLayoutParams)) {
                            return;
                        }
                        ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams)layoutParams;
                        int n = Math.round(28.0f * view.getResources().getDisplayMetrics().density);
                        if (marginLayoutParams.topMargin < n) {
                            marginLayoutParams.topMargin = n;
                            view.setLayoutParams((ViewGroup.LayoutParams)marginLayoutParams);
                        }
                    }
                    catch (Throwable throwable) {
                        // empty catch block
                    }
                }
            });
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private static ArrayList<String> flattenIds(ArrayList<ArrayList<Object>> arrayList) {
        ArrayList<String> arrayList2 = new ArrayList<String>();
        for (int i = 0; i < arrayList.size(); ++i) {
            ArrayList<Object> arrayList3 = arrayList.get(i);
            for (int j = 0; j < arrayList3.size(); ++j) {
                arrayList2.add(MainHook.homeId(arrayList3.get(j)));
            }
        }
        return arrayList2;
    }

    private static void collectHome(Object object, ArrayList<Object> arrayList, ArrayList<ArrayList<Object>> arrayList2) {
        int n;
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        ArrayList<Object> arrayList3 = new ArrayList<Object>();
        for (int i = 0; i < n; ++i) {
            Object object2 = MainHook.callObject(object, "getPreference", i);
            if (object2 == null) continue;
            if (MainHook.isGroup(object2)) {
                MainHook.collectHome(object2, arrayList, arrayList2);
                continue;
            }
            if (MainHook.homeId(object2) == null) continue;
            arrayList3.add(object2);
        }
        if (!arrayList3.isEmpty()) {
            arrayList.add(object);
            arrayList2.add(arrayList3);
        }
    }

    private static String homeId(Object object) {
        String string;
        String string2 = MainHook.callString(object, "getKey");
        if ("settings_plus_superuser".equals(string2)) {
            return "superuser";
        }
        if ("settings_plus_xposed".equals(string2)) {
            return "xposed";
        }
        if ("settings_plus_oxygen".equals(string2)) {
            return "oxygen";
        }
        if ("settings_plus_developer".equals(string2)) {
            return "developer";
        }
        if ("settings_plus_oplus_account".equals(string2)) {
            return "oplus_account";
        }
        if (string2 != null && string2.startsWith("settings_plus_app_")) {
            return string2.substring("settings_plus_".length());
        }
        if (string2 != null && string2.startsWith("settings_plus_folder_")) {
            return string2.substring("settings_plus_".length());
        }
        if (string2 != null && string2.startsWith("settings_plus_header_")) {
            return null;
        }
        if (string2 != null && KEY_TO_ID.containsKey(string2)) {
            return KEY_TO_ID.get(string2);
        }
        try {
            Intent intent = (Intent)MainHook.callObject(object, "getIntent", new Object[0]);
            if (intent != null) {
                String string3 = intent.getPackage();
                if (string3 == null && intent.getComponent() != null) {
                    string3 = intent.getComponent().getPackageName();
                }
                if ("it.dhd.oxygencustomizer".equals(string3)) {
                    if (string2 != null) {
                        KEY_TO_ID.put(string2, "oxygen");
                    }
                    return "oxygen";
                }
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        string = HomeOrder.idForTitle(MainHook.titleOf(object));
        if (string != null && string2 != null && !string2.startsWith("settings_plus_")) {
            KEY_TO_ID.put(string2, string);
        }
        return string;
    }

    private static boolean treeHasId(Object object, String string) {
        int n;
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return false;
        }
        for (int i = 0; i < n; ++i) {
            Object object2 = MainHook.callObject(object, "getPreference", i);
            if (object2 == null || !(MainHook.isGroup(object2) ? MainHook.treeHasId(object2, string) : string.equals(MainHook.homeId(object2)))) continue;
            return true;
        }
        return false;
    }

    private static Drawable entryIcon(Context context, String string, String string2) {
        Tr.attach(context);
        Bitmap bitmap;
        if (string == null || context == null) {
            return null;
        }
        if (ICON_BITMAPS.containsKey(string)) {
            bitmap = ICON_BITMAPS.get(string);
        } else {
            bitmap = MainHook.loadIconBitmap(string);
            ICON_BITMAPS.put(string, bitmap);
        }
        if (bitmap == null) {
            return null;
        }
        return MainHook.bitmapDrawable(context, bitmap, MainHook.tintOf(context, string2));
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     * Loose catch block
     */
    private static Bitmap loadIconBitmap(String string) {
        String path = MainHook.moduleApkPath();
        if (path == null) {
            return null;
        }
        String fallback = string != null && string.startsWith("assets/")
                ? "res/drawable/" + string.substring("assets/".length()) : null;
        ZipFile zipFile = null;
        try {
            zipFile = new ZipFile(path);
            ZipEntry zipEntry = zipFile.getEntry(string);
            if (zipEntry == null && fallback != null) {
                zipEntry = zipFile.getEntry(fallback);
            }
            if (zipEntry == null) {
                return null;
            }
            InputStream inputStream = zipFile.getInputStream(zipEntry);
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inScaled = false;
                return BitmapFactory.decodeStream(inputStream, null, options);
            } finally {
                inputStream.close();
            }
        } catch (Throwable throwable) {
            return null;
        } finally {
            if (zipFile != null) {
                try {
                    zipFile.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void hookIconBind(Class<?> clazz) {
        for (Class<?> clazz2 = clazz; clazz2 != null && clazz2 != Object.class; clazz2 = clazz2.getSuperclass()) {
            if (!HOOKED_BIND.add(clazz2.getName())) continue;
            try {
                XposedBridge.hookAllMethods(clazz2, (String)"onBindViewHolder", (XC_MethodHook)new XC_MethodHook(){

                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                        Object object = methodHookParam.thisObject;
                        String string = MainHook.callString(object, "getKey");
                        if (string == null || !string.startsWith("settings_plus_")) {
                            return;
                        }
                        Context context = (Context)MainHook.callObject(object, "getContext", new Object[0]);
                        Drawable drawable = MainHook.iconForPreference(object, context);
                        MainHook.applyDrawable(object, drawable);
                        if (methodHookParam.args != null && methodHookParam.args.length > 0) {
                            MainHook.paintIconView(methodHookParam.args[0], drawable);
                        }
                    }
                });
                continue;
            }
            catch (Throwable throwable) {
                // empty catch block
            }
        }
    }

    private static void applyEntryIcon(Object object, Context context) {
        Tr.attach(context);
        MainHook.applyDrawable(object, MainHook.iconForPreference(object, context));
    }

    private void hookSearch(ClassLoader classLoader) {
        try {
            XposedBridge.hookAllMethods(ContentProvider.class, (String)"query", (XC_MethodHook)new XC_MethodHook(){

                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    Object object;
                    try {
                        object = XposedHelpers.getObjectField((Object)methodHookParam, (String)"result");
                    }
                    catch (Throwable throwable) {
                        return;
                    }
                    if (object == null || methodHookParam.args == null || methodHookParam.args.length == 0) {
                        return;
                    }
                    String string = methodHookParam.thisObject.getClass().getName().toLowerCase(Locale.ROOT);
                    if (!string.contains("searchindex")) {
                        return;
                    }
                    if (!(methodHookParam.args[0] instanceof Uri)) {
                        return;
                    }
                    String string2 = methodHookParam.args[0].toString().toLowerCase(Locale.ROOT);
                    if (!string2.contains("raw")) {
                        return;
                    }
                    Cursor cursor = (Cursor)object;
                    Context context = null;
                    try {
                        context = (Context)XposedHelpers.callMethod((Object)methodHookParam.thisObject, (String)"getContext", (Object[])new Object[0]);
                    }
                    catch (Throwable throwable) {
                        // empty catch block
                    }
                    Cursor cursor2 = MainHook.searchRows(context, cursor);
                    if (cursor2 == null) {
                        return;
                    }
                    try {
                        Field field = methodHookParam.getClass().getField("result");
                        field.set(methodHookParam, new MergeCursor(new Cursor[]{cursor, cursor2}));
                    }
                    catch (Throwable throwable) {
                        // empty catch block
                    }
                }
            });
        }
        catch (Throwable throwable) {
            XposedBridge.log((String)"SettingsPlus: \u043f\u043e\u0438\u0441\u043a \u043d\u0435 \u043f\u043e\u0434\u043a\u043b\u044e\u0447\u0451\u043d");
            XposedBridge.log((Throwable)throwable);
        }
    }

    private static Cursor searchRows(Context context, Cursor cursor) {
        Tr.attach(context);
        Object[] objectArray;
        String string;
        Object object;
        int n;
        if (context == null || cursor == null) {
            return null;
        }
        String[] stringArray = cursor.getColumnNames();
        if (stringArray == null || stringArray.length == 0) {
            return null;
        }
        int n2 = MainHook.column(stringArray, "intentTargetClass", "intent_target_class", "className");
        int n3 = MainHook.column(stringArray, "keywords", "entries");
        int n4 = MainHook.column(stringArray, "title", "data_title");
        int n5 = MainHook.column(stringArray, "intentTargetPackage", "intent_target_package");
        int n6 = MainHook.column(stringArray, "intentAction", "intent_action");
        int n7 = MainHook.column(stringArray, "key");
        if (n4 < 0) {
            return null;
        }
        MatrixCursor matrixCursor = new MatrixCursor(stringArray);
        int n8 = 0;
        ArrayList<UserApps> arrayList = UserApps.parse(MainHook.cachedText(context, "user_apps", ""));
        for (n = 0; n < arrayList.size(); ++n) {
            object = arrayList.get(n);
            string = MainHook.cachedText(context, "title_" + ((UserApps)object).id, "");
            if (string.length() == 0) {
                string = ((UserApps)object).title;
            }
            objectArray = new Object[stringArray.length];
            objectArray[n4] = string;
            if (n5 >= 0) {
                objectArray[n5] = ((UserApps)object).pkg;
            }
            if (n6 >= 0) {
                objectArray[n6] = "android.intent.action.MAIN";
            }
            if (n7 >= 0) {
                objectArray[n7] = "settings_plus_" + ((UserApps)object).id;
            }
            if (n3 >= 0) {
                objectArray[n3] = string;
            }
            matrixCursor.addRow(objectArray);
            ++n8;
        }
        for (n = 0; n < HomeOrder.ITEMS.length; ++n) {
            String string2;
            object = HomeOrder.ITEMS[n];
            string = MainHook.cachedText(context, "title_" + ((HomeOrder.Item)object).id, "");
            if (string.length() == 0 || string.equals(((HomeOrder.Item)object).title)) continue;
            objectArray = new Object[stringArray.length];
            objectArray[n4] = string;
            if (n3 >= 0) {
                objectArray[n3] = string + " " + ((HomeOrder.Item)object).title;
            }
            if (n6 >= 0) {
                objectArray[n6] = "android.intent.action.MAIN";
            }
            if (n7 >= 0) {
                objectArray[n7] = "settings_plus_rename_" + ((HomeOrder.Item)object).id;
            }
            if ((string2 = HomeOrder.activityOf(((HomeOrder.Item)object).id)).length() > 0) {
                String string3 = HomeOrder.packageOf(((HomeOrder.Item)object).id);
                if (n5 >= 0 && string3.length() > 0) {
                    objectArray[n5] = string3;
                }
                if (n2 >= 0) {
                    objectArray[n2] = string2;
                }
            }
            matrixCursor.addRow(objectArray);
            ++n8;
        }
        if (!MainHook.isHidden(context, "oplus_account")) {
            String accountTitle = MainHook.cachedText(context, "title_oplus_account", "");
            if (accountTitle.length() == 0 || "OnePlus".equals(accountTitle)) {
                Object[] accountRow = new Object[stringArray.length];
                if (accountTitle.length() == 0) {
                    accountTitle = "OnePlus";
                }
                accountRow[n4] = accountTitle;
                if (n3 >= 0) {
                    accountRow[n3] = accountTitle + Tr.t(" аккаунт oneplus");
                }
                if (n6 >= 0) {
                    accountRow[n6] = "android.intent.action.MAIN";
                }
                if (n7 >= 0) {
                    accountRow[n7] = "settings_plus_oplus_account";
                }
                if (n5 >= 0) {
                    accountRow[n5] = "com.oneplus.account";
                }
                if (n2 >= 0) {
                    accountRow[n2] = "com.platform.account.market.open";
                }
                matrixCursor.addRow(accountRow);
                ++n8;
            }
        }
        if (n8 == 0) {
            return null;
        }
        return matrixCursor;
    }

    private static int column(String[] stringArray, String ... stringArray2) {
        for (int i = 0; i < stringArray.length; ++i) {
            for (int j = 0; j < stringArray2.length; ++j) {
                if (!stringArray2[j].equalsIgnoreCase(stringArray[i])) continue;
                return i;
            }
        }
        return -1;
    }

    private static Drawable iconForPreference(Object object, Context context) {
        Tr.attach(context);
        Entry entry = MainHook.entryForKey(MainHook.callString(object, "getKey"));
        if (entry == null) {
            return MainHook.iconForId(context, MainHook.homeId(object));
        }
        Drawable drawable = MainHook.iconForId(context, entry.id);
        if (drawable != null) {
            return drawable;
        }
        String string = MainHook.cachedText(context, "iconmode_" + entry.id, "default");
        if ("alt".equals(string) && entry.altAsset != null) {
            return MainHook.entryIcon(context, entry.altAsset, entry.id);
        }
        if ("alt2".equals(string) && entry.alt2Asset != null) {
            return MainHook.entryIcon(context, entry.alt2Asset, entry.id);
        }
        if ("pack".equals(string) || "custom".equals(string)) {
            return null;
        }
        return MainHook.entryIcon(context, entry.iconAsset, entry.id);
    }

    private static Drawable iconForId(Context context, String string) {
        Tr.attach(context);
        if (context == null || string == null || string.length() == 0) {
            return null;
        }
        String string2 = MainHook.cachedText(context, "iconmode_" + string, "");
        if ("custom".equals(string2)) {
            return MainHook.customIcon(context, string);
        }
        if ("pack".equals(string2)) {
            String string3 = MainHook.cachedText(context, "iconfile_" + string, "");
            if (string3.length() == 0) {
                return null;
            }
            return MainHook.entryIcon(context, IconPack.asset(string3), string);
        }
        return null;
    }

    private static void paintChosenIcon(Object object, Object object2) {
        if (object == null || MainHook.isGroup(object)) {
            return;
        }
        String string = MainHook.homeId(object);
        if (string == null) {
            return;
        }
        Context context = (Context)MainHook.callObject(object, "getContext", new Object[0]);
        Drawable drawable = MainHook.iconForId(context, string);
        if (drawable == null) {
            return;
        }
        MainHook.applyDrawable(object, drawable);
        MainHook.paintIconView(object2, drawable);
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private static Drawable customIcon(Context context, String string) {
        Tr.attach(context);
        Bitmap bitmap;
        if (context == null) {
            return null;
        }
        if (CUSTOM_ICONS.containsKey(string)) {
            bitmap = CUSTOM_ICONS.get(string);
        } else {
            block9: {
                bitmap = null;
                try {
                    InputStream inputStream = context.getContentResolver().openInputStream(Uri.parse((String)("content://ru.nickstokes215.settings1plus.prefs/icon/" + string)));
                    if (inputStream == null) break block9;
                    try {
                        BitmapFactory.Options options = new BitmapFactory.Options();
                        options.inScaled = false;
                        bitmap = BitmapFactory.decodeStream((InputStream)inputStream, null, (BitmapFactory.Options)options);
                    }
                    finally {
                        inputStream.close();
                    }
                }
                catch (Throwable throwable) {
                    XposedBridge.log((String)("SettingsPlus: \u0441\u0432\u043e\u044f \u0438\u043a\u043e\u043d\u043a\u0430 \u043d\u0435 \u043f\u0440\u043e\u0447\u0438\u0442\u0430\u043b\u0430\u0441\u044c " + string));
                    XposedBridge.log((Throwable)throwable);
                }
            }
            CUSTOM_ICONS.put(string, bitmap);
        }
        if (bitmap == null) {
            return null;
        }
        return MainHook.bitmapDrawable(context, bitmap, MainHook.tintOf(context, string));
    }

    private static int tintOf(Context context, String string) {
        Tr.attach(context);
        String string2 = MainHook.cachedText(context, "color_" + string, "");
        if (string2 == null || string2.length() == 0) {
            return 0;
        }
        try {
            return Color.parseColor((String)string2);
        }
        catch (Throwable throwable) {
            return 0;
        }
    }

    private static Bitmap tintBitmap(Bitmap bitmap, int n) {
        Bitmap bitmap2 = Bitmap.createBitmap((int)bitmap.getWidth(), (int)bitmap.getHeight(), (Bitmap.Config)Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap2);
        Paint paint = new Paint(1);
        paint.setColorFilter((ColorFilter)new PorterDuffColorFilter(n, PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(bitmap, 0.0f, 0.0f, paint);
        return bitmap2;
    }

    private static Drawable bitmapDrawable(Context context, Bitmap bitmap, int n) {
        Tr.attach(context);
        Bitmap bitmap2 = n != 0 ? MainHook.tintBitmap(bitmap, n) : bitmap;
        int n2 = MainHook.iconPx(context);
        Bitmap bitmap3 = Bitmap.createScaledBitmap((Bitmap)bitmap2, (int)n2, (int)n2, (boolean)true);
        if (bitmap2 != bitmap) {
            bitmap2.recycle();
        }
        bitmap3.setDensity(context.getResources().getDisplayMetrics().densityDpi);
        BitmapDrawable bitmapDrawable = new BitmapDrawable(context.getResources(), bitmap3);
        bitmapDrawable.setTargetDensity(context.getResources().getDisplayMetrics().densityDpi);
        return bitmapDrawable;
    }

    private static void applyDrawable(Object object, Drawable drawable) {
        if (drawable == null) {
            return;
        }
        try {
            XposedHelpers.callMethod((Object)object, (String)"setIcon", (Object[])new Object[]{drawable});
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        try {
            XposedHelpers.callMethod((Object)object, (String)"setIconTintList", (Object[])new Object[]{null});
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private static void paintIconView(Object object, Drawable drawable) {
        if (object == null || drawable == null) {
            return;
        }
        try {
            Object object2 = XposedHelpers.getObjectField((Object)object, (String)"itemView");
            if (!(object2 instanceof View)) {
                return;
            }
            View view = (View)object2;
            View view2 = view.findViewById(16908294);
            if (!(view2 instanceof ImageView)) {
                view2 = MainHook.firstImageView(view);
            }
            if (!(view2 instanceof ImageView)) {
                return;
            }
            ImageView imageView = (ImageView)view2;
            imageView.setImageTintList(null);
            imageView.setColorFilter(null);
            imageView.setAdjustViewBounds(false);
            ImageView imageView2 = MainHook.siblingIcon(view);
            if ((imageView2 == null || imageView2.getWidth() == 0 && (imageView2.getDrawable() == null || imageView2.getDrawable().getIntrinsicWidth() <= 0)) && ICON_POSTED.add(view)) {
                Drawable drawable2 = drawable;
                view.post(() -> {
                    ICON_POSTED.remove(view);
                    MainHook.paintIconView(object, drawable2);
                });
            }
            MainHook.fitIconSlot(imageView, imageView2, drawable);
            view.requestLayout();
        }
        catch (Throwable throwable) {
            XposedBridge.log((String)"SettingsPlus: \u043d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043d\u0430\u0440\u0438\u0441\u043e\u0432\u0430\u0442\u044c \u0438\u043a\u043e\u043d\u043a\u0443 \u0432 \u0441\u0442\u0440\u043e\u043a\u0435");
            XposedBridge.log((Throwable)throwable);
        }
    }

    private static void fitIconSlot(ImageView imageView, ImageView imageView2, Drawable drawable) {
        BitmapDrawable bitmapDrawable;
        ViewGroup.LayoutParams layoutParams;
        Bitmap bitmap;
        int n = 0;
        int n2 = 0;
        if (imageView2 != null) {
            Drawable drawable2;
            imageView.setScaleType(imageView2.getScaleType());
            imageView.setPadding(imageView2.getPaddingLeft(), imageView2.getPaddingTop(), imageView2.getPaddingRight(), imageView2.getPaddingBottom());
            ViewGroup.LayoutParams sample = imageView2.getLayoutParams();
            layoutParams = imageView.getLayoutParams();
            if (sample != null && layoutParams != null) {
                layoutParams.width = sample.width;
                layoutParams.height = sample.height;
                if (sample instanceof ViewGroup.MarginLayoutParams && layoutParams instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams from = (ViewGroup.MarginLayoutParams)sample;
                    ViewGroup.MarginLayoutParams to = (ViewGroup.MarginLayoutParams)layoutParams;
                    to.leftMargin = from.leftMargin;
                    to.topMargin = from.topMargin;
                    to.rightMargin = from.rightMargin;
                    to.bottomMargin = from.bottomMargin;
                    to.setMarginStart(from.getMarginStart());
                    to.setMarginEnd(from.getMarginEnd());
                }
                imageView.setLayoutParams(layoutParams);
            }
            if ((drawable2 = imageView2.getDrawable()) != null) {
                n = drawable2.getIntrinsicWidth();
                n2 = drawable2.getIntrinsicHeight();
            }
            if (n <= 0 && imageView2.getWidth() > 0) {
                n = imageView2.getWidth() - imageView2.getPaddingLeft() - imageView2.getPaddingRight();
                n2 = imageView2.getHeight() - imageView2.getPaddingTop() - imageView2.getPaddingBottom();
            }
        } else if (imageView.getContext() != null) {
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setPadding(0, 0, 0, 0);
            n = n2 = MainHook.iconPx(imageView.getContext());
        }
        if (n > 0 && n2 > 0 && drawable instanceof BitmapDrawable && (bitmap = ((BitmapDrawable)drawable).getBitmap()) != null && (bitmap.getWidth() != n || bitmap.getHeight() != n2)) {
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap, n, n2, true);
            int n3 = imageView.getResources().getDisplayMetrics().densityDpi;
            scaled.setDensity(n3);
            bitmapDrawable = new BitmapDrawable(imageView.getResources(), scaled);
            bitmapDrawable.setTargetDensity(n3);
            drawable = bitmapDrawable;
        }
        imageView.setImageDrawable(drawable);
    }

    private static ImageView siblingIcon(View view) {
        if (!(view.getParent() instanceof ViewGroup)) {
            return null;
        }
        ViewGroup viewGroup = (ViewGroup)view.getParent();
        for (int i = 0; i < viewGroup.getChildCount(); ++i) {
            View view2 = viewGroup.getChildAt(i);
            if (view2 == view) continue;
            View view3 = view2.findViewById(16908294);
            if (!(view3 instanceof ImageView)) {
                view3 = MainHook.firstImageView(view2);
            }
            if (!(view3 instanceof ImageView)) continue;
            return (ImageView)view3;
        }
        return null;
    }

    private static int iconPx(Context context) {
        Tr.attach(context);
        return Math.round(24.0f * context.getResources().getDisplayMetrics().density);
    }

    private static ImageView firstImageView(View view) {
        if (view instanceof ImageView) {
            return (ImageView)view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup)view;
            for (int i = 0; i < viewGroup.getChildCount(); ++i) {
                ImageView imageView = MainHook.firstImageView(viewGroup.getChildAt(i));
                if (imageView == null) continue;
                return imageView;
            }
        }
        return null;
    }

    private static String moduleApkPath() {
        if (sModulePath != null && new File(sModulePath).isFile()) {
            return sModulePath;
        }
        try {
            URL uRL = MainHook.class.getProtectionDomain().getCodeSource().getLocation();
            if (uRL == null) {
                return sModulePath;
            }
            String string = URLDecoder.decode(uRL.getPath(), "UTF-8");
            if (string != null && new File(string).isFile()) {
                return string;
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        return sModulePath;
    }

    private static Object newPreferenceLike(Object object, Context context) {
        Tr.attach(context);
        try {
            return XposedHelpers.newInstance(object.getClass(), (Object[])new Object[]{context});
        }
        catch (Throwable throwable) {
            try {
                Class clazz = XposedHelpers.findClass((String)"androidx.preference.Preference", (ClassLoader)context.getClassLoader());
                return XposedHelpers.newInstance((Class)clazz, (Object[])new Object[]{context});
            }
            catch (Throwable throwable2) {
                XposedBridge.log((String)"SettingsPlus: \u043d\u0435 \u0441\u043e\u0437\u0434\u0430\u0442\u044c Preference");
                XposedBridge.log((Throwable)throwable2);
                return null;
            }
        }
    }

    private static Object clickListener(ClassLoader classLoader, Entry entry) {
        Class clazz;
        try {
            clazz = XposedHelpers.findClass((String)"androidx.preference.Preference$OnPreferenceClickListener", (ClassLoader)classLoader);
        }
        catch (Throwable throwable) {
            clazz = XposedHelpers.findClass((String)"android.support.v7.preference.Preference$OnPreferenceClickListener", (ClassLoader)classLoader);
        }
        return Proxy.newProxyInstance(classLoader, new Class[]{clazz}, (object, method, objectArray) -> {
            if ("onPreferenceClick".equals(method.getName()) && objectArray != null && objectArray.length > 0) {
                Context context = (Context)MainHook.callObject(objectArray[0], "getContext", new Object[0]);
                if ("developer".equals(entry.id)) {
                    MainHook.openDeveloper(context);
                } else {
                    MainHook.openApp(context, MainHook.resolvePackage(context, entry), entry.title);
                }
                return Boolean.TRUE;
            }
            return false;
        });
    }

    private static Object clickPackage(ClassLoader classLoader, String string, String string2) {
        Class clazz;
        try {
            clazz = XposedHelpers.findClass((String)"androidx.preference.Preference$OnPreferenceClickListener", (ClassLoader)classLoader);
        }
        catch (Throwable throwable) {
            clazz = XposedHelpers.findClass((String)"android.support.v7.preference.Preference$OnPreferenceClickListener", (ClassLoader)classLoader);
        }
        return Proxy.newProxyInstance(classLoader, new Class[]{clazz}, (object, method, objectArray) -> {
            if ("onPreferenceClick".equals(method.getName()) && objectArray != null && objectArray.length > 0) {
                Context context = (Context)MainHook.callObject(objectArray[0], "getContext", new Object[0]);
                MainHook.openApp(context, string, string2);
                return Boolean.TRUE;
            }
            return false;
        });
    }

    private static String resolvePackage(Context context, Entry entry) {
        Tr.attach(context);
        String string = MainHook.readProvider(context, entry.prefKey);
        if (string == null) {
            string = MainHook.readXposedPrefs(entry.prefKey);
        }
        if (string != null && string.length() > 0) {
            return string;
        }
        return entry.defaultPackage;
    }

    private static String readProvider(Context context, String string) {
        Tr.attach(context);
        if (context == null) {
            return null;
        }
        try {
            Bundle bundle = context.getContentResolver().call(Uri.parse((String)"content://ru.nickstokes215.settings1plus.prefs"), "get", string, null);
            if (bundle == null) {
                return null;
            }
            return bundle.getString(string);
        }
        catch (Throwable throwable) {
            XposedBridge.log((String)"SettingsPlus: \u043f\u0440\u043e\u0432\u0430\u0439\u0434\u0435\u0440 \u043f\u0430\u043a\u0435\u0442\u043e\u0432 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u0435\u043d");
            XposedBridge.log((Throwable)throwable);
            return null;
        }
    }

    private static String readXposedPrefs(String string) {
        try {
            Class clazz = XposedHelpers.findClass((String)"de.robv.android.xposed.XSharedPreferences", null);
            Object object = XposedHelpers.newInstance((Class)clazz, (Object[])new Object[]{"ru.nickstokes215.settings1plus", "targets"});
            try {
                XposedHelpers.callMethod((Object)object, (String)"reload", (Object[])new Object[0]);
            }
            catch (Throwable throwable) {
                // empty catch block
            }
            Object object2 = XposedHelpers.callMethod((Object)object, (String)"getString", (Object[])new Object[]{string, ""});
            if (object2 instanceof String && ((String)object2).length() > 0) {
                return (String)object2;
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        return null;
    }

    private static void openApp(Context context, String string, String string2) {
        Tr.attach(context);
        if (context == null || UserApps.isGray(string)) {
            return;
        }
        if (UserApps.isCmd(string)) {
            String command = UserApps.commandOf(string);
            try {
                android.os.Bundle result = context.getContentResolver().call(
                        android.net.Uri.parse("content://ru.nickstokes215.settings1plus.prefs"),
                        "run_cmd", command, null);
                String text = result == null ? Tr.t("Модуль не ответил.") : result.getString("message");
                Toast.makeText(context, text == null ? Tr.t("Команда не выполнилась") : text, Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(context, Tr.t("Команда не ушла в модуль"), Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (UserApps.isLink(string)) {
            try {
                Intent view = MainHook.linkIntent(string);
                context.startActivity(view);
            } catch (Throwable t) {
                Toast.makeText((Context)context, (CharSequence)(string2 + Tr.t(" не открылась")), (int)1).show();
            }
            return;
        }
        Intent intent = MainHook.launchIntent(context, string);
        if (intent == null) {
            Toast.makeText((Context)context, (CharSequence)(string2 + Tr.t(" \u043d\u0435 \u043d\u0430\u0439\u0434\u0435\u043d (") + string + ")"), (int)1).show();
            XposedBridge.log((String)("SettingsPlus: \u043f\u0430\u043a\u0435\u0442 \u043d\u0435 \u043d\u0430\u0439\u0434\u0435\u043d " + string));
            return;
        }
        intent.addFlags(0x10000000);
        context.startActivity(intent);
    }

    private static Intent linkIntent(String url) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()));
        view.addFlags(0x10000000);
        return view;
    }

    private static Intent launchIntent(Context context, String string) {
        Tr.attach(context);
        Intent intent;
        if (context == null || string == null || string.length() == 0) {
            return null;
        }
        PackageManager packageManager = context.getPackageManager();
        Intent intent2 = packageManager.getLaunchIntentForPackage(string);
        if (intent2 != null) {
            intent2.addFlags(0x10000000);
            return intent2;
        }
        try {
            intent = new Intent("android.intent.action.MAIN");
            intent.addCategory("android.intent.category.LAUNCHER");
            intent.setPackage(string);
            List list = packageManager.queryIntentActivities(intent, 0);
            if (list != null && !list.isEmpty()) {
                ResolveInfo resolveInfo = (ResolveInfo)list.get(0);
                Intent intent3 = new Intent("android.intent.action.MAIN");
                intent3.addCategory("android.intent.category.LAUNCHER");
                intent3.setClassName(resolveInfo.activityInfo.packageName, resolveInfo.activityInfo.name);
                intent3.addFlags(0x10000000);
                return intent3;
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        try {
            android.content.pm.PackageInfo info = packageManager.getPackageInfo(string, 1);
            if (info.activities != null) {
                for (int i = 0; i < info.activities.length; ++i) {
                    ActivityInfo activityInfo = info.activities[i];
                    if (!activityInfo.exported) continue;
                    Intent intent4 = new Intent();
                    intent4.setClassName(string, activityInfo.name);
                    intent4.addFlags(0x10000000);
                    return intent4;
                }
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        return null;
    }

    private static void openDeveloper(Context context) {
        Tr.attach(context);
        if (context == null) {
            return;
        }
        Intent intent = MainHook.developerIntent();
        try {
            context.startActivity(intent);
        }
        catch (Throwable throwable) {
            String[] stringArray = new String[]{"com.android.settings.Settings$DevelopmentSettingsDashboardActivity", "com.android.settings.Settings$DevelopmentSettingsActivity", "com.oplus.settings.Settings$DevelopmentSettingsActivity"};
            for (int i = 0; i < stringArray.length; ++i) {
                try {
                    Intent intent2 = new Intent();
                    intent2.setClassName("com.android.settings", stringArray[i]);
                    intent2.addFlags(0x10000000);
                    context.startActivity(intent2);
                    return;
                }
                catch (Throwable throwable2) {
                    continue;
                }
            }
            Toast.makeText((Context)context, (CharSequence)Tr.t("\u041f\u0430\u0440\u0430\u043c\u0435\u0442\u0440\u044b \u0440\u0430\u0437\u0440\u0430\u0431\u043e\u0442\u0447\u0438\u043a\u0430 \u043d\u0435 \u043e\u0442\u043a\u0440\u044b\u043b\u0438\u0441\u044c"), (int)1).show();
            XposedBridge.log((String)"SettingsPlus: \u043f\u0430\u0440\u0430\u043c\u0435\u0442\u0440\u044b \u0440\u0430\u0437\u0440\u0430\u0431\u043e\u0442\u0447\u0438\u043a\u0430 \u043d\u0435 \u043e\u0442\u043a\u0440\u044b\u043b\u0438\u0441\u044c");
            XposedBridge.log((Throwable)throwable);
        }
    }

    private static Intent developerIntent() {
        Intent intent = new Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS");
        intent.addFlags(0x10000000);
        return intent;
    }

    private static Object findAnchor(Object object) {
        int n;
        try {
            n = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return null;
        }
        for (int i = 0; i < n; ++i) {
            Object object2;
            Object object3 = MainHook.callObject(object, "getPreference", i);
            if (object3 == null) continue;
            if (MainHook.isAnchor(object3)) {
                return object3;
            }
            if (!MainHook.isGroup(object3) || (object2 = MainHook.findAnchor(object3)) == null) continue;
            return object2;
        }
        return null;
    }

    private static boolean isGroup(Object object) {
        try {
            XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
            return true;
        }
        catch (Throwable throwable) {
            return false;
        }
    }

    private static boolean isAnchor(Object object) {
        String string = MainHook.callString(object, "getKey");
        String string2 = MainHook.titleOf(object).toLowerCase(Locale.ROOT);
        if (string2.contains("\u0441\u0438\u0441\u0442\u0435\u043c\u0430 \u0438 \u043e\u0431\u043d\u043e\u0432") || string2.contains("system & update") || string2.contains("system and update")) {
            return true;
        }
        return "top_level_system".equals(string) && string2.contains("\u0441\u0438\u0441\u0442\u0435\u043c");
    }

    private static void dumpOnce(Object object) {
        if (sDumpedTitles) {
            return;
        }
        sDumpedTitles = true;
        StringBuilder stringBuilder = new StringBuilder("SettingsPlus: \u044f\u043a\u043e\u0440\u044c \u043d\u0435 \u043d\u0430\u0439\u0434\u0435\u043d, \u043f\u0443\u043d\u043a\u0442\u044b \u044d\u043a\u0440\u0430\u043d\u0430:\n");
        MainHook.dumpTree(object, stringBuilder, 0);
        XposedBridge.log((String)stringBuilder.toString());
    }

    private static void dumpTree(Object object, StringBuilder stringBuilder, int n) {
        int n2;
        try {
            n2 = (Integer)XposedHelpers.callMethod((Object)object, (String)"getPreferenceCount", (Object[])new Object[0]);
        }
        catch (Throwable throwable) {
            return;
        }
        for (int i = 0; i < n2; ++i) {
            Object object2 = MainHook.callObject(object, "getPreference", i);
            if (object2 == null) continue;
            for (int j = 0; j < n; ++j) {
                stringBuilder.append("  ");
            }
            stringBuilder.append("- key=").append(MainHook.callString(object2, "getKey")).append(" title=").append(MainHook.titleOf(object2)).append('\n');
            if (!MainHook.isGroup(object2)) continue;
            MainHook.dumpTree(object2, stringBuilder, n + 1);
        }
    }

    private static Entry entryForKey(String string) {
        if (string == null) {
            return null;
        }
        for (Entry entry : ENTRIES) {
            if (!string.equals(entry.key)) continue;
            return entry;
        }
        return null;
    }

    private static String titleOf(Object object) {
        try {
            Object object2 = MainHook.callObject(object, "getTitle", new Object[0]);
            return object2 == null ? "" : object2.toString();
        }
        catch (Throwable throwable) {
            return "";
        }
    }

    private static String callString(Object object, String string) {
        try {
            Object object2 = XposedHelpers.callMethod((Object)object, (String)string, (Object[])new Object[0]);
            return object2 == null ? null : object2.toString();
        }
        catch (Throwable throwable) {
            return null;
        }
    }

    private static Object callObject(Object object, String string, Object ... objectArray) {
        return XposedHelpers.callMethod((Object)object, (String)string, (Object[])objectArray);
    }

    static {
        ICON_BITMAPS = new HashMap<String, Bitmap>();
        IN_RENAME = new ThreadLocal();
        KEY_TO_ID = new HashMap<String, String>();
        GROUP_SP = new WeakHashMap<Object, Integer>();
        TITLE_SP = new HashMap<String, Integer>();
        HOOKED_STYLE = Collections.synchronizedSet(new HashSet());
        TEXT_CACHE = new HashMap<String, String>();
        CUSTOM_ICONS = new HashMap<String, Bitmap>();
        SOFT_GAPS = Collections.synchronizedSet(new HashSet());
        ICON_POSTED = Collections.newSetFromMap(new WeakHashMap());
    }

    private static final class Entry {
        final String id;
        final String title;
        final String summary;
        final String defaultPackage;
        final String key;
        final String prefKey;
        final String iconAsset;
        final String altAsset;
        final String alt2Asset;

        Entry(String string, String string2, String string3, String string4, String string5, String string6, String string7) {
            this.id = string;
            this.title = string2;
            this.summary = string3;
            this.defaultPackage = string4;
            this.iconAsset = string5;
            this.altAsset = string6;
            this.alt2Asset = string7;
            this.key = "settings_plus_" + string;
            this.prefKey = "pkg_" + string;
        }
    }
}
