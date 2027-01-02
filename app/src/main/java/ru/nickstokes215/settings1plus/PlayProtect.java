package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Play Защита. Root пишет четыре ключа. Хук не даёт Маркету и GMS вернуть их обратно.
 * Секретов тут нет: только флаги и счётчики.
 */
public final class PlayProtect {

    public static final String KEY_HOLD = "play_hold";
    public static final String KEY_CLEAR = "play_clear";
    public static final String KEY_STEALTH = "play_stealth";
    public static final String KEY_TEST = "play_test_until";
    public static final String KEY_LOG = "play_log";
    public static final String KEY_BLOCK = "play_n_block";
    public static final String KEY_CLICK = "play_n_click";
    public static final String KEY_SPOOF = "play_n_spoof";
    public static final String KEY_LAST = "play_last";

    public static final String PKG_VENDING = "com.android.vending";
    public static final String PKG_GMS = "com.google.android.gms";
    public static final String ACTION_SYNTH = "ru.nickstokes215.settings1plus.PLAY_SYNTH";

    public static final String[] KEYS = {
            "package_verifier_user_consent",
            "package_verifier_enable",
            "upload_apk_enable",
            "verifier_verify_adb_installs"
    };

    private PlayProtect() {
    }

    public static boolean hold(Context ctx) {
        return "1".equals(TargetStore.get(ctx, KEY_HOLD, "0"));
    }

    public static boolean clearMarket(Context ctx) {
        return "1".equals(TargetStore.get(ctx, KEY_CLEAR, "0"));
    }

    public static boolean stealth(Context ctx) {
        return "1".equals(TargetStore.get(ctx, KEY_STEALTH, "0"));
    }

    public static boolean testOpen(Context ctx) {
        long until = 0L;
        try {
            until = Long.parseLong(TargetStore.get(ctx, KEY_TEST, "0"));
        } catch (Throwable ignored) {
        }
        return until > System.currentTimeMillis();
    }

    public static Bundle flags(Context ctx) {
        Bundle out = new Bundle();
        out.putString("hold", hold(ctx) ? "1" : "0");
        out.putString("stealth", stealth(ctx) ? "1" : "0");
        out.putString("test", TargetStore.get(ctx, KEY_TEST, "0"));
        return out;
    }

    /** consent -1 и три нуля. user 0 и user 10. clear — только если тумблер и защита была включена. */
    public static String enforce(Context ctx, boolean clearIfOn) {
        String before = RootCmd.output(readScript());
        boolean wasOn = before != null && before.contains("CONSENT0=1");
        String applied = RootCmd.output(writeScript());
        String wipe = "";
        if (clearIfOn && wasOn && clearMarket(ctx)) {
            wipe = RootCmd.output("pm clear " + PKG_VENDING + "\necho CLEAR_DONE\nexit 0\n");
        }
        String line = "ключи записаны"
                + (wasOn ? ", до этого consent был 1" : "")
                + (wipe.contains("CLEAR_DONE") ? ", данные Маркета сброшены" : "");
        remember(ctx, line);
        return (before == null ? "" : before) + "\n" + (applied == null ? "" : applied) + "\n" + wipe;
    }

    public static String clearMarketNow(Context ctx) {
        if (!clearMarket(ctx)) {
            remember(ctx, "сброс не делал: тумблер выключен");
            return "CLEAR_SKIP";
        }
        String before = RootCmd.output(readScript());
        if (before == null || before.indexOf("CONSENT0=1") < 0) {
            remember(ctx, "сброс не делал: consent не был 1");
            return before == null ? "" : before;
        }
        String wipe = RootCmd.output("pm clear " + PKG_VENDING + "\necho CLEAR_DONE\nexit 0\n");
        remember(ctx, wipe != null && wipe.indexOf("CLEAR_DONE") >= 0
                ? "данные Маркета сброшены" : "сброс Маркета не подтвердился");
        return wipe == null ? "" : wipe;
    }

    public static String readNow() {
        return RootCmd.output(readScript());
    }

    public static void armTest(Context ctx) {
        long until = System.currentTimeMillis() + 30000L;
        TargetStore.put(ctx, KEY_TEST, Long.toString(until));
        RootCmd.output(
                "settings put global package_verifier_user_consent 0\n"
                        + "settings put global package_verifier_enable 1\n"
                        + "echo TEST_ARMED\nexit 0\n");
        remember(ctx, "тест на 30 с: consent 0, enable 1, запись не блокируется");
    }

    public static void endTest(Context ctx) {
        TargetStore.put(ctx, KEY_TEST, "0");
        if (hold(ctx)) {
            enforce(ctx, false);
            remember(ctx, "тест закрыт, ключи снова выключены");
        } else {
            remember(ctx, "тест закрыт, удержание выключено — ключи не трогал");
        }
    }

    public static String pokeWindow() {
        return RootCmd.output(
                "set +e\n"
                        + "am start -a android.intent.action.MAIN -p com.android.vending >/dev/null 2>&1\n"
                        + "am start -a android.intent.action.VIEW -d https://play.google.com/protect -p com.android.vending\n"
                        + "echo '---ACT---'\n"
                        + "dumpsys package com.android.vending 2>/dev/null | grep -i -E 'protect|consent' | head -n 24\n"
                        + "echo POKE_DONE\nexit 0\n");
    }

    public static void ping(Context ctx, String pkg) {
        if (ctx == null || pkg == null || pkg.length() == 0) {
            return;
        }
        String key = "play_ping_" + safeKey(pkg);
        TargetStore.put(ctx, key, Long.toString(System.currentTimeMillis()));
    }

    public static void event(Context ctx, String kind, String text) {
        if (ctx == null) {
            return;
        }
        if ("block".equals(kind)) {
            bump(ctx, KEY_BLOCK);
        } else if ("click".equals(kind)) {
            bump(ctx, KEY_CLICK);
        } else if ("spoof".equals(kind)) {
            bump(ctx, KEY_SPOOF);
        }
        remember(ctx, (text == null ? kind : text));
    }

    public static String panel(Context ctx) {
        String raw = readNow();
        StringBuilder sb = new StringBuilder();
        sb.append(lineOf(raw, "CONSENT0")).append('\n');
        sb.append(lineOf(raw, "ENABLE0")).append('\n');
        sb.append(lineOf(raw, "UPLOAD0")).append('\n');
        sb.append(lineOf(raw, "ADB0")).append('\n');
        sb.append(lineOf(raw, "CONSENT10")).append('\n');
        sb.append(lineOf(raw, "ENABLE10")).append('\n');
        sb.append(lineOf(raw, "UPLOAD10")).append('\n');
        sb.append(lineOf(raw, "ADB10")).append('\n');
        sb.append("Мосты\n");
        sb.append(pingLine(ctx, "android")).append('\n');
        sb.append(pingLine(ctx, PKG_VENDING)).append('\n');
        sb.append(pingLine(ctx, PKG_GMS)).append('\n');
        sb.append("Счётчики\n");
        sb.append("заблокировано записей: ").append(num(ctx, KEY_BLOCK)).append('\n');
        sb.append("автонажатий «Отклонить»: ").append(num(ctx, KEY_CLICK)).append('\n');
        sb.append("подменённых чтений: ").append(num(ctx, KEY_SPOOF)).append('\n');
        sb.append("последнее: ").append(TargetStore.get(ctx, KEY_LAST, "ещё не было"));
        if (testOpen(ctx)) {
            sb.append("\nтестовое окно ещё открыто");
        }
        return sb.toString();
    }

    public static String log(Context ctx) {
        return TargetStore.get(ctx, KEY_LOG, "");
    }

    public static void synth(Context ctx) {
        try {
            Intent intent = new Intent(ACTION_SYNTH);
            intent.setPackage(PKG_VENDING);
            ctx.sendBroadcast(intent);
            Intent gms = new Intent(ACTION_SYNTH);
            gms.setPackage(PKG_GMS);
            ctx.sendBroadcast(gms);
        } catch (Throwable ignored) {
        }
        remember(ctx, "запрос синтеза ушёл в Маркет и GMS");
    }

    private static void remember(Context ctx, String line) {
        String stamp = clock();
        String row = "[" + stamp + "] " + line;
        TargetStore.put(ctx, KEY_LAST, row);
        String prev = TargetStore.get(ctx, KEY_LOG, "");
        String next = row + "\n" + prev;
        if (next.length() > 8000) {
            next = next.substring(0, 8000);
        }
        TargetStore.put(ctx, KEY_LOG, next);
    }

    private static void bump(Context ctx, String key) {
        int n = 0;
        try {
            n = Integer.parseInt(TargetStore.get(ctx, key, "0"));
        } catch (Throwable ignored) {
        }
        TargetStore.put(ctx, key, Integer.toString(n + 1));
    }

    private static String num(Context ctx, String key) {
        return TargetStore.get(ctx, key, "0");
    }

    private static String pingLine(Context ctx, String pkg) {
        String raw = TargetStore.get(ctx, "play_ping_" + safeKey(pkg), "");
        if (raw.length() == 0) {
            return pkg + ": молчит";
        }
        long at;
        try {
            at = Long.parseLong(raw);
        } catch (Throwable t) {
            return pkg + ": молчит";
        }
        long age = Math.max(0L, (System.currentTimeMillis() - at) / 1000L);
        String stamp;
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("GMT+3"));
            stamp = fmt.format(new Date(at));
        } catch (Throwable t) {
            stamp = "";
        }
        return pkg + ": " + stamp + " (" + age + " с)";
    }

    private static String lineOf(String raw, String key) {
        if (raw == null) {
            return key + ": нет ответа";
        }
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith(key + "=")) {
                return key + " = " + line.substring(key.length() + 1);
            }
        }
        return key + ": нет строки";
    }

    private static String safeKey(String pkg) {
        return pkg.replace('.', '_');
    }

    public static String clock() {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("GMT+3"));
            return fmt.format(new Date());
        } catch (Throwable t) {
            return "";
        }
    }

    private static String readScript() {
        return "set +e\n"
                + "echo CONSENT0=$(settings get global package_verifier_user_consent)\n"
                + "echo ENABLE0=$(settings get global package_verifier_enable)\n"
                + "echo UPLOAD0=$(settings get global upload_apk_enable)\n"
                + "echo ADB0=$(settings get global verifier_verify_adb_installs)\n"
                + "echo CONSENT10=$(settings --user 10 get global package_verifier_user_consent 2>/dev/null)\n"
                + "echo ENABLE10=$(settings --user 10 get global package_verifier_enable 2>/dev/null)\n"
                + "echo UPLOAD10=$(settings --user 10 get global upload_apk_enable 2>/dev/null)\n"
                + "echo ADB10=$(settings --user 10 get global verifier_verify_adb_installs 2>/dev/null)\n"
                + "exit 0\n";
    }

    private static String writeScript() {
        return "set +e\n"
                + "settings put global package_verifier_user_consent -1\n"
                + "settings put global package_verifier_enable 0\n"
                + "settings put global upload_apk_enable 0\n"
                + "settings put global verifier_verify_adb_installs 0\n"
                + "settings --user 10 put global package_verifier_user_consent -1\n"
                + "settings --user 10 put global package_verifier_enable 0\n"
                + "settings --user 10 put global upload_apk_enable 0\n"
                + "settings --user 10 put global verifier_verify_adb_installs 0\n"
                + "echo CONSENT0=$(settings get global package_verifier_user_consent)\n"
                + "echo WRITE_DONE\nexit 0\n";
    }
}
