package ru.nickstokes215.settings1plus;

import android.content.ContentProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.regex.Pattern;

/**
 * Перезапуск приложения от root. Вызывается только из процесса модуля.
 * Имя пакета проходит проверку до того, как попадёт в команду.
 */
public final class RestartWork {

    public static final String KEY_ON = "restart_on";
    public static final String KEY_LINKS = "restart_links";
    public static final String KEY_BUNDLES = "restart_bundles";
    public static final String KEY_TOAST = "restart_toast";

    private static final Pattern PACKAGE = Pattern.compile(
            "^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$");

    /** Встроенная связка Gemini. Своя строка в настройках её заменяет. */
    private static final String PRESET =
            "com.google.android.apps.bard=com.google.android.googlequicksearchbox";

    private static final String[] BLOCKED = {
            "android",
            "com.android.systemui",
            "com.oplus.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.providers.settings",
            "com.android.shell",
            "com.google.android.gms",
            "com.google.android.gsf",
            "ru.nickstokes215.settings1plus"
    };

    private RestartWork() {
    }

    public static boolean allowed(String packageName) {
        return packageName != null && PACKAGE.matcher(packageName).matches() && !blocked(packageName);
    }

    public static boolean blocked(String packageName) {
        if (packageName == null) {
            return true;
        }
        for (int i = 0; i < BLOCKED.length; i++) {
            if (BLOCKED[i].equals(packageName)) {
                return true;
            }
        }
        return false;
    }

    private static Bundle gate(ContentProvider provider, String requested) {
        Context context = provider.getContext();
        if (context == null) {
            return message(false, "Модуль не готов.");
        }
        if (!callerAllowed(provider)) {
            return message(false, "Запрос отклонён: это не экран Настроек.");
        }
        if (!allowed(requested)) {
            return message(false, blocked(requested)
                    ? Tr.t("Это системный процесс. Перезапуск с этой кнопки закрыт.")
                    : Tr.t("Имя пакета не принято."));
        }
        if ("0".equals(TargetStore.get(context, KEY_ON, "1"))) {
            return message(false, "Кнопка отключена в модуле.");
        }
        return null;
    }

    public static Bundle stopFromProvider(ContentProvider provider, String requested) {
        Bundle denied = gate(provider, requested);
        if (denied != null) {
            return denied;
        }
        Context context = provider.getContext();
        boolean links = !"0".equals(TargetStore.get(context, KEY_LINKS, "1"));
        ArrayList<String> related = links ? related(context, requested) : new ArrayList<String>();
        Su su = run(stopScript(requested, related));
        if (!su.ok) {
            return message(false, su.output);
        }
        StringBuilder text = new StringBuilder();
        text.append("Погашено: ").append(requested);
        if (!related.isEmpty()) {
            for (int i = 0; i < related.size(); i++) {
                text.append(", ").append(related.get(i));
            }
        }
        text.append('.');
        return message(true, text.toString());
    }

    public static Bundle startFromProvider(ContentProvider provider, String requested) {
        Bundle denied = gate(provider, requested);
        if (denied != null) {
            return denied;
        }
        Su su = run(startScript(requested));
        if (!su.ok) {
            return message(false, su.output);
        }
        String how = resultOf(su.output);
        if (how == null) {
            String error = errorLine(su.output);
            if (error.length() == 0) {
                error = "Команда запуска не подтвердила старт.";
            }
            return message(false, Tr.t("Не открылось. ") + error);
        }
        return message(true, Tr.t("Готово. Приложение закрыто и снова открыто: ") + plainHow(how) + ".");
    }

    /** Пустая строка — норма. Иначе текст, который нужно показать, ничего не записывая. */
    public static String checkBundles(String raw) {
        if (raw == null || raw.trim().length() == 0) {
            return "";
        }
        String[] lines = raw.split("\n");
        int kept = 0;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0 || line.startsWith("#")) {
                continue;
            }
            int cut = line.indexOf('=');
            if (cut <= 0) {
                return Tr.t("Строка без знака равенства: ") + line;
            }
            String key = line.substring(0, cut).trim();
            if (!PACKAGE.matcher(key).matches()) {
                return Tr.t("Слева нужно имя пакета: ") + line;
            }
            String rest = line.substring(cut + 1).trim();
            if (rest.length() == 0) {
                kept++;
                continue;
            }
            String[] parts = rest.split(",");
            for (int p = 0; p < parts.length; p++) {
                String dep = parts[p].trim();
                if (dep.length() == 0) {
                    continue;
                }
                if (!PACKAGE.matcher(dep).matches()) {
                    return Tr.t("Справа нужно имя пакета: ") + dep;
                }
            }
            kept++;
            if (kept > 40) {
                return Tr.t("Слишком много строк. Хватит сорока.");
            }
        }
        return "";
    }

    private static boolean callerAllowed(ContentProvider provider) {
        int uid = Binder.getCallingUid();
        if (uid == android.os.Process.myUid()) {
            return true;
        }
        String calling = provider.getCallingPackage();
        if ("com.android.settings".equals(calling)) {
            return true;
        }
        Context context = provider.getContext();
        if (context == null) {
            return false;
        }
        try {
            String[] pkgs = context.getPackageManager().getPackagesForUid(uid);
            if (pkgs == null) {
                return false;
            }
            for (int i = 0; i < pkgs.length; i++) {
                if ("com.android.settings".equals(pkgs[i])) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static ArrayList<String> related(Context context, String target) {
        Tr.attach(context);
        LinkedHashSet<String> seen = new LinkedHashSet<String>();
        applyMap(seen, PRESET, target);
        applyMap(seen, TargetStore.get(context, KEY_BUNDLES, ""), target);
        ArrayList<String> out = new ArrayList<String>();
        for (String dep : seen) {
            if (dep.equals(target) || blocked(dep)) {
                continue;
            }
            out.add(dep);
            if (out.size() >= 8) {
                break;
            }
        }
        return out;
    }

    private static void applyMap(LinkedHashSet<String> seen, String raw, String target) {
        if (raw == null || raw.length() == 0) {
            return;
        }
        boolean replaced = false;
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0 || line.startsWith("#")) {
                continue;
            }
            int cut = line.indexOf('=');
            if (cut <= 0) {
                continue;
            }
            String key = line.substring(0, cut).trim();
            if (!key.equals(target)) {
                continue;
            }
            if (!replaced) {
                seen.clear();
                replaced = true;
            }
            String rest = line.substring(cut + 1).trim();
            if (rest.length() == 0) {
                continue;
            }
            String[] parts = rest.split(",");
            for (int p = 0; p < parts.length; p++) {
                String dep = parts[p].trim();
                if (PACKAGE.matcher(dep).matches()) {
                    seen.add(dep);
                }
            }
        }
    }

    private static boolean presetSkipped(Context context, String target) {
        Tr.attach(context);
        if (!"com.google.android.apps.bard".equals(target)) {
            return false;
        }
        String custom = TargetStore.get(context, KEY_BUNDLES, "");
        if (custom != null && custom.contains("com.google.android.gms")) {
            return true;
        }
        return false;
    }

    private static String stopScript(String target, ArrayList<String> related) {
        StringBuilder script = new StringBuilder();
        script.append("export PATH=/system/bin:/system/xbin:/data/adb/ksu/bin:$PATH\n");
        script.append("set +e\n");
        for (int i = 0; i < related.size(); i++) {
            stopOne(script, related.get(i));
        }
        stopOne(script, target);
        script.append("echo STOPPED\n");
        return script.toString();
    }

    private static void stopOne(StringBuilder script, String packageName) {
        script.append("am force-stop --user 0 ").append(packageName).append(" || true\n");
        script.append("am kill --user 0 ").append(packageName).append(" || true\n");
        script.append("for p in $(pidof ").append(packageName).append(" 2>/dev/null); do kill -9 \"$p\" || true; done\n");
    }

    /**
     * Запуск из root-оболочки KSUN. Модуль чужие экраны не видит,
     * поэтому компонент ищет сам ksud, а не PackageManager модуля.
     * Сценарий сам не вызывает exit: иначе маркер успеха не печатается.
     */
    private static String startScript(String target) {
        StringBuilder script = new StringBuilder();
        script.append("export PATH=/system/bin:/system/xbin:/data/adb/ksu/bin:$PATH\n");
        script.append("set +e\n");
        script.append("PKG='").append(target).append("'\n");
        script.append("RESULT=нет\n");
        script.append("COMP=$(cmd package resolve-activity --brief --user 0 ");
        script.append("-a android.intent.action.MAIN -c android.intent.category.LAUNCHER \"$PKG\" ");
        script.append("2>/dev/null | tail -n 1)\n");
        script.append("echo \"COMP=$COMP\"\n");
        script.append("try_one() {\n");
        script.append("  if [ \"$RESULT\" != нет ]; then return 0; fi\n");
        script.append("  LABEL=\"$1\"\n");
        script.append("  shift\n");
        script.append("  OUT=$(\"$@\" 2>&1)\n");
        script.append("  CODE=$?\n");
        script.append("  echo \"CODE=$CODE\"\n");
        script.append("  echo \"$OUT\"\n");
        script.append("  case \"$OUT\" in\n");
        script.append("    *Error*|*Exception*|*aborted*|*unable*|*'not started'*|*'does not exist'*|*'No activity'*) return 0;;\n");
        script.append("  esac\n");
        script.append("  if [ \"$CODE\" -eq 0 ]; then RESULT=\"$LABEL\"; fi\n");
        script.append("}\n");
        script.append("case \"$COMP\" in\n");
        script.append("  [A-Za-z0-9_.]*/[A-Za-z0-9_.]*)\n");
        script.append("    try_one main am start --user 0 -n \"$COMP\" -f 0x10000000\n");
        script.append("    try_one sys cmd activity start-activity --user 0 -n \"$COMP\"\n");
        script.append("    ;;\n");
        script.append("esac\n");
        script.append("try_one normal am start --user 0 -a android.intent.action.MAIN ");
        script.append("-c android.intent.category.LAUNCHER -p \"$PKG\"\n");
        script.append("try_one spare monkey --user 0 -p \"$PKG\" -c android.intent.category.LAUNCHER 1\n");
        script.append("case \"$OUT\" in *injected*|*finished*) ;; *) if [ \"$RESULT\" = spare ]; then RESULT=нет; fi;; esac\n");
        script.append("echo \"RESULT=$RESULT\"\n");
        return script.toString();
    }

    private static String resultOf(String output) {
        if (output == null) {
            return null;
        }
        String[] lines = output.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("RESULT=") && !"RESULT=нет".equals(line)) {
                return line.substring("RESULT=".length());
            }
        }
        return null;
    }

    /** Короткие слова для тоста. В команду уходит метка, человеку — что именно произошло. */
    private static String plainHow(String how) {
        if (how == null) {
            return Tr.t("оно снова на экране");
        }
        if ("main".equals(how)) {
            return Tr.t("нашёлся главный экран и он запущен");
        }
        if ("sys".equals(how)) {
            return Tr.t("система сама запустила главный экран");
        }
        if ("normal".equals(how)) {
            return Tr.t("открыто как обычное приложение");
        }
        if ("spare".equals(how)) {
            return Tr.t("открыто запасным нажатием по ярлыку");
        }
        return Tr.t("оно снова на экране");
    }

    private static String errorLine(String output) {
        if (output == null) {
            return "";
        }
        String[] lines = output.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.contains("Error") || line.contains("Exception") || line.contains("unable")) {
                if (line.length() > 180) {
                    return line.substring(0, 180);
                }
                return line;
            }
        }
        return "";
    }

    private static final class Su {
        final boolean ok;
        final String output;

        Su(boolean ok, String output) {
            this.ok = ok;
            this.output = output == null ? "" : output;
        }
    }

    private static final Pattern COMMAND = Pattern.compile("^[A-Za-z0-9_./:@= \\-]{1,240}$");

    /** Одна команда от root. Без переводов строки, пайпов и подстановок. */
    public static Bundle runCommand(ContentProvider provider, String command) {
        if (provider.getContext() == null) {
            return message(false, "Модуль не готов.");
        }
        if (!callerAllowed(provider)) {
            return message(false, "Запрос отклонён: это не экран Настроек.");
        }
        String line = command == null ? "" : command.trim();
        if (!COMMAND.matcher(line).matches() || line.indexOf(" -c ") >= 0) {
            return message(false, "Команда не принята. Нужна одна строка вроде am start, без ; и |.");
        }
        Su su = run(line + "\n");
        if (!su.ok) {
            return message(false, su.output == null || su.output.length() == 0 ? Tr.t("Root не выполнил команду.") : su.output);
        }
        return message(true, "Команда выполнена.");
    }

    private static Su run(String script) {
        String body = script + "echo S1P_OK\nexit 0\n";
        String[][] cmds = {
                {"/data/adb/ksud", "su", "-c", body},
                {"/data/adb/ksu/bin/ksud", "su", "-c", body},
                {"/debug_ramdisk/ksud", "su", "-c", body},
                {"su", "-c", body},
                {"/system/bin/su", "-c", body},
                {"/data/adb/ksu/bin/su", "-c", body},
                {"/debug_ramdisk/su", "-c", body},
                {"/data/adb/ap/bin/su", "-c", body}
        };
        StringBuilder details = new StringBuilder();
        for (int i = 0; i < cmds.length; i++) {
            Su one = exec(cmds[i], null, 12);
            if (one.output.contains("S1P_OK")) {
                return new Su(true, one.output);
            }
            if (one.output.length() > 0 || one.ok) {
                details.append(labelOf(cmds[i])).append(": код сценария, без маркера\n");
                details.append(tail(one.output));
            } else {
                details.append(labelOf(cmds[i])).append(Tr.t(": нет\n"));
            }
        }
        String[][] stdin = {
                {"/data/adb/ksud", "su"},
                {"su"},
                {"/data/adb/ksu/bin/su"},
                {"/debug_ramdisk/su"}
        };
        for (int i = 0; i < stdin.length; i++) {
            Su one = exec(stdin[i], body, 12);
            if (one.output.contains("S1P_OK")) {
                return new Su(true, one.output);
            }
            details.append(labelOf(stdin[i])).append(" stdin: нет маркера\n");
            details.append(tail(one.output));
        }
        Su id = exec(new String[] {"/data/adb/ksud", "su", "-c", "id"}, null, 6);
        if (!id.output.contains("uid=0")) {
            id = exec(new String[] {"su", "-c", "id"}, null, 6);
        }
        if (id.output.contains("uid=0")) {
            return new Su(false, Tr.t("Root есть, uid=0. Сценарий не дошёл до конца.\n") + details);
        }
        return new Su(false, Tr.t("KSUN не подтвердил root. Проверь, что «Настройки 1+» разрешены в KernelSU Next.\n")
                + details + tail(id.output));
    }

    private static String labelOf(String[] cmd) {
        return cmd == null || cmd.length == 0 ? "?" : cmd[0];
    }

    private static String tail(String text) {
        if (text == null || text.length() == 0) {
            return "";
        }
        String cut = text.length() > 240 ? text.substring(text.length() - 240) : text;
        return cut + "\n";
    }

    /** ok здесь значит только «процесс завершился». Успех сценария решает маркер S1P_OK. */
    private static Su exec(String[] cmd, String stdin, int seconds) {
        try {
            Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            if (stdin != null) {
                java.io.OutputStream raw = process.getOutputStream();
                raw.write(stdin.getBytes(StandardCharsets.UTF_8));
                raw.flush();
                raw.close();
            } else {
                process.getOutputStream().close();
            }
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            Thread reader = new Thread(() -> {
                try {
                    byte[] block = new byte[1024];
                    int n;
                    while ((n = process.getInputStream().read(block)) >= 0) {
                        buf.write(block, 0, n);
                    }
                } catch (Throwable ignored) {
                }
            });
            reader.start();
            boolean finished = process.waitFor(seconds, java.util.concurrent.TimeUnit.SECONDS);
            try {
                reader.join(400);
            } catch (InterruptedException ignored) {
            }
            String out = new String(buf.toByteArray(), StandardCharsets.UTF_8);
            if (!finished) {
                process.destroyForcibly();
                return new Su(false, out + Tr.t("\nтаймаут"));
            }
            return new Su(process.exitValue() == 0, out);
        } catch (Throwable t) {
            return new Su(false, "");
        }
    }

    private static Bundle message(boolean ok, String text) {
        Bundle bundle = new Bundle();
        bundle.putString("ok", ok ? "1" : "0");
        bundle.putString("message", text == null ? "" : text);
        return bundle;
    }
}
