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

    private static final String[] OPS = {
            "WRITE_SETTINGS",
            "SYSTEM_ALERT_WINDOW",
            "MANAGE_EXTERNAL_STORAGE",
            "GET_USAGE_STATS",
            "PACKAGE_USAGE_STATS",
            "REQUEST_INSTALL_PACKAGES",
            "MANAGE_MEDIA",
            "SCHEDULE_EXACT_ALARM",
            "USE_FULL_SCREEN_INTENT",
            "TURN_SCREEN_ON",
            "RUN_IN_BACKGROUND",
            "RUN_ANY_IN_BACKGROUND",
            "START_FOREGROUND",
            "CHANGE_WIFI_STATE",
            "WIFI_CONTROL",
            "NEARBY_WIFI_DEVICES",
            "SEND_SMS",
            "RECEIVE_SMS",
            "READ_SMS",
            "WRITE_SMS",
            "SMS_FINANCIAL_TRANSACTIONS",
            "WAKE_LOCK",
            "TOAST_WINDOW",
            "PICTURE_IN_PICTURE",
            "PROJECT_MEDIA",
            "CAMERA",
            "RECORD_AUDIO",
            "FINE_LOCATION",
            "COARSE_LOCATION",
            "READ_CONTACTS",
            "WRITE_CONTACTS",
            "READ_CALL_LOG",
            "WRITE_CALL_LOG",
            "CALL_PHONE",
            "READ_PHONE_STATE",
            "ANSWER_PHONE_CALLS",
            "READ_EXTERNAL_STORAGE",
            "WRITE_EXTERNAL_STORAGE",
            "POST_NOTIFICATIONS",
            "BLUETOOTH_CONNECT",
            "BLUETOOTH_SCAN",
            "BLUETOOTH_ADVERTISE",
            "NFC",
            "NFC_TRANSACTION_EVENT",
            "BODY_SENSORS",
            "ACTIVITY_RECOGNITION",
            "READ_MEDIA_IMAGES",
            "READ_MEDIA_VIDEO",
            "READ_MEDIA_AUDIO"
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
        TextView lead = text("Отметь приложения, которым доверяешь, включая системные. Кнопка выдаёт все обычные разрешения и специальный доступ, который вообще берётся командой. Слушатель уведомлений добавляется, если у приложения есть такая служба. То, что система не отдаёт никому, кроме себя, так и останется.", 13, false, Look.body);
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
        Switch idle = toggle("Скрыть повтор простоя", !"0".equals(TargetStore.get(this, IdleDup.KEY, "1")));
        idle.setOnCheckedChangeListener((button, checked) -> TargetStore.put(this, IdleDup.KEY, checked ? "1" : "0"));
        root.addView(idle);
        TextView idleNote = text("Прячется пункт «Настройки неиспользуемых приложений». Тумблер «Остановить работу приложения при простое» на странице приложения остаётся, он и управляет этим.", 12, false, Look.muted);
        idleNote.setPadding(0, 0, 0, dp(8));
        root.addView(idleNote);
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
            String error = execRoot(script);
            runOnUiThread(() -> Toast.makeText(this,
                    error == null ? "Готово" : error,
                    error == null ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show());
        }).start();
    }

    private String script(boolean battery) {
        StringBuilder out = new StringBuilder();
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
                    out.append("pm grant --user 0 ").append(pkg).append(' ').append(perm).append(" || true\n");
                }
            }
            for (int i = 0; i < OPS.length; i++) {
                out.append("appops set --user 0 ").append(pkg).append(' ').append(OPS[i]).append(" allow || true\n");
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
                out.append("dumpsys deviceidle whitelist +").append(pkg).append(" || true\n");
                out.append("cmd deviceidle whitelist +").append(pkg).append(" || true\n");
            }
        }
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
                java.io.OutputStream raw = process.getOutputStream();
                raw.write(script.getBytes(StandardCharsets.UTF_8));
                raw.write("exit\n".getBytes(StandardCharsets.UTF_8));
                raw.flush();
                raw.close();
                boolean finished = process.waitFor(90, java.util.concurrent.TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    details.append(bins[i]).append(": таймаут\n");
                    continue;
                }
                if (process.exitValue() == 0) {
                    return null;
                }
                details.append(bins[i]).append(" код ").append(process.exitValue()).append('\n');
            } catch (Throwable t) {
                details.append(bins[i]).append(": нет\n");
            }
        }
        return "Root не дан. Разреши «Настройки 1+» в KernelSU.\n" + details;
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
