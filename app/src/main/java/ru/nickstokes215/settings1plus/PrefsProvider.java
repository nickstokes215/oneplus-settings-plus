package ru.nickstokes215.settings1plus;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import java.io.File;

/** Отдаёт выбранный пакет процессу Настроек. Внутри только имена пакетов. */
public class PrefsProvider extends ContentProvider {

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if ("restart_stop".equals(method)) {
            return RestartWork.stopFromProvider(this, arg);
        }
        if ("restart_start".equals(method)) {
            return RestartWork.startFromProvider(this, arg);
        }
        if ("run_cmd".equals(method)) {
            return RestartWork.runCommand(this, arg);
        }
        if ("input_get".equals(method) && getContext() != null) {
            android.content.SharedPreferences prefs = getContext()
                    .getSharedPreferences(TargetStore.PREF, android.content.Context.MODE_PRIVATE);
            long at = prefs.getLong("input_at", 0L);
            Bundle out = new Bundle();
            if (System.currentTimeMillis() - at < 120000L) {
                String text = prefs.getString("input_text", "");
                if (text != null) {
                    out.putString("text", text);
                }
                out.putString("pkg", prefs.getString("input_pkg", ""));
            }
            return out;
        }
        if ("diag".equals(method)) {
            return Diag.accept(getContext(), extras);
        }
        if ("diag_read".equals(method) && getContext() != null) {
            Bundle out = new Bundle();
            out.putString("text", Diag.read(getContext()));
            return out;
        }
        if ("put".equals(method) && arg != null && extras != null && getContext() != null
                && arg.startsWith("air_") && arg.length() < 24) {
            String value = extras.getString("value");
            if (!"0".equals(value) && !"1".equals(value)) {
                return null;
            }
            getContext()
                    .getSharedPreferences(TargetStore.PREF, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putString(arg, value)
                    .commit();
            TargetStore.expose(getContext());
            return new Bundle();
        }
        if ("seen".equals(method) && extras != null && getContext() != null) {
            String list = extras.getString("list");
            if (list == null) {
                list = "";
            }
            if (list.length() > 8000) {
                list = list.substring(0, 8000);
            }
            getContext()
                    .getSharedPreferences(TargetStore.PREF, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putString("sticky_seen", list)
                    .commit();
            return new Bundle();
        }
        if ("play_flags".equals(method) && getContext() != null) {
            return PlayProtect.flags(getContext());
        }
        if ("play_ping".equals(method) && getContext() != null && extras != null) {
            PlayProtect.ping(getContext(), extras.getString("pkg"));
            return new Bundle();
        }
        if ("play_event".equals(method) && getContext() != null && extras != null) {
            PlayProtect.event(getContext(), extras.getString("kind"), extras.getString("text"));
            if ("click".equals(extras.getString("kind")) && PlayProtect.hold(getContext())) {
                final android.content.Context app = getContext().getApplicationContext();
                new Thread(() -> PlayProtect.enforce(app, false), "play-hold").start();
            }
            return new Bundle();
        }
        if ("all".equals(method) && getContext() != null) {
            android.os.Bundle all = new android.os.Bundle();
            java.util.Map<String, ?> map = getContext()
                    .getSharedPreferences(TargetStore.PREF, android.content.Context.MODE_PRIVATE)
                    .getAll();
            for (java.util.Map.Entry<String, ?> entry : map.entrySet()) {
                if (entry.getValue() instanceof String) {
                    all.putString(entry.getKey(), (String) entry.getValue());
                }
            }
            return all;
        }
        if (!"get".equals(method) || arg == null || getContext() == null) {
            return null;
        }
        String value = getContext()
                .getSharedPreferences(TargetStore.PREF, android.content.Context.MODE_PRIVATE)
                .getString(arg, null);
        if (value == null || value.length() == 0) {
            return null;
        }
        Bundle result = new Bundle();
        result.putString(arg, value);
        return result;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) {
        if (getContext() == null || uri == null || uri.getPath() == null) {
            return null;
        }
        String path = uri.getPath();
        if (!path.startsWith("/icon/")) {
            return null;
        }
        String id = path.substring("/icon/".length());
        if (id.length() == 0 || id.indexOf('/') >= 0 || id.indexOf('.') >= 0) {
            return null;
        }
        File file = IconFit.file(getContext(), id);
        if (!file.isFile()) {
            return null;
        }
        try {
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
