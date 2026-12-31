package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Маскировка VPN: Интерфейс просит, этот процесс гасит приложение и открывает клиент.
 * Root есть у модуля, не у SystemUI.
 */
public final class VpnMask extends BroadcastReceiver {

    public static final String ACTION = "ru.nickstokes215.settings1plus.VPN_MASK";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) {
            return;
        }
        final String kill = clean(intent.getStringExtra("kill"));
        final String also = intent.getStringExtra("also");
        final String open = clean(intent.getStringExtra("open"));
        final String cmd = command(intent.getStringExtra("cmd"));
        if (kill.length() == 0 && open.length() == 0 && (also == null || also.trim().length() == 0)) {
            return;
        }
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                run(script(kill, also, open, cmd));
            } finally {
                pending.finish();
            }
        }, "vpn-mask").start();
    }

    private static String script(String kill, String also, String open, String cmd) {
        StringBuilder out = new StringBuilder("set +e\n");
        if (kill.length() > 0) {
            out.append("am force-stop ").append(kill).append('\n');
        }
        if (also != null) {
            String[] extra = also.split("[,\\s]+");
            for (int i = 0; i < extra.length; i++) {
                String pkg = clean(extra[i]);
                if (pkg.length() > 0 && !pkg.equals(kill)) {
                    out.append("am force-stop ").append(pkg).append('\n');
                }
            }
        }
        if (open.length() > 0) {
            out.append("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p ")
                    .append(open).append('\n');
            out.append("monkey -p ").append(open)
                    .append(" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1\n");
        }
        if (cmd.length() > 0) {
            out.append(cmd).append('\n');
        }
        out.append("echo MASK_DONE\n");
        return out.toString();
    }

    private static String command(String raw) {
        if (raw == null) {
            return "";
        }
        String cmd = raw.trim();
        if (cmd.length() == 0 || cmd.length() > 180 || cmd.indexOf('\n') >= 0) {
            return "";
        }
        if (cmd.indexOf(';') >= 0 || cmd.indexOf('|') >= 0 || cmd.indexOf('&') >= 0
                || cmd.indexOf('`') >= 0 || cmd.indexOf('$') >= 0) {
            return "";
        }
        return cmd;
    }

    private static void run(String script) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        byte[] body = (script + "exit\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                process.getOutputStream().write(body);
                process.getOutputStream().flush();
                process.getOutputStream().close();
                if (process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS) && process.exitValue() == 0) {
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String pkg = raw.trim();
        if (pkg.length() < 3 || pkg.length() > 120 || pkg.indexOf('.') < 1) {
            return "";
        }
        for (int i = 0; i < pkg.length(); i++) {
            char c = pkg.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_';
            if (!ok) {
                return "";
            }
        }
        return pkg;
    }
}
