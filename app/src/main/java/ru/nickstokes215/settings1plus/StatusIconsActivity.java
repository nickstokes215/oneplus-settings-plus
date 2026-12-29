package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Ряд, порядок и закрепление каждого индикатора.
 * Свои приложения добавляются снизу и ведут себя так же.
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

    private LinearLayout root;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Look.apply(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        takePicked();
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Look.bg);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("Ряды и исключения", 22, Look.text);
        root.addView(title);
        TextView lead = text("«Само» выбирает ряд. «Верх» и «Низ» — две строки. «Обе» оставляет знак на всю высоту. Стрелки меняют порядок в ряду. «Слева» фиксирует у часов и выреза, «Справа» — у края, «Центр» ставит один знак в середину, остальные в ряду сдвигаются.", 15, Look.body);
        lead.setPadding(0, dp(8), 0, dp(8));
        root.addView(lead);
        ArrayList<String> order = order();
        for (int i = 0; i < order.size(); i++) {
            root.addView(block(order.get(i), nameOf(order.get(i)), i, order.size()));
        }
        Button add = new Button(this);
        add.setText("Добавить своё приложение");
        add.setAllCaps(false);
        add.setTextColor(Look.onAccent);
        add.setBackground(chipBg(Look.accent));
        add.setOnClickListener(v -> {
            Intent intent = new Intent(this, AppPickerActivity.class);
            intent.putExtra(AppPickerActivity.EXTRA_KEY, "sb_pick_pkg");
            intent.putExtra(AppPickerActivity.EXTRA_TITLE, "Приложение в полосу");
            startActivity(intent);
        });
        root.addView(add);
        scroll.addView(root);
        Screen.apply(this, scroll);
        setContentView(scroll);
    }

    private void takePicked() {
        String picked = TargetStore.get(this, "sb_pick_pkg", "");
        if (picked == null || picked.length() == 0 || picked.indexOf('.') < 0) {
            return;
        }
        TargetStore.put(this, "sb_pick_pkg", "");
        String cur = TargetStore.get(this, "sb_extra_pkgs", "");
        if (cur == null) {
            cur = "";
        }
        if (cur.contains(picked)) {
            return;
        }
        String next = cur.length() == 0 ? picked : cur + "," + picked;
        TargetStore.put(this, "sb_extra_pkgs", next);
        String id = picked.replace('.', '_');
        String order = TargetStore.get(this, "sb_icon_order", "");
        if (order == null || order.length() == 0 || !order.contains(id)) {
            String base = order == null || order.length() == 0 ? defaultOrder() : order;
            TargetStore.put(this, "sb_icon_order", base + "," + id);
        }
        try {
            PrefsBus.send(this);
        } catch (Throwable ignored) {
        }
    }

    private LinearLayout block(String id, String name, int index, int count) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(10), 0, dp(6));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(name, 17, Look.text);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (index > 0) {
            head.addView(move(id, -1, "Выше"));
        }
        if (index < count - 1) {
            head.addView(move(id, 1, "Ниже"));
        }
        box.addView(head);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String key = "sb_row_" + id;
        String now = TargetStore.get(this, key, "");
        if (now == null) {
            now = "";
        }
        row.addView(chip(key, "", "Само", now));
        row.addView(chip(key, "1", "Верх", now));
        row.addView(chip(key, "2", "Низ", now));
        row.addView(chip(key, "x", "Обе", now));
        box.addView(row);
        LinearLayout pins = new LinearLayout(this);
        pins.setOrientation(LinearLayout.HORIZONTAL);
        pins.setPadding(0, dp(6), 0, 0);
        String pinKey = "sb_pin_" + id;
        String pin = TargetStore.get(this, pinKey, "");
        if (pin == null) {
            pin = "";
        }
        pins.addView(chip(pinKey, "", "В ряду", pin));
        pins.addView(chip(pinKey, "left", "Слева", pin));
        pins.addView(chip(pinKey, "center", "Центр", pin));
        pins.addView(chip(pinKey, "right", "Справа", pin));
        box.addView(pins);
        if ("left".equals(pin)) {
            box.addView(scale("Где слева, к часам и вырезу", "sb_fix_" + id + "_x", -180, 80, 0));
        }
        if ("x".equals(now)) {
            box.addView(scale("Сдвиг по горизонтали", "sb_ex_" + id + "_x", -120, 120, 0));
            box.addView(scale("Сдвиг по вертикали", "sb_ex_" + id + "_y", -60, 60, 0));
            box.addView(scale("Размер", "sb_ex_" + id + "_s", 40, 220, 100));
        }
        if (id.indexOf('_') > 0 && !builtin(id)) {
            Button drop = new Button(this);
            drop.setText("Убрать это приложение");
            drop.setAllCaps(false);
            drop.setTextColor(Look.text);
            drop.setBackground(chipBg(Look.chip));
            drop.setOnClickListener(v -> removeApp(id));
            box.addView(drop);
        }
        return box;
    }

    private boolean builtin(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) {
                return true;
            }
        }
        return false;
    }

    private void removeApp(String id) {
        String cur = TargetStore.get(this, "sb_extra_pkgs", "");
        StringBuilder next = new StringBuilder();
        if (cur != null) {
            String[] parts = cur.split(",");
            for (int i = 0; i < parts.length; i++) {
                String pkg = parts[i].trim();
                if (pkg.length() == 0 || pkg.replace('.', '_').equals(id)) {
                    continue;
                }
                if (next.length() > 0) {
                    next.append(',');
                }
                next.append(pkg);
            }
        }
        TargetStore.put(this, "sb_extra_pkgs", next.toString());
        TargetStore.put(this, "sb_icon_order", orderWithout(id));
        try {
            PrefsBus.send(this);
        } catch (Throwable ignored) {
        }
        recreate();
    }

    private Button move(String id, int dir, String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Look.text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        button.setBackground(chipBg(Look.chip));
        button.setOnClickListener(v -> swap(id, dir));
        return button;
    }

    private void swap(String id, int dir) {
        ArrayList<String> order = order();
        int at = order.indexOf(id);
        int to = at + dir;
        if (at < 0 || to < 0 || to >= order.size()) {
            return;
        }
        String other = order.get(to);
        order.set(to, id);
        order.set(at, other);
        StringBuilder raw = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) {
                raw.append(',');
            }
            raw.append(order.get(i));
        }
        TargetStore.put(this, "sb_icon_order", raw.toString());
        try {
            PrefsBus.send(this);
        } catch (Throwable ignored) {
        }
        recreate();
    }

    private ArrayList<String> order() {
        String raw = TargetStore.get(this, "sb_icon_order", "");
        ArrayList<String> list = new ArrayList<String>();
        if (raw != null && raw.length() > 0) {
            String[] parts = raw.split(",");
            for (int i = 0; i < parts.length; i++) {
                String id = parts[i].trim();
                if (id.length() > 0 && !list.contains(id)) {
                    list.add(id);
                }
            }
        }
        for (int i = 0; i < IDS.length; i++) {
            if (!list.contains(IDS[i])) {
                list.add(IDS[i]);
            }
        }
        String extra = TargetStore.get(this, "sb_extra_pkgs", "");
        if (extra != null && extra.length() > 0) {
            String[] parts = extra.split(",");
            for (int i = 0; i < parts.length; i++) {
                String pkg = parts[i].trim();
                if (pkg.length() == 0) {
                    continue;
                }
                String id = pkg.replace('.', '_');
                if (!list.contains(id)) {
                    list.add(id);
                }
            }
        }
        return list;
    }

    private String orderWithout(String id) {
        ArrayList<String> list = order();
        list.remove(id);
        StringBuilder raw = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                raw.append(',');
            }
            raw.append(list.get(i));
        }
        return raw.toString();
    }

    private String defaultOrder() {
        StringBuilder raw = new StringBuilder();
        for (int i = 0; i < IDS.length; i++) {
            if (i > 0) {
                raw.append(',');
            }
            raw.append(IDS[i]);
        }
        return raw.toString();
    }

    private String nameOf(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) {
                return NAMES[i];
            }
        }
        return id.replace('_', '.');
    }

    private Button chip(String key, String value, String label, String now) {
        boolean on = value.equals(now);
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(on ? Look.onAccent : Look.text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        button.setBackground(chipBg(on ? Look.accent : Look.chip));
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
        TextView label = text(title + ": " + now, 14, Look.body);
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

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTypeface(Look.face);
        return view;
    }

    private GradientDrawable chipBg(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(16));
        return bg;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
