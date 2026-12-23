package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** Выдать доверенным приложениям все права, которые вообще выдаются командой, и снять лимит батареи. */
public final class GrantActivity extends Activity {

    public static final String KEY = "grant_pkgs";
    public static final String BATTERY = "grant_battery";

    /** Пакетный режим. Список «специальный доступ» читает его, uid-режим рядом ломает ответ. */
    private static final String[][] PKG_OPS = {
            {"android:write_settings", "WRITE_SETTINGS"},
            {"android:get_usage_stats", "GET_USAGE_STATS"},
            {"android:system_alert_window", "SYSTEM_ALERT_WINDOW"},
            {"android:request_install_packages", "REQUEST_INSTALL_PACKAGES"},
            {"android:access_notifications", "ACCESS_NOTIFICATIONS"},
            {"android:sms_financial_transactions", "SMS_FINANCIAL_TRANSACTIONS"},
            {"android:start_foreground", "START_FOREGROUND"},
            {"android:picture_in_picture", "PICTURE_IN_PICTURE"},
            {"android:change_wifi_state", "CHANGE_WIFI_STATE"}
    };

    /** Uid-режим. Будильник, все файлы, полный экран, включение экрана, всплывающие окна в фоне. */
    private static final String[][] UID_OPS = {
            {"android:manage_external_storage", "MANAGE_EXTERNAL_STORAGE"},
            {"android:schedule_exact_alarm", "SCHEDULE_EXACT_ALARM"},
            {"android:use_full_screen_intent", "USE_FULL_SCREEN_INTENT"},
            {"android:turn_screen_on", "TURN_SCREEN_ON"},
            {"android:manage_media", "MANAGE_MEDIA"},
            {"android:interact_across_profiles", "INTERACT_ACROSS_PROFILES"},
            {"android:system_exempt_from_activity_bg_start_restriction", "SYSTEM_EXEMPT_FROM_ACTIVITY_BG_START_RESTRICTION"}
    };

    private static final String[] EXTRA = {
            "android.permission.WRITE_SETTINGS",
            "android.permission.PACKAGE_USAGE_STATS",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.MANAGE_MEDIA",
            "android.permission.SCHEDULE_EXACT_ALARM",
            "android.permission.USE_EXACT_ALARM",
            "android.permission.USE_FULL_SCREEN_INTENT",
            "android.permission.TURN_SCREEN_ON",
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.NEARBY_WIFI_DEVICES",
            "android.permission.ACCESS_NOTIFICATIONS"
    };

    private final ArrayList<Row> all = new ArrayList<Row>();
    private final HashSet<String> picked = new HashSet<String>();
    private ListView list;
    private BaseAdapter adapter;
    private boolean showSystem = true;
    private String query = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Look.apply(this);
        loadPicked();
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Look.bg);
        root.setPadding(pad, pad, pad, 0);
        root.addView(text("Права", 22, true, Look.text));
        TextView lead = text("Отметь приложения, которым доверяешь, включая системные. Кнопка выдаёт обычные разрешения и специальный доступ: настройки, статистику, все файлы, поверх окон, всплывающие окна в фоне, будильники, полный экран, включение экрана, Wi-Fi, уведомления. Запуск NFC-меткой система командой не отдаёт. В конце будет, что именно не встало.", 13, false, Look.body);
        lead.setPadding(0, dp(8), 0, dp(8));
        root.addView(lead);
        Switch system = toggle("Показывать системные", showSystem);
        system.setOnCheckedChangeListener((button, checked) -> {
            showSystem = checked;
            show();
        });
        root.addView(system);
        Switch battery = toggle("Снять энергосбережение", !"0".equals(TargetStore.get(this, BATTERY, "1")));
        battery.setOnCheckedChangeListener((button, checked) -> TargetStore.put(this, BATTERY, checked ? "1" : "0"));
        root.addView(battery);
        EditText search = new EditText(this);
        search.setHint("Поиск");
        search.setSingleLine(true);
        search.setTextColor(Look.text);
        search.setHintTextColor(Look.muted);
        search.setBackgroundColor(Look.card);
        search.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(search);
        Button run = button("Выдать выбранным");
        run.setOnClickListener(v -> grant());
        LinearLayout.LayoutParams runLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        runLp.topMargin = dp(8);
        runLp.bottomMargin = dp(8);
        root.addView(run, runLp);
        list = new ListView(this);
        list.setDividerHeight(0);
        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return visible().size();
            }

            @Override
            public Object getItem(int position) {
                return visible().get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                Row row = visible().get(position);
                LinearLayout line = new LinearLayout(GrantActivity.this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                line.setPadding(0, dp(8), 0, dp(8));
                line.setGravity(android.view.Gravity.CENTER_VERTICAL);
                CompoundButton box = new android.widget.CheckBox(GrantActivity.this);
                box.setChecked(picked.contains(row.pkg));
                box.setOnCheckedChangeListener((button, checked) -> {
                    if (checked) {
                        picked.add(row.pkg);
                    } else {
                        picked.remove(row.pkg);
                    }
                    save();
                });
                LinearLayout textCol = new LinearLayout(GrantActivity.this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.addView(text(row.label, 16, true, Look.text));
                textCol.addView(text(row.pkg, 12, false, Look.muted));
                line.addView(box);
                line.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                return line;
            }
        };
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Screen.apply(this, root);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                show();
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        loadApps();
        show();
    }

    private void loadApps() {
        all.clear();
        PackageManager pm = getPackageManager();
        List<PackageInfo> infos = pm.getInstalledPackages(0);
        for (int i = 0; i < infos.size(); i++) {
            PackageInfo info = infos.get(i);
            if (info.applicationInfo == null) {
                continue;
            }
            Row row = new Row();
            row.pkg = info.packageName;
            CharSequence label = info.applicationInfo.loadLabel(pm);
            row.label = label == null ? info.packageName : label.toString();
            row.system = (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            all.add(row);
        }
        Collections.sort(all, (a, b) -> a.label.compareToIgnoreCase(b.label));
    }

    private ArrayList<Row> visible() {
        ArrayList<Row> out = new ArrayList<Row>();
        for (int i = 0; i < all.size(); i++) {
            Row row = all.get(i);
            if (!showSystem && row.system && !picked.contains(row.pkg)) {
                continue;
            }
            if (query.length() > 0
                    && !row.label.toLowerCase(Locale.ROOT).contains(query)
                    && !row.pkg.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            out.add(row);
        }
        return out;
    }

    private void show() {
        adapter.notifyDataSetChanged();
    }

    private void grant() {
        if (picked.size() == 0) {
            Toast.makeText(this, "Сначала отметь приложения", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean battery = !"0".equals(TargetStore.get(this, BATTERY, "1"));
        String script = script(battery);
        Toast.makeText(this, "Выдаю права…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String out = execRoot(script);
            runOnUiThread(() -> showResult(out, battery));
        }).start();
    }

    private void showResult(String out, boolean battery) {
        String message;
        if (out == null || out.startsWith("ROOT_FAIL")) {
            message = out == null
                    ? "Root не дан. Разреши «Настройки 1+» в KernelSU."
                    : out.replace("ROOT_FAIL\n", "Root не дан. Разреши «Настройки 1+» в KernelSU.\n");
        } else {
            String result = "";
            StringBuilder fails = new StringBuilder();
            boolean batteryOk = false;
            String[] lines = out.split("\n");
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.startsWith("RESULT ")) {
                    result = line.substring(7);
                } else if (line.startsWith("FAIL ") && fails.length() < 900) {
                    fails.append(line.substring(5)).append('\n');
                } else if (line.startsWith("BATTERY ") && line.endsWith(" ok")) {
                    batteryOk = true;
                }
            }
            StringBuilder msg = new StringBuilder();
            msg.append(result.length() == 0 ? "Команды отработали." : result);
            if (battery) {
                msg.append('\n');
                msg.append(batteryOk
                        ? "Батарея: без ограничений, не умный режим."
                        : "Батарея: белый список не подтвердился.");
            }
            if (fails.length() == 0) {
                msg.append("\nСпециальный доступ записан. Открой список заново: страница могла держать старое состояние.");
            } else {
                msg.append("\nНе встало:\n").append(fails);
            }
            message = msg.toString();
        }
        new android.app.AlertDialog.Builder(this)
                .setMessage(message)
                .setPositiveButton("Понятно", null)
                .show();
    }

    private String script(boolean battery) {
        StringBuilder out = new StringBuilder();
        out.append("ok=0\n");
        out.append("bad=0\n");
        out.append("say() { if [ \"$bad\" -lt 14 ]; then echo \"FAIL $*\"; fi; bad=$((bad+1)); }\n");
        out.append("mark() {\n");
        out.append("  got=$(cmd appops get --user 0 \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  case \"$got\" in *allow*) ok=$((ok+1)); return;; esac\n");
        out.append("  got=$(cmd appops get --user 0 \"$1\" \"$3\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  case \"$got\" in *allow*) ok=$((ok+1)); return;; esac\n");
        out.append("  say \"$1 $3 $got\"\n");
        out.append("}\n");
        out.append("pkgop() {\n");
        out.append("  cmd appops set --user 0 \"$1\" \"$2\" allow >/dev/null 2>&1 || cmd appops set --user 0 \"$1\" \"$3\" allow >/dev/null 2>&1 || true\n");
        out.append("  mark \"$1\" \"$2\" \"$3\"\n");
        out.append("}\n");
        out.append("uidop() {\n");
        out.append("  cmd appops set --user 0 --uid \"$1\" \"$2\" allow >/dev/null 2>&1 || cmd appops set --user 0 --uid \"$1\" \"$3\" allow >/dev/null 2>&1 || true\n");
        out.append("  mark \"$1\" \"$2\" \"$3\"\n");
        out.append("}\n");
        PackageManager pm = getPackageManager();
        for (String pkg : picked) {
            if (!safe(pkg)) {
                continue;
            }
            PackageInfo info = null;
            try {
                info = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES);
            } catch (Throwable ignored) {
            }
            if (info != null && info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (!safePerm(perm)) {
                        continue;
                    }
                    out.append("pm grant --user 0 ").append(pkg).append(' ').append(perm).append(" >/dev/null 2>&1 || true\n");
                }
            }
            for (int i = 0; i < EXTRA.length; i++) {
                out.append("pm grant --user 0 ").append(pkg).append(' ').append(EXTRA[i]).append(" >/dev/null 2>&1 || true\n");
            }
            for (int i = 0; i < PKG_OPS.length; i++) {
                out.append("pkgop ").append(pkg).append(' ').append(PKG_OPS[i][0]).append(' ').append(PKG_OPS[i][1]).append('\n');
            }
            for (int i = 0; i < UID_OPS.length; i++) {
                out.append("uidop ").append(pkg).append(' ').append(UID_OPS[i][0]).append(' ').append(UID_OPS[i][1]).append('\n');
            }
            if (info != null && info.services != null) {
                for (int i = 0; i < info.services.length; i++) {
                    ServiceInfo service = info.services[i];
                    if (service == null || service.permission == null
                            || !service.permission.contains("BIND_NOTIFICATION_LISTENER_SERVICE")
                            || !safeClass(service.name)) {
                        continue;
                    }
                    String component = pkg + "/" + service.name;
                    out.append("cur=$(settings get secure enabled_notification_listeners); ");
                    out.append("if [ \"$cur\" = \"null\" ]; then cur=\"\"; fi; ");
                    out.append("case \":$cur:\" in *:")
                            .append(component)
                            .append(":*) ;; *) settings put secure enabled_notification_listeners \"${cur:+$cur:}")
                            .append(component)
                            .append("\" ;; esac\n");
                }
            }
            if (battery) {
                // exempted — это «без ограничений». active — тот самый умный режим, его ставить нельзя.
                out.append("cmd appops set --user 0 ").append(pkg).append(" RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1 || true\n");
                out.append("cmd appops set --user 0 ").append(pkg).append(" RUN_IN_BACKGROUND allow >/dev/null 2>&1 || true\n");
                out.append("cmd appops set --user 0 ").append(pkg).append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore >/dev/null 2>&1 || true\n");
                out.append("dumpsys deviceidle whitelist +").append(pkg).append(" >/dev/null 2>&1 || true\n");
                out.append("cmd deviceidle whitelist +").append(pkg).append(" >/dev/null 2>&1 || true\n");
                out.append("am set-standby-bucket --user 0 ").append(pkg).append(" exempted >/dev/null 2>&1 || true\n");
                out.append("wl=$(dumpsys deviceidle whitelist 2>/dev/null)\n");
                out.append("case \"$wl\" in *").append(pkg).append("*) echo \"BATTERY ").append(pkg).append(" ok\";; *) say \"battery ").append(pkg).append("\";; esac\n");
            }
        }
        out.append("echo \"RESULT встало $ok, не встало $bad\"\n");
        out.append("exit 0\n");
        return out.toString();
    }

    private void loadPicked() {
        picked.clear();
        String raw = TargetStore.get(this, KEY, "");
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (safe(lines[i])) {
                picked.add(lines[i]);
            }
        }
    }

    private void save() {
        StringBuilder out = new StringBuilder();
        for (String pkg : picked) {
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(pkg);
        }
        TargetStore.put(this, KEY, out.toString());
    }

    private static boolean safe(String pkg) {
        return token(pkg, false);
    }

    private static boolean safePerm(String perm) {
        return token(perm, false);
    }

    private static boolean safeClass(String name) {
        return token(name, true);
    }

    private static boolean token(String value, boolean dollar) {
        if (value == null || value.length() == 0 || value.length() > 240) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_';
            if (dollar && c == '$') {
                ok = true;
            }
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private String execRoot(String script) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        StringBuilder details = new StringBuilder();
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                StringBuilder log = new StringBuilder();
                Thread reader = new Thread(() -> {
                    try {
                        byte[] buf = new byte[2048];
                        java.io.InputStream in = process.getInputStream();
                        int n;
                        while ((n = in.read(buf)) >= 0) {
                            if (log.length() < 12000) {
                                log.append(new String(buf, 0, n, StandardCharsets.UTF_8));
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                });
                reader.start();
                java.io.OutputStream raw = process.getOutputStream();
                raw.write(script.getBytes(StandardCharsets.UTF_8));
                raw.write('\n');
                raw.flush();
                raw.close();
                boolean finished = process.waitFor(180, java.util.concurrent.TimeUnit.SECONDS);
                reader.join(2000);
                if (!finished) {
                    process.destroyForcibly();
                    details.append(bins[i]).append(": таймаут\n");
                    continue;
                }
                if (process.exitValue() == 0) {
                    return log.toString();
                }
                details.append(bins[i]).append(" код ").append(process.exitValue()).append('\n').append(log);
            } catch (Throwable t) {
                details.append(bins[i]).append(": нет\n");
            }
        }
        return "ROOT_FAIL\n" + details;
    }

    private Switch toggle(String label, boolean on) {
        Switch view = new Switch(this);
        view.setText(label);
        view.setChecked(on);
        view.setTextColor(Look.text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        view.setPadding(0, dp(6), 0, dp(6));
        return view;
    }

    private Button button(String label) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(label);
        view.setTextColor(Look.onAccent);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.accent);
        bg.setCornerRadius(dp(24));
        view.setBackground(bg);
        return view;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        return view;
    }

    private int dp(int value) {
        return Screen.dp(this, value);
    }

    private static final class Row {
        String pkg;
        String label;
        boolean system;
    }
}
