package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.Calendar;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Календарь на экране блокировки и имя сети Wi-Fi под операторами.
 */
public final class LockFace {

    private static final int WIFI = 0x51a71041;
    private static final int CAL = 0x51a71042;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean hooked;
    private static String cachedTemp = "";

    private LockFace() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        String[] names = {
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                "com.oplus.systemui.keyguard.OplusKeyguardStatusBarView",
                "com.android.systemui.keyguard.ui.view.KeyguardRootView",
                "com.android.keyguard.KeyguardStatusView",
                "com.oplus.keyguard.OplusKeyguardStatusView"
        };
        boolean any = false;
        for (int i = 0; i < names.length; i++) {
            any = hook(loader, names[i]) || any;
        }
        if (any) {
            hooked = true;
            XposedBridge.log("SettingsPlus: экран блокировки слушается");
        }
    }

    public static String temperature() {
        return cachedTemp;
    }

    private static boolean hook(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XC_MethodHook after = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        final View view = (View) param.thisObject;
                        view.post(new Runnable() {
                            @Override
                            public void run() {
                                mount(view);
                            }
                        });
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", after);
            XposedBridge.hookAllMethods(clazz, "onFinishInflate", after);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void mount(View host) {
        if (!(host instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) host;
        rememberTemp(group);
        String place = flag("lock_wifi", "off");
        if ("under".equals(place) || "top".equals(place) || "1".equals(place)) {
            ensureWifi(group, "top".equals(place));
        } else {
            View old = group.findViewById(WIFI);
            if (old != null) {
                group.removeView(old);
            }
        }
        String cal = flag("lock_cal", "off");
        if (!"off".equals(cal)) {
            ensureCal(group, "year".equals(cal));
        } else {
            View old = group.findViewById(CAL);
            if (old != null) {
                ((ViewGroup) old.getParent()).removeView(old);
            }
        }
    }

    private static void ensureWifi(ViewGroup group, boolean top) {
        TextView line = group.findViewById(WIFI);
        if (line == null) {
            line = new TextView(group.getContext());
            line.setId(WIFI);
            line.setTextColor(Color.WHITE);
            line.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            int pad = dp(group, 8);
            line.setPadding(pad, 0, pad, 0);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.START | Gravity.TOP;
            lp.topMargin = dp(group, top ? 36 : 28);
            lp.leftMargin = dp(group, 12);
            group.addView(line, lp);
        }
        String name = ssid(group.getContext());
        line.setText(name);
        line.setVisibility(name.length() == 0 ? View.GONE : View.VISIBLE);
        if (!top) {
            View carrier = findCarrier(group);
            if (carrier != null) {
                line.setX(carrier.getX());
                line.setY(carrier.getY() + carrier.getHeight() + dp(group, 2));
                return;
            }
        }
        line.setX(dp(group, 12));
        line.setY(dp(group, top ? 36 : 28));
    }

    private static void ensureCal(ViewGroup root, boolean year) {
        ViewGroup host = root.getRootView() instanceof ViewGroup ? (ViewGroup) root.getRootView() : root;
        Cal view = host.findViewById(CAL);
        if (view == null) {
            view = new Cal(host.getContext());
            view.setId(CAL);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.bottomMargin = dp(host, 72);
            host.addView(view, lp);
        }
        view.year = year;
        view.invalidate();
    }

    private static View findCarrier(ViewGroup group) {
        View[] best = new View[1];
        walk(group, best, 0);
        return best[0];
    }

    private static void walk(View view, View[] best, int depth) {
        if (view == null || depth > 8 || view.getId() == WIFI || view.getId() == CAL) {
            return;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            String raw = text == null ? "" : text.toString().trim();
            if (raw.length() > 1 && raw.length() < 28 && raw.indexOf('°') < 0 && raw.indexOf(':') < 0) {
                if (best[0] == null || view.getY() < best[0].getY()) {
                    best[0] = view;
                }
            }
            String low = raw.toLowerCase(java.util.Locale.ROOT);
            if (low.contains("°")) {
                cachedTemp = raw.replaceAll("[^0-9+\\-°]", "");
                if (cachedTemp.length() > 0 && cachedTemp.indexOf('°') < 0) {
                    cachedTemp = cachedTemp + "°";
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                walk(group.getChildAt(i), best, depth + 1);
            }
        }
    }

    private static void rememberTemp(View view) {
        View[] ignore = new View[1];
        walk(view, ignore, 0);
    }

    private static String ssid(Context ctx) {
        try {
            WifiManager wifi = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) {
                return "";
            }
            WifiInfo info = wifi.getConnectionInfo();
            if (info == null || info.getSSID() == null) {
                return "";
            }
            String name = info.getSSID().replace("\"", "").trim();
            if (name.length() == 0 || "<unknown ssid>".equals(name) || "0x".equals(name)) {
                return "";
            }
            return name;
        } catch (Throwable t) {
            return "";
        }
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    private static String flag(String key, String fallback) {
        return LiveFlag.get(key, fallback);
    }

    private static final class Cal extends View {
        boolean year;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Cal(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float d = getResources().getDisplayMetrics().density;
            float cell = 14f * d;
            int cols = 7;
            int rows = year ? 12 : 1;
            // Месяц — одна сетка. Год — двенадцать маленьких месяцев столбиком не влезет,
            // поэтому год рисуется тремя рядами по четыре месяца.
            if (year) {
                cell = 11f * d;
            }
            float w = year ? cell * 7f * 4f + 8f * d * 3f : cell * cols;
            float h = year ? cell * 6f * 3f + 10f * d * 2f : cell * 7f;
            setMinimumWidth(Math.round(w));
            setMinimumHeight(Math.round(h));
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(cell * 0.55f);
            Calendar now = Calendar.getInstance();
            if (!year) {
                drawMonth(canvas, now, 0f, 0f, cell, now.get(Calendar.MONTH));
                return;
            }
            int month = 0;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 4; col++) {
                    float x = col * (cell * 7f + 8f * d);
                    float y = row * (cell * 6f + 10f * d);
                    Calendar cursor = (Calendar) now.clone();
                    cursor.set(Calendar.MONTH, month);
                    cursor.set(Calendar.DAY_OF_MONTH, 1);
                    drawMonth(canvas, cursor, x, y, cell * 0.72f, month);
                    month++;
                }
            }
        }

        private void drawMonth(Canvas canvas, Calendar cursor, float x, float y, float cell, int month) {
            String[] names = {"янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек"};
            paint.setColor(0xFFB0B0B0);
            canvas.drawText(names[month], x + cell * 3.5f, y + cell * 0.8f, paint);
            Calendar now = Calendar.getInstance();
            int today = now.get(Calendar.DAY_OF_MONTH);
            boolean thisMonth = now.get(Calendar.MONTH) == month && now.get(Calendar.YEAR) == cursor.get(Calendar.YEAR);
            int lead = (cursor.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            int days = cursor.getActualMaximum(Calendar.DAY_OF_MONTH);
            paint.setTextSize(cell * 0.62f);
            for (int day = 1; day <= days; day++) {
                int index = lead + day - 1;
                int col = index % 7;
                int row = index / 7;
                float cx = x + col * cell + cell / 2f;
                float mid = y + cell * 1.3f + row * cell + cell / 2f;
                android.graphics.Rect box = new android.graphics.Rect();
                String text = Integer.toString(day);
                paint.getTextBounds(text, 0, text.length(), box);
                float base = mid - (box.top + box.bottom) / 2f;
                if (thisMonth && day == today) {
                    paint.setColor(0xFF3DA5FF);
                    canvas.drawCircle(cx, mid, cell * 0.38f, paint);
                    paint.setColor(Color.BLACK);
                } else {
                    paint.setColor(col >= 5 ? 0xFF9BB8DD : Color.WHITE);
                }
                canvas.drawText(text, cx, base, paint);
            }
        }
    }
}
