package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.res.Configuration;

/** Цвета модуля в духе OnePlus: чёрный, белый, красный. Светлая тема целиком светлая. */
public final class Look {

    public static boolean light;
    public static int bg = 0xFF000000;
    public static int card = 0xFF141414;
    public static int text = 0xFFFFFFFF;
    public static int body = 0xFFB5B5B5;
    public static int muted = 0xFF8A8A8A;
    public static int field = 0xFF0C0C0C;
    public static int stroke = 0xFF2A2A2A;
    public static int line = 0xFF2A2A2A;
    public static int accent = 0xFFEB0028;
    public static int onAccent = 0xFFFFFFFF;
    public static int paper = 0xFFFFFFFF;
    public static int ink = 0xFF111111;
    public static int mark = 0xFF2A1216;
    public static int chip = 0xFF2E2E2E;
    public static android.graphics.Typeface face = android.graphics.Typeface.DEFAULT;

    private Look() {
    }

    public static void apply(Context context) {
        String mode = TargetStore.get(context, "theme_mode", "dark");
        boolean useLight = false;
        if ("light".equals(mode)) {
            useLight = true;
        } else if ("system".equals(mode) && context != null) {
            int night = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            useLight = night == Configuration.UI_MODE_NIGHT_NO;
        }
        light = useLight;
        accent = 0xFFEB0028;
        String font = TargetStore.get(context, "theme_font", "system");
        if ("serif".equals(font)) {
            face = android.graphics.Typeface.SERIF;
        } else if ("mono".equals(font)) {
            face = android.graphics.Typeface.MONOSPACE;
        } else if ("sans".equals(font)) {
            face = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL);
        } else if ("cond".equals(font)) {
            face = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL);
        } else {
            face = android.graphics.Typeface.DEFAULT;
        }
        if (useLight) {
            bg = 0xFFF4F4F4;
            card = 0xFFFFFFFF;
            text = 0xFF111111;
            body = 0xFF3A3A3A;
            muted = 0xFF6A6A6A;
            field = 0xFFF7F7F7;
            stroke = 0xFF8A8A8A;
            line = 0xFFD0D0D0;
            onAccent = 0xFFFFFFFF;
            paper = 0xFFFFFFFF;
            ink = 0xFF111111;
            mark = 0xFFFFF1F1;
            chip = 0xFFE6E6E6;
        } else {
            bg = 0xFF000000;
            card = 0xFF141414;
            text = 0xFFFFFFFF;
            body = 0xFFB5B5B5;
            muted = 0xFF8A8A8A;
            field = 0xFF0C0C0C;
            stroke = 0xFF6A6A6A;
            line = 0xFF3A3A3A;
            onAccent = 0xFFFFFFFF;
            paper = 0xFFFFFFFF;
            ink = 0xFF111111;
            mark = 0xFF2A1216;
            chip = 0xFF2E2E2E;
        }
        paintDynamic(context, useLight);
    }

    /**
     * Material You. Те же системные роли, что читает DynamicColors: accent и neutral с обоев.
     * Выключенный тумблер или Android старше 12 оставляют сдержанную палитру выше.
     */
    private static void paintDynamic(Context context, boolean useLight) {
        if (context == null || android.os.Build.VERSION.SDK_INT < 31) {
            return;
        }
        if ("0".equals(TargetStore.get(context, "theme_dynamic", "1"))) {
            return;
        }
        if (useLight) {
            bg = tone(context, "system_neutral1_50", bg);
            card = tone(context, "system_neutral1_10", card);
            text = tone(context, "system_neutral1_900", text);
            body = tone(context, "system_neutral2_700", body);
            muted = tone(context, "system_neutral2_500", muted);
            field = tone(context, "system_neutral1_100", field);
            stroke = tone(context, "system_neutral2_200", stroke);
            line = tone(context, "system_neutral2_100", line);
            accent = tone(context, "system_accent1_600", accent);
            onAccent = tone(context, "system_accent1_50", onAccent);
            chip = tone(context, "system_neutral2_100", chip);
            mark = tone(context, "system_accent2_100", mark);
        } else {
            bg = tone(context, "system_neutral1_900", bg);
            card = tone(context, "system_neutral1_800", card);
            text = tone(context, "system_neutral1_50", text);
            body = tone(context, "system_neutral2_200", body);
            muted = tone(context, "system_neutral2_400", muted);
            field = tone(context, "system_neutral1_900", field);
            stroke = tone(context, "system_neutral2_700", stroke);
            line = tone(context, "system_neutral1_700", line);
            accent = tone(context, "system_accent1_200", accent);
            onAccent = tone(context, "system_accent1_800", onAccent);
            chip = tone(context, "system_neutral1_700", chip);
            mark = tone(context, "system_accent2_900", mark);
        }
        paper = card;
        ink = text;
    }

    private static int tone(Context context, String name, int fallback) {
        try {
            int id = context.getResources().getIdentifier(name, "color", "android");
            if (id == 0) {
                return fallback;
            }
            int color = context.getColor(id);
            if ((color >>> 24) == 0) {
                return fallback;
            }
            return color;
        } catch (Throwable t) {
            return fallback;
        }
    }

    /** Размер текста только экранов модуля. 100 — как в системе. */
    public static Context scaled(Context base) {
        if (base == null) {
            return null;
        }
        float mul = 1f;
        String raw = TargetStore.get(base, "theme_scale", "100");
        if ("85".equals(raw)) {
            mul = 0.85f;
        } else if ("115".equals(raw)) {
            mul = 1.15f;
        } else if ("130".equals(raw)) {
            mul = 1.30f;
        }
        if (mul == 1f) {
            return base;
        }
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.fontScale = config.fontScale * mul;
        return base.createConfigurationContext(config);
    }
}
