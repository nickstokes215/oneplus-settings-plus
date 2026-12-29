package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Ряд каждого индикатора: сам, верх, низ или обе клетки.
 * У исключения свои шкалы сдвига и размера.
 */
public final class StatusIconsActivity extends Activity {

    private static final String[] IDS = {
            "note", "wifi", "mobile", "gps", "bt", "alarm", "plane",
            "volte", "vowifi", "mute", "nfc", "headset", "saver", "perf", "dnd", "vpn", "speed"
    };
    private static final String[] NAMES = {
            "Уведомления", "Wi-Fi", "Сотовая сеть", "GPS", "Bluetooth", "Будильник", "Авиарежим",
            "Голос HD", "VoWiFi", "Беззвучный", "NFC", "Наушники", "Экономия трафика",
            "Высокая производительность", "Не беспокоить", "VPN", "Скорость сети"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Look.apply(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Look.bg);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText("Ряды и исключения");
        title.setTextColor(Look.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Look.face);
        root.addView(title);
        TextView lead = new TextView(this);
        lead.setText("«Само» выбирает ряд и держит его. «Верх» и «Низ» — двойная полоса. «Обе» оставляет знак на всю высоту, как обычную иконку, и открывает свои шкалы.");
        lead.setTextColor(Look.body);
        lead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);
        for (int i = 0; i < IDS.length; i++) {
            root.addView(block(IDS[i], NAMES[i]));
        }
        scroll.addView(root);
        setContentView(scroll);
    }

    private LinearLayout block(String id, String name) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(10), 0, dp(6));
        TextView title = new TextView(this);
        title.setText(name);
        title.setTextColor(Look.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Look.face);
        box.addView(title);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String key = "sb_row_" + id;
        String now = TargetStore.get(this, key, "");
        row.addView(chip(key, "", "Само", now, box));
        row.addView(chip(key, "1", "Верх", now, box));
        row.addView(chip(key, "2", "Низ", now, box));
        row.addView(chip(key, "x", "Обе", now, box));
        box.addView(row);
        if ("x".equals(now)) {
            box.addView(scale("Сдвиг по горизонтали", "sb_ex_" + id + "_x", -80, 80, 0));
            box.addView(scale("Сдвиг по вертикали", "sb_ex_" + id + "_y", -40, 40, 0));
            box.addView(scale("Размер", "sb_ex_" + id + "_s", 40, 220, 100));
        }
        return box;
    }

    private Button chip(String key, String value, String label, String now, LinearLayout host) {
        boolean on = value.equals(now);
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(on ? Look.onAccent : Look.text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(on ? Look.accent : Look.chip);
        bg.setCornerRadius(dp(16));
        button.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginEnd(dp(4));
        button.setLayoutParams(lp);
        button.setOnClickListener(v -> {
            TargetStore.put(this, key, value);
            try {
                PrefsBus.send(this);
            } catch (Throwable ignored) {
            }
            recreate();
        });
        return button;
    }

    private LinearLayout scale(String title, String key, int min, int max, int fallback) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int now = fallback;
        try {
            now = Integer.parseInt(TargetStore.get(this, key, String.valueOf(fallback)));
        } catch (Throwable ignored) {
        }
        if (now < min) {
            now = min;
        }
        if (now > max) {
            now = max;
        }
        TextView label = new TextView(this);
        label.setText(title + ": " + now);
        label.setTextColor(Look.body);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        box.addView(label);
        SeekBar bar = new SeekBar(this);
        bar.setMax(Math.max(1, max - min));
        bar.setProgress(now - min);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int value = min + progress;
                label.setText(title + ": " + value);
                TargetStore.put(StatusIconsActivity.this, key, String.valueOf(value));
                try {
                    PrefsBus.send(StatusIconsActivity.this);
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        box.addView(bar);
        return box;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
