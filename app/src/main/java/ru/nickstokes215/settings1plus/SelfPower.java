package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Сам модуль снимает с себя энергосбережение через root, без экрана системы. */
public final class SelfPower {

    private SelfPower() {
    }

    public static void ask(Activity activity) {
        String pkg = activity.getPackageName();
        Toast.makeText(activity, Tr.t("Снимаю ограничение батареи…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String script = ""
                    + "pkg=" + pkg + "\n"
                    + "dumpsys deviceidle whitelist +$pkg\n"
                    + "cmd deviceidle whitelist +$pkg\n"
                    + "cmd appops set --user 0 $pkg RUN_ANY_IN_BACKGROUND allow\n"
                    + "cmd appops set --user 0 $pkg RUN_IN_BACKGROUND allow\n"
                    + "cmd appops set --user 0 $pkg REQUEST_IGNORE_BATTERY_OPTIMIZATIONS allow\n"
                    + "echo CHECK\n"
                    + "dumpsys deviceidle whitelist\n"
                    + "exit\n";
            String out = su(script);
            boolean ok = out.contains("CHECK") && out.contains(pkg);
            String text = ok
                    ? Tr.t("Модуль исключён из энергосбережения")
                    : Tr.t("Не вышло: root не ответил или пакета нет в белом списке");
            activity.runOnUiThread(() -> Toast.makeText(activity, text, Toast.LENGTH_LONG).show());
        }).start();
    }

    private static String su(String script) {
        try {
            Process process = new ProcessBuilder("su").redirectErrorStream(true).start();
            OutputStream out = process.getOutputStream();
            out.write(script.getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.close();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            java.io.InputStream in = process.getInputStream();
            int n;
            while ((n = in.read(chunk)) >= 0) {
                buf.write(chunk, 0, n);
            }
            boolean done = process.waitFor(12, java.util.concurrent.TimeUnit.SECONDS);
            if (!done) {
                process.destroy();
                return "";
            }
            return buf.toString(StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        }
    }
}
