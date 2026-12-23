package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.ScrollView;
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

    /** Короткое имя, длинное имя, разрешение. Прочерк — разрешения нет, только appop. */
    private static final String[][] OPS = {
            {"WRITE_SETTINGS", "android:write_settings", "android.permission.WRITE_SETTINGS"},
            {"GET_USAGE_STATS", "android:get_usage_stats", "android.permission.PACKAGE_USAGE_STATS"},
            {"SYSTEM_ALERT_WINDOW", "android:system_alert_window", "android.permission.SYSTEM_ALERT_WINDOW"},
            {"REQUEST_INSTALL_PACKAGES", "android:request_install_packages", "android.permission.REQUEST_INSTALL_PACKAGES"},
            {"ACCESS_NOTIFICATIONS", "android:access_notifications", "android.permission.ACCESS_NOTIFICATIONS"},
            {"SMS_FINANCIAL_TRANSACTIONS", "android:sms_financial_transactions", "android.permission.SMS_FINANCIAL_TRANSACTIONS"},
            {"START_FOREGROUND", "android:start_foreground", "-"},
            {"PICTURE_IN_PICTURE", "android:picture_in_picture", "android.permission.PICTURE_IN_PICTURE"},
            {"CHANGE_WIFI_STATE", "android:change_wifi_state", "android.permission.CHANGE_WIFI_STATE"},
            {"MANAGE_EXTERNAL_STORAGE", "android:manage_external_storage", "android.permission.MANAGE_EXTERNAL_STORAGE"},
            {"SCHEDULE_EXACT_ALARM", "android:schedule_exact_alarm", "android.permission.SCHEDULE_EXACT_ALARM"},
            {"USE_FULL_SCREEN_INTENT", "android:use_full_screen_intent", "android.permission.USE_FULL_SCREEN_INTENT"},
            {"TURN_SCREEN_ON", "android:turn_screen_on", "android.permission.TURN_SCREEN_ON"},
            {"MANAGE_MEDIA", "android:manage_media", "android.permission.MANAGE_MEDIA"},
            {"INTERACT_ACROSS_PROFILES", "android:interact_across_profiles", "android.permission.INTERACT_ACROSS_PROFILES"},
            {"SYSTEM_EXEMPT_FROM_ACTIVITY_BG_START_RESTRICTION", "android:system_exempt_from_activity_bg_start_restriction", "-"},
            {"RUN_IN_BACKGROUND", "android:run_in_background", "-"},
            {"RUN_ANY_IN_BACKGROUND", "android:run_any_in_background", "-"},
            {"ACCESS_RESTRICTED_SETTINGS", "android:access_restricted_settings", "-"},
            {"RUN_USER_INITIATED_JOBS", "android:run_user_initiated_jobs", "android.permission.RUN_USER_INITIATED_JOBS"},
            {"BACKGROUND_START_ACTIVITY", "BACKGROUND_START_ACTIVITY", "-"}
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
    private TextView term;
    private ScrollView termScroll;
    private final StringBuilder termLog = new StringBuilder();
    private boolean granting;
    private boolean showSystem = true;
    private String query = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Look.apply(this);
        if (!"1".equals(TargetStore.get(this, "grant_cleared_373", ""))) {
            TargetStore.put(this, KEY, "");
            TargetStore.put(this, "grant_cleared_373", "1");
        }
        loadPicked();
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Look.bg);
        root.setPadding(dp(8), pad, dp(8), 0);
        root.addView(text("Права", 22, true, Look.text));
        TextView lead = text("Отметь приложения и нажми «Выдать выбранным». Красные кнопки выдают права. Для проверки поставь «Тестовое приложение»: оно просит все права, включая специальные. Серо-синие кнопки внизу права не меняют.", 13, false, Look.body);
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
        Button clear = button("Снять все галочки");
        clear.setTextColor(Look.text);
        GradientDrawable clearBg = new GradientDrawable();
        clearBg.setColor(Look.card);
        clearBg.setCornerRadius(dp(24));
        clear.setBackground(clearBg);
        clear.setOnClickListener(v -> {
            picked.clear();
            save();
            show();
            appendTerm("Галочки сняты.\n");
        });
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.topMargin = dp(14);
        half.bottomMargin = dp(6);
        LinearLayout.LayoutParams halfGap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        halfGap.topMargin = dp(14);
        halfGap.bottomMargin = dp(6);
        halfGap.leftMargin = dp(12);
        actions.addView(run, half);
        actions.addView(clear, halfGap);
        root.addView(actions);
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
                box.setMinWidth(dp(32));
                box.setMinimumWidth(dp(32));
                box.setPadding(0, 0, dp(4), 0);
                LinearLayout textCol = new LinearLayout(GrantActivity.this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                TextView name = text(row.label, 16, true, Look.text);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                TextView pkg = text(row.pkg, 12, false, Look.muted);
                pkg.setSingleLine(true);
                pkg.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(name);
                textCol.addView(pkg);
                line.addView(box);
                line.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                return line;
            }
        };
        list.setAdapter(adapter);
        int listH = Math.max(dp(480), (int) (getResources().getDisplayMetrics().heightPixels * 0.62f));
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listH));
        rollOwn(list);
        TextView diagTitle = text("Диагностика", 16, true, Look.text);
        diagTitle.setPadding(0, dp(12), 0, 0);
        root.addView(diagTitle);
        TextView diag = text("Серые кнопки права не включают, только смотрят. «Скопировать лог» кладёт текст в буфер, чтобы прислать его. «Очистить лог» стирает окно. «Срез батареи» запоминает файлы энергосбережения: переключи тумблер руками и нажми «Что изменилось». «Текст файлов» печатает эти XML. «Срез окон» и «Дифф окон» так же ищут, что сдвинул тумблер всплывающих окон. Для обычной выдачи они не нужны.", 12, false, Look.muted);
        diag.setPadding(0, dp(10), 0, dp(6));
        root.addView(diag);
        term = new TextView(this);
        term.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        term.setTypeface(Typeface.MONOSPACE);
        term.setTextColor(Color.parseColor("#D7E6D4"));
        term.setText("Ждёт команду.\n");
        termScroll = new ScrollView(this);
        termScroll.setBackgroundColor(Color.parseColor("#121410"));
        termScroll.setPadding(dp(8), dp(8), dp(8), dp(8));
        termScroll.addView(term);
        LinearLayout.LayoutParams termLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(112));
        root.addView(termScroll, termLp);
        rollOwn(termScroll);
        Button copy = quiet("Скопировать лог");
        copy.setOnClickListener(v -> {
            String text = termLog.length() == 0 ? term.getText().toString() : termLog.toString();
            ClipboardManager clips = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clips != null) {
                clips.setPrimaryClip(ClipData.newPlainText("settings1plus", text));
                Toast.makeText(this, "Лог скопирован", Toast.LENGTH_SHORT).show();
            }
        });
        Button wipe = quiet("Очистить лог");
        wipe.setOnClickListener(v -> {
            termLog.setLength(0);
            if (term != null) {
                term.setText("Ждёт команду.\n");
            }
        });
        LinearLayout logRow = new LinearLayout(this);
        logRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams logHalf = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams logGap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        logGap.leftMargin = dp(8);
        logRow.addView(copy, logHalf);
        logRow.addView(wipe, logGap);
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        copyLp.topMargin = dp(8);
        copyLp.bottomMargin = dp(8);
        root.addView(logRow, copyLp);
        Button before = quiet("Срез батареи");
        before.setOnClickListener(v -> probe(0));
        Button afterBtn = quiet("Что изменилось");
        afterBtn.setOnClickListener(v -> probe(1));
        Button textBtn = quiet("Текст файлов");
        textBtn.setOnClickListener(v -> probe(2));
        LinearLayout probeRow = new LinearLayout(this);
        probeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams probeHalf = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams probeGap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        probeGap.leftMargin = dp(8);
        probeRow.addView(before, probeHalf);
        probeRow.addView(afterBtn, probeGap);
        root.addView(probeRow);
        Button popBefore = quiet("Срез окон");
        popBefore.setOnClickListener(v -> probe(3));
        Button popAfter = quiet("Дифф окон");
        popAfter.setOnClickListener(v -> probe(4));
        LinearLayout popRow = new LinearLayout(this);
        popRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams popGap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        popGap.leftMargin = dp(8);
        LinearLayout.LayoutParams popRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        popRowLp.topMargin = dp(8);
        popRow.addView(popBefore, probeHalf);
        popRow.addView(popAfter, popGap);
        root.addView(popRow, popRowLp);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.topMargin = dp(8);
        textLp.bottomMargin = dp(8);
        root.addView(textBtn, textLp);
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.addView(root);
        setContentView(page);
        Screen.apply(this, page);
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

    /** Список и лог крутятся сами. У края жест отдаётся странице, чтобы домотать до диагностики. */
    private void rollOwn(View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            private float downY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    downY = event.getY();
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    float dy = event.getY() - downY;
                    boolean atTop = false;
                    boolean atBottom = false;
                    if (v instanceof ListView) {
                        ListView lv = (ListView) v;
                        View top = lv.getChildAt(0);
                        View bottom = lv.getChildCount() == 0 ? null : lv.getChildAt(lv.getChildCount() - 1);
                        atTop = lv.getFirstVisiblePosition() == 0 && top != null && top.getTop() >= 0;
                        atBottom = lv.getLastVisiblePosition() >= lv.getCount() - 1
                                && bottom != null && bottom.getBottom() <= lv.getHeight();
                    } else if (v instanceof ScrollView) {
                        ScrollView sv = (ScrollView) v;
                        View child = sv.getChildAt(0);
                        atTop = sv.getScrollY() <= 0;
                        atBottom = child == null || sv.getScrollY() + sv.getHeight() >= child.getHeight() - 1;
                    }
                    boolean hand = (dy > 12 && atTop) || (dy < -12 && atBottom);
                    v.getParent().requestDisallowInterceptTouchEvent(!hand);
                } else if (event.getAction() == MotionEvent.ACTION_UP
                        || event.getAction() == MotionEvent.ACTION_CANCEL) {
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                }
                return false;
            }
        });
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

    private void probe(int mode) {
        if (granting) {
            return;
        }
        granting = true;
        termLog.setLength(0);
        term.setText("");
        String script;
        String done;
        if (mode == 4) {
            script = popupProbe(true);
            done = "Дифф окон готов";
        } else if (mode == 3) {
            script = popupProbe(false);
            done = "Срез окон готов";
        } else if (mode == 2) {
            script = probeText();
            done = "Текст файлов готов";
        } else if (mode == 1) {
            script = probeAfter();
            done = "Сравнение готово";
        } else {
            script = probeBefore();
            done = "Срез до готов";
        }
        new Thread(() -> {
            String error = execRoot(script);
            runOnUiThread(() -> {
                granting = false;
                if (error != null) {
                    appendTerm(error + "\n");
                    Toast.makeText(this, "Срез не запустился", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, done, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    /** Читает только те XML, которые сменились от тумблера. Ничего не пишет. */
    private String probeText() {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        out.append("echo \"ТЕКСТ ФАЙЛОВ. Ничего не меняю.\"\n");
        out.append("for f in \\\n");
        out.append("  /data/oplus/os/battery/startinfo_white.xml \\\n");
        out.append("  /data/oplus/os/battery/not_restrict.xml \\\n");
        out.append("  /data/oplus/os/battery/allow_prohibit_app.xml \\\n");
        out.append("  /data/oplus/os/battery/power_consum_opt_status.xml \\\n");
        out.append("  /data/oplus/os/battery/doze_wl_local.xml \\\n");
        out.append("  /data/oplus/os/battery/notify_whitelist.xml \\\n");
        out.append("  /data/oplus/os/bpm/bpm.xml \\\n");
        out.append("  /data/oplus/os/bpm/fixedRecord.xml \\\n");
        out.append("  /data/oplus/os/bpm/sys_elsa_config_list.xml\n");
        out.append("do\n");
        out.append("  echo \"==== $f\"\n");
        out.append("  if [ ! -e \"$f\" ]; then echo \"нет\"; continue; fi\n");
        out.append("  ls -li \"$f\"\n");
        out.append("  echo \"HEX $(od -An -tx1 -N 24 \"$f\" 2>/dev/null | tr -d ' \\n')\"\n");
        out.append("  sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' ')\n");
        out.append("  echo \"SIZE $sz\"\n");
        out.append("  if [ \"${sz:-0}\" -lt 24000 ]; then echo \"---- ТЕКСТ\"; cat \"$f\"; echo; echo \"---- КОНЕЦ\"; else echo \"большой, текст не печатаю\"; fi\n");
        out.append("done\n");
        out.append("echo \"==== КАТАЛОГ battery\"\n");
        out.append("ls -li /data/oplus/os/battery 2>&1\n");
        out.append("echo \"==== КАТАЛОГ bpm без history\"\n");
        out.append("find /data/oplus/os/bpm -maxdepth 1 -type f -o -maxdepth 1 -type l 2>/dev/null | while read -r f; do ls -li \"$f\"; done\n");
        out.append("exit 0\n");
        return out.toString();
    }

    /** Только чтение. Ищем, что меняет ручной тумблер всплывающих окон из фона. Файлы не пишем. */
    private String popupProbe(boolean after) {
        StringBuilder pkgs = new StringBuilder();
        for (String pkg : picked) {
            if (!safe(pkg)) {
                continue;
            }
            if (pkgs.length() > 0) {
                pkgs.append(' ');
            }
            pkgs.append(pkg);
        }
        if (pkgs.length() == 0) {
            pkgs.append("ru.nickstokes215.testpermissions");
        }
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        out.append("echo \"id $(id 2>/dev/null)\"\n");
        out.append("SNAP=/data/local/tmp/s1p-popup\n");
        out.append("mkdir -p \"$SNAP\"\n");
        out.append("PKGS='").append(pkgs).append("'\n");
        out.append("SIDE=").append(after ? "after" : "before").append("\n");
        out.append("rm -rf \"$SNAP/$SIDE\"\n");
        out.append("mkdir -p \"$SNAP/$SIDE\"\n");
        out.append("echo \"").append(after ? "СРЕЗ ПОСЛЕ" : "СРЕЗ ДО").append(". Всплывающие окна из фона. Ничего не меняю.\"\n");
        out.append("echo \"ЦЕЛЬ $PKGS\"\n");
        if (!after && picked.size() == 0) {
            out.append("echo \"Отмеченных пакетов нет, смотрю тестовое приложение.\"\n");
        }
        if (after) {
            out.append("logcat -d -v threadtime > \"$SNAP/logcat.txt\" 2>/dev/null\n");
            out.append("echo \"logcat строк $(wc -l < \"$SNAP/logcat.txt\" 2>/dev/null | tr -d ' ')\"\n");
        }
        out.append("for p in $PKGS; do\n");
        out.append("  cmd appops get --user 0 \"$p\" > \"$SNAP/$SIDE/appops_$p.txt\" 2>&1\n");
        out.append("  cmd appops get --user 0 --uid \"$p\" > \"$SNAP/$SIDE/appopsuid_$p.txt\" 2>&1\n");
        out.append("  dumpsys appops 2>/dev/null | awk -v p=\"$p\" 'index($0, \"Package \" p) {on=1} on {print} on && /^Package / && index($0, p)==0 {exit}' | head -c 400000 > \"$SNAP/$SIDE/dumpsys_$p.txt\"\n");
        out.append("  echo \"снял appops $p\"\n");
        out.append("done\n");
        out.append("settings list system > \"$SNAP/$SIDE/system.txt\" 2>&1\n");
        out.append("settings list secure > \"$SNAP/$SIDE/secure.txt\" 2>&1\n");
        out.append("settings list global > \"$SNAP/$SIDE/global.txt\" 2>&1\n");
        out.append("hashone() {\n");
        out.append("  f=\"$1\"\n");
        out.append("  [ -f \"$f\" ] || return\n");
        out.append("  sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' ')\n");
        out.append("  case \"$f\" in */cache/*|*/code_cache/*|*/oat/*) return;; esac\n");
        out.append("  if [ \"${sz:-0}\" -gt 8000000 ]; then echo \"skipbig $sz $f\" >> \"$SNAP/$SIDE/files.txt\"; return; fi\n");
        out.append("  sum=$(sha256sum \"$f\" 2>/dev/null | awk '{print $1}')\n");
        out.append("  echo \"$sum $sz $f\" >> \"$SNAP/$SIDE/files.txt\"\n");
        out.append("}\n");
        out.append(": > \"$SNAP/$SIDE/files.txt\"\n");
        out.append("for d in /data/user/0/com.oplus.securitypermission /data/user_de/0/com.oplus.securitypermission /data/user/0/com.oplus.safecenter /data/user_de/0/com.oplus.safecenter /data/user/0/com.coloros.safecenter /data/user_de/0/com.coloros.safecenter /data/oplus/os/permission /data/oplus/os/safecenter; do\n");
        out.append("  if [ ! -d \"$d\" ]; then echo \"нет $d\"; continue; fi\n");
        out.append("  echo \"хеш $d\"\n");
        out.append("  find \"$d\" -type f 2>/dev/null | while read -r f; do hashone \"$f\"; done\n");
        out.append("done\n");
        out.append("for f in /data/system/appops.xml /data/system/appops.xml.reservecopy /data/system/users/0/appops.xml /data/system/users/0/settings_system.xml /data/system/users/0/settings_secure.xml /data/system/users/0/settings_global.xml; do hashone \"$f\"; done\n");
        if (!after) {
            out.append("touch \"$SNAP/marker\"\n");
            out.append("logcat -c\n");
            out.append("echo \"Дальше один раз включи «Отображать всплывающие окна» у тестового приложения и сразу нажми «Дифф окон». Файлы не меняю.\"\n");
            out.append("exit 0\n");
            return out.toString();
        }
        out.append("if [ ! -d \"$SNAP/before\" ]; then echo \"нет среза ДО. Сначала «Срез окон».\"; exit 0; fi\n");
        out.append("echo \"==== DIFF appops\"\n");
        out.append("for p in $PKGS; do\n");
        out.append("  for kind in appops appopsuid; do\n");
        out.append("    if diff -q \"$SNAP/before/${kind}_$p.txt\" \"$SNAP/after/${kind}_$p.txt\" >/dev/null 2>&1; then echo \"$kind $p без изменений\"; else echo \"---- $kind $p\"; diff -u \"$SNAP/before/${kind}_$p.txt\" \"$SNAP/after/${kind}_$p.txt\" | head -n 160; fi\n");
        out.append("  done\n");
        out.append("  echo \"---- dumpsys $p\"\n");
        out.append("  diff -u \"$SNAP/before/dumpsys_$p.txt\" \"$SNAP/after/dumpsys_$p.txt\" 2>/dev/null | grep -E '^[+-]' | grep -vE '^[+-][+-][+-]|Time=|rejectTime|lastTime|duration=' | head -n 80\n");
        out.append("done\n");
        out.append("echo \"==== DIFF settings\"\n");
        out.append("for ns in system secure global; do\n");
        out.append("  got=$(diff -u \"$SNAP/before/$ns.txt\" \"$SNAP/after/$ns.txt\" 2>/dev/null | grep -E '^[+-]' | grep -vE '^[+-][+-][+-]|s1p_grant' | head -n 40)\n");
        out.append("  if [ -z \"$got\" ]; then echo \"$ns без изменений\"; else echo \"---- $ns\"; echo \"$got\"; fi\n");
        out.append("done\n");
        out.append("echo \"==== ФАЙЛЫ ПО ХЕШУ\"\n");
        out.append("awk 'NR==FNR { if ($1 ~ /^[0-9a-f]{64}$/) a[$3]=$1; next } $1 ~ /^[0-9a-f]{64}$/ { if (a[$3] == \"\") print \"НОВЫЙ\", $3; else if (a[$3] != $1) print \"ИЗМЕНИЛСЯ\", $3 }' \"$SNAP/before/files.txt\" \"$SNAP/after/files.txt\" > \"$SNAP/changed.txt\"\n");
        out.append("if [ ! -s \"$SNAP/changed.txt\" ]; then echo \"по хешу тишина\"; else cat \"$SNAP/changed.txt\"; fi\n");
        out.append("echo \"==== НОВЕЕ МЕТКИ\"\n");
        out.append("find /data/system /data/user/0/com.oplus.securitypermission /data/user_de/0/com.oplus.securitypermission /data/user/0/com.oplus.safecenter /data/user_de/0/com.oplus.safecenter /data/user/0/com.coloros.safecenter /data/user_de/0/com.coloros.safecenter /data/oplus/os/permission /data/oplus/os/safecenter -type f -newer \"$SNAP/marker\" ! -path '*/usagestats/*' ! -path '*/batterystats/*' ! -path '*/dropbox/*' ! -path '*/procstats/*' ! -path '*/netstats/*' ! -path '*/graphicsstats/*' 2>/dev/null | head -n 80 | while read -r f; do sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' '); echo \"$sz $f\"; done\n");
        out.append("echo \"==== СОДЕРЖИМОЕ ИЗМЕНЁННЫХ\"\n");
        out.append("while read -r kind f; do\n");
        out.append("  [ -f \"$f\" ] || continue\n");
        out.append("  sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' ')\n");
        out.append("  hd=$(od -An -tx1 -N 12 \"$f\" 2>/dev/null | tr -d ' \\n')\n");
        out.append("  echo \"---- $kind $sz $hd $f\"\n");
        out.append("  case \"$hd\" in\n");
        out.append("    53514c697465*)\n");
        out.append("      if command -v sqlite3 >/dev/null 2>&1; then echo \"таблицы:\"; sqlite3 \"file:$f?mode=ro\" \".tables\" 2>&1 | head -n 20; else echo \"sqlite, sqlite3 нет, не открываю\"; fi;;\n");
        out.append("    3c*|7b*)\n");
        out.append("      if [ \"${sz:-0}\" -lt 12000 ]; then echo \"ТЕКСТ\"; cat \"$f\"; echo; else echo \"текст большой, строки с пакетом:\"; grep -n -F -e ru.nickstokes215.testpermissions -e com.sand.airsos \"$f\" | head -n 40; fi;;\n");
        out.append("    *) echo \"не текст, содержимое не печатаю\";;\n");
        out.append("  esac\n");
        out.append("done < \"$SNAP/changed.txt\"\n");
        out.append("echo \"==== LOGCAT\"\n");
        out.append("grep -iE 'securitypermission|safecenter|appops|background|popup|float|oplus|alert|startActivity' \"$SNAP/logcat.txt\" 2>/dev/null | head -n 160\n");
        out.append("echo \"==== LOGCAT ПАКЕТ\"\n");
        out.append("for p in $PKGS; do grep -F \"$p\" \"$SNAP/logcat.txt\" 2>/dev/null | head -n 40; done\n");
        out.append("echo \"Готово. Это только чтение. Пришли лог от DIFF appops до конца.\"\n");
        out.append("exit 0\n");
        return out.toString();
    }

    private String probeBefore() {
        return probeScript(false);
    }

    private String probeAfter() {
        return probeScript(true);
    }

    /** Только чтение. Имена таблиц не выдумываем: смотрим, какой файл изменился от ручного тумблера. */
    private String probeScript(boolean after) {
        StringBuilder out = new StringBuilder();
        out.append("set +e\n");
        out.append("echo \"id $(id 2>/dev/null)\"\n");
        out.append("SNAP=/data/local/tmp/s1p-battery-snap\n");
        out.append("mkdir -p \"$SNAP\"\n");
        out.append("OUT=$SNAP/").append(after ? "after" : "before").append(".txt\n");
        out.append(": > \"$OUT\"\n");
        out.append("say() { echo \"$1\" | tee -a \"$OUT\"; }\n");
        out.append("say \"").append(after ? "СРЕЗ ПОСЛЕ" : "СРЕЗ ДО").append(". Файлы батареи не меняю.\"\n");
        out.append("for d in /data/user_de/0/com.oplus.battery /data/user/0/com.oplus.battery /data/oplus/os/battery /data/oplus/os/bpm; do\n");
        out.append("  say \"==== КАТАЛОГ $d\"\n");
        out.append("  if [ ! -e \"$d\" ]; then say \"нет\"; continue; fi\n");
        out.append("  ls -ld \"$d\" 2>&1 | tee -a \"$OUT\"\n");
        out.append("  find \"$d\" -maxdepth 3 \\( -type d -o -type f \\) 2>/dev/null | head -n 250 | tee -a \"$OUT\"\n");
        out.append("done\n");
        out.append("say \"==== ПРОВАЙДЕРЫ com.oplus.battery\"\n");
        out.append("dumpsys package com.oplus.battery 2>/dev/null | grep -iE 'Provider|authority|exported' | head -n 120 | tee -a \"$OUT\"\n");
        out.append("say \"==== СЛУЖБЫ\"\n");
        out.append("service list 2>/dev/null | grep -iE 'oplus|athena|hans|battery|bpm|elsa' | head -n 40 | tee -a \"$OUT\"\n");
        out.append("say \"==== ФАЙЛЫ\"\n");
        out.append("find /data/user_de/0/com.oplus.battery /data/user/0/com.oplus.battery /data/oplus/os/battery /data/oplus/os/bpm -path '*/history' -prune -o -type f -print 2>/dev/null | head -n 180 | while read -r f; do\n");
        out.append("  sz=$(wc -c < \"$f\" 2>/dev/null | tr -d ' ')\n");
        out.append("  mt=$(stat -c %Y \"$f\" 2>/dev/null || echo 0)\n");
        out.append("  sum=$(sha256sum \"$f\" 2>/dev/null | awk '{print $1}')\n");
        out.append("  hd=$(od -An -tx1 -N 16 \"$f\" 2>/dev/null | tr -d ' \\n')\n");
        out.append("  kind=bin\n");
        out.append("  case \"$hd\" in 53514c697465*) kind=sqlite;; 414258*) kind=abx;; 3c3f786d6c*|3c*) kind=xml;; 7b*) kind=json;; esac\n");
        out.append("  say \"$sum $mt $sz $kind $f\"\n");
        out.append("  say \"HEX $f $hd\"\n");
        out.append("done\n");
        if (after) {
            out.append("say \"==== ИЗМЕНИЛИСЬ\"\n");
            out.append("if [ ! -f \"$SNAP/before.txt\" ]; then say \"нет среза ДО. Сначала нажми «Срез батареи».\"; exit 0; fi\n");
            out.append("awk 'NR==FNR { if ($1 ~ /^[0-9a-f]{64}$/ && $5 ~ /^\\//) a[$5]=$1; next } $1 ~ /^[0-9a-f]{64}$/ && $5 ~ /^\\// { if (a[$5] != $1) print \"ИЗМЕНИЛСЯ\", $5, \"было=\" a[$5], \"стало=\" $1 }' \"$SNAP/before.txt\" \"$SNAP/after.txt\" | tee -a \"$OUT\"\n");
            out.append("say \"Готово. Пришли этот лог. Имена таблиц возьму из него, не из догадки.\"\n");
        } else {
            out.append("say \"Дальше вручную переключи «Разрешить фоновую активность» у одного приложения и нажми «Что изменилось».\"\n");
        }
        out.append("exit 0\n");
        return out.toString();
    }

    private void grant() {
        if (granting) {
            return;
        }
        if (picked.size() == 0) {
            Toast.makeText(this, "Сначала отметь приложения", Toast.LENGTH_SHORT).show();
            return;
        }
        granting = true;
        termLog.setLength(0);
        term.setText("");
        boolean battery = !"0".equals(TargetStore.get(this, BATTERY, "1"));
        String script = script(battery);
        new Thread(() -> {
            String error = execRoot(script);
            runOnUiThread(() -> {
                granting = false;
                if (error != null) {
                    appendTerm(error + "\n");
                    Toast.makeText(this, "Выдача не запустилась", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "Выдача закончена", Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void appendTerm(String chunk) {
        if (chunk == null || chunk.length() == 0 || term == null) {
            return;
        }
        termLog.append(chunk);
        if (termLog.length() > 240000) {
            termLog.delete(0, termLog.length() - 200000);
        }
        term.setText(termLog.toString());
        termScroll.post(() -> termScroll.fullScroll(View.FOCUS_DOWN));
    }

    private String script(boolean battery) {
        StringBuilder out = new StringBuilder();
        out.append("ok=0\nbad=0\nsysdead=0\nseq=0\n");
        out.append("echo \"id $(id 2>/dev/null)\"\n");
        out.append("echo \"ctx $(id -Z 2>/dev/null || true)\"\n");
        out.append("hitone() {\n");
        out.append("  got=$(cmd appops get --user 0 \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  ugot=$(cmd appops get --user 0 --uid \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  case \"$ugot\" in *\"Uid mode: $2: allow\"*|*\"Uid mode:$2: allow\"*|*\"Uid mode: $2:allow\"*) return 0;; esac\n");
        out.append("  case \"$got\" in *\"Uid mode: $2: allow\"*|*\"Uid mode:$2: allow\"*) return 0;; esac\n");
        out.append("  stripped=$(printf '%s' \"$got $ugot\" | sed \"s/[Dd]efault mode: *$2: *[A-Za-z]*//g\")\n");
        out.append("  case \"$stripped\" in *\"$2: allow\"*|*\"" + "$2:allow\"*) return 0;; esac\n");
        out.append("  return 1\n");
        out.append("}\n");
        out.append("hit() {\n");
        out.append("  hitone \"$1\" \"$2\" && return 0\n");
        out.append("  if [ -n \"$3\" ] && [ \"$3\" != \"-\" ]; then hitone \"$1\" \"$3\" && return 0; fi\n");
        out.append("  return 1\n");
        out.append("}\n");
        out.append("runtry() {\n");
        out.append("  echo \"+ $*\"\n");
        out.append("  out=$(\"$@\" 2>&1) || true\n");
        out.append("  if [ -n \"$out\" ]; then echo \"$out\" | head -n 3; fi\n");
        out.append("}\n");
        out.append("ask() {\n");
        out.append("  if [ \"$sysdead\" = 1 ]; then return 1; fi\n");
        out.append("  seq=$((seq+1))\n");
        out.append("  settings put global s1p_grant_out WAIT\n");
        out.append("  echo \"+ system $*\"\n");
        out.append("  settings put global s1p_grant \"$* allow $seq\"\n");
        out.append("  i=0\n");
        out.append("  while [ \"$i\" -lt 24 ]; do\n");
        out.append("    got=$(settings get global s1p_grant_out 2>/dev/null)\n");
        out.append("    case \"$got\" in OK*\" $seq\") echo \"  $got\"; return 0;; ERR*) echo \"  $got\"; return 1;; esac\n");
        out.append("    i=$((i+1))\n");
        out.append("    sleep 0.15\n");
        out.append("  done\n");
        out.append("  echo \"  system нет ответа. В LSPosed отметь android и перезагрузи телефон.\"\n");
        out.append("  sysdead=1\n");
        out.append("  return 1\n");
        out.append("}\n");
        out.append("echo \"+ проверка моста\"\n");
        out.append("ask PING x x\n");
        out.append("if [ \"$sysdead\" = 1 ]; then\n");
        out.append("  echo \"+ перезапуск Настроек, чтобы мост загрузился\"\n");
        out.append("  am force-stop com.android.settings >/dev/null 2>&1 || true\n");
        out.append("  if am start -a android.settings.SETTINGS >/dev/null 2>&1; then\n");
        out.append("    sleep 2\n");
        out.append("    sysdead=0\n");
        out.append("    ask PING x x\n");
        out.append("    input keyevent 4 >/dev/null 2>&1 || true\n");
        out.append("  fi\n");
        out.append("fi\n");
        out.append("oldmon=$(getprop persist.sys.permission_monitor.enable 2>/dev/null || true)\n");
        out.append("echo \"CHECK prop persist.sys.permission_monitor.enable=${oldmon:-пусто}\"\n");
        out.append("restoremon=0\n");
        out.append("if [ -n \"$oldmon\" ] && [ \"$oldmon\" != \"0\" ]; then\n");
        out.append("  setprop persist.sys.permission_monitor.enable 0 || true\n");
        out.append("  echo \"+ мониторинг разрешений на время выдачи: 0\"\n");
        out.append("  restoremon=1\n");
        out.append("fi\n");
        out.append("force() {\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  ask SET \"$1\" \"$2\" \"$3\" \"$4\"\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  if [ \"$4\" != \"-\" ]; then ask GRANT \"$1\" \"$4\"; fi\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry cmd appops set --user 0 \"$1\" \"$2\" allow\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry cmd appops set --user 0 --uid \"$1\" \"$2\" allow\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry cmd appops set --user 0 \"$1\" \"$3\" allow\n");
        out.append("  runtry cmd appops set --user 0 --uid \"$1\" \"$3\" allow\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry appops set \"$1\" \"$2\" allow\n");
        out.append("  runtry appops set --uid \"$1\" \"$2\" allow\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry su 1000 -c \"cmd appops set --user 0 --uid $1 $2 allow\"\n");
        out.append("  runtry su 1000 -c \"cmd appops set --user 0 $1 $3 allow\"\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  runtry appops set \"$1\" \"$3\" allow\n");
        out.append("  runtry appops set --uid \"$1\" \"$3\" allow\n");
        out.append("  runtry su 1000 -c \"appops set --uid $1 $2 allow\"\n");
        out.append("  runtry su 1000 -c \"cmd appops set --user 0 --uid $1 $3 allow\"\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  if [ \"$4\" != \"-\" ]; then runtry pm grant --user 0 \"$1\" \"$4\"; fi\n");
        out.append("  if hit \"$1\" \"$2\" \"$3\"; then echo \"OK $1 $2\"; ok=$((ok+1)); return; fi\n");
        out.append("  case \"$out\" in *\"not a changeable\"*) echo \"SKIP $1 $2 pm grant этот тип не меняет. Это не камера и не микрофон. На чистом Android хватает appops. На OxygenOS своя страница часто этот режим не читает, галочка остаётся пустой.\"; return;; esac\n");
        out.append("  left=$(cmd appops get --user 0 \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  uleft=$(cmd appops get --user 0 --uid \"$1\" \"$2\" 2>&1 | tr '\\n' ' ')\n");
        out.append("  echo \"FAIL $1 $2 режим не allow. $left | uid $uleft\"\n");
        out.append("  if [ \"$4\" != \"-\" ]; then\n");
        out.append("    case \" $req \" in *\" $4 \"*) echo \"WHY $1 $2 право в манифесте есть, запись не закрепилась.\";; *) echo \"WHY $1 $2 в манифесте приложения этого права нет. Пункта в Настройках не будет.\";; esac\n");
        out.append("  fi\n");
        out.append("  bad=$((bad+1))\n");
        out.append("}\n");
        out.append("echo \"NOTE KernelSU не принимает su --context, а runcon в домен shell ему запрещён. Эти попытки всегда падали, их больше нет. Рабочие appops, pm grant и su 1000 остались.\"\n");
        out.append("echo \"NOTE корзину 5 вручную ставить нельзя. Её ставит сам Android после белого списка.\"\n");
        if (battery) {
            out.append("oplusreload=0\n");
            out.append("oplus_put() {\n");
            out.append("  f=\"$1\"; needle=\"$2\"; insert=\"$3\"; end=\"$4\"\n");
            out.append("  if [ ! -f \"$f\" ]; then echo \"OXYGEN нет $f\"; return; fi\n");
            out.append("  if grep -F -q \"$needle\" \"$f\"; then echo \"OXYGEN уже $f\"; return; fi\n");
            out.append("  if ! grep -F -q \"$end\" \"$f\"; then echo \"OXYGEN нет метки $end в $f\"; return; fi\n");
            out.append("  tmp=/data/local/tmp/s1p-oxygen.xml\n");
            out.append("  sed \"s|$end|$insert$end|\" \"$f\" > \"$tmp\" || { echo \"OXYGEN sed $f\"; return; }\n");
            out.append("  if ! grep -F -q \"$needle\" \"$tmp\"; then echo \"OXYGEN sed не вставил $f\"; rm -f \"$tmp\"; return; fi\n");
            out.append("  cat \"$tmp\" > \"$f\"\n");
            out.append("  rm -f \"$tmp\"\n");
            out.append("  oplusreload=1\n");
            out.append("  echo \"OXYGEN записал $f\"\n");
            out.append("}\n");
        }
        out.append("echo \"WHY энергосбережение: белый список Android страница OxygenOS не читает. Тумблер живёт в XML /data/oplus/os/battery. Дописываем пакет в те же файлы, заводские списки не трогаем.\"\n");
        out.append("echo \"+ службы батареи и фона\"\n");
        out.append("service list 2>/dev/null | grep -iE 'oplus|hans|athena|battery|power' | head -n 20\n");
        out.append("echo \"NOTE всплывающие окна из фона на этом телефоне — режим BACKGROUND_START_ACTIVITY. Дифф ручного тумблера сменил его с ignore на allow. XML не трогаю.\"\n");
        PackageManager pm = getPackageManager();
        ArrayList<String> pkgs = new ArrayList<String>(picked);
        boolean dropped = false;
        for (String pkg : pkgs) {
            if (!safe(pkg)) {
                continue;
            }
            PackageInfo info = null;
            try {
                info = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES
                        | PackageManager.GET_RECEIVERS);
            } catch (Throwable ignored) {
            }
            if (info == null) {
                picked.remove(pkg);
                dropped = true;
                out.append("echo \"SKIP ").append(pkg).append(" пакета нет, галочку снимаю\"\n");
                continue;
            }
            if (info != null && info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (!safePerm(perm)) {
                        continue;
                    }
                    out.append("out=$(pm grant --user 0 ").append(pkg).append(' ').append(perm)
                            .append(" 2>&1) || true\n");
                    out.append("if [ -z \"$out\" ]; then echo \"OK pm ").append(pkg).append(' ').append(perm).append("\"; ");
                    out.append("elif echo \"$out\" | grep -q 'not a changeable'; then echo \"NOTE ").append(pkg).append(' ')
                            .append(perm).append(" pm grant этот тип не ставит\"; ");
                    out.append("else echo \"pm ").append(pkg).append(' ').append(perm)
                            .append("\"; echo \"$out\" | head -n 2; fi\n");
                }
            }
            StringBuilder requested = new StringBuilder();
            if (info != null && info.requestedPermissions != null) {
                for (int i = 0; i < info.requestedPermissions.length; i++) {
                    String perm = info.requestedPermissions[i];
                    if (!safePerm(perm)) {
                        continue;
                    }
                    if (requested.length() > 0) {
                        requested.append(' ');
                    }
                    requested.append(perm);
                }
            }
            out.append("req=\"").append(requested).append("\"\n");
            for (int i = 0; i < OPS.length; i++) {
                out.append("force ").append(pkg).append(' ')
                        .append(OPS[i][0]).append(' ')
                        .append(OPS[i][1]).append(' ')
                        .append(OPS[i][2]).append('\n');
            }
            out.append("echo \"VERIFY ").append(pkg).append("\"\n");
            for (int i = 0; i < OPS.length; i++) {
                out.append("if hit ").append(pkg).append(' ')
                        .append(OPS[i][0]).append(' ')
                        .append(OPS[i][1])
                        .append("; then echo \"VERIFY OK ").append(OPS[i][0]).append("\"; else ");
                if ("-".equals(OPS[i][2])) {
                    out.append("echo \"VERIFY FAIL ").append(OPS[i][0])
                            .append(" это режим appops, не пункт манифеста. Запись осталась default.\"; ");
                } else {
                    out.append("case \" $req \" in *\" ").append(OPS[i][2])
                            .append(" \"*) echo \"VERIFY FAIL ").append(OPS[i][0])
                            .append(" в манифесте есть, режим остался default\";; *) echo \"VERIFY FAIL ")
                            .append(OPS[i][0]).append(" в манифесте нет, пункта в Настройках не будет\";; esac; ");
                }
                out.append("fi\n");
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
                    out.append("echo \"+ listener ").append(component).append("\"\n");
                    out.append("runtry cmd notification allow_listener ").append(component).append("\n");
                    out.append("cur=$(settings get secure enabled_notification_listeners); ");
                    out.append("if [ \"$cur\" = \"null\" ]; then cur=\"\"; fi; ");
                    out.append("case \":$cur:\" in *:")
                            .append(component)
                            .append(":*) echo \"CHECK listener уже ").append(component).append("\";; *) ");
                    out.append("settings put secure enabled_notification_listeners \"${cur:+$cur:}")
                            .append(component)
                            .append("\"; echo \"CHECK listener дописал ").append(component).append("\";; esac\n");
                }
            }
            if (info != null && info.services != null) {
                for (int i = 0; i < info.services.length; i++) {
                    ServiceInfo access = info.services[i];
                    if (access == null || access.permission == null
                            || !access.permission.contains("BIND_ACCESSIBILITY_SERVICE")
                            || !safeClass(access.name)) {
                        continue;
                    }
                    String component = pkg + "/" + access.name;
                    out.append("echo \"+ доступность ").append(component).append("\"\n");
                    out.append("cur=$(settings get secure enabled_accessibility_services); ");
                    out.append("if [ \"$cur\" = \"null\" ]; then cur=\"\"; fi; ");
                    out.append("case \":$cur:\" in *:")
                            .append(component)
                            .append(":*) ;; *) settings put secure enabled_accessibility_services \"${cur:+$cur:}")
                            .append(component)
                            .append("\" ;; esac\n");
                    out.append("settings put secure accessibility_enabled 1\n");
                }
            }
            if (info != null && info.receivers != null) {
                for (int i = 0; i < info.receivers.length; i++) {
                    android.content.pm.ActivityInfo receiver = info.receivers[i];
                    if (receiver == null || receiver.permission == null
                            || !receiver.permission.contains("BIND_DEVICE_ADMIN")
                            || !safeClass(receiver.name)) {
                        continue;
                    }
                    String component = pkg + "/" + receiver.name;
                    out.append("echo \"+ админ ").append(component).append("\"\n");
                    out.append("runtry dpm set-active-admin --user 0 ").append(component).append("\n");
                }
            }
            out.append("echo \"+ спецдоступ ").append(pkg).append("\"\n");
            out.append("runtry cmd notification allow_dnd ").append(pkg).append("\n");
            out.append("runtry pm grant --user 0 ").append(pkg)
                    .append(" android.permission.ACCESS_NOTIFICATION_POLICY\n");
            out.append("uid=$(cmd package list packages -U --user 0 ").append(pkg)
                    .append(" | sed -n 's/.*uid://p' | tr -d '[:space:]')\n");
            out.append("if [ -n \"$uid\" ]; then echo \"+ безлимит трафика uid $uid\"; ");
            out.append("runtry cmd netpolicy add restrict-background-whitelist \"$uid\"; fi\n");
            out.append("echo \"+ простой ").append(pkg).append(" снять галочку\"\n");
            out.append("runtry cmd appops set --user 0 ").append(pkg)
                    .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
            out.append("runtry cmd appops set --user 0 --uid ").append(pkg)
                    .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
            out.append("runtry appops set ").append(pkg)
                    .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
            out.append("runtry appops set --uid ").append(pkg)
                    .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore\n");
            out.append("runtry cmd app_hibernation set-state --user 0 ").append(pkg).append(" false\n");
            out.append("idle=$(cmd appops get --user 0 ").append(pkg)
                    .append(" AUTO_REVOKE_PERMISSIONS_IF_UNUSED 2>&1 | tr '\\n' ' ')\n");
            out.append("echo \"CHECK простой ").append(pkg).append(" $idle\"\n");
            if (battery) {
                out.append("echo \"+ батарея ").append(pkg).append("\"\n");
                out.append("runtry dumpsys deviceidle whitelist +").append(pkg).append("\n");
                out.append("runtry cmd deviceidle whitelist +").append(pkg).append("\n");
                out.append("runtry cmd appops set --user 0 ").append(pkg).append(" RUN_ANY_IN_BACKGROUND allow\n");
                out.append("runtry cmd appops set --user 0 --uid ").append(pkg).append(" RUN_ANY_IN_BACKGROUND allow\n");
                out.append("runtry cmd appops set --user 0 ").append(pkg).append(" RUN_IN_BACKGROUND allow\n");
                out.append("bucket=$(am get-standby-bucket --user 0 ").append(pkg).append(" 2>&1 | tr -d '[:space:]')\n");
                out.append("echo \"CHECK bucket ").append(pkg).append(" $bucket\"\n");
                out.append("wl=$(dumpsys deviceidle whitelist 2>/dev/null)\n");
                out.append("case \"$wl\" in *").append(pkg).append("*) echo \"CHECK whitelist ").append(pkg)
                        .append(" да\";; *) echo \"CHECK whitelist ").append(pkg).append(" нет\";; esac\n");
                out.append("bg=$(cmd appops get --user 0 ").append(pkg).append(" RUN_ANY_IN_BACKGROUND 2>&1 | tr '\\n' ' ')\n");
                out.append("echo \"CHECK фон ").append(pkg).append(" $bg\"\n");
                out.append("case \"$wl\" in *").append(pkg).append("*) echo \"BATTERY ").append(pkg)
                        .append(" whitelist\";; *) echo \"FAIL battery ").append(pkg).append(" нет в белом списке\";; esac\n");
                out.append("case \"$bucket\" in *exempt*|*EXEMPT*|5) echo \"BATTERY ").append(pkg)
                        .append(" список Android есть, корзина 5.\";; *) echo \"FAIL battery ").append(pkg).append(" bucket $bucket\";; esac\n");
                out.append("echo \"+ oxygen xml ").append(pkg).append("\"\n");
                out.append("oplus_put /data/oplus/os/battery/startinfo_white.xml 'att=\"").append(pkg)
                        .append("\"' '<p att=\"").append(pkg).append("\" />' '</gs>'\n");
                out.append("oplus_put /data/oplus/os/battery/not_restrict.xml 'att=\"").append(pkg)
                        .append("\"' '<p att=\"").append(pkg).append("\" />' '</gs>'\n");
                out.append("oplus_put /data/oplus/os/battery/allow_prohibit_app.xml '<allow>").append(pkg)
                        .append("</allow>' '<allow>").append(pkg).append("</allow>' '</gs>'\n");
                out.append("oplus_put /data/oplus/os/battery/power_consum_opt_status.xml '<").append(pkg)
                        .append(">' '<").append(pkg).append(">9</").append(pkg).append(">' '</pkgStatus>'\n");
                out.append("oplus_put /data/oplus/os/bpm/bpm.xml 'att=\"").append(pkg)
                        .append("\"' '<p att=\"").append(pkg).append("\" />' '</gs>'\n");
                out.append("oplus_put /data/oplus/os/bpm/fixedRecord.xml 'pkg=\"").append(pkg)
                        .append("\"' '<p pkg=\"").append(pkg).append("\" isClick=\"true\" />' '</freeze>'\n");
                out.append("echo \"OXYGEN число 9 ставлю только если пакета в power_consum_opt_status ещё нет. Чужое число не меняю.\"\n");
            }
        }
        if (dropped) {
            save();
        }
        if (battery) {
            out.append("if [ \"$oplusreload\" = 1 ]; then\n");
            out.append("  am force-stop com.oplus.battery || true\n");
            out.append("  am force-stop com.oplus.athena || true\n");
            out.append("  echo \"OXYGEN процессы батареи перезапущены, чтобы перечитали XML. Открой страницу энергосбережения заново.\"\n");
            out.append("else\n");
            out.append("  echo \"OXYGEN XML уже содержал пакеты, процессы не гасил.\"\n");
            out.append("fi\n");
        }
        out.append("if [ \"$restoremon\" = 1 ]; then\n");
        out.append("  setprop persist.sys.permission_monitor.enable \"$oldmon\" || true\n");
        out.append("  echo \"CHECK prop восстановлен $(getprop persist.sys.permission_monitor.enable 2>/dev/null)\"\n");
        out.append("fi\n");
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
                Thread reader = new Thread(() -> {
                    try {
                        byte[] buf = new byte[1024];
                        java.io.InputStream in = process.getInputStream();
                        int n;
                        while ((n = in.read(buf)) >= 0) {
                            String chunk = new String(buf, 0, n, StandardCharsets.UTF_8);
                            runOnUiThread(() -> appendTerm(chunk));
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

    /** Не красная: это не выдача прав, а разведка. */
    private Button quiet(String label) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(label);
        view.setTextColor(0xFFD6E4FF);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setMinHeight(dp(40));
        view.setMinimumHeight(dp(40));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF243044);
        bg.setCornerRadius(dp(20));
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
