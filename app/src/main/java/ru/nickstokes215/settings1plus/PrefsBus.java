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
    private static boolean pulled;

    private PrefsBus() {
    }

    public static void send(Context context) {
        try {
            Intent intent = new Intent(QsLabels.REFRESH);
            intent.setPackage("com.android.systemui");
            Map<String, ?> all = TargetStore.prefs(context).getAll();
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                if (entry.getValue() instanceof String) {
                    intent.putExtra(entry.getKey(), (String) entry.getValue());
                }
            }
            context.sendBroadcast(intent);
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
        if (context == null || pulled) {
            return;
        }
        pulled = false;
        try {
            Bundle bundle = context.getContentResolver().call(
                    Uri.parse("content://" + TargetStore.AUTH),
                    "all",
                    null,
                    null);
            if (bundle == null) {
                return;
            }
            pulled = true;
            for (String key : bundle.keySet()) {
                String value = bundle.getString(key);
                if (value != null && value.length() > 0) {
                    MAP.put(key, value);
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
