package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import java.util.HashMap;
import java.util.Map;

/** Настройки, которые шторка видит сразу: из рассылки и из поставщика модуля. */
public final class PrefsBus {

    private static final HashMap<String, String> MAP = new HashMap<String, String>();
    private static long pulledAt;

    private PrefsBus() {
    }

    public static void send(Context context) {
        try {
            Intent intent = new Intent(QsLabels.REFRESH);
            String[] pkgs = {
                    "com.android.systemui",
                    "com.oplus.systemui",
                    "com.android.launcher",
                    "com.oplus.launcher"
            };
            Map<String, ?> all = TargetStore.prefs(context).getAll();
            for (int i = 0; i < pkgs.length; i++) {
                Intent copy = new Intent(intent);
                copy.setPackage(pkgs[i]);
                for (Map.Entry<String, ?> entry : all.entrySet()) {
                    if (entry.getValue() instanceof String) {
                        copy.putExtra(entry.getKey(), (String) entry.getValue());
                    }
                }
                context.sendBroadcast(copy);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void take(Intent intent) {
        if (intent == null) {
            return;
        }
        Bundle extras = intent.getExtras();
        if (extras == null) {
            return;
        }
        for (String key : extras.keySet()) {
            Object value = extras.get(key);
            if (value instanceof String) {
                if (((String) value).length() == 0) {
                    MAP.remove(key);
                } else {
                    MAP.put(key, (String) value);
                }
            }
        }
    }

    public static String peek(String key) {
        return MAP.get(key);
    }

    public static void pull(Context context) {
        if (context == null) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - pulledAt < 2000L) {
            return;
        }
        pulledAt = now;
        try {
            Bundle bundle = context.getContentResolver().call(
                    Uri.parse("content://" + TargetStore.AUTH),
                    "all",
                    null,
                    null);
            if (bundle == null) {
                pulledAt = 0L;
                return;
            }
            for (String key : bundle.keySet()) {
                String value = bundle.getString(key);
                if (value != null && value.length() > 0) {
                    MAP.put(key, value);
                }
            }
        } catch (Throwable ignored) {
            pulledAt = 0L;
        }
    }
}
