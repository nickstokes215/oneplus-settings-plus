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
        if (asleep(host)) {
            line.setVisibility(View.GONE);
            return;
        }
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

    private static boolean asleep(View view) {
        try {
            android.view.Display display = view.getDisplay();
            if (display != null) {
                int state = display.getState();
                if (state == android.view.Display.STATE_ON) {
                    return false;
                }
                if (state == android.view.Display.STATE_DOZE
                        || state == android.view.Display.STATE_DOZE_SUSPEND
                        || state == android.view.Display.STATE_OFF) {
                    return true;
                }
            }
            android.os.PowerManager pm = (android.os.PowerManager) view.getContext()
                    .getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        View cur = view;
        for (int i = 0; i < 8 && cur != null; i++) {
            String name = cur.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("aod") || name.contains("doze") || name.contains("dream")) {
                return true;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return false;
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
            lp.gravity = Gravity.TOP | Gravity.START;
            host.addView(view, lp);
            view.setOnTouchListener(new View.OnTouchListener() {
                float dx;
                float dy;

                @Override
                public boolean onTouch(View v, android.view.MotionEvent event) {
                    if (asleep(v)) {
                        return false;
                    }
                    int action = event.getActionMasked();
                    if (action == android.view.MotionEvent.ACTION_DOWN) {
                        dx = event.getRawX() - v.getX();
                        dy = event.getRawY() - v.getY();
                        return true;
                    }
                    if (action == android.view.MotionEvent.ACTION_MOVE) {
                        v.setX(event.getRawX() - dx);
                        v.setY(event.getRawY() - dy);
                        return true;
                    }
                    if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                        v.getContext().getSharedPreferences("settings_plus_lock", 0)
                                .edit()
                                .putFloat("px", v.getX())
                                .putFloat("py", v.getY())
                                .apply();
                        return true;
                    }
                    return false;
                }
            });
        }
        if (view.getWidth() < 2) {
            view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        }
        placeCal(host, view);
        view.invalidate();
        // Шкала пишет файл сразу. Холст перечитывает сдвиг раз в секунду, без рестарта Интерфейса.
        if (view.getTag(0x51a71072) == null) {
            view.setTag(0x51a71072, Boolean.TRUE);
            final View follow = view;
            final ViewGroup followHost = host;
            follow.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (follow.getParent() == null) {
                        follow.setTag(0x51a71072, null);
                        return;
                    }
                    try {
                        placeCal(followHost, follow);
                    } catch (Throwable ignored) {
                    }
                    follow.postDelayed(this, 1000L);
                }
            }, 1000L);
        }
    }

    /** Сначала над часами блокировки. Пальцем можно сдвинуть, место запоминается. На AOD гуляет в пределе. */
    private static void placeCal(View host, View view) {
        android.content.SharedPreferences sp = view.getContext().getSharedPreferences("settings_plus_lock", 0);
        int vw = Math.max(view.getWidth(), view.getMeasuredWidth());
        int vh = Math.max(view.getHeight(), view.getMeasuredHeight());
        if (vw < 2) {
            vw = dp(host, 120);
        }
        if (vh < 2) {
            vh = dp(host, 110);
        }
        float x;
        float y;
        if (sp.contains("px")) {
            x = sp.getFloat("px", 0f);
            y = sp.getFloat("py", 0f);
        } else {
            View clock = findLockClock(host);
            if (clock != null && clock.getWidth() > 0) {
                x = clock.getX() + (clock.getWidth() - vw) / 2f;
                y = clock.getY() - vh - dp(host, 10);
            } else {
                int sw = host.getWidth() > 0 ? host.getWidth() : host.getResources().getDisplayMetrics().widthPixels;
                x = (sw - vw) / 2f;
                y = dp(host, 88);
            }
        }
        int sw = host.getWidth() > 0 ? host.getWidth() : host.getResources().getDisplayMetrics().widthPixels;
        int sh = host.getHeight() > 0 ? host.getHeight() : host.getResources().getDisplayMetrics().heightPixels;
        float maxX = Math.max(0, sw - vw);
        float maxY = Math.max(0, sh - vh);
        int cdx = num(flag("lock_cal_dx", "0"), 0, -180, 180);
        float density = host.getResources().getDisplayMetrics().density;
        x += cdx * density;
        if (asleep(host)) {
            long minute = System.currentTimeMillis() / 60000L;
            int steps = 8;
            int phase = (int) (minute % (steps * 2L));
            if (phase >= steps) {
                phase = (steps * 2 - 1) - phase;
            }
            x = maxX * phase / (float) Math.max(1, steps - 1);
        }
        view.setX(Math.max(0f, Math.min(maxX, x)));
        view.setY(Math.max(0f, Math.min(maxY, y)));
    }

    /** Виджет блокировки вроде погоды не должен накрываться календарём. Календарь поднимается над ним. */
    private static float[] avoidWidget(View host, View cal, float x, float y, int vw, int vh) {
        View widget = findWidget(host, cal);
        if (widget == null || widget.getWidth() < dp(host, 80) || widget.getHeight() < dp(host, 48)) {
            return new float[] {x, y};
        }
        int[] hostAt = new int[2];
        int[] boxAt = new int[2];
        host.getLocationOnScreen(hostAt);
        widget.getLocationOnScreen(boxAt);
        float left = boxAt[0] - hostAt[0];
        float top = boxAt[1] - hostAt[1];
        float right = left + widget.getWidth();
        float bottom = top + widget.getHeight();
        boolean hit = x < right && x + vw > left && y < bottom && y + vh > top;
        if (!hit) {
            return new float[] {x, y};
        }
        float above = top - vh - dp(host, 8);
        if (above >= dp(host, 8)) {
            return new float[] {x, above};
        }
        float side = right + dp(host, 8);
        return new float[] {side, y};
    }

    private static View findWidget(View root, View cal) {
        View[] best = new View[1];
        int[] area = new int[1];
        walkWidget(root, cal, best, area, 0);
        return best[0];
    }

    private static void walkWidget(View view, View cal, View[] best, int[] area, int depth) {
        if (view == null || view == cal || depth > 12) {
            return;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        int box = w * h;
        int screenW = view.getResources().getDisplayMetrics().widthPixels;
        int screenH = view.getResources().getDisplayMetrics().heightPixels;
        String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        boolean widget = name.contains("widget") || name.contains("keyguardslice") || name.contains("smartspace");
        boolean sized = w > screenW * 0.35f && h > dp(view, 64) && h < screenH * 0.45f && view.getY() > screenH * 0.25f;
        if (box > area[0] && (widget || sized) && !name.contains("clock") && view.getId() != CAL) {
            best[0] = view;
            area[0] = box;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                walkWidget(group.getChildAt(i), cal, best, area, depth + 1);
            }
        }
    }

    private static View findLockClock(View root) {
        View[] best = new View[1];
        int[] area = new int[1];
        walkClock(root, best, area, 0);
        return best[0];
    }

    private static void walkClock(View view, View[] best, int[] area, int depth) {
        if (view == null || depth > 12 || view.getId() == WIFI || view.getId() == CAL) {
            return;
        }
        String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        int box = view.getWidth() * view.getHeight();
        if (box > area[0] && view.getY() > dp(view, 36)
                && (name.contains("clock") || name.contains("timeview") || name.contains("keyguardclock"))) {
            best[0] = view;
            area[0] = box;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                walkClock(group.getChildAt(i), best, area, depth + 1);
            }
        }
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

    private static volatile String cachedSsid = "";
    private static long ssidAsked;

    private static String ssid(Context ctx) {
        Tr.attach(ctx);
        String name = directSsid(ctx);
        if (name.length() > 0) {
            cachedSsid = name;
            return name;
        }
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                android.net.Network net = cm.getActiveNetwork();
                android.net.NetworkCapabilities caps = net == null ? null : cm.getNetworkCapabilities(net);
                if (caps != null && caps.getTransportInfo() instanceof WifiInfo) {
                    name = clean(((WifiInfo) caps.getTransportInfo()).getSSID());
                }
            }
        } catch (Throwable ignored) {
        }
        if (name.length() > 0) {
            cachedSsid = name;
            return name;
        }
        if (cachedSsid.length() > 0) {
            return cachedSsid;
        }
        askDump();
        return cachedSsid;
    }

    /** SystemUI часто не видит имя сети. Читаем его в фоне и кладём в кэш. */
    private static void askDump() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - ssidAsked < 8000L) {
            return;
        }
        ssidAsked = now;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String found = dumpSsid();
                if (found.length() > 0) {
                    cachedSsid = found;
                }
            }
        }, "s1p-ssid").start();
    }

    private static String dumpSsid() {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        String script = "cmd wifi status 2>/dev/null; dumpsys wifi 2>/dev/null | head -n 60\nexit\n";
        byte[] body = script.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                process.getOutputStream().write(body);
                process.getOutputStream().flush();
                process.getOutputStream().close();
                java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[512];
                java.io.InputStream in = process.getInputStream();
                long until = android.os.SystemClock.uptimeMillis() + 4000L;
                while (android.os.SystemClock.uptimeMillis() < until) {
                    int n = in.read(chunk);
                    if (n < 0) {
                        break;
                    }
                    if (n == 0) {
                        continue;
                    }
                    buf.write(chunk, 0, n);
                    if (buf.size() > 12000) {
                        break;
                    }
                }
                process.destroy();
                String text = buf.toString(java.nio.charset.StandardCharsets.UTF_8.name());
                String parsed = parseSsid(text);
                if (parsed.length() > 0) {
                    return parsed;
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    private static String parseSsid(String text) {
        if (text == null || text.length() == 0) {
            return "";
        }
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int at = line.toLowerCase(java.util.Locale.ROOT).indexOf("ssid");
            if (at < 0) {
                continue;
            }
            int colon = line.indexOf(':', at);
            if (colon < 0) {
                colon = line.indexOf('=', at);
            }
            if (colon < 0) {
                continue;
            }
            String raw = line.substring(colon + 1).trim();
            int cut = raw.indexOf(',');
            if (cut > 0) {
                raw = raw.substring(0, cut);
            }
            String name = clean(raw);
            if (name.length() > 0) {
                return name;
            }
        }
        return "";
    }

    private static String directSsid(Context ctx) {
        Tr.attach(ctx);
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
                    int state = display == null ? -1 : display.getState();
                    // Только настоящий AOD. «Не интерактивен» на блокировке Oxygen
                    // бывает и при включённом экране — из-за этого календарь пропадал.
                    if (state == android.view.Display.STATE_DOZE
                            || state == android.view.Display.STATE_DOZE_SUSPEND
                            || state == android.view.Display.STATE_ON_SUSPEND) {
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
            if ("1".equals(LockFace.flag("lock_cal_frame", "0"))) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, d));
                paint.setColor(0x99FFFFFF);
                float bw = getWidth() > 2 ? getWidth() : cell * 7f;
                float bh = getHeight() > 2 ? getHeight() : cell * 8f;
                canvas.drawRoundRect(d, d, bw - d, bh - d, d * 4f, d * 4f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        private void drawMonth(Canvas canvas, Calendar cursor, float x, float y, float cell, int month) {
            boolean title = !"0".equals(LockFace.flag("lock_cal_head", "1"));
            boolean week = !"0".equals(LockFace.flag("lock_cal_week", "1"));
            boolean mark = !"0".equals(LockFace.flag("lock_cal_mark", "1"));
            String[] names = {Tr.t("янв"), Tr.t("фев"), Tr.t("мар"), Tr.t("апр"), Tr.t("май"), Tr.t("июн"), Tr.t("июл"), Tr.t("авг"), Tr.t("сен"), Tr.t("окт"), Tr.t("ноя"), Tr.t("дек")};
            String[] heads = {Tr.t("пн"), Tr.t("вт"), Tr.t("ср"), Tr.t("чт"), Tr.t("пт"), Tr.t("сб"), Tr.t("вс")};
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
