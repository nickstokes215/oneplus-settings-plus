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
            new Row("NFC", "qs_name_nfc_on", "qs_name_nfc", "NFC", "", false),
            new Row("Фонарик", "qs_name_torch_on", "qs_name_torch", "Фонарик", "", false),
            new Row("Авиарежим", "qs_name_air_on", "qs_name_air", "Авиарежим", "", false),
            new Row("Не беспокоить", "qs_name_dnd_on", "qs_name_dnd", "Не беспокоить", "", false),
            new Row("Энергосбережение", "qs_name_save_on", "qs_name_save", "Энергосбережение", "", false),
            new Row("Снимок экрана", "qs_name_shot_on", "qs_name_shot", "Снимок экрана", "", false),
            new Row("Трансляция экрана", "qs_name_cast_on", "qs_name_cast", "Трансляция экрана", "", false),
            new Row("Запрет сна", "qs_name_sleep_on", "qs_name_sleep", "Запрет сна", "", false),
            new Row("Блокировка экрана", "qs_name_lock_on", "qs_name_lock", "Блокировка экрана", "", false),
            new Row("Связь с Windows", "qs_name_win_on", "qs_name_win", "Связь с Windows", "", false),
            new Row("AdGuard VPN", "qs_name_adg_on", "qs_name_adg", "AdGuard VPN", "", false),
            new Row("AdAway", "qs_name_adw_on", "qs_name_adw", "AdAway", "", false),
            new Row("Happ", "qs_name_happ_on", "qs_name_happ", "Happ", "", false),
            new Row("CF.lumen", "qs_name_cfl_on", "qs_name_cfl", "CF.lumen", "", false),
            new Row("Экран", "qs_name_screen_on", "qs_name_screen", "Экран", "", false),
            new Row("Wi-Fi", "qs_name_wifi_on", "qs_name_wifi", "Wi-Fi", "", false),
            new Row("Bluetooth", "qs_name_bt_on", "qs_name_bt", "Bluetooth", "", false),
            new Row("Батарея", "qs_name_bat_on", "qs_name_bat", "Батарея", "", false)
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        int pad = dp(20);
        scroll.setPadding(pad, pad, pad, pad);
        scroll.setBackgroundColor(0xFF101114);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("Названия быстрых настроек", 24, true, 0xFFF4F6F8);
        root.addView(title);
        TextView lead = text("Первая строка и вторая. Пустая вторая — подпись в одну строку. Пока замена выключена, плитка остаётся системной. Стрелки у пунктов не трогаются.", 14, false, 0xFFC5CBD4);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1A1D22);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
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
        toggle.setTextColor(0xFFF4F6F8);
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
            Intent intent = new Intent(QsLabels.REFRESH);
            intent.setPackage("com.android.systemui");
            sendBroadcast(intent);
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
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setTextColor(0xFFF4F6F8);
        edit.setHintTextColor(0xFF7E8694);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF121418);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), 0xFF3A3E46);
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
