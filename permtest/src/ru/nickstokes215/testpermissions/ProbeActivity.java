package ru.nickstokes215.testpermissions;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * Просит все права, которые вообще можно заявить.
 * Сначала открой это приложение и нажми «Запросить все». Потом в «Настройках 1+» отметь его и выдай права.
 * Вернись сюда: зелёное — встало, красное — нет.
 */
public final class ProbeActivity extends Activity {

    private static final int ASK = 7;
    private LinearLayout list;
    private boolean asking;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(8));
        TextView title = line("Тестовое приложение", 22, true, 0xFFFFFFFF);
        root.addView(title);
        TextView lead = line("Пакет ru.nickstokes215.testpermissions. Сначала «Запросить все»: всплывут диалоги. Потом в модуле «Настройки 1+», экран «Права», отметь это приложение и нажми «Выдать выбранным». Вернись сюда. Зелёное — выдано. Красное — нет.", 14, false, 0xFFB5B5B5);
        lead.setPadding(0, dp(8), 0, dp(8));
        root.addView(lead);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button ask = button("Запросить все");
        ask.setOnClickListener(v -> {
            asking = true;
            askNext();
        });
        Button vpn = button("Запросить VPN");
        vpn.setOnClickListener(v -> askVpn());
        buttons.addView(ask, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gap.leftMargin = dp(8);
        buttons.addView(vpn, gap);
        root.addView(buttons);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setBackgroundColor(0xFF000000);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    private void askVpn() {
        Intent prepare = VpnService.prepare(this);
        if (prepare == null) {
            Toast.makeText(this, "VPN уже разрешён", Toast.LENGTH_SHORT).show();
            show();
            return;
        }
        try {
            startActivity(prepare);
        } catch (Throwable t) {
            Toast.makeText(this, "Диалог VPN не открылся", Toast.LENGTH_SHORT).show();
        }
    }

    private void askNext() {
        ArrayList<String> need = new ArrayList<String>();
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
                        continue;
                    }
                    try {
                        PermissionInfo meta = pm.getPermissionInfo(perm, 0);
                        if (meta.getProtection() == PermissionInfo.PROTECTION_DANGEROUS) {
                            need.add(perm);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (need.isEmpty()) {
            asking = false;
            Toast.makeText(this, "Диалоги кончились. Остальное ставит модуль.", Toast.LENGTH_LONG).show();
            show();
            return;
        }
        int n = Math.min(need.size(), 6);
        String[] batch = new String[n];
        for (int i = 0; i < n; i++) {
            batch[i] = need.get(i);
        }
        requestPermissions(batch, ASK);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (asking) {
            askNext();
        } else {
            show();
        }
    }

    private void show() {
        list.removeAllViews();
        list.addView(head("Специальные"));
        special("Поверх других окон", Settings.canDrawOverlays(this));
        special("Изменение настроек", Settings.System.canWrite(this));
        special("Все файлы", Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager());
        AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
        special("Точные будильники", alarms != null && Build.VERSION.SDK_INT >= 31 && alarms.canScheduleExactAlarms());
        NotificationManager notes = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean full = false;
        if (notes != null && Build.VERSION.SDK_INT >= 34) {
            full = notes.canUseFullScreenIntent();
        }
        special("Полный экран уведомления", full);
        special("Не беспокоить", notes != null && notes.isNotificationPolicyAccessGranted());
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        special("Без оптимизации батареи", power != null && power.isIgnoringBatteryOptimizations(getPackageName()));
        special("VPN", VpnService.prepare(this) == null);
        special("Слушатель уведомлений", secureHas("enabled_notification_listeners", ListenService.class));
        special("Специальные возможности", secureHas("enabled_accessibility_services", AccessService.class));
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, AdminRecv.class);
        special("Администратор", dpm != null && dpm.isAdminActive(admin));
        list.addView(head("Все права из манифеста"));
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions == null) {
                return;
            }
            for (int i = 0; i < info.requestedPermissions.length; i++) {
                String perm = info.requestedPermissions[i];
                boolean granted = checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
                String shortName = perm;
                int dot = perm.lastIndexOf('.');
                if (dot >= 0 && dot < perm.length() - 1) {
                    shortName = perm.substring(dot + 1);
                }
                TextView row = line((granted ? "выдано  " : "нет  ") + shortName, 13, false,
                        granted ? 0xFF7DCEA0 : 0xFFE74C3C);
                row.setPadding(0, dp(3), 0, dp(3));
                list.addView(row);
            }
        } catch (Throwable t) {
            list.addView(line("Список прав не прочитался", 14, false, 0xFFE74C3C));
        }
    }

    private boolean secureHas(String key, Class<?> clazz) {
        String raw = Settings.Secure.getString(getContentResolver(), key);
        if (raw == null) {
            return false;
        }
        String component = new ComponentName(this, clazz).flattenToString();
        return raw.contains(component) || raw.contains(clazz.getName());
    }

    private void special(String name, boolean on) {
        TextView row = line((on ? "выдано  " : "нет  ") + name, 16, true, on ? 0xFF7DCEA0 : 0xFFE74C3C);
        row.setPadding(0, dp(6), 0, dp(6));
        list.addView(row);
    }

    private TextView head(String value) {
        TextView view = line(value, 18, true, 0xFFFFFFFF);
        view.setPadding(0, dp(14), 0, dp(6));
        return view;
    }

    private TextView line(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private Button button(String label) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(label);
        view.setTextColor(0xFFFFFFFF);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
