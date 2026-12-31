package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.Map;

/** Подтверждение перед авиарежимом, Wi-Fi, Bluetooth, геолокацией и NFC. Один тумблер модуля на все пять. */
public final class AirplaneGuard {

    private enum Kind {
        AIR, WIFI, BT, GPS, NFC
    }

    private static final ThreadLocal<Boolean> PASS = new ThreadLocal<Boolean>();
    private static volatile boolean showing;
    /** Ключ тега у строки выбора. Старший байт не 0x00 и не 0x01, иначе setTag бросает. */
    private static final int PICK_KEY = 0x51a71a11;

    private AirplaneGuard() {
    }

    public static void install(ClassLoader loader) {
        hookClick(loader, "androidx.preference.Preference", "performClick");
        hookClick(loader, "android.support.v7.preference.Preference", "performClick");
        hookClick(loader, "com.coui.appcompat.preference.COUISwitchPreference", "performClick");
        hookClick(loader, "com.coui.appcompat.preference.COUISwitchLoadingPreference", "performClick");
        hookClick(loader, "androidx.preference.TwoStatePreference", "onClick");
        hookClick(loader, "android.support.v7.preference.TwoStatePreference", "onClick");
        hookClick(loader, "com.coui.appcompat.preference.COUISwitchPreference", "onClick");
        hookClick(loader, "com.coui.appcompat.preference.COUISwitchWithDividerPreference", "performClick");
        hookClick(loader, "com.coui.appcompat.preference.COUISwitchWithDividerPreference", "onClick");
        hookChange(loader, "androidx.preference.Preference");
        hookChange(loader, "android.support.v7.preference.Preference");
        hookSwitchView(loader);
        hookBar(loader, "com.android.settings.widget.SettingsMainSwitchBar");
        hookBar(loader, "com.android.settingslib.widget.MainSwitchBar");
        hookBar(loader, "com.android.settingslib.widget.SettingsMainSwitchBar");
        hookBar(loader, "com.coui.appcompat.preference.COUISwitchBar");
        XposedBridge.log((String) "SettingsPlus: подтверждение переключателей");
    }

    private static void hookClick(ClassLoader loader, String className, final String method) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, loader);
            XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Kind kind = kindOf(param.thisObject);
                    if (kind == null) {
                        return;
                    }
                    boolean enabling = !checked(param.thisObject);
                    if (block(contextOf(param.thisObject), kind, enabling, replay(param))) {
                        param.setResult(null);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookChange(ClassLoader loader, String className) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, loader);
            XposedBridge.hookAllMethods(clazz, "callChangeListener", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Kind kind = kindOf(param.thisObject);
                    if (kind == null) {
                        return;
                    }
                    boolean enabling = nextFromArg(param, !checked(param.thisObject));
                    if (block(contextOf(param.thisObject), kind, enabling, replay(param))) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static Runnable replay(final XC_MethodHook.MethodHookParam param) {
        return new Runnable() {
            @Override
            public void run() {
                try {
                    XposedBridge.invokeOriginalMethod(param.method, param.thisObject, param.args);
                } catch (Throwable throwable) {
                    XposedBridge.log((String) ("SettingsPlus: подтверждение " + throwable));
                }
            }
        };
    }

    /** true — исходный вызов надо отменить, ждём кнопку. */
    public static boolean block(Context context, final Kind kind, final boolean enabling, final Runnable replay) {
        Tr.attach(context);
        if (Boolean.TRUE.equals(PASS.get())) {
            return false;
        }
        final Activity activity = activityOf(context);
        Context source = context != null ? context : activity;
        if (!confirmOn(source, kind)) {
            if (kind == Kind.AIR && enabling && source != null) {
                applyRadios(source, prefOn(source, "air_cell"), prefOn(source, "air_wifi"), prefOn(source, "air_bt"), prefOn(source, "air_nfc"));
                syncNfc(source);
            } else if (kind == Kind.AIR && !enabling && source != null) {
                restoreNfc(source);
            }
            return false;
        }
        if (activity == null || activity.isFinishing()) {
            return false;
        }
        if (showing) {
            return true;
        }
        showing = true;
        Runnable show = new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing()) {
                    showing = false;
                    return;
                }
                try {
                    showMaterial(activity, kind, enabling, replay);
                } catch (Throwable throwable) {
                    showing = false;
                    XposedBridge.log((String) ("SettingsPlus: диалог подтверждения " + throwable));
                    PASS.set(Boolean.TRUE);
                    try {
                        replay.run();
                    } finally {
                        PASS.set(Boolean.FALSE);
                    }
                }
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            show.run();
        } else {
            new Handler(Looper.getMainLooper()).post(show);
        }
        return true;
    }

    /** Карточка без значка: заголовок по центру, у обеих кнопок явный контур. */
    private static void showMaterial(final Activity activity, Kind kind, boolean enabling, final Runnable replay) {
        Tr.attach(activity);
        final boolean dark = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        final int surface = dark ? 0xFF17181B : 0xFFF7F8FA;
        final int onSurface = dark ? 0xFFF4F6F8 : 0xFF16181C;
        final int variant = dark ? 0xFFB7BDC7 : 0xFF4E5662;
        final int stroke = dark ? 0xFF8B93A0 : 0xFF6E7682;
        final int accent = dark ? 0xFFE7C36A : 0xFF8A6420;
        final int accentFill = dark ? 0xFF2A2618 : 0xFFFFF6E4;
        final int accentText = dark ? 0xFFF6E7B8 : 0xFF5C430C;

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 24);
        panel.setPadding(pad, dp(activity, 22), pad, dp(activity, 18));
        GradientDrawable plate = new GradientDrawable();
        plate.setColor(surface);
        plate.setCornerRadius(dp(activity, 28));
        plate.setStroke(dp(activity, 1), dark ? 0xFF3A3E46 : 0xFFE2E5EA);
        panel.setBackground(plate);
        panel.setElevation(dp(activity, 8));

        TextView title = new TextView(activity);
        title.setText(titleOf(kind));
        title.setTextColor(onSurface);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setPadding(0, 0, 0, dp(activity, 12));
        panel.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView body = new TextView(activity);
        body.setText(bodyOf(kind, enabling));
        body.setTextColor(variant);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        body.setLineSpacing(dp(activity, 3), 1f);
        panel.addView(body);

        final TextView cellBox = kind == Kind.AIR && enabling ? radioRow(activity, "Сотовая связь", prefOn(activity, "air_cell"), onSurface, accentFill, accent, stroke) : null;
        final TextView wifiBox = kind == Kind.AIR && enabling ? radioRow(activity, "Wi-Fi", prefOn(activity, "air_wifi"), onSurface, accentFill, accent, stroke) : null;
        final TextView btBox = kind == Kind.AIR && enabling ? radioRow(activity, "Bluetooth", prefOn(activity, "air_bt"), onSurface, accentFill, accent, stroke) : null;
        final TextView nfcBox = kind == Kind.AIR && enabling ? radioRow(activity, "NFC", prefOn(activity, "air_nfc"), onSurface, accentFill, accent, stroke) : null;
        if (cellBox != null) {
            cellBox.setTag(PICK_KEY, "air_cell");
            wifiBox.setTag(PICK_KEY, "air_wifi");
            btBox.setTag(PICK_KEY, "air_bt");
            nfcBox.setTag(PICK_KEY, "air_nfc");
            LinearLayout picks = new LinearLayout(activity);
            picks.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams picksLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            picksLp.topMargin = dp(activity, 8);
            panel.addView(picks, picksLp);
            addPick(picks, cellBox);
            addPick(picks, wifiBox);
            addPick(picks, btBox);
            addPick(picks, nfcBox);
        }

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(activity, 22);
        panel.addView(row, rowLp);

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnCancelListener(d -> showing = false);
        dialog.setOnDismissListener(d -> showing = false);

        TextView cancel = materialButton(activity, Tr.t("Отмена"), onSurface, 0x00000000, stroke, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showing = false;
                dialog.dismiss();
            }
        });
        row.addView(cancel, new LinearLayout.LayoutParams(0, dp(activity, 48), 1f));

        TextView ok = materialButton(activity, enabling ? Tr.t("Включить") : Tr.t("Отключить"), accentText, accentFill, accent, true);
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(0, dp(activity, 48), 1f);
        okLp.leftMargin = dp(activity, 10);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showing = false;
                dialog.setOnDismissListener(null);
                dialog.dismiss();
                if (cellBox != null) {
                    boolean cell = picked(cellBox);
                    boolean wifi = picked(wifiBox);
                    boolean bt = picked(btBox);
                    boolean nfc = picked(nfcBox);
                    applyRadios(activity, cell, wifi, bt, nfc);
                    writePref(activity, "air_cell", cell);
                    writePref(activity, "air_wifi", wifi);
                    writePref(activity, "air_bt", bt);
                    writePref(activity, "air_nfc", nfc);
                    if (nfc) {
                        syncNfc(activity);
                    }
                } else if (kind == Kind.AIR && !enabling) {
                    restoreNfc(activity);
                }
                PASS.set(Boolean.TRUE);
                try {
                    replay.run();
                } finally {
                    PASS.set(Boolean.FALSE);
                }
            }
        });
        row.addView(ok, okLp);

        dialog.setContentView(panel);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            // На внутреннем экране Open 88% ширины — это почти весь планшет. Диалог не шире 480 dp.
            int screen = activity.getResources().getDisplayMetrics().widthPixels;
            int width = Math.min((int) (screen * 0.88f), dp(activity, 480));
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static TextView materialButton(Context context, String label, int text, int fill, int stroke, boolean strong) {
        Tr.attach(context);
        TextView view = new TextView(context);
        view.setText(label);
        view.setTextColor(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        if (strong) {
            view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(context, 48));
        int h = dp(context, 12);
        view.setPadding(h, 0, h, 0);
        view.setClickable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 14));
        bg.setColor(fill);
        bg.setStroke(dp(context, 2), stroke);
        view.setBackground(bg);
        return view;
    }

    private static String titleOf(Kind kind) {
        if (kind == Kind.WIFI) {
            return "Wi-Fi";
        }
        if (kind == Kind.BT) {
            return "Bluetooth";
        }
        if (kind == Kind.GPS) {
            return Tr.t("Геолокация");
        }
        if (kind == Kind.NFC) {
            return "NFC";
        }
        return Tr.t("Авиарежим");
    }

    private static String bodyOf(Kind kind, boolean enabling) {
        if (kind == Kind.WIFI) {
            return enabling
                    ? Tr.t("Сейчас включится Wi-Fi. Телефон начнёт искать сети и сможет подключиться к уже сохранённой.")
                    : Tr.t("Сейчас отключится Wi-Fi. Беспроводные сети отключатся, интернет по Wi-Fi пропадёт.");
        }
        if (kind == Kind.BT) {
            return enabling
                    ? Tr.t("Сейчас включится Bluetooth. Телефон сможет снова соединиться с наушниками, часами и другими сопряжёнными устройствами.")
                    : Tr.t("Сейчас отключится Bluetooth. Сопряжённые устройства отключатся, пока его снова не включат.");
        }
        if (kind == Kind.GPS) {
            return enabling
                    ? Tr.t("Сейчас включится геолокация. Приложения с разрешением снова смогут узнавать, где находится телефон.")
                    : Tr.t("Сейчас отключится геолокация. Карты и другие приложения не будут получать местоположение, пока её не включат.");
        }
        if (kind == Kind.NFC) {
            return enabling
                    ? Tr.t("Сейчас включится NFC. Оплата телефоном и обмен с метками сработают, когда устройство поднесут вплотную.")
                    : Tr.t("Сейчас отключится NFC. Оплата телефоном и быстрый обмен перестанут работать, пока его не включат.");
        }
        return enabling
                ? Tr.t("Отметь, что отключить вместе с авиарежимом. Неотмеченное останется работать.")
                : Tr.t("Сейчас отключится авиарежим. Связь сможет включиться снова. Это занимает несколько секунд.");
    }

    /** Своя строка, не системный CheckBox: в теме Настроек он рисуется, но нажатие не принимает. */
    private static TextView radioRow(Context context, String label, boolean on, int text, int fill, int mark, int idle) {
        Tr.attach(context);
        TextView view = new TextView(context);
        view.setTag(Boolean.valueOf(on));
        view.setTextColor(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        view.setMinHeight(dp(context, 48));
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(dp(context, 16), 0, dp(context, 16), 0);
        view.setClickable(true);
        view.setFocusable(true);
        showPick(view, label, on, fill, mark, idle);
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !Boolean.TRUE.equals(view.getTag());
                view.setTag(Boolean.valueOf(next));
                showPick(view, label, next, fill, mark, idle);
                Object key = view.getTag(PICK_KEY);
                if (key instanceof String) {
                    writePref(view.getContext(), (String) key, next);
                }
            }
        });
        return view;
    }

    private static void showPick(TextView view, String label, boolean on, int fill, int mark, int idle) {
        view.setText((on ? "●  " : "○  ") + label);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(view.getContext(), 14));
        bg.setColor(on ? fill : 0x00000000);
        bg.setStroke(dp(view.getContext(), 2), on ? mark : idle);
        view.setBackground(bg);
    }

    private static void addPick(LinearLayout host, TextView row) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(host.getContext(), 8);
        host.addView(row, lp);
    }

    private static boolean picked(TextView view) {
        return view != null && Boolean.TRUE.equals(view.getTag());
    }

    private static boolean prefOn(Context context, String key) {
        Tr.attach(context);
        String value = readPref(context, key);
        return value == null || value.length() == 0 || !"0".equals(value);
    }

    private static void writePref(Context context, String key, boolean on) {
        Tr.attach(context);
        String value = on ? "1" : "0";
        try {
            Bundle extras = new Bundle();
            extras.putString("value", value);
            context.getContentResolver().call(
                    Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "put", key, extras);
        } catch (Throwable ignored) {
        }
        try {
            Settings.Global.putString(context.getContentResolver(), "s1p_" + key, value);
        } catch (Throwable ignored) {
        }
    }

    /** Сотовая связь, Wi-Fi, Bluetooth и NFC — как отметили. Остальное в списке не трогаем. */
    private static void applyRadios(Context context, boolean cell, boolean wifi, boolean bt, boolean nfc) {
        Tr.attach(context);
        try {
            String current = android.provider.Settings.Global.getString(
                    context.getContentResolver(), "airplane_mode_radios");
            if (current == null || current.length() == 0) {
                current = "cell,bluetooth,wifi,nfc,wimax";
            }
            java.util.LinkedHashSet<String> radios = new java.util.LinkedHashSet<String>();
            String[] parts = current.split(",");
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i].trim().toLowerCase(java.util.Locale.US);
                if (part.length() == 0 || "cell".equals(part) || "wifi".equals(part)
                        || "bluetooth".equals(part) || "nfc".equals(part)) {
                    continue;
                }
                radios.add(part);
            }
            if (cell) {
                radios.add("cell");
            }
            if (wifi) {
                radios.add("wifi");
            }
            if (bt) {
                radios.add("bluetooth");
            }
            if (nfc) {
                radios.add("nfc");
            }
            StringBuilder built = new StringBuilder();
            for (String radio : radios) {
                if (built.length() > 0) {
                    built.append(',');
                }
                built.append(radio);
            }
            android.provider.Settings.Global.putString(
                    context.getContentResolver(), "airplane_mode_radios", built.toString());
            try {
                android.provider.Settings.Global.putString(
                        context.getContentResolver(), "oplus_airplane_mode_radios", built.toString());
            } catch (Throwable ignored) {
            }
        } catch (Throwable throwable) {
            XposedBridge.log((String) ("SettingsPlus: радио авиарежима " + throwable));
        }
    }

    /** SystemUI и процесс NFC сами следят за авиарежимом. Галочку на NFC в LSPosed нужно включить вручную. */
    public static void watch(ClassLoader loader) {
        try {
            Class<?> clazz = XposedHelpers.findClass("android.app.Application", loader);
            XposedBridge.hookAllMethods(clazz, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof Context) {
                        armNfc((Context) param.thisObject);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        String[] names = new String[] {
                "com.android.nfc.NfcService",
                "com.oplus.nfc.NfcService",
                "com.oplus.nfc.OplusNfcService",
                "com.android.nfc.NfcService$NfcAdapterService"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], loader);
                XposedBridge.hookAllMethods(clazz, "enable", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (airplaneHoldsNfc(appContext())) {
                            param.setResult(Boolean.FALSE);
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static void armNfc(Context context) {
        Tr.attach(context);
        try {
            context.getContentResolver().registerContentObserver(
                    Settings.Global.getUriFor("airplane_mode_on"),
                    false,
                    new ContentObserver(new Handler(Looper.getMainLooper())) {
                        @Override
                        public void onChange(boolean selfChange) {
                            if (airplaneOn(context) && prefOn(context, "air_nfc")) {
                                syncNfc(context);
                            } else {
                                restoreNfc(context);
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }
        if (airplaneOn(context) && prefOn(context, "air_nfc")) {
            syncNfc(context);
        }
    }

    /** Список радиомодулей OxygenOS NFC не слушает. Гасим адаптер сами и повторяем, если система включит его обратно. */
    public static void syncNfc(Context context) {
        Tr.attach(context);
        if (context == null || !prefOn(context, "air_nfc") || !airplaneOn(context)) {
            return;
        }
        quietDisable(context);
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                quietDisable(context);
            }
        }, 400L);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                quietDisable(context);
            }
        }, 1200L);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                quietDisable(context);
            }
        }, 2500L);
    }

    public static void restoreNfc(Context context) {
        Tr.attach(context);
        if (context == null || airplaneOn(context)) {
            return;
        }
        try {
            if (Settings.Global.getInt(context.getContentResolver(), "settings1plus_nfc_restore", 0) != 1) {
                return;
            }
            Object adapter = nfcAdapter(context);
            if (adapter == null) {
                return;
            }
            adapter.getClass().getMethod("enable").invoke(adapter);
            Settings.Global.putInt(context.getContentResolver(), "settings1plus_nfc_restore", 0);
        } catch (Throwable throwable) {
            XposedBridge.log((String) ("SettingsPlus: nfc вернуть " + throwable));
        }
    }

    private static boolean airplaneHoldsNfc(Context context) {
        Tr.attach(context);
        return context != null && airplaneOn(context) && prefOn(context, "air_nfc");
    }

    private static boolean airplaneOn(Context context) {
        Tr.attach(context);
        try {
            return Settings.Global.getInt(context.getContentResolver(), "airplane_mode_on", 0) == 1;
        } catch (Throwable throwable) {
            return false;
        }
    }

    private static void quietDisable(Context context) {
        Tr.attach(context);
        try {
            if (!airplaneOn(context)) {
                return;
            }
            Object adapter = nfcAdapter(context);
            if (adapter == null) {
                return;
            }
            Object enabled = adapter.getClass().getMethod("isEnabled").invoke(adapter);
            if (!(enabled instanceof Boolean) || !((Boolean) enabled).booleanValue()) {
                return;
            }
            Settings.Global.putInt(context.getContentResolver(), "settings1plus_nfc_restore", 1);
            try {
                adapter.getClass().getMethod("disable", boolean.class).invoke(adapter, Boolean.FALSE);
            } catch (Throwable ignored) {
                adapter.getClass().getMethod("disable").invoke(adapter);
            }
        } catch (Throwable throwable) {
            XposedBridge.log((String) ("SettingsPlus: nfc отключить " + throwable));
        }
    }

    private static Object nfcAdapter(Context context) throws Exception {
        Tr.attach(context);
        Class<?> clazz = Class.forName("android.nfc.NfcAdapter");
        return clazz.getMethod("getDefaultAdapter", Context.class).invoke(null, context);
    }

    private static Context appContext() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object app = thread.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Пустое значение берёт общий тумблер. «0» — этот пункт не спрашивает. */
    private static boolean confirmOn(Context context, Kind kind) {
        Tr.attach(context);
        String key = "confirm_air";
        if (kind == Kind.WIFI) {
            key = "confirm_wifi";
        } else if (kind == Kind.BT) {
            key = "confirm_bt";
        } else if (kind == Kind.GPS) {
            key = "confirm_gps";
        } else if (kind == Kind.NFC) {
            key = "confirm_nfc";
        }
        String own = readPref(context, key);
        if (own != null && own.length() > 0) {
            return !"0".equals(own);
        }
        String value = readPref(context, "airplane_confirm");
        return value == null || value.length() == 0 || !"0".equals(value);
    }

    private static String readPref(Context context, String key) {
        Tr.attach(context);
        if (context != null) {
            try {
                Bundle bundle = context.getContentResolver().call(
                        Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "get", key, null);
                if (bundle != null) {
                    String value = bundle.getString(key);
                    if (value != null && value.length() > 0) {
                        return value;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Class<?> clazz = XposedHelpers.findClass("de.robv.android.xposed.XSharedPreferences", null);
            Object prefs = XposedHelpers.newInstance(clazz, "ru.nickstokes215.settings1plus", "targets");
            try {
                XposedHelpers.callMethod(prefs, "reload");
            } catch (Throwable ignored) {
            }
            Object value = XposedHelpers.callMethod(prefs, "getString", key, "");
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        if (context != null) {
            try {
                String global = Settings.Global.getString(context.getContentResolver(), "s1p_" + key);
                if ("0".equals(global) || "1".equals(global)) {
                    return global;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static int dp(Context context, int value) {
        Tr.attach(context);
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static Kind kindOf(Object pref) {
        if (pref == null) {
            return null;
        }
        String key = text(call(pref, "getKey"));
        String title = text(call(pref, "getTitle")).trim();
        Kind air = airplaneKind(key + " " + title);
        if (air != null) {
            return air;
        }
        // «Включить геолокацию» на OxygenOS часто не класс *Switch, а строка со своим виджетом.
        if (exactKind(title) == Kind.GPS || keyKind(key) == Kind.GPS) {
            return Kind.GPS;
        }
        if (!isSwitch(pref)) {
            return null;
        }
        Kind exact = exactKind(title);
        if (exact != null) {
            return exact;
        }
        return keyKind(key);
    }

    /** Короткое имя на самом переключателе. Длинный текст рядом не берём, чтобы не ловить чужие строки. */
    private static Kind kindOfView(android.widget.CompoundButton button) {
        String cn = button.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (cn.contains("radio")) {
            return null;
        }
        CharSequence own = button.getContentDescription();
        if (own == null || own.toString().trim().length() == 0) {
            own = button.getText();
        }
        Kind fromOwn = own == null ? null : exactOrAir(own.toString());
        if (fromOwn != null) {
            return fromOwn;
        }
        android.view.ViewParent parent = button.getParent();
        for (int hop = 0; parent instanceof android.view.View && hop < 4; hop++) {
            android.view.View box = (android.view.View) parent;
            String boxName = box.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (boxName.contains("switchbar") || boxName.contains("mainswitch")) {
                try {
                    java.lang.reflect.Method method = box.getClass().getMethod("getTitle");
                    Object title = method.invoke(box);
                    if (title != null) {
                        return exactOrAir(title.toString());
                    }
                } catch (Throwable ignored) {
                }
            }
            parent = box.getParent();
        }
        String row = rowTitle(button);
        if (row.length() > 0) {
            Kind fromRow = exactOrAir(row);
            if (fromRow != null) {
                return fromRow;
            }
        }
        return kindFromLabels(button);
    }

    /** Заголовок строки списка, не подпись всего экрана. */
    private static String rowTitle(android.view.View start) {
        android.view.View cursor = start;
        for (int hop = 0; hop < 8 && cursor != null; hop++) {
            android.view.View title = cursor.findViewById(16908310);
            if (title instanceof TextView) {
                CharSequence text = ((TextView) title).getText();
                if (text != null && text.toString().trim().length() > 0) {
                    return text.toString();
                }
            }
            android.view.ViewParent parent = cursor.getParent();
            if (!(parent instanceof android.view.View)) {
                break;
            }
            String name = ((android.view.View) parent).getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("recyclerview") || name.contains("listview") || name.contains("adapterview")) {
                break;
            }
            cursor = (android.view.View) parent;
        }
        return "";
    }

    /** Нажатие по плашке, а не по самому тумблеру: pressed стоит на родителе. */
    private static boolean pressedInChain(android.view.View start) {
        android.view.View cursor = start;
        for (int hop = 0; hop < 8 && cursor != null; hop++) {
            if (cursor.isPressed()) {
                return true;
            }
            android.view.ViewParent parent = cursor.getParent();
            if (!(parent instanceof android.view.View)) {
                break;
            }
            cursor = (android.view.View) parent;
        }
        return false;
    }

    /** Текст на строке, даже если у заголовка не стандартный id. */
    private static Kind kindFromLabels(android.view.View start) {
        android.view.View cursor = start;
        for (int hop = 0; hop < 8 && cursor != null; hop++) {
            Kind found = labelKind(cursor, 0);
            if (found != null) {
                return found;
            }
            android.view.ViewParent parent = cursor.getParent();
            if (!(parent instanceof android.view.View)) {
                break;
            }
            String name = ((android.view.View) parent).getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("recyclerview") || name.contains("listview") || name.contains("adapterview")) {
                break;
            }
            cursor = (android.view.View) parent;
        }
        return null;
    }

    private static Kind labelKind(android.view.View view, int depth) {
        if (view == null || depth > 8) {
            return null;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                Kind kind = exactOrAir(text.toString());
                if (kind != null) {
                    return kind;
                }
            }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            int count = Math.min(group.getChildCount(), 12);
            for (int i = 0; i < count; i++) {
                Kind kind = labelKind(group.getChildAt(i), depth + 1);
                if (kind != null) {
                    return kind;
                }
            }
        }
        return null;
    }

    /** Верхний переключатель экрана. Класса может не быть — тогда молча пропускаем. */
    private static void hookBar(ClassLoader loader, String className) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, loader);
            XposedBridge.hookAllMethods(clazz, "setChecked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof android.view.View)) {
                        return;
                    }
                    if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof Boolean)) {
                        return;
                    }
                    android.view.View bar = (android.view.View) param.thisObject;
                    if (!pressedInChain(bar)) {
                        return;
                    }
                    Kind kind = null;
                    Object title = call(bar, "getTitle");
                    if (title != null) {
                        kind = exactOrAir(title.toString());
                    }
                    if (kind == null) {
                        kind = kindFromLabels(bar);
                    }
                    if (kind == null) {
                        return;
                    }
                    boolean enabling = (Boolean) param.args[0];
                    if (block(bar.getContext(), kind, enabling, replay(param))) {
                        param.setResult(null);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static Kind exactOrAir(String raw) {
        if (raw == null) {
            return null;
        }
        String n = HomeOrder.norm(raw);
        if (n.length() == 0 || n.length() > 48) {
            return null;
        }
        Kind exact = exactKind(raw);
        if (exact != null) {
            return exact;
        }
        return airplaneKind(raw);
    }

    private static Kind airplaneKind(String raw) {
        String blob = HomeOrder.norm(raw);
        if (blob.contains("airplane")
                || blob.contains("aeroplane")
                || blob.contains("авиареж")
                || blob.contains("flight mode")
                || blob.contains("режим полета")) {
            return Kind.AIR;
        }
        return null;
    }

    private static Kind exactKind(String title) {
        String n = HomeOrder.norm(title);
        if (n.equals("wi-fi") || n.equals("wifi") || n.equals("wlan") || n.equals("вай-фай") || n.equals("вайфай")) {
            return Kind.WIFI;
        }
        if (n.equals("bluetooth") || n.equals("блутуз") || n.equals("блютуз")) {
            return Kind.BT;
        }
        if (n.equals("nfc")) {
            return Kind.NFC;
        }
        if (n.equals("включить геолокацию") || n.startsWith("включить геолокацию ")
                || n.equals("использовать геолокацию") || n.startsWith("использовать геолокацию ")
                || n.equals("геолокация") || n.equals("use location") || n.equals("gps")) {
            return Kind.GPS;
        }
        return null;
    }

    private static Kind keyKind(String key) {
        String k = HomeOrder.norm(key).replace(" ", "");
        if (k.equals("toggle_wifi") || k.equals("main_toggle_wifi") || k.equals("wifi_switch")) {
            return Kind.WIFI;
        }
        if (k.equals("bluetooth_switch") || k.equals("toggle_bluetooth") || k.equals("bt_switch")) {
            return Kind.BT;
        }
        if (k.equals("toggle_nfc") || k.equals("nfc_switch")) {
            return Kind.NFC;
        }
        if (k.equals("use_location") || k.equals("location_switch") || k.equals("location_toggle")
                || k.equals("oplus_location_enable") || k.equals("location_master_switch")
                || k.equals("main_toggle_location") || k.equals("key_location_toggle")) {
            return Kind.GPS;
        }
        return null;
    }

    private static boolean isSwitch(Object pref) {
        String name = pref.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (name.contains("jump") || name.contains("category") || name.contains("seek") || name.contains("slider")) {
            return false;
        }
        if (!(name.contains("switch") || name.contains("checkbox") || name.contains("twostate") || name.contains("toggle"))) {
            return false;
        }
        try {
            pref.getClass().getMethod("isChecked");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void hookSwitchView(ClassLoader loader) {
        try {
            Class<?> clazz = XposedHelpers.findClass("android.widget.CompoundButton", loader);
            XposedBridge.hookAllMethods(clazz, "performClick", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof android.widget.CompoundButton)) {
                        return;
                    }
                    android.widget.CompoundButton button = (android.widget.CompoundButton) param.thisObject;
                    Kind kind = kindOfView(button);
                    if (kind == null) {
                        return;
                    }
                    boolean enabling = !button.isChecked();
                    if (block(button.getContext(), kind, enabling, replay(param))) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
            XposedBridge.hookAllMethods(clazz, "setChecked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof android.widget.CompoundButton)) {
                        return;
                    }
                    if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof Boolean)) {
                        return;
                    }
                    android.widget.CompoundButton button = (android.widget.CompoundButton) param.thisObject;
                    if (!pressedInChain(button)) {
                        return;
                    }
                    Kind kind = kindOfView(button);
                    if (kind == null) {
                        return;
                    }
                    boolean enabling = (Boolean) param.args[0];
                    if (block(button.getContext(), kind, enabling, replay(param))) {
                        param.setResult(null);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static boolean checked(Object pref) {
        try {
            Object value = call(pref, "isChecked");
            if (value instanceof Boolean) {
                return (Boolean) value;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean nextFromArg(XC_MethodHook.MethodHookParam param, boolean fallback) {
        if (param.args != null && param.args.length > 0 && param.args[0] instanceof Boolean) {
            return (Boolean) param.args[0];
        }
        return fallback;
    }

    private static Context contextOf(Object pref) {
        try {
            Object context = call(pref, "getContext");
            if (context instanceof Context) {
                return (Context) context;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Activity activityOf(Context context) {
        Tr.attach(context);
        Context cursor = context;
        while (cursor instanceof ContextWrapper) {
            if (cursor instanceof Activity) {
                return (Activity) cursor;
            }
            cursor = ((ContextWrapper) cursor).getBaseContext();
        }
        try {
            Class<?> threadClass = Class.forName("android.app.ActivityThread");
            Object thread = threadClass.getMethod("currentActivityThread").invoke(null);
            Object map = XposedHelpers.getObjectField(thread, "mActivities");
            if (!(map instanceof Map)) {
                return null;
            }
            Activity paused = null;
            for (Object record : ((Map<?, ?>) map).values()) {
                Activity activity = (Activity) XposedHelpers.getObjectField(record, "activity");
                if (activity == null || activity.isFinishing()) {
                    continue;
                }
                boolean isPaused = false;
                try {
                    isPaused = (Boolean) XposedHelpers.getObjectField(record, "paused");
                } catch (Throwable ignored) {
                }
                if (!isPaused) {
                    return activity;
                }
                paused = activity;
            }
            return paused;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object call(Object target, String name) {
        return XposedHelpers.callMethod(target, name);
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
