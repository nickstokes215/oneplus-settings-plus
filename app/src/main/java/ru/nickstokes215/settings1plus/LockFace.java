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
        if (cachedTemp != null && cachedTemp.length() > 0) {
            return cachedTemp;
        }
        return "";
    }

    public static void noteTemp(String raw) {
        if (raw == null || raw.length() == 0 || raw.length() > 16) {
            return;
        }
        String text = raw.trim();
        if (text.indexOf('°') < 0 && text.indexOf('\u00B0') < 0) {
            return;
        }
        String keep = text.replaceAll("[^0-9+\\-\\u2212°]", "");
        if (keep.length() == 0) {
            return;
        }
        if (keep.indexOf('°') < 0) {
            keep = keep + "°";
        }
        cachedTemp = keep.replace('\u2212', '-');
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
        if ("under".equals(place) || "top".equals(place) || "beside".equals(place) || "1".equals(place)) {
            ensureWifi(group, place);
        } else {
            View old = group.findViewById(WIFI);
            if (old != null) {
                group.removeView(old);
            }
        }
        String cal = flag("lock_cal", "off");
        if ("month".equals(cal) || "1".equals(cal)) {
            ensureCal(group);
        } else {
            View old = group.findViewById(CAL);
            if (old != null) {
                ((ViewGroup) old.getParent()).removeView(old);
            }
        }
    }

    private static long wanderAt;

    private static void ensureWifi(ViewGroup group, String place) {
        ViewGroup host = group;
        if ("under".equals(place) || "top".equals(place)) {
            View root = group.getRootView();
            if (root instanceof ViewGroup) {
                host = (ViewGroup) root;
            }
        }
        TextView line = host.findViewById(WIFI);
        if (line == null) {
            line = group.findViewById(WIFI);
        }
        if (line != null && line.getParent() != host && line.getParent() instanceof ViewGroup) {
            ((ViewGroup) line.getParent()).removeView(line);
        }
        if (line == null || line.getParent() == null) {
            if (line == null) {
                line = new TextView(host.getContext());
                line.setId(WIFI);
                line.setTextColor(Color.WHITE);
                line.setSingleLine(true);
            }
            int pad = dp(host, 8);
            line.setPadding(pad, 0, pad, 0);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.START | Gravity.TOP;
            host.addView(line, lp);
        }
        int sp = num(flag("lock_wifi_sp", "11"), 11, 8, 16);
        int nudge = num(flag("lock_wifi_dx", "18"), 18, 0, 64);
        int lift = num(flag("lock_wifi_up", "0"), 0, 0, 24);
        line.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        String name = ssid(host.getContext());
        line.setText(name);
        line.setVisibility(name.length() == 0 ? View.GONE : View.VISIBLE);
        View carrier = findCarrier(group);
        if ("beside".equals(place) && carrier != null) {
            float width = carrier.getWidth();
            if (width < 1f) {
                width = carrier.getMeasuredWidth();
            }
            if (width < 1f) {
                final ViewGroup again = group;
                final String againPlace = place;
                group.post(() -> ensureWifi(again, againPlace));
                width = dp(group, 64);
            }
            line.setX(carrier.getX() + width + dp(group, nudge));
            line.setY(Math.max(0f, carrier.getY() - dp(group, lift)));
            return;
        }
        int bar = statusBarHeight(host);
        float x = dp(host, 12 + nudge);
        if (carrier != null && "under".equals(place)) {
            x = carrier.getX() + dp(host, nudge);
        }
        float y = bar + dp(host, "top".equals(place) ? 2 : 8) - dp(host, lift);
        line.setX(Math.max(0f, x));
        line.setY(Math.max(0f, y));
    }

    private static int statusBarHeight(View view) {
        int res = view.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (res > 0) {
            return view.getResources().getDimensionPixelSize(res);
        }
        return dp(view, 32);
    }

    private static int num(String raw, int fallback, int min, int max) {
        try {
            int value = Integer.parseInt(raw);
            if (value < min) {
                return min;
            }
            if (value > max) {
                return max;
            }
            return value;
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static void ensureCal(ViewGroup root) {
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
            view.setOnTouchListener(new View.OnTouchListener() {
                float dx;
                float dy;
                @Override
                public boolean onTouch(View v, android.view.MotionEvent event) {
                    if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                        dx = event.getRawX() - v.getX();
                        dy = event.getRawY() - v.getY();
                        return true;
                    }
                    if (event.getActionMasked() == android.view.MotionEvent.ACTION_MOVE) {
                        v.setX(event.getRawX() - dx);
                        v.setY(event.getRawY() - dy);
                        return true;
                    }
                    if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                        v.getContext().getSharedPreferences("settings_plus_lock", 0)
                                .edit()
                                .putFloat("x", v.getX())
                                .putFloat("y", v.getY())
                                .apply();
                        return true;
                    }
                    return false;
                }
            });
        }
        try {
            android.content.SharedPreferences sp = view.getContext().getSharedPreferences("settings_plus_lock", 0);
            boolean wander = "1".equals(flag("lock_cal_wander", "0"));
            if (wander) {
                long now = android.os.SystemClock.elapsedRealtime();
                if (now - wanderAt > 50000L) {
                    wanderAt = now;
                    int sw = host.getWidth() > 0 ? host.getWidth() : host.getResources().getDisplayMetrics().widthPixels;
                    int sh = host.getHeight() > 0 ? host.getHeight() : host.getResources().getDisplayMetrics().heightPixels;
                    int vw = Math.max(view.getWidth(), dp(host, 120));
                    int vh = Math.max(view.getHeight(), dp(host, 110));
                    float maxX = Math.max(dp(host, 8), sw - vw - dp(host, 8));
                    float minY = dp(host, 56);
                    float maxY = Math.max(minY + dp(host, 8), sh - vh - dp(host, 72));
                    view.setX(dp(host, 8) + (float) (Math.random() * (maxX - dp(host, 8))));
                    view.setY(minY + (float) (Math.random() * (maxY - minY)));
                }
            } else if (sp.contains("x")) {
                view.setX(sp.getFloat("x", view.getX()));
                view.setY(sp.getFloat("y", view.getY()));
            } else {
                placeCal(host, view);
            }
        } catch (Throwable ignored) {
        }
        view.invalidate();
    }

    private static void placeCal(View host, View view) {
        String anchor = flag("lock_cal_anchor", "bottom");
        int dx = num(flag("lock_cal_dx", "0"), 0, -80, 80);
        int dy = num(flag("lock_cal_dy", "0"), 0, -80, 80);
        int sw = host.getWidth() > 0 ? host.getWidth() : host.getResources().getDisplayMetrics().widthPixels;
        int sh = host.getHeight() > 0 ? host.getHeight() : host.getResources().getDisplayMetrics().heightPixels;
        int vw = Math.max(view.getWidth(), dp(host, 120));
        int vh = Math.max(view.getHeight(), dp(host, 110));
        float x = (sw - vw) / 2f + dp(host, dx);
        float y = sh - vh - dp(host, 72) + dp(host, dy);
        if ("top".equals(anchor)) {
            y = dp(host, 64) + dp(host, dy);
        } else if ("middle".equals(anchor)) {
            y = (sh - vh) / 2f + dp(host, dy);
        } else if ("left".equals(anchor)) {
            x = dp(host, 16) + dp(host, dx);
        } else if ("right".equals(anchor)) {
            x = sw - vw - dp(host, 16) + dp(host, dx);
        }
        view.setX(Math.max(0f, x));
        view.setY(Math.max(0f, y));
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
        String name = directSsid(ctx);
        if (name.length() > 0) {
            return name;
        }
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return "";
            }
            android.net.Network net = cm.getActiveNetwork();
            android.net.NetworkCapabilities caps = net == null ? null : cm.getNetworkCapabilities(net);
            if (caps != null && caps.getTransportInfo() instanceof WifiInfo) {
                return clean(((WifiInfo) caps.getTransportInfo()).getSSID());
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String directSsid(Context ctx) {
        try {
            WifiManager wifi = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) {
                return "";
            }
            WifiInfo info = wifi.getConnectionInfo();
            if (info == null) {
                return "";
            }
            String name = clean(info.getSSID());
            if (name.length() > 0) {
                return name;
            }
            int id = info.getNetworkId();
            java.util.List<android.net.wifi.WifiConfiguration> list = wifi.getConfiguredNetworks();
            if (list == null) {
                return "";
            }
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).networkId == id) {
                    return clean(list.get(i).SSID);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String name = raw.replace("\"", "").trim();
        if (name.length() == 0 || "<unknown ssid>".equals(name) || name.startsWith("0x")) {
            return "";
        }
        return name;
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
        protected void onMeasure(int widthSpec, int heightSpec) {
            float d = getResources().getDisplayMetrics().density;
            float cell = 14f * d * num(LockFace.flag("lock_cal_scale", "100"), 100, 60, 160) / 100f;
            boolean title = !"0".equals(LockFace.flag("lock_cal_head", "1"));
            boolean week = !"0".equals(LockFace.flag("lock_cal_week", "1"));
            float height = (title ? cell * 0.95f : 0f) + (week ? cell * 0.85f : 0f) + cell * 6f;
            setMeasuredDimension(Math.round(cell * 7f), Math.round(height));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!"1".equals(LockFace.flag("lock_cal_aod", "0"))) {
                try {
                    android.view.Display display = getDisplay();
                    boolean doze = display != null && (display.getState() == android.view.Display.STATE_DOZE
                            || display.getState() == android.view.Display.STATE_DOZE_SUSPEND);
                    android.os.PowerManager pm = (android.os.PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
                    if (doze || (pm != null && !pm.isInteractive())) {
                        return;
                    }
                } catch (Throwable ignored) {
                }
            }
            float d = getResources().getDisplayMetrics().density;
            float cell = 14f * d * num(LockFace.flag("lock_cal_scale", "100"), 100, 60, 160) / 100f;
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(cell * 0.55f);
            Calendar now = Calendar.getInstance();
            Calendar cursor = (Calendar) now.clone();
            cursor.set(Calendar.DAY_OF_MONTH, 1);
            drawMonth(canvas, cursor, 0f, 0f, cell, now.get(Calendar.MONTH));
        }

        private void drawMonth(Canvas canvas, Calendar cursor, float x, float y, float cell, int month) {
            boolean title = !"0".equals(LockFace.flag("lock_cal_head", "1"));
            boolean week = !"0".equals(LockFace.flag("lock_cal_week", "1"));
            boolean mark = !"0".equals(LockFace.flag("lock_cal_mark", "1"));
            String[] names = {"янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек"};
            String[] heads = {"пн", "вт", "ср", "чт", "пт", "сб", "вс"};
            float head = title ? cell * 0.9f : 0f;
            if (title) {
                paint.setColor(0xFFB0B0B0);
                canvas.drawText(names[month], x + cell * 3.5f, y + cell * 0.75f, paint);
            }
            float weekTop = y + head;
            if (week) {
                paint.setTextSize(cell * 0.42f);
                for (int i = 0; i < 7; i++) {
                    paint.setColor(i >= 5 ? 0xFF9BB8DD : 0xFF8A8A8A);
                    canvas.drawText(heads[i], x + i * cell + cell / 2f, weekTop + cell * 0.62f, paint);
                }
            }
            float grid = weekTop + (week ? cell * 0.85f : 0f);
            Calendar now = Calendar.getInstance();
            int today = now.get(Calendar.DAY_OF_MONTH);
            boolean thisMonth = now.get(Calendar.MONTH) == cursor.get(Calendar.MONTH)
                    && now.get(Calendar.YEAR) == cursor.get(Calendar.YEAR);
            int lead = (cursor.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            int days = cursor.getActualMaximum(Calendar.DAY_OF_MONTH);
            paint.setTextSize(cell * 0.62f);
            for (int day = 1; day <= days; day++) {
                int index = lead + day - 1;
                int col = index % 7;
                int row = index / 7;
                float cx = x + col * cell + cell / 2f;
                float mid = grid + row * cell + cell / 2f;
                android.graphics.Rect box = new android.graphics.Rect();
                String text = Integer.toString(day);
                paint.getTextBounds(text, 0, text.length(), box);
                float base = mid - (box.top + box.bottom) / 2f;
                if (mark && thisMonth && day == today) {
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
