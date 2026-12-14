package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;

/** Экспорт и импорт всех настроек модуля в /sdcard/Backup/Settings+.bak. */
public final class Backup {

    public static final String PATH = "/sdcard/Backup/Settings+.bak";

    private Backup() {
    }

    public static void export(Context context) throws Exception {
        JSONObject root = new JSONObject();
        root.put("v", 1);
        JSONObject prefs = new JSONObject();
        Map<String, ?> all = TargetStore.prefs(context).getAll();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            if (entry.getValue() != null) {
                prefs.put(entry.getKey(), String.valueOf(entry.getValue()));
            }
        }
        root.put("prefs", prefs);
        JSONObject icons = new JSONObject();
        File[] files = context.getFilesDir().listFiles();
        if (files != null) {
            for (int i = 0; i < files.length; i++) {
                File file = files[i];
                String name = file.getName();
                if (name.startsWith("icon_") && name.endsWith(".png")) {
                    icons.put(name, Base64.encodeToString(read(file), Base64.NO_WRAP));
                }
            }
        }
        root.put("icons", icons);
        write(context, root.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static void restore(Context context) throws Exception {
        byte[] data = readBackup(context);
        JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
        JSONObject prefs = root.optJSONObject("prefs");
        if (prefs == null) {
            throw new IllegalStateException("empty");
        }
        SharedPreferences.Editor editor = TargetStore.prefs(context).edit().clear();
        Iterator<String> keys = prefs.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            editor.putString(key, prefs.optString(key, ""));
        }
        editor.commit();
        TargetStore.expose(context);
        JSONObject icons = root.optJSONObject("icons");
        if (icons != null) {
            Iterator<String> names = icons.keys();
            while (names.hasNext()) {
                String name = names.next();
                if (!name.startsWith("icon_") || !name.endsWith(".png")) {
                    continue;
                }
                byte[] png = Base64.decode(icons.optString(name, ""), Base64.NO_WRAP);
                File out = new File(context.getFilesDir(), name);
                FileOutputStream stream = new FileOutputStream(out);
                try {
                    stream.write(png);
                } finally {
                    stream.close();
                }
            }
        }
    }

    private static void write(Context context, byte[] data) throws Exception {
        File target = new File(PATH);
        try {
            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            FileOutputStream stream = new FileOutputStream(target);
            try {
                stream.write(data);
            } finally {
                stream.close();
            }
            if (target.isFile() && target.length() == data.length) {
                return;
            }
        } catch (Throwable ignored) {
        }
        File cache = new File(context.getCacheDir(), "Settings+.bak");
        FileOutputStream stream = new FileOutputStream(cache);
        try {
            stream.write(data);
        } finally {
            stream.close();
        }
        Process process = Runtime.getRuntime().exec(new String[] {
                "su", "-c",
                "mkdir -p /sdcard/Backup && cp '" + cache.getAbsolutePath()
                        + "' '" + PATH + "' && chmod 644 '" + PATH + "'"
        });
        if (process.waitFor() != 0 || !target.isFile()) {
            throw new IllegalStateException("write");
        }
    }

    private static byte[] readBackup(Context context) throws Exception {
        File target = new File(PATH);
        if (target.isFile() && target.length() > 0) {
            return read(target);
        }
        File cache = new File(context.getCacheDir(), "Settings-import.bak");
        Process process = Runtime.getRuntime().exec(new String[] {
                "su", "-c",
                "cp '" + PATH + "' '" + cache.getAbsolutePath() + "' && chmod 644 '"
                        + cache.getAbsolutePath() + "'"
        });
        if (process.waitFor() != 0 || !cache.isFile()) {
            throw new IllegalStateException("read");
        }
        return read(cache);
    }

    private static byte[] read(File file) throws Exception {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
