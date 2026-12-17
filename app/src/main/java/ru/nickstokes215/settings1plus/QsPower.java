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
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопка питания в правом верхнем углу раскрытой шторки.
 * Ищет ряд иконок по нескольким именам и не роняет SystemUI, если ряд не нашёлся.
 */
public final class QsPower {

    public static final String REFRESH = "ru.nickstokes215.settings1plus.QS_REFRESH";
    private static final int TAG_KIND = 0x51a71001;
    private static final String KIND_POWER = "power";
    private static final String KIND_EXTRA = "extra";
    private static boolean logged;
    private static boolean receiverOn;
    private static WeakReference<View> last = new WeakReference<View>(null);

    private QsPower() {
    }

    public static void install(ClassLoader loader) {
        String[] names = {
                "com.android.systemui.qs.QuickStatusBarHeader",
                "com.android.systemui.statusbar.phone.QuickStatusBarHeader",
                "com.oplus.systemui.qs.OplusQuickStatusBarHeader",
                "com.oplus.systemui.qs.OplusQSContainerImpl",
                "com.android.systemui.qs.QSContainerImpl",
                "com.android.systemui.qs.QSPanel",
                "com.android.systemui.shade.NotificationShadeWindowView",
                "com.android.systemui.shade.NotificationPanelView",
                "com.android.systemui.statusbar.phone.NotificationPanelView"
        };
        for (int i = 0; i < names.length; i++) {
            hookView(loader, names[i]);
        }
        XposedBridge.log("SettingsPlus: хук шторки поставлен");
    }

    private static void hookView(ClassLoader loader, String name) {
        final Class<?> clazz;
        try {
            clazz = XposedHelpers.findClass(name, loader);
        } catch (Throwable t) {
            return;
        }
        XposedBridge.log("SettingsPlus: шторка, класс " + name);
        String[] methods = {"onFinishInflate", "onAttachedToWindow", "onConfigurationChanged", "setExpanded"};
        for (int i = 0; i < methods.length; i++) {
            try {
                XposedBridge.hookAllMethods(clazz, methods[i], new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            schedule((View) param.thisObject);
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static void schedule(final View view) {
        if (view == null) {
            return;
        }
        ensureReceiver(view.getContext());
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

    private static void ensureReceiver(Context context) {
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                View root = last.get();
                if (root != null) {
                    schedule(root);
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

    private static void apply(View any) {
        last = new WeakReference<View>(any);
        View root = climb(any);
        if (root == null) {
            return;
        }
        Context context = any.getContext();
        if (!wanted(context)) {
            drop(root);
            return;
        }
        View settings = findNamed(root, 0, "settings_button", "qs_settings", "settings");
        View user = findNamed(root, 0, "user", "avatar", "multi_user");
        View edit = findNamed(root, 0, "edit", "customize", "more", "overflow");
        View anchor = settings != null ? settings : (edit != null ? edit : user);
        if (!(anchor instanceof View) || !(anchor.getParent() instanceof ViewGroup)) {
            if (!logged) {
                logged = true;
                XposedBridge.log("SettingsPlus: ряд иконок шторки не найден, класс "
                        + any.getClass().getName());
            }
            return;
        }
        ViewGroup row = (ViewGroup) anchor.getParent();
        if (!logged) {
            logged = true;
            XposedBridge.log("SettingsPlus: ряд шторки "
                    + row.getClass().getName() + " / " + nameOf(anchor));
        }
        drop(row);
        ImageView power = button(context, row, settings != null ? settings : anchor, KIND_POWER, true);
        place(row, power, settings, user, edit, stored(context, "qs_power_pos", "mid"));
        if ("1".equals(stored(context, "qs_extra_on", "0"))) {
            ImageView extra = button(context, row, settings != null ? settings : anchor, KIND_EXTRA, false);
            place(row, extra, settings, user, edit, "right");
        }
    }

    private static boolean wanted(Context context) {
        return "1".equals(stored(context, "qs_power_on", "0"));
    }

    private static ImageView button(Context context, ViewGroup row, View sample, String kind, boolean power) {
        ImageView view = new ImageView(context);
        view.setTag(TAG_KIND, kind);
        int size = sizePx(context, sample);
        view.setImageDrawable(icon(context, colorOf(context, sample), size, power));
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = padPx(context);
        view.setPadding(pad, pad, pad, pad);
        view.setContentDescription(power ? "Питание" : "Быстрая кнопка");
        ViewGroup.LayoutParams lp = copyParams(row, sample, size);
        view.setLayoutParams(lp);
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act(v.getContext(), stored(v.getContext(), power ? "qs_power_click" : "qs_extra_click", power ? "menu" : "lock"));
            }
        });
        view.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                String key = power ? "qs_power_long" : "qs_extra_click";
                act(v.getContext(), stored(v.getContext(), key, power ? "reboot_menu" : "screenshot"));
                return true;
            }
        });
        return view;
    }

    private static void place(ViewGroup row, View button, View settings, View user, View edit, String pos) {
        int index = row.getChildCount();
        if ("left".equals(pos)) {
            index = 0;
            if (user != null) {
                index = Math.max(0, row.indexOfChild(user));
            }
        } else if ("right".equals(pos)) {
            index = row.getChildCount();
            if (edit != null && row.indexOfChild(edit) >= 0) {
                index = row.indexOfChild(edit) + 1;
            } else if (settings != null && row.indexOfChild(settings) >= 0) {
                index = row.indexOfChild(settings) + 1;
            }
        } else {
            if (settings != null && row.indexOfChild(settings) >= 0) {
                index = row.indexOfChild(settings);
            } else if (user != null && row.indexOfChild(user) >= 0) {
                index = row.indexOfChild(user) + 1;
            }
        }
        if (index < 0) {
            index = 0;
        }
        if (index > row.getChildCount()) {
            index = row.getChildCount();
        }
        row.addView(button, index);
    }

    private static ViewGroup.LayoutParams copyParams(ViewGroup row, View sample, int size) {
        if (row instanceof LinearLayout) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.gravity = Gravity.CENTER_VERTICAL;
            lp.leftMargin = padPx(row.getContext());
            lp.rightMargin = padPx(row.getContext());
            return lp;
        }
        return new ViewGroup.LayoutParams(size, size);
    }

    private static int sizePx(Context context, View sample) {
        String raw = stored(context, "qs_power_size", "");
        if (raw.length() > 0) {
            try {
                int dp = Integer.parseInt(raw);
                if (dp >= 16 && dp <= 48) {
                    return Math.round(dp * context.getResources().getDisplayMetrics().density);
                }
            } catch (Throwable ignored) {
            }
        }
        if (sample != null && sample.getWidth() > 0) {
            return sample.getWidth();
        }
        return Math.round(24f * context.getResources().getDisplayMetrics().density);
    }

    private static int padPx(Context context) {
        String raw = stored(context, "qs_power_pad", "");
        int dp = 4;
        if (raw.length() > 0) {
            try {
                dp = Integer.parseInt(raw);
            } catch (Throwable ignored) {
            }
        }
        if (dp < 0) {
            dp = 0;
        }
        if (dp > 24) {
            dp = 24;
        }
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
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
        int night = context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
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
    }

    private static void confirm(Context context, String title, String text, final String reason) {
        AlertDialog dialog = new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setMessage(text)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Перезагрузить", (d, w) -> reboot(context, reason))
                .create();
        lift(dialog);
        dialog.show();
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
                try {
                    java.lang.reflect.Method m = PowerManager.class.getMethod("goToSleep", long.class);
                    m.invoke(pm, SystemClock.uptimeMillis());
                } catch (Throwable t) {
                    XposedHelpers.callMethod(pm, "goToSleep", SystemClock.uptimeMillis());
                }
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

    private static void drop(View root) {
        if (!(root instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) root;
        ArrayList<View> gone = new ArrayList<View>();
        collectOurs(group, gone, 0);
        for (int i = 0; i < gone.size(); i++) {
            View view = gone.get(i);
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
        }
    }

    private static void collectOurs(View view, ArrayList<View> out, int depth) {
        if (view == null || depth > 12) {
            return;
        }
        Object tag = view.getTag(TAG_KIND);
        if (KIND_POWER.equals(tag) || KIND_EXTRA.equals(tag)) {
            out.add(view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectOurs(group.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static View findNamed(View view, int depth, String... bits) {
        if (view == null || depth > 14) {
            return null;
        }
        String name = nameOf(view);
        String desc = "";
        try {
            CharSequence raw = view.getContentDescription();
            if (raw != null) {
                desc = raw.toString().toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        for (int i = 0; i < bits.length; i++) {
            if (name.contains(bits[i]) || desc.contains(bits[i]) || desc.contains(ru(bits[i]))) {
                if (view instanceof ImageView || view.isClickable()) {
                    return view;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View hit = findNamed(group.getChildAt(i), depth + 1, bits);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static String ru(String bit) {
        if ("settings".equals(bit)) {
            return "настрой";
        }
        if ("edit".equals(bit) || "customize".equals(bit)) {
            return "редакт";
        }
        if ("user".equals(bit)) {
            return "пользов";
        }
        return bit;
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

    private static View climb(View view) {
        View cur = view;
        for (int i = 0; i < 8 && cur.getParent() instanceof View; i++) {
            cur = (View) cur.getParent();
        }
        return cur;
    }

    private static String stored(Context context, String key, String fallback) {
        if (context == null) {
            return fallback;
        }
        try {
            Bundle bundle = context.getContentResolver().call(
                    Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "get", key, null);
            if (bundle != null && bundle.getString(key) != null && bundle.getString(key).trim().length() > 0) {
                return bundle.getString(key).trim();
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

}
