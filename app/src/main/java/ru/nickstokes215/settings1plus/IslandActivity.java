package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Свои короткие подписи капсулы. Перезапуск гасит SystemUI: остров живёт там. */
public final class IslandActivity extends Activity {

    private static final Line[] LINES = {
            new Line(Tr.t("Звонок"), "island_call_on", "island_call", Tr.t("Звонок")),
            new Line("Вибрировать", "island_vib_on", "island_vib", Tr.t("Вибрация")),
            new Line("Без звука", "island_mute_on", "island_mute", Tr.t("Тишина")),
            new Line("Низкий Зарядка", "island_bat_on", "island_bat", Tr.t("Батарея")),
            new Line("Идет Зарядка", "island_chg_on", "island_chg", Tr.t("Зарядка")),
            new Line("Рекомендуется включить режим энергосбережения.", "island_save_on", "island_save", Tr.t("Энергосбережение"))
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
        root.addView(text(Tr.t("Динамический остров"), 24, true, Look.text));
        TextView lead = text(Tr.t("Короткие слова капсулы сверху. «Низкий Зарядка» становится «Батарея», «Идет Зарядка» — «Зарядка». Для этих двух слов капсула шире примерно на две буквы вправо, а сама надпись сдвинута внутрь плашки, чтобы не обрезалась. Остальные слова не расширяют капсулу. Длинная рекомендация становится «Энергосбережение», без бегущей строки."), 14, false, Look.body);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(8), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        for (int i = 0; i < LINES.length; i++) {
            addLine(card, LINES[i], i > 0);
        }
        root.addView(card);

        Button restart = new Button(this);
        restart.setAllCaps(false);
        restart.setText(Tr.t("Перезапустить остров"));
        restart.setTextColor(Look.onAccent);
        restart.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable restartBg = new GradientDrawable();
        restartBg.setColor(Look.accent);
        restartBg.setCornerRadius(Math.round(24 * getResources().getDisplayMetrics().density));
        restart.setBackground(restartBg);
        restart.setOnClickListener(v -> restartIsland());
        LinearLayout.LayoutParams restartLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        restartLp.topMargin = dp(16);
        root.addView(restart, restartLp);
        root.addView(text(Tr.t("Кнопка гасит SystemUI (Интерфейс) и службу острова. Одного интерфейса мало: капсула часто живёт в другом процессе. В LSPosed у модуля должны стоять галочки на com.android.systemui, com.oplus.pantanal.ums, com.oplus.exsystemservice, com.oplus.metis и com.oplus.deepthinker, если такие пакеты есть в списке. Шторка на секунду пропадёт."), 13, false, Look.muted));

        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
    }

    private void addLine(LinearLayout card, Line line, boolean splitOn) {
        if (splitOn) {
        View split = new View(this);
        split.setBackgroundColor(Look.line);
        LinearLayout.LayoutParams splitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        splitLp.topMargin = dp(14);
        splitLp.bottomMargin = dp(8);
        card.addView(split, splitLp);
        }
        card.addView(text(line.system, 13, false, Look.muted));

        String stored = TargetStore.get(this, line.textKey, "");
        String shown = stored.length() == 0 ? line.fallback : stored.replace('\n', ' ');
        boolean on = !"0".equals(TargetStore.get(this, line.onKey, "1"));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(on ? Tr.t("Замена включена") : Tr.t("Замена отключена"));
        toggle.setTextColor(Look.text);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        EditText field = field(shown);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, line.onKey, checked ? "1" : "0");
            button.setText(checked ? Tr.t("Замена включена") : Tr.t("Замена отключена"));
            save(field, line);
        });
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                save(field, line);
            }
        });
        card.addView(toggle, gap());
        card.addView(field, gap());
    }

    private void save(EditText field, Line line) {
        String value = field.getText() == null ? "" : field.getText().toString().trim();
        if (value.length() == 0) {
            value = line.fallback;
        }
        String prev = TargetStore.get(this, line.textKey, "");
        if (!value.equals(prev)) {
            TargetStore.put(this, line.textKey, value);
        }
        try {
            PrefsBus.send(this);
        } catch (Throwable ignored) {
        }
    }

    private void restartIsland() {
        Toast.makeText(this, Tr.t("Перезапуск SystemUI (Интерфейс) от root…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String error = execRoot(
                    "killall com.android.systemui || am crash com.android.systemui\n"
                            + "am force-stop com.oplus.pantanal.ums || true\n"
                            + "am force-stop com.oplus.exsystemservice || true\n"
                            + "am force-stop com.oplus.metis || true\n"
                            + "am force-stop com.oplus.deepthinker || true\n");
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

    private EditText field(String value) {
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(Tr.t("Своё слово"));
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

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class Line {
        final String system;
        final String onKey;
        final String textKey;
        final String fallback;

        Line(String system, String onKey, String textKey, String fallback) {
            this.system = system;
            this.onKey = onKey;
            this.textKey = textKey;
            this.fallback = fallback;
        }
    }
}
