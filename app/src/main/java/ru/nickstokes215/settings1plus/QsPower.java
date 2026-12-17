package ru.nickstokes215.settings1plus;

import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.io.File;
import java.io.FileInputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопка питания в заголовке быстрых настроек.
 * До конца загрузки телефона и без точного ряда иконок дерево SystemUI не трогает.
 */
public final class QsPower {

    public static final String REFRESH = "ru.nickstokes215.settings1plus.QS_REFRESH";
    private static final int TAG_KIND = 0x51a71001;
    private static final String KIND_POWER = "power";
    private static final String KIND_EXTRA = "extra";
    private static final String[] HEADS = {
            "com.android.systemui.qs.QuickStatusBarHeader",
            "com.android.systemui.statusbar.phone.QuickStatusBarHeader",
            "com.oplus.systemui.qs.OplusQuickStatusBarHeader",
            "com.oplus.systemui.qs.OplusQSFooterImpl",
            "com.android.systemui.qs.QSFooterView",
            "com.android.systemui.shade.NotificationShadeWindowView",
            "com.android.systemui.statusbar.phone.NotificationShadeWindowView",
            "com.oplus.systemui.shade.OplusNotificationShadeWindowView",
            "com.android.systemui.qs.QSContainerImpl",
            "com.oplus.systemui.qs.OplusQSContainerImpl"
    };
    private static final String[] GEAR = {
            "settings_button",
            "qs_settings_button",
            "settings_button_container",
            "qs_footer_settings_button",
            "oplus_qs_settings_button"
    };
    private static boolean logged;
    private static boolean receiverOn;
    private static boolean waiting;
    private static int waits;
    private static long prefsAt;
    private static String prefsXml = "";
    private static WeakReference<View> header = new WeakReference<View>(null);

    private QsPower() {
    }

    public static void install(ClassLoader loader) {
        try {
            for (int i = 0; i < HEADS.length; i++) {
                hookHead(loader, HEADS[i]);
            }
            XposedBridge.log("SettingsPlus: хук заголовка шторки поставлен, окно шторки не хукается");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: хук шторки не ставится");
            XposedBridge.log(t);
        }
    }

    private static void hookHead(ClassLoader loader, String name) {
        final Class<?> clazz;
        try {
            clazz = XposedHelpers.findClass(name, loader);
        } catch (Throwable t) {
            return;
        }
        if (!View.class.isAssignableFrom(clazz)) {
            return;
        }
        XposedBridge.log("SettingsPlus: заголовок шторки " + name);
        String[] methods = {"onFinishInflate", "onAttachedToWindow", "onConfigurationChanged"};
        for (int i = 0; i < methods.length; i++) {
            try {
                XposedBridge.hookAllMethods(clazz, methods[i], new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (param.thisObject instanceof View) {
                                arm((View) param.thisObject);
                            }
                        } catch (Throwable t) {
                            XposedBridge.log("SettingsPlus: хук заголовка проглочен");
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static void arm(final View view) {
        if (view == null) {
            return;
        }
        header = new WeakReference<View>(view);
        if (!booted()) {
            if (waiting || waits > 10) {
                return;
            }
            waiting = true;
            waits++;
            view.postDelayed(new Runnable() {
                @Override
                public void run() {
                    waiting = false;
                    View again = header.get();
                    if (again != null) {
                        arm(again);
                    }
                }
            }, 4000L);
            return;
        }
        try {
            ensureReceiver(view.getContext());
        } catch (Throwable ignored) {
        }
        view.post(new Runnable() {
            @Override
            public void run() {
                try {
                    apply(view);
                } catch (Throwable t) {
                    XposedBridge.log("SettingsPlus: кнопка шторки не встала");
                    XposedBridge.log(t);
                }
            }
        });
    }

    private static boolean booted() {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object value = sp.getMethod("get", String.class, String.class)
                    .invoke(null, "sys.boot_completed", "0");
            return "1".equals(value);
        } catch (Throwable t) {
            return false;
        }
    }

    private static void ensureReceiver(Context context) {
        if (receiverOn || context == null || !booted()) {
            return;
        }
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                try {
                    View root = header.get();
                    if (root != null) {
                        arm(root);
                    }
                } catch (Throwable ignored) {
                }
            }
        };
        IntentFilter filter = new IntentFilter(REFRESH);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            receiverOn = true;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: приёмник шторки не встал");
        }
    }

    private static void apply(View headerView) {
        if (!booted() || headerView == null) {
            return;
        }
        Context context = headerView.getContext();
        try {
            QsLabels.scan(headerView);
        } catch (Throwable ignored) {
        }
        boolean on = "1".equals(stored(context, "qs_power_on", "1"));
        View gear = findExact(headerView, 0);
        ViewGroup row = gear != null && gear.getParent() instanceof ViewGroup
                ? (ViewGroup) gear.getParent() : null;
        if (!on) {
            if (row != null) {
                drop(row);
            }
            return;
        }
        if (row == null || !rowOk(row)) {
            overlay(headerView, context);
            return;
        }
        if (!logged) {
            logged = true;
            XposedBridge.log("SettingsPlus: ряд шторки " + row.getClass().getName() + " / " + nameOf(gear));
        }
        drop(row);
        ImageView power = button(context, row, gear, KIND_POWER, true);
        if (power == null) {
            return;
        }
        place(row, power, gear, stored(context, "qs_power_pos", "mid"));
        if ("1".equals(stored(context, "qs_extra_on", "0"))) {
            ImageView extra = button(context, row, gear, KIND_EXTRA, false);
            if (extra != null) {
                place(row, extra, gear, "right");
            }
        }
    }

    private static boolean rowOk(ViewGroup row) {
        int n = row.getChildCount();
        if (n < 1 || n > 24) {
            return false;
        }
        String cls = row.getClass().getName();
        if (cls.contains("Window")) {
            return false;
        }
        int h = row.getHeight();
        int screen = row.getContext().getResources().getDisplayMetrics().heightPixels;
        if (h > 0 && h > screen / 2) {
            return false;
        }
        return true;
    }

    public static void offer(View any) {
        if (any == null || !booted()) {
            return;
        }
        try {
            View top = any;
            View cursor = any;
            while (cursor != null) {
                String name = cursor.getClass().getName();
                if (name.contains("Shade") || name.contains("QSContainer") || name.contains("QuickStatus")) {
                    top = cursor;
                }
                if (!(cursor.getParent() instanceof View)) {
                    break;
                }
                cursor = (View) cursor.getParent();
            }
            apply(top);
        } catch (Throwable ignored) {
        }
    }

    private static void overlay(View from, Context context) {
        try {
            ViewGroup host = overlayHost(from);
            if (host == null) {
                return;
            }
            drop(host);
            ImageView power = overlayButton(context, host, KIND_POWER, true);
            if (power == null) {
                return;
            }
            int size = sizePx(context, null);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                    size, size, android.view.Gravity.TOP | android.view.Gravity.END);
            lp.topMargin = dp(context, 8);
            lp.setMarginEnd(dp(context, 56));
            host.addView(power, lp);
            power.bringToFront();
            if ("1".equals(stored(context, "qs_extra_on", "0"))) {
                ImageView extra = overlayButton(context, host, KIND_EXTRA, false);
                if (extra != null) {
                    android.widget.FrameLayout.LayoutParams extraLp = new android.widget.FrameLayout.LayoutParams(
                            size, size, android.view.Gravity.TOP | android.view.Gravity.END);
                    extraLp.topMargin = dp(context, 8);
                    extraLp.setMarginEnd(dp(context, 56 + 44));
                    host.addView(extra, extraLp);
                    extra.bringToFront();
                }
            }
            if (!logged) {
                logged = true;
                XposedBridge.log("SettingsPlus: кнопка легла поверх, класс " + host.getClass().getName());
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: наложение кнопки не вышло");
        }
    }

    private static ViewGroup overlayHost(View from) {
        View cursor = from;
        ViewGroup frame = null;
        while (cursor != null) {
            if (cursor instanceof android.widget.FrameLayout) {
                frame = (android.widget.FrameLayout) cursor;
                String name = cursor.getClass().getName();
                if (name.contains("Shade") || name.contains("QS") || name.contains("Header")) {
                    return frame;
                }
            }
            if (!(cursor.getParent() instanceof View)) {
                break;
            }
            cursor = (View) cursor.getParent();
        }
        return frame;
    }

    private static ImageView overlayButton(Context context, ViewGroup host, String kind, boolean power) {
        try {
            ImageView view = new ImageView(context);
            view.setTag(TAG_KIND, kind);
            int size = sizePx(context, null);
            view.setImageDrawable(icon(context, 0xFFF4F6F8, size, power));
            view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            int pad = padPx(context);
            view.setPadding(pad, pad, pad, pad);
            view.setContentDescription(power ? "Питание" : "Быстрая кнопка");
            view.setClickable(true);
            view.setElevation(dp(context, 8));
            final boolean own = power;
            view.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        act(v.getContext(), stored(v.getContext(), own ? "qs_power_click" : "qs_extra_click", own ? "menu" : "lock"));
                    } catch (Throwable ignored) {
                    }
                }
            });
            view.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    try {
                        act(v.getContext(), stored(v.getContext(), own ? "qs_power_long" : "qs_extra_click", own ? "reboot_menu" : "screenshot"));
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
            });
            return view;
        } catch (Throwable t) {
            return null;
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static ImageView button(Context context, ViewGroup row, View sample, String kind, boolean power) {
        try {
            ImageView view = new ImageView(context);
            view.setTag(TAG_KIND, kind);
            int size = sizePx(context, sample);
            view.setImageDrawable(icon(context, colorOf(context, sample), size, power));
            view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            int pad = padPx(context);
            view.setPadding(pad, pad, pad, pad);
            view.setContentDescription(power ? "Питание" : "Быстрая кнопка");
            ViewGroup.LayoutParams lp = copyParams(row, sample, size);
            if (lp == null) {
                return null;
            }
            view.setLayoutParams(lp);
            final boolean own = power;
            view.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        act(v.getContext(), stored(v.getContext(), own ? "qs_power_click" : "qs_extra_click", own ? "menu" : "lock"));
                    } catch (Throwable t) {
                        XposedBridge.log("SettingsPlus: нажатие кнопки шторки не прошло");
                    }
                }
            });
            view.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    try {
                        String key = own ? "qs_power_long" : "qs_extra_click";
                        act(v.getContext(), stored(v.getContext(), key, own ? "reboot_menu" : "screenshot"));
                    } catch (Throwable t) {
                        XposedBridge.log("SettingsPlus: долгое нажатие кнопки шторки не прошло");
                    }
                    return true;
                }
            });
            return view;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: кнопку шторки не собрал");
            return null;
        }
    }

    private static void place(ViewGroup row, View button, View gear, String pos) {
        try {
            int index = row.getChildCount();
            int gearAt = gear != null ? row.indexOfChild(gear) : -1;
            if ("left".equals(pos)) {
                index = 0;
            } else if ("right".equals(pos)) {
                index = gearAt >= 0 ? gearAt + 1 : row.getChildCount();
            } else if (gearAt >= 0) {
                index = gearAt;
            }
            if (index < 0) {
                index = 0;
            }
            if (index > row.getChildCount()) {
                index = row.getChildCount();
            }
            row.addView(button, index);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: кнопку в ряд не вставил");
        }
    }

    private static ViewGroup.LayoutParams copyParams(ViewGroup row, View sample, int size) {
        try {
            ViewGroup.LayoutParams src = sample != null ? sample.getLayoutParams() : null;
            if (src == null) {
                return null;
            }
            ViewGroup.LayoutParams lp = null;
            if (row instanceof android.widget.LinearLayout) {
                lp = new android.widget.LinearLayout.LayoutParams(src);
            } else if (row instanceof android.widget.FrameLayout) {
                lp = new android.widget.FrameLayout.LayoutParams(src);
            } else if (row instanceof android.widget.RelativeLayout) {
                lp = new android.widget.RelativeLayout.LayoutParams(src);
            } else {
                java.lang.reflect.Method method = ViewGroup.class.getDeclaredMethod(
                        "generateLayoutParams", ViewGroup.LayoutParams.class);
                method.setAccessible(true);
                Object made = method.invoke(row, src);
                if (made instanceof ViewGroup.LayoutParams) {
                    lp = (ViewGroup.LayoutParams) made;
                }
            }
            // Чужой класс параметров роняет onMeasure. Тогда кнопки просто нет.
            if (lp == null || lp.getClass() != src.getClass()) {
                return null;
            }
            lp.width = size;
            lp.height = size;
            return lp;
        } catch (Throwable t) {
            return null;
        }
    }

    private static int sizePx(Context context, View sample) {
        String raw = stored(context, "qs_power_size", "");
        if (raw.length() > 0) {
            try {
                int value = Integer.parseInt(raw);
                if (value >= 16 && value <= 48) {
                    return dp(context, value);
                }
            } catch (Throwable ignored) {
            }
        }
        if (sample != null && sample.getWidth() > 0 && sample.getWidth() < dp(context, 96)) {
            return sample.getWidth();
        }
        return dp(context, 24);
    }

    private static int padPx(Context context) {
        String raw = stored(context, "qs_power_pad", "");
        int value = 4;
        if (raw.length() > 0) {
            try {
                value = Integer.parseInt(raw);
            } catch (Throwable ignored) {
            }
        }
        if (value < 0) {
            value = 0;
        }
        if (value > 24) {
            value = 24;
        }
        return dp(context, value);
    }

    private static int colorOf(Context context, View sample) {
        if (sample instanceof ImageView) {
            try {
                android.content.res.ColorStateList tint = ((ImageView) sample).getImageTintList();
                if (tint != null) {
                    return tint.getDefaultColor();
                }
            } catch (Throwable ignored) {
            }
        }
        int night = context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return night == android.content.res.Configuration.UI_MODE_NIGHT_YES ? Color.WHITE : 0xFF1A1A1A;
    }

    private static BitmapDrawable icon(Context context, int color, int size, boolean power) {
        int px = Math.max(size, 48);
        Bitmap bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(px * 0.09f);
        float cx = px / 2f;
        if (power) {
            float r = px * 0.30f;
            RectF oval = new RectF(cx - r, cx - r, cx + r, cx + r);
            canvas.drawArc(oval, 50f, 260f, false, paint);
            canvas.drawLine(cx, px * 0.16f, cx, cx - r * 0.15f, paint);
        } else {
            float r = px * 0.28f;
            canvas.drawCircle(cx, cx, r, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cx, r * 0.35f, paint);
        }
        return new BitmapDrawable(context.getResources(), bitmap);
    }

    private static void act(Context context, String action) {
        collapse(context);
        if ("lock".equals(action)) {
            lock(context);
            return;
        }
        if ("screenshot".equals(action)) {
            shot();
            return;
        }
        if ("recovery".equals(action)) {
            confirm(context, "Recovery", "Перезагрузить в Recovery?", "recovery");
            return;
        }
        if ("bootloader".equals(action)) {
            confirm(context, "Bootloader", "Перезагрузить в Bootloader?", "bootloader");
            return;
        }
        if ("reboot_menu".equals(action)) {
            menu(context);
            return;
        }
        showPower(context);
    }

    private static void showPower(Context context) {
        ClassLoader loader = context.getClassLoader();
        try {
            Class<?> dep = Class.forName("com.android.systemui.Dependency", true, loader);
            Class<?> ga = Class.forName("com.android.systemui.globalactions.GlobalActions", true, loader);
            Object obj = XposedHelpers.callStaticMethod(dep, "get", ga);
            try {
                XposedHelpers.callMethod(obj, "showDialog", Boolean.FALSE, Boolean.TRUE);
                return;
            } catch (Throwable ignored) {
            }
            XposedHelpers.callMethod(obj, "showOrHideDialog", Boolean.FALSE, Boolean.TRUE, null);
            return;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: меню питания через Dependency не открылось");
        }
        String[] names = {
                "com.oplus.systemui.globalactions.OplusGlobalActionsDialog",
                "com.android.systemui.globalactions.GlobalActionsDialogLite",
                "com.android.systemui.globalactions.GlobalActionsDialog"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = Class.forName(names[i], true, loader);
                Object dialog = XposedHelpers.newInstance(clazz, context);
                XposedHelpers.callMethod(dialog, "showOrHideDialog", Boolean.FALSE, Boolean.TRUE, null);
                return;
            } catch (Throwable ignored) {
            }
        }
        XposedBridge.log("SettingsPlus: меню питания не открылось");
    }

    private static void menu(final Context context) {
        try {
            AlertDialog dialog = new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Питание")
                    .setItems(new String[]{"Перезагрузка", "Recovery", "Bootloader"}, (d, which) -> {
                        if (which == 0) {
                            reboot(context, null);
                        } else if (which == 1) {
                            reboot(context, "recovery");
                        } else {
                            reboot(context, "bootloader");
                        }
                    })
                    .setNegativeButton("Отмена", null)
                    .create();
            lift(dialog);
            dialog.show();
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: меню перезагрузки не открылось");
        }
    }

    private static void confirm(Context context, String title, String text, final String reason) {
        try {
            AlertDialog dialog = new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(title)
                    .setMessage(text)
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Перезагрузить", (d, w) -> reboot(context, reason))
                    .create();
            lift(dialog);
            dialog.show();
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: подтверждение перезагрузки не открылось");
        }
    }

    private static void lift(AlertDialog dialog) {
        try {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setType(2003);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void reboot(Context context, String reason) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                pm.reboot(reason);
                return;
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: reboot из SystemUI не прошёл");
        }
        try {
            String cmd = reason == null ? "reboot" : "reboot " + reason;
            Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: reboot от root не прошёл");
        }
    }

    private static void lock(Context context) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                java.lang.reflect.Method m = PowerManager.class.getMethod("goToSleep", long.class);
                m.invoke(pm, SystemClock.uptimeMillis());
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: экран не погас");
        }
    }

    private static void shot() {
        try {
            Runtime.getRuntime().exec(new String[]{"input", "keyevent", "120"});
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: снимок не снялся");
        }
    }

    private static void collapse(Context context) {
        try {
            Object sb = context.getSystemService("statusbar");
            if (sb != null) {
                XposedHelpers.callMethod(sb, "collapsePanels");
            }
        } catch (Throwable ignored) {
        }
    }

    private static void drop(ViewGroup row) {
        try {
            ArrayList<View> gone = new ArrayList<View>();
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                Object tag = child.getTag(TAG_KIND);
                if (KIND_POWER.equals(tag) || KIND_EXTRA.equals(tag)) {
                    gone.add(child);
                }
            }
            for (int i = 0; i < gone.size(); i++) {
                row.removeView(gone.get(i));
            }
        } catch (Throwable ignored) {
        }
    }

    private static View findExact(View view, int depth) {
        if (view == null || depth > 14) {
            return null;
        }
        String name = nameOf(view);
        String desc = descOf(view);
        if ((exact(name) || gearDesc(desc)) && (view instanceof ImageView || view.isClickable())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int n = group.getChildCount();
            if (n > 60) {
                return null;
            }
            for (int i = 0; i < n; i++) {
                View hit = findExact(group.getChildAt(i), depth + 1);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static boolean gearDesc(String desc) {
        if (desc == null || desc.length() == 0) {
            return false;
        }
        return desc.equals("настройки")
                || desc.equals("settings")
                || desc.equals("параметры")
                || desc.contains("настройки")
                || desc.contains("settings");
    }

    private static String descOf(View view) {
        try {
            CharSequence raw = view.getContentDescription();
            if (raw == null) {
                return "";
            }
            return raw.toString().trim().toLowerCase(java.util.Locale.ROOT);
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean exact(String name) {
        if (name == null || name.length() == 0) {
            return false;
        }
        for (int i = 0; i < GEAR.length; i++) {
            if (GEAR[i].equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static String nameOf(View view) {
        try {
            int id = view.getId();
            if (id == 0 || id == View.NO_ID) {
                return "";
            }
            return view.getResources().getResourceEntryName(id).toLowerCase(java.util.Locale.ROOT);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String stored(Context context, String key, String fallback) {
        String fromFile = fileValue(key);
        if (fromFile != null) {
            return fromFile;
        }
        return fallback;
    }

    private static String fileValue(String key) {
        String xml = prefs();
        if (xml == null || xml.length() == 0) {
            return null;
        }
        String needle = "name=\"" + key + "\">";
        int at = xml.indexOf(needle);
        if (at < 0) {
            return null;
        }
        int start = at + needle.length();
        int end = xml.indexOf('<', start);
        if (end < start) {
            return null;
        }
        String value = xml.substring(start, end).trim();
        if (value.length() == 0) {
            return null;
        }
        return value.replace("\u0026quot;", "\"")
                .replace("\u0026amp;", "\u0026")
                .replace("\u0026lt;", "<")
                .replace("\u0026gt;", ">");
    }

    private static String prefs() {
        long now = SystemClock.uptimeMillis();
        if (now - prefsAt < 1500L && prefsXml != null) {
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
            byte[] buf = new byte[(int) file.length()];
            int got = 0;
            while (got < buf.length) {
                int n = in.read(buf, got, buf.length - got);
                if (n < 0) {
                    break;
                }
                got += n;
            }
            return new String(buf, 0, got, java.nio.charset.StandardCharsets.UTF_8);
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
