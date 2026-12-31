package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Список подписей плиток шторки. Дерево SystemUI отсюда не трогается.
 */
public final class QsNamesActivity extends Activity {

    private static final Row[] ROWS = {
            new Row(Tr.t("Автоповорот"), "qs_name_auto_on", "qs_name_auto", "Авто-", "поворот", true),
            new Row(Tr.t("Персональная точка доступа"), "qs_name_hot_on", "qs_name_hot", "Точка", "доступа", true),
            new Row(Tr.t("Местоположение"), "qs_name_gps_on", "qs_name_gps", "GPS", "", true),
            new Row(Tr.t("Запись экрана"), "qs_name_rec_on", "qs_name_rec", "Запись", "экрана", true),
            new Row("X-plore WiFi", "qs_name_xpl_on", "qs_name_xpl", "X-Plore", "Wi-Fi", true),
            new Row(Tr.t("Энергосбережение"), "qs_name_save_on", "qs_name_save", "Энерго-", "сбережение", true)
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        Look.apply(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        int pad = dp(20);
        scroll.setPadding(pad, pad, pad, pad);
        scroll.setBackgroundColor(Look.bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = text(Tr.t("Названия быстрых настроек"), 24, true, Look.text);
        root.addView(titleView);
        TextView lead = text(Tr.t("Первая строка и вторая. Пустая вторая — подпись в одну строку. Размер ниже относится ко всем подписям плиток. Свои пункты ниже: пиши название так, как оно сейчас в шторке. Суперэнергосбережение больше не берёт замену обычного режима."), 14, false, Look.body);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bgDrawable = new GradientDrawable();
        bgDrawable.setColor(Look.card);
        bgDrawable.setCornerRadius(dp(16));
        card.setBackground(bgDrawable);
        addSizes(card);
        for (int i = 0; i < ROWS.length; i++) {
            addRow(card, ROWS[i]);
        }
        addCustom(card);
        root.addView(card);
        Button restart = new Button(this);
        restart.setAllCaps(false);
        restart.setText(Tr.t("Перезапустить SystemUI (Интерфейс)"));
        restart.setTextColor(Look.onAccent);
        restart.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable restartBg = new GradientDrawable();
        restartBg.setColor(Look.accent);
        restartBg.setCornerRadius(dp(24));
        restart.setBackground(restartBg);
        restart.setOnClickListener(v -> restartSystemUi());
        LinearLayout.LayoutParams restartLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        restartLp.topMargin = dp(16);
        root.addView(restart, restartLp);
        root.addView(text(Tr.t("Кнопка гасит SystemUI (Интерфейс) от root. Подписи плиток читаются заново. Шторка на секунду пропадёт."), 13, false, Look.muted));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
    }

    private void addSizes(LinearLayout card) {
        card.addView(text(Tr.t("Размер подписей"), 13, false, Look.muted));
        String current = TargetStore.get(this, "qs_label_scale", "100");
        String[] values = {"70", "80", "90", "100", "115"};
        String[] labels = {"70%", "80%", "90%", "Как есть", "Крупнее"};
        LinearLayout row = null;
        for (int i = 0; i < values.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setTag("qs_label_scale");
                card.addView(row, gap());
            }
            final String value = values[i];
            boolean picked = value.equals(current);
            Button item = new Button(this);
            item.setAllCaps(false);
            item.setText(labels[i]);
            item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            item.setMinHeight(dp(44));
            item.setTag("qs_label_scale");
            paintSize(item, picked);
            item.setOnClickListener(v -> {
                TargetStore.put(this, "qs_label_scale", value);
                try {
                    PrefsBus.send(this);
                } catch (Throwable ignored) {
                }
                ViewGroup host = (ViewGroup) v.getParent().getParent();
                for (int r = 0; r < host.getChildCount(); r++) {
                    View line = host.getChildAt(r);
                    if (!(line instanceof LinearLayout) || !"qs_label_scale".equals(line.getTag())) {
                        continue;
                    }
                    LinearLayout lineBox = (LinearLayout) line;
                    for (int c = 0; c < lineBox.getChildCount(); c++) {
                        View child = lineBox.getChildAt(c);
                        if (child instanceof Button) {
                            paintSize((Button) child, child == v);
                        }
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = i % 2 == 0 ? 0 : dp(8);
            lp.topMargin = dp(8);
            row.addView(item, lp);
        }
    }

    private final java.util.ArrayList<QsCustom.Row> custom = new java.util.ArrayList<QsCustom.Row>();
    private LinearLayout customHost;
    private boolean fillingCustom;

    private void addCustom(LinearLayout card) {
        custom.clear();
        custom.addAll(QsCustom.parse(TargetStore.get(this, QsCustom.KEY, "")));
        View split = new View(this);
        split.setBackgroundColor(Look.line);
        LinearLayout.LayoutParams splitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        splitLp.topMargin = dp(18);
        splitLp.bottomMargin = dp(8);
        card.addView(split, splitLp);
        card.addView(text(Tr.t("Свои пункты"), 16, true, Look.text));
        card.addView(text(Tr.t("Скопируй название с плитки целиком. Если у двух кнопок одно и то же слово, это один пункт."), 13, false, Look.muted));
        customHost = new LinearLayout(this);
        customHost.setOrientation(LinearLayout.VERTICAL);
        card.addView(customHost);
        Button add = new Button(this);
        add.setAllCaps(false);
        add.setText(Tr.t("Добавить пункт"));
        add.setTextColor(Look.onAccent);
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.accent);
        bg.setCornerRadius(dp(24));
        add.setBackground(bg);
        add.setOnClickListener(v -> {
            QsCustom.Row row = new QsCustom.Row();
            custom.add(row);
            persistCustom();
            refillCustom();
        });
        card.addView(add, gap());
        refillCustom();
    }

    private void refillCustom() {
        fillingCustom = true;
        customHost.removeAllViews();
        for (int i = 0; i < custom.size(); i++) {
            addCustomRow(custom.get(i));
        }
        fillingCustom = false;
    }

    private void addCustomRow(QsCustom.Row row) {
        customHost.addView(text(Tr.t("Как в шторке"), 13, false, Look.muted), gap());
        EditText original = field(row.original, "Например, Суперэнергосбережение");
        EditText first = field(row.line1, "Первая строка");
        EditText second = field(row.line2, "Вторая строка");
        Switch toggle = new Switch(this);
        toggle.setChecked(row.on);
        toggle.setText(row.on ? Tr.t("Замена включена") : Tr.t("Замена отключена"));
        toggle.setTextColor(Look.text);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            row.on = checked;
            button.setText(checked ? Tr.t("Замена включена") : Tr.t("Замена отключена"));
            persistCustom();
        });
        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                row.original = original.getText() == null ? "" : original.getText().toString();
                row.line1 = first.getText() == null ? "" : first.getText().toString();
                row.line2 = second.getText() == null ? "" : second.getText().toString();
                persistCustom();
            }
        };
        original.addTextChangedListener(watcher);
        first.addTextChangedListener(watcher);
        second.addTextChangedListener(watcher);
        customHost.addView(toggle, gap());
        customHost.addView(original, gap());
        customHost.addView(first, gap());
        customHost.addView(second, gap());
        Button remove = new Button(this);
        remove.setAllCaps(false);
        remove.setText(Tr.t("Удалить пункт"));
        remove.setTextColor(0xFFFFFFFF);
        GradientDrawable removeBg = new GradientDrawable();
        removeBg.setColor(0xFF3D5A80);
        removeBg.setCornerRadius(dp(24));
        removeBg.setStroke(dp(1), 0xFF8FB4D6);
        remove.setBackground(removeBg);
        remove.setOnClickListener(v -> {
            custom.remove(row);
            persistCustom();
            refillCustom();
        });
        customHost.addView(remove, gap());
    }

    private void persistCustom() {
        if (fillingCustom) {
            return;
        }
        TargetStore.put(this, QsCustom.KEY, QsCustom.format(custom));
        try {
            PrefsBus.send(this);
        } catch (Throwable ignored) {
        }
    }

    private void paintSize(Button item, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(on ? Look.accent : Look.chip);
        bg.setCornerRadius(dp(24));
        item.setBackground(bg);
        item.setTextColor(on ? Look.onAccent : Look.text);
    }

    private void addRow(LinearLayout card, Row row) {
        View split = new View(this);
        split.setBackgroundColor(Look.line);
        LinearLayout.LayoutParams splitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        splitLp.topMargin = dp(14);
        splitLp.bottomMargin = dp(8);
        card.addView(split, splitLp);
        card.addView(text(row.title, 13, false, Look.muted));

        String stored = TargetStore.get(this, row.textKey, "");
        String line1 = row.def1;
        String line2 = row.def2;
        if (stored.length() > 0) {
            int br = stored.indexOf('\n');
            if (br < 0) {
                line1 = stored;
                line2 = "";
            } else {
                line1 = stored.substring(0, br);
                line2 = stored.substring(br + 1);
            }
        }
        String onFallback = row.defaultOn ? "1" : "0";
        boolean on = !"0".equals(TargetStore.get(this, row.onKey, onFallback));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(on ? Tr.t("Замена включена") : Tr.t("Замена отключена"));
        toggle.setTextColor(Look.text);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        EditText first = field(line1, "Первая строка");
        EditText second = field(line2, "Вторая строка");
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, row.onKey, checked ? "1" : "0");
            button.setText(checked ? Tr.t("Замена включена") : Tr.t("Замена отключена"));
            save(first, second, row);
        });
        card.addView(toggle, gap());
        card.addView(first, gap());
        card.addView(second, gap());
        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                save(first, second, row);
            }
        };
        first.addTextChangedListener(watcher);
        second.addTextChangedListener(watcher);
    }

    private void save(EditText first, EditText second, Row row) {
        String a = first.getText() == null ? "" : first.getText().toString().trim();
        String b = second.getText() == null ? "" : second.getText().toString().trim();
        if (a.length() == 0 && b.length() == 0) {
            a = row.def1;
            b = row.def2;
        }
        String value = b.length() == 0 ? a : a + "\n" + b;
        String prev = TargetStore.get(this, row.textKey, "");
        if (!value.equals(prev)) {
            TargetStore.put(this, row.textKey, value);
        }
        try {
            PrefsBus.send(this);
        } catch (Throwable ignored) {
        }
    }

    private void restartSystemUi() {
        Toast.makeText(this, Tr.t("Перезапуск SystemUI (Интерфейс) от root…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String error = execRoot("killall com.android.systemui || am crash com.android.systemui\n");
            runOnUiThread(() -> {
                if (error != null) {
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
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
            String bin = bins[i];
            try {
                Process process = new ProcessBuilder(bin).redirectErrorStream(true).start();
                java.io.OutputStream raw = process.getOutputStream();
                raw.write(script.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                raw.write("exit\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                raw.flush();
                raw.close();
                boolean finished = process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    details.append(bin).append(Tr.t(": таймаут\n"));
                    continue;
                }
                if (process.exitValue() == 0) {
                    return null;
                }
                details.append(bin).append(Tr.t(" код ")).append(process.exitValue()).append('\n');
            } catch (Throwable t) {
                details.append(bin).append(Tr.t(": нет\n"));
            }
        }
        return Tr.t("Root не дан. Разреши «Настройки 1+» в KernelSU.\n") + details;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        return view;
    }

    private EditText field(String value, String hint) {
        boolean light = Look.light;
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setTextColor(Look.text);
        edit.setHintTextColor(Look.muted);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.field);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Look.stroke);
        edit.setBackground(bg);
        return edit;
    }

    private boolean lightTheme() {
        String mode = TargetStore.get(this, "theme_mode", "dark");
        if ("light".equals(mode)) {
            return true;
        }
        if ("system".equals(mode)) {
            int night = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            return night == android.content.res.Configuration.UI_MODE_NIGHT_NO;
        }
        return false;
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private int dp(int value) {
        return Screen.dp(this, value);
    }

    private static final class Row {
        final String title;
        final String onKey;
        final String textKey;
        final String def1;
        final String def2;
        final boolean defaultOn;

        Row(String title, String onKey, String textKey, String def1, String def2, boolean defaultOn) {
            this.title = title;
            this.onKey = onKey;
            this.textKey = textKey;
            this.def1 = def1;
            this.def2 = def2;
            this.defaultOn = defaultOn;
        }
    }
}
