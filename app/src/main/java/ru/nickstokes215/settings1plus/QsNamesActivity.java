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

/**
 * Список подписей плиток шторки. Дерево SystemUI отсюда не трогается.
 */
public final class QsNamesActivity extends Activity {

    private static final Row[] ROWS = {
            new Row("Автоповорот", "qs_name_auto_on", "qs_name_auto", "Авто-", "поворот", true),
            new Row("Персональная точка доступа", "qs_name_hot_on", "qs_name_hot", "Точка", "доступа", true),
            new Row("Местоположение", "qs_name_gps_on", "qs_name_gps", "GPS", "", true),
            new Row("Запись экрана", "qs_name_rec_on", "qs_name_rec", "Запись", "экрана", true),
            new Row("X-plore WiFi", "qs_name_xpl_on", "qs_name_xpl", "X-Plore", "Wi-Fi", true),
            new Row("Энергосбережение", "qs_name_save_on", "qs_name_save", "Энерго-", "сбережение", true)
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        int pad = dp(20);
        scroll.setPadding(pad, pad, pad, pad);
        boolean light = lightTheme();
        int bg = light ? 0xFFF6F7F9 : 0xFF101114;
        int title = light ? 0xFF101114 : 0xFFF4F6F8;
        int body = light ? 0xFF3A4150 : 0xFFC5CBD4;
        int cardBg = light ? 0xFFFFFFFF : 0xFF1A1D22;
        scroll.setBackgroundColor(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = text("Названия быстрых настроек", 24, true, title);
        root.addView(titleView);
        TextView lead = text("Первая строка и вторая. Пустая вторая — подпись в одну строку. Пока замена выключена, плитка остаётся системной. Стрелки у пунктов не трогаются.", 14, false, body);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bgDrawable = new GradientDrawable();
        bgDrawable.setColor(cardBg);
        bgDrawable.setCornerRadius(dp(16));
        card.setBackground(bgDrawable);
        for (int i = 0; i < ROWS.length; i++) {
            addRow(card, ROWS[i]);
        }
        root.addView(card);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
    }

    private void addRow(LinearLayout card, Row row) {
        View split = new View(this);
        split.setBackgroundColor(0xFF343A44);
        LinearLayout.LayoutParams splitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        splitLp.topMargin = dp(14);
        splitLp.bottomMargin = dp(8);
        card.addView(split, splitLp);
        card.addView(text(row.title, 13, false, 0xFF8E96A3));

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
        toggle.setText(on ? "Замена включена" : "Замена выключена");
        toggle.setTextColor(lightTheme() ? 0xFF101114 : 0xFFF4F6F8);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        EditText first = field(line1, "Первая строка");
        EditText second = field(line2, "Вторая строка");
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, row.onKey, checked ? "1" : "0");
            button.setText(checked ? "Замена включена" : "Замена выключена");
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

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        return view;
    }

    private EditText field(String value, String hint) {
        boolean light = lightTheme();
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setTextColor(light ? 0xFF101114 : 0xFFF4F6F8);
        edit.setHintTextColor(0xFF7E8694);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(light ? 0xFFF0F2F5 : 0xFF121418);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), light ? 0xFFD0D5DE : 0xFF3A3E46);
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
