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
    public static int chip = 0xFF1A1A1A;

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
        if (useLight) {
            bg = 0xFFF4F4F4;
            card = 0xFFFFFFFF;
            text = 0xFF111111;
            body = 0xFF3A3A3A;
            muted = 0xFF6A6A6A;
            field = 0xFFF7F7F7;
            stroke = 0xFFE4E4E4;
            line = 0xFFE6E6E6;
            onAccent = 0xFFFFFFFF;
            paper = 0xFFFFFFFF;
            ink = 0xFF111111;
            mark = 0xFFFFF1F1;
            chip = 0xFFF0F0F0;
        } else {
            bg = 0xFF000000;
            card = 0xFF141414;
            text = 0xFFFFFFFF;
            body = 0xFFB5B5B5;
            muted = 0xFF8A8A8A;
            field = 0xFF0C0C0C;
            stroke = 0xFF2A2A2A;
            line = 0xFF2A2A2A;
            onAccent = 0xFFFFFFFF;
            paper = 0xFFFFFFFF;
            ink = 0xFF111111;
            mark = 0xFF2A1216;
            chip = 0xFF1A1A1A;
        }
    }
}
