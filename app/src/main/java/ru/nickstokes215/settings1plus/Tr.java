package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.res.Configuration;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;

/**
 * Английский слой интерфейса. Русский литерал остаётся запасным текстом.
 * Ресурсы модуля читаются через свой пакет, не через чужое приложение-хост.
 */
public final class Tr {
    public static final String PKG = "ru.nickstokes215.settings1plus";
    private static volatile Context anchor;
    private static final HashMap<String, String> CACHE = new HashMap<String, String>();
    private static String cachedLang = "";

    private Tr() {
    }

    public static void attach(Context context) {
        if (context != null) {
            anchor = context;
        }
    }

    public static String t(String ru) {
        if (ru == null || ru.length() == 0 || !hasCyr(ru)) {
            return ru == null ? "" : ru;
        }
        Context any = anchor;
        if (any == null) {
            return ru;
        }
        try {
            String lang = langOf(any);
            synchronized (CACHE) {
                if (!lang.equals(cachedLang)) {
                    CACHE.clear();
                    cachedLang = lang;
                }
                String hit = CACHE.get(ru);
                if (hit != null) {
                    return hit;
                }
            }
            Context mod = PKG.equals(any.getPackageName())
                    ? any
                    : any.createPackageContext(PKG, Context.CONTEXT_IGNORE_SECURITY);
            Configuration cfg = new Configuration(mod.getResources().getConfiguration());
            if ("en".equals(lang)) {
                cfg.setLocale(Locale.ENGLISH);
            } else if ("ru".equals(lang)) {
                cfg.setLocale(new Locale("ru"));
            } else if (lang != null && lang.length() > 0) {
                cfg.setLocale(new Locale(lang));
            }
            mod = mod.createConfigurationContext(cfg);
            int id = mod.getResources().getIdentifier(key(ru), "string", PKG);
            String out = id == 0 ? ru : mod.getResources().getString(id);
            synchronized (CACHE) {
                CACHE.put(ru, out);
            }
            return out;
        } catch (Throwable ignored) {
            return ru;
        }
    }

    private static String langOf(Context any) {
        try {
            String mode = TargetStore.get(any, "lang_mode", "ru");
            if ("en".equals(mode)) {
                return "en";
            }
            if ("system".equals(mode)) {
                return any.getResources().getConfiguration().getLocales().get(0).getLanguage();
            }
            return "ru";
        } catch (Throwable t) {
            return "ru";
        }
    }

    private static boolean hasCyr(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0400' && c <= '\u04FF') {
                return true;
            }
        }
        return false;
    }

    public static String key(String ru) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(ru.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder("u_");
            for (int i = 0; i < 4; i++) {
                sb.append(String.format(Locale.US, "%02x", d[i] & 0xff));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "u_00000000";
        }
    }
}
