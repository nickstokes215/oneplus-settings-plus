package ru.nickstokes215.settings1plus;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Служба спецвозможностей держит последний текст строки ввода.
 * Если она выключена, перед закрытием снимается дерево экрана через root.
 */
public final class InputGrab extends AccessibilityService {

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || getApplicationContext() == null) {
            return;
        }
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
                && type != AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED
                && type != AccessibilityEvent.TYPE_VIEW_FOCUSED) {
            return;
        }
        String pkg = event.getPackageName() == null ? "" : event.getPackageName().toString();
        String text = "";
        AccessibilityNodeInfo source = event.getSource();
        if (source != null) {
            try {
                if (!source.isPassword() && (source.isEditable()
                        || String.valueOf(source.getClassName()).contains("EditText"))) {
                    CharSequence value = source.getText();
                    if (value != null) {
                        text = value.toString();
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                try {
                    source.recycle();
                } catch (Throwable ignored) {
                }
            }
        }
        if (text.trim().length() == 0 && event.getText() != null && !event.getText().isEmpty()
                && event.getText().get(0) != null) {
            text = event.getText().get(0).toString();
        }
        if (text.trim().length() == 0) {
            return;
        }
        if (text.length() > 4000) {
            text = text.substring(0, 4000);
        }
        getApplicationContext()
                .getSharedPreferences(TargetStore.PREF, Context.MODE_PRIVATE)
                .edit()
                .putString("input_pkg", pkg)
                .putString("input_text", text)
                .putLong("input_at", System.currentTimeMillis())
                .commit();
    }

    @Override
    public void onInterrupt() {
    }

    /** Текст из службы, иначе из снимка экрана. Пустая строка, если взять нечего. */
    static String pull(Context ctx) {
        String live = fromProvider(ctx);
        if (live.length() > 0) {
            return live;
        }
        return fromDump();
    }

    static void copy(Context ctx, String text) {
        if (ctx == null || text == null || text.length() == 0) {
            return;
        }
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    ClipboardManager clipboard = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("s1p", text));
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static String fromProvider(Context ctx) {
        if (ctx == null) {
            return "";
        }
        try {
            Bundle out = ctx.getContentResolver().call(
                    android.net.Uri.parse("content://ru.nickstokes215.settings1plus.prefs"),
                    "input_get", null, null);
            if (out == null) {
                return "";
            }
            String text = out.getString("text");
            return text == null ? "" : text;
        } catch (Throwable t) {
            return "";
        }
    }

    private static String fromDump() {
        String xml = RootCmd.read("uiautomator dump /data/local/tmp/s1p-ui.xml >/dev/null 2>&1\n"
                + "cat /data/local/tmp/s1p-ui.xml 2>/dev/null\nexit\n", 400000, 8000);
        if (xml.indexOf("<node") < 0) {
            return "";
        }
        String best = "";
        int at = 0;
        while (at < xml.length()) {
            int start = xml.indexOf("<node", at);
            if (start < 0) {
                break;
            }
            int end = xml.indexOf('>', start);
            if (end < 0) {
                break;
            }
            String node = xml.substring(start, end);
            at = end + 1;
            if (node.contains("password=\"true\"")) {
                continue;
            }
            boolean field = node.contains("focused=\"true\"") || node.contains("EditText");
            if (!field) {
                continue;
            }
            String text = attr(node, "text");
            if (text.trim().length() > best.trim().length()) {
                best = text;
            }
        }
        return best.trim();
    }

    private static String attr(String node, String name) {
        String key = name + "=\"";
        int start = node.indexOf(key);
        if (start < 0) {
            return "";
        }
        start += key.length();
        int end = node.indexOf('"', start);
        if (end < 0) {
            return "";
        }
        return unescape(node.substring(start, end));
    }

    private static String unescape(String raw) {
        String amp = "&";
        return raw.replace(amp + "quot;", "\"")
                .replace(amp + "apos;", "'")
                .replace(amp + "lt;", "<")
                .replace(amp + "gt;", ">")
                .replace(amp + "#10;", "\n")
                .replace(amp + "amp;", amp);
    }
}
