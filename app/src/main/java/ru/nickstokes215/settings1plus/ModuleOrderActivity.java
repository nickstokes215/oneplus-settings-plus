package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Отдельный экран: порядок разделов самого модуля. */
public final class ModuleOrderActivity extends Activity {

    private static final String KEY = "module_card_order";
    private static final String[] IDS = {
            "airplane", "system", "icons", "backup", "qs", "island", "pct", "sticky", "actions", "theme", "launcher"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Look.apply(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Look.bg);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("Порядок разделов", 26, true, Look.text);
        root.addView(title);
        TextView lead = text("Любой уже существующий раздел модуля. Выше поднимает, Ниже опускает. Перезапуск и титры остаются на своих местах.", 15, false, Look.body);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);

        java.util.ArrayList<String> order = order();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(22));
        card.setBackground(bg);
        for (int i = 0; i < order.size(); i++) {
            final String id = order.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = text(nameOf(id), 16, false, Look.text);
            name.setPadding(0, dp(8), dp(8), dp(8));
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button up = chip("Выше");
            Button down = chip("Ниже");
            up.setEnabled(i > 0);
            down.setEnabled(i < order.size() - 1);
            up.setOnClickListener(v -> move(id, -1));
            down.setOnClickListener(v -> move(id, 1));
            row.addView(up);
            LinearLayout.LayoutParams downLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            downLp.leftMargin = dp(8);
            row.addView(down, downLp);
            card.addView(row);
        }
        root.addView(card);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
    }

    private void move(String id, int dir) {
        java.util.ArrayList<String> order = order();
        int at = order.indexOf(id);
        int to = at + dir;
        if (at < 0 || to < 0 || to >= order.size()) {
            return;
        }
        order.remove(at);
        order.add(to, id);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(order.get(i));
        }
        TargetStore.put(this, KEY, sb.toString());
        recreate();
    }

    private java.util.ArrayList<String> order() {
        java.util.ArrayList<String> order = new java.util.ArrayList<String>();
        String raw = TargetStore.get(this, KEY, "");
        if (raw.length() > 0) {
            String[] parts = raw.split(",");
            for (int i = 0; i < parts.length; i++) {
                String id = parts[i].trim();
                if (known(id) && !order.contains(id)) {
                    order.add(id);
                }
            }
        }
        for (int i = 0; i < IDS.length; i++) {
            if (!order.contains(IDS[i])) {
                order.add(IDS[i]);
            }
        }
        return order;
    }

    private boolean known(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) {
                return true;
            }
        }
        return false;
    }

    private String nameOf(String id) {
        if ("airplane".equals(id)) return "Подтверждение и Wi-Fi";
        if ("system".equals(id)) return "Системные настройки";
        if ("icons".equals(id)) return "Пакет значков";
        if ("backup".equals(id)) return "Резервная копия";
        if ("qs".equals(id)) return "Названия быстрых настроек";
        if ("island".equals(id)) return "Капсула";
        if ("pct".equals(id)) return "Проценты шкал";
        if ("sticky".equals(id)) return "Не смахивать";
        if ("actions".equals(id)) return "Кнопки уведомлений";
        if ("theme".equals(id)) return "Тема";
        if ("launcher".equals(id)) return "Иконка в лаунчере";
        return id;
    }

    private Button chip(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Look.text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        button.setMinWidth(dp(88));
        button.setMinimumHeight(dp(36));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.chip);
        bg.setCornerRadius(dp(18));
        button.setBackground(bg);
        return button;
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
}
