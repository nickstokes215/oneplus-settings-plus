package ru.nickstokes215.settings1plus;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.util.HashMap;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Левая кнопка экрана блокировки. Правая камера не трогается.
 * Меняется только картинка и нажатие, без перестройки шторки.
 */
public final class LockLeft {

    public static final String MODE = "lock_left";
    public static final String PKG = "lock_left_pkg";
    public static final String ICON = "lock_left_icon";
    private static final int TAG = 0x51a71e11;
    private static final int PLATE = 0x51a71e12;

    private static boolean hooked;
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static final HashMap<Integer, Boolean> LEFT = new HashMap<Integer, Boolean>();
    private static long readAt;
    private static String mode = "";
    private static String pkg = "";
    private static String icon = "";
    private static Bitmap phone;
    private static Bitmap custom;
    private static String customKey = "";

    private LockLeft() {
    }

    public static void install() {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XC_MethodHook images = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    paint(param.thisObject);
                }
            };
            XposedBridge.hookAllMethods(ImageView.class, "setImageDrawable", images);
            XposedBridge.hookAllMethods(ImageView.class, "setImageResource", images);
            XposedBridge.hookAllMethods(ImageView.class, "setImageBitmap", images);
            try {
                XposedBridge.hookAllMethods(ImageView.class, "setImageIcon", images);
            } catch (Throwable ignored) {
            }
            XposedBridge.hookAllMethods(View.class, "setOnClickListener", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = viewOf(param);
                    if (view == null || !owns(view)) {
                        return;
                    }
                    param.args[0] = (View.OnClickListener) v -> open(v);
                }
            });
            XposedBridge.hookAllMethods(View.class, "setOnTouchListener", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = viewOf(param);
                    if (view == null || !owns(view)) {
                        return;
                    }
                    param.args[0] = (View.OnTouchListener) (v, event) -> tap(v, event);
                }
            });
            XposedBridge.log((String) "SettingsPlus: левая кнопка блокировки");
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: кнопка блокировки не встала: " + t));
        }
    }

    private static View viewOf(XC_MethodHook.MethodHookParam param) {
        if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
            return null;
        }
        return (View) param.thisObject;
    }

    private static boolean owns(View view) {
        return active() && left(view) && low(view);
    }

    private static void paint(Object host) {
        if (Boolean.TRUE.equals(BUSY.get()) || !(host instanceof ImageView)) {
            return;
        }
        ImageView view = (ImageView) host;
        if (!owns(view)) {
            return;
        }
        Drawable drawable = icon(view.getContext());
        if (drawable == null) {
            return;
        }
        if (view.getDrawable() == drawable) {
            if ("phone".equals(mode)) {
                plate(view);
            }
            return;
        }
        BUSY.set(Boolean.TRUE);
        try {
            view.setImageDrawable(drawable);
        } catch (Throwable ignored) {
        } finally {
            BUSY.set(Boolean.FALSE);
        }
        if ("phone".equals(mode)) {
            plate(view);
        }
    }

    /** Круг как у камеры: её подложка, если она уже на экране, иначе свой полупрозрачный диск. */
    private static Drawable cameraBg;
    private static int cameraTries;

    private static void plate(ImageView view) {
        try {
            if (cameraBg == null && cameraTries < 8) {
                cameraTries++;
                cameraBg = cameraBackground(view.getRootView());
            }
            if (view.getTag(PLATE) == null) {
                Drawable bg = null;
                if (cameraBg != null && cameraBg.getConstantState() != null) {
                    bg = cameraBg.getConstantState().newDrawable().mutate();
                }
                if (bg == null) {
                    GradientDrawable circle = new GradientDrawable();
                    circle.setShape(GradientDrawable.OVAL);
                    circle.setColor(Color.argb(108, 255, 255, 255));
                    bg = circle;
                }
                view.setBackground(bg);
                view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                view.setTag(PLATE, Boolean.TRUE);
            }
            view.post(() -> inset(view));
        } catch (Throwable ignored) {
        }
    }

    private static void inset(ImageView view) {
        try {
            int size = Math.min(view.getWidth(), view.getHeight());
            if (size <= 0) {
                return;
            }
            int pad = Math.round(size * 0.27f);
            if (view.getPaddingLeft() != pad) {
                view.setPadding(pad, pad, pad, pad);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Drawable cameraBackground(View root) {
        View camera = findCamera(root, 0);
        if (camera == null) {
            return null;
        }
        Drawable bg = camera.getBackground();
        View parent = camera.getParent() instanceof View ? (View) camera.getParent() : null;
        if (bg == null && parent != null) {
            bg = parent.getBackground();
        }
        return bg;
    }

    private static View findCamera(View view, int depth) {
        if (view == null || depth > 16) {
            return null;
        }
        if (view instanceof ImageView && cameraName(view)) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = group.getChildCount();
            for (int i = 0; i < count; i++) {
                View found = findCamera(group.getChildAt(i), depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean cameraName(View view) {
        int id = view.getId();
        if (id == View.NO_ID) {
            return false;
        }
        try {
            String name = view.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
            if (name.contains("left") || name.contains("start")) {
                return false;
            }
            return name.contains("camera")
                    || ((name.contains("end") || name.contains("right"))
                    && (name.contains("button") || name.contains("afford") || name.contains("shortcut")));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean tap(View view, MotionEvent event) {
        if (event == null) {
            return true;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            view.setTag(TAG, new float[] {event.getRawX(), event.getRawY()});
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            Object tag = view.getTag(TAG);
            boolean near = true;
            if (tag instanceof float[]) {
                float[] start = (float[]) tag;
                float dx = event.getRawX() - start[0];
                float dy = event.getRawY() - start[1];
                near = dx * dx + dy * dy < 48f * 48f * view.getResources().getDisplayMetrics().density
                        * view.getResources().getDisplayMetrics().density;
            }
            if (near) {
                open(view);
            }
        }
        return true;
    }

    private static void open(View view) {
        try {
            refresh();
            Context context = view.getContext();
            Intent intent;
            if ("phone".equals(mode)) {
                intent = new Intent(Intent.ACTION_DIAL);
                try {
                    context.getPackageManager().getPackageInfo("com.google.android.dialer", 0);
                    intent.setPackage("com.google.android.dialer");
                } catch (Throwable ignored) {
                }
            } else {
                if (pkg.length() == 0) {
                    return;
                }
                intent = context.getPackageManager().getLaunchIntentForPackage(pkg);
                if (intent == null) {
                    return;
                }
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            android.os.Bundle bundle = null;
            try {
                ActivityOptions options = ActivityOptions.makeBasic();
                options.getClass().getMethod("setDismissKeyguard").invoke(options);
                bundle = options.toBundle();
            } catch (Throwable ignored) {
            }
            context.startActivity(intent, bundle);
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: кнопка блокировки: " + t));
        }
    }

    private static Drawable icon(Context context) {
        refresh();
        if ("phone".equals(mode)) {
            if (phone == null) {
                phone = Glyph.phone();
            }
            return new BitmapDrawable(context.getResources(), phone);
        }
        if (icon.length() > 0) {
            if (custom == null || !icon.equals(customKey)) {
                try {
                    byte[] raw = Base64.decode(icon, Base64.DEFAULT);
                    custom = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
                    customKey = icon;
                } catch (Throwable ignored) {
                    custom = null;
                }
            }
            if (custom != null) {
                return new BitmapDrawable(context.getResources(), custom);
            }
        }
        try {
            return context.getPackageManager().getApplicationIcon(pkg);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean active() {
        refresh();
        return "phone".equals(mode) || ("app".equals(mode) && pkg.length() > 0);
    }

    private static boolean left(View view) {
        int id = view.getId();
        if (id == View.NO_ID) {
            return false;
        }
        Boolean cached = LEFT.get(Integer.valueOf(id));
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean answer = false;
        try {
            String name = view.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
            boolean side = (name.contains("left") || name.contains("start"))
                    && (name.contains("button") || name.contains("afford") || name.contains("shortcut"));
            boolean bad = name.contains("camera") || name.contains("end") || name.contains("right")
                    || name.contains("lock") || name.contains("finger");
            answer = side && !bad;
        } catch (Throwable ignored) {
        }
        LEFT.put(Integer.valueOf(id), Boolean.valueOf(answer));
        return answer;
    }

    private static boolean low(View view) {
        if (!view.isAttachedToWindow()) {
            return true;
        }
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        int height = view.getResources().getDisplayMetrics().heightPixels;
        if (at[1] <= 0) {
            return true;
        }
        return at[1] > height * 0.45f;
    }

    private static void refresh() {
        long now = SystemClock.uptimeMillis();
        if (now - readAt < 1000L && readAt != 0L) {
            return;
        }
        readAt = now;
        mode = remote(MODE);
        pkg = remote(PKG);
        String next = remote(ICON);
        if (!next.equals(icon)) {
            icon = next;
            custom = null;
        }
    }

    private static boolean xspBroken;

    private static String remote(String key) {
        if (!xspBroken) {
            try {
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                Object prefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("makeWorldReadable").invoke(prefs);
                } catch (Throwable ignored) {
                }
                clazz.getMethod("reload").invoke(prefs);
                Object value = clazz.getMethod("getString", String.class, String.class).invoke(prefs, key, "");
                return value instanceof String ? (String) value : "";
            } catch (Throwable ignored) {
                xspBroken = true;
            }
        }
        return viaProvider(key);
    }

    private static String viaProvider(String key) {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object app = thread.getMethod("currentApplication").invoke(null);
            if (!(app instanceof Context)) {
                return "";
            }
            android.os.Bundle bundle = ((Context) app).getContentResolver().call(
                    android.net.Uri.parse("content://" + TargetStore.AUTH),
                    "get",
                    key,
                    null);
            if (bundle == null) {
                return "";
            }
            String value = bundle.getString(key);
            return value == null ? "" : value;
        } catch (Throwable ignored) {
            return "";
        }
    }
}
