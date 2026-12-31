package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.graphics.Typeface;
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

/**
 * Белый список уведомлений, которые нельзя смахнуть.
 * Список «сейчас в шторке» пишет SystemUI в настройки модуля.
 */
public final class StickyActivity extends Activity {

    private static final char SEP = '\u001f';

    private LinearLayout root;
    private EditText packageField;
    private EditText titleField;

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
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Look.apply(this);
        paint();
    }

    private void paint() {
        root.removeAllViews();
        root.addView(text(Tr.t("Не смахивать"), 24, true, Look.text));
        TextView lead = text(Tr.t("Выбранное уведомление нельзя смахнуть, в том числе закреплённое. Пока отключено, шторка как была. Открой шторку и вернись сюда: список ниже — то, что модуль увидел."), 14, false, Look.body);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);

        LinearLayout card = card();
        boolean on = !"0".equals(TargetStore.get(this, StickyGuard.KEY_ON, "0"));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(on ? Tr.t("Защита включена") : Tr.t("Защита отключена"));
        toggle.setTextColor(Look.text);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, StickyGuard.KEY_ON, checked ? "1" : "0");
            button.setText(checked ? Tr.t("Защита включена") : Tr.t("Защита отключена"));
            PrefsBus.send(this);
        });
        card.addView(toggle);

        card.addView(caption(Tr.t("Пакет, вручную")));
        packageField = field("", "com.example.app");
        card.addView(packageField, gap());
        card.addView(caption(Tr.t("Заголовок, можно пустым")));
        titleField = field("", "пусто — все уведомления пакета");
        card.addView(titleField, gap());
        Button add = button(Tr.t("Добавить в список"), Look.onAccent, Look.accent);
        add.setOnClickListener(v -> addManual());
        card.addView(add, gap());
        root.addView(card, gap());

        root.addView(section("Защищены"));
        String raw = TargetStore.get(this, StickyGuard.KEY_LIST, "");
        String[] saved = raw.length() == 0 ? new String[0] : raw.split("\n");
        int shown = 0;
        for (int i = 0; i < saved.length; i++) {
            final String line = saved[i].trim();
            if (line.length() == 0) {
                continue;
            }
            shown++;
            String[] p = line.split(String.valueOf(SEP), -1);
            String pkg = p.length > 0 ? p[0] : "";
            String title = p.length > 2 ? p[2] : "";
            String caption = title.length() == 0 ? Tr.t("все уведомления") : title;
            LinearLayout row = card();
            row.addView(text(caption, 16, true, Look.text));
            row.addView(text(pkg, 13, false, Look.body));
            Button drop = button(Tr.t("Убрать защиту"), Look.text, Look.chip);
            drop.setOnClickListener(v -> remove(line));
            row.addView(drop, gap());
            root.addView(row, gap());
        }
        if (shown == 0) {
            root.addView(text(Tr.t("Пока пусто."), 14, false, Look.muted), gap());
        }

        root.addView(section("Сейчас в шторке"));
        String seenRaw = TargetStore.get(this, StickyGuard.KEY_SEEN, "");
        String[] seen = seenRaw.length() == 0 ? new String[0] : seenRaw.split("\n");
        int live = 0;
        for (int i = 0; i < seen.length; i++) {
            final String line = seen[i].trim();
            if (line.length() == 0) {
                continue;
            }
            String[] p = line.split(String.valueOf(SEP), -1);
            if (p.length < 3 || p[0].length() == 0) {
                continue;
            }
            live++;
            final String pkg = p[0];
            final String channel = p[1];
            final String title = p[2];
            String app = p.length > 3 && p[3].length() > 0 ? p[3] : pkg;
            String head = title.length() == 0 ? app : title;
            LinearLayout row = card();
            row.addView(text(head, 16, true, Look.text));
            row.addView(text(app + "\n" + pkg, 13, false, Look.body));
            boolean has = contains(key(pkg, channel, title));
            Button protect = button(has ? Tr.t("Уже в списке") : Tr.t("Защитить"), Look.onAccent, has ? Look.chip : Look.accent);
            protect.setEnabled(!has);
            protect.setOnClickListener(v -> add(pkg, channel, title));
            row.addView(protect, gap());
            root.addView(row, gap());
        }
        if (live == 0) {
            root.addView(text(Tr.t("Пока ничего не видно. Открой шторку и вернись на этот экран."), 14, false, Look.muted), gap());
        }
    }

    private void addManual() {
        String pkg = packageField.getText() == null ? "" : packageField.getText().toString().trim();
        String title = titleField.getText() == null ? "" : StickyGuard.clean(titleField.getText().toString());
        if (pkg.length() == 0 || pkg.indexOf('.') < 0 || pkg.indexOf(' ') >= 0 || pkg.length() > 120) {
            return;
        }
        add(pkg, "", title);
    }

    private void add(String pkg, String channel, String title) {
        String line = key(pkg, channel == null ? "" : channel, title == null ? "" : title);
        if (contains(line)) {
            return;
        }
        String raw = TargetStore.get(this, StickyGuard.KEY_LIST, "");
        String next = raw.length() == 0 ? line : raw + "\n" + line;
        TargetStore.put(this, StickyGuard.KEY_LIST, next);
        PrefsBus.send(this);
        paint();
    }

    private void remove(String line) {
        String raw = TargetStore.get(this, StickyGuard.KEY_LIST, "");
        String[] saved = raw.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < saved.length; i++) {
            String item = saved[i].trim();
            if (item.length() == 0 || item.equals(line)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(item);
        }
        if (sb.length() == 0) {
            TargetStore.put(this, StickyGuard.KEY_LIST, "");
        } else {
            TargetStore.put(this, StickyGuard.KEY_LIST, sb.toString());
        }
        PrefsBus.send(this);
        paint();
    }

    private boolean contains(String line) {
        String raw = TargetStore.get(this, StickyGuard.KEY_LIST, "");
        String[] saved = raw.split("\n");
        for (int i = 0; i < saved.length; i++) {
            if (line.equals(saved[i].trim())) {
                return true;
            }
        }
        return false;
    }

    private static String key(String pkg, String channel, String title) {
        return pkg + SEP + (channel == null ? "" : channel) + SEP + (title == null ? "" : title);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        return card;
    }

    private TextView section(String value) {
        TextView view = text(value, 13, true, Look.muted);
        view.setPadding(dp(4), dp(16), 0, dp(4));
        return view;
    }

    private TextView caption(String value) {
        TextView view = text(value, 13, false, Look.muted);
        view.setPadding(0, dp(12), 0, 0);
        return view;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(Tr.t(value));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        return view;
    }

    private EditText field(String value, String hint) {
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(Tr.t(hint));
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

    private Button button(String label, int text, int fill) {
        Button button = new Button(this);
        button.setText(Tr.t(label));
        button.setAllCaps(false);
        button.setTextColor(text);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(24));
        button.setBackground(bg);
        return button;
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
}
