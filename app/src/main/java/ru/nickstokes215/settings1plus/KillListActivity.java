package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** Белый список: эти пакеты удержание «Назад» не закрывает. */
public final class KillListActivity extends Activity {

    private final ArrayList<Row> all = new ArrayList<Row>();
    private final HashSet<String> selected = new HashSet<String>();
    private ListView list;
    private RowAdapter adapter;
    private EditText search;
    private boolean showSystem;
    private TextView count;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        Look.apply(this);
        readSelected();
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Look.bg);
        root.setPadding(pad, pad, pad, 0);

        TextView header = new TextView(this);
        header.setText(Tr.t("Белый список"));
        header.setTextColor(Look.text);
        header.setTypeface(Look.face);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        root.addView(header);

        TextView lead = new TextView(this);
        lead.setText(Tr.t("Отмеченные приложения не закрываются удержанием «Назад». Тост для них не показывается. Список пишется сразу."));
        lead.setTextColor(Look.body);
        lead.setTypeface(Look.face);
        lead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        lead.setPadding(0, dp(8), 0, dp(8));
        root.addView(lead);

        search = new EditText(this);
        search.setHint(Tr.t("Поиск по названию или пакету"));
        search.setHintTextColor(Look.muted);
        search.setTextColor(Look.text);
        search.setTypeface(Look.face);
        search.setSingleLine(true);
        search.setBackgroundColor(Look.card);
        search.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        showSystem = false;
        Switch system = new Switch(this);
        system.setText(Tr.t("Показывать системные приложения"));
        system.setChecked(false);
        system.setTextColor(Look.text);
        system.setTypeface(Look.face);
        system.setPadding(0, dp(12), 0, dp(4));
        system.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean checked) {
                showSystem = checked;
                rebuild();
            }
        });
        root.addView(system);

        count = new TextView(this);
        count.setTextColor(Look.muted);
        count.setTypeface(Look.face);
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        count.setPadding(0, dp(4), 0, dp(4));
        root.addView(count);

        adapter = new RowAdapter();
        list = new ListView(this);
        list.setAdapter(adapter);
        list.setDividerHeight(0);
        list.setCacheColorHint(0);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Screen.apply(this, root);
        setContentView(root);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int c, int a) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int c) {
                rebuild();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        paintCount();
        load();
    }

    private void readSelected() {
        selected.clear();
        String raw = TargetStore.get(this, KillBack.KEY_PKGS, "");
        if (raw.length() == 0) {
            return;
        }
        String[] parts = raw.split("[,;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            String pkg = parts[i].trim();
            if (pkg.length() > 0) {
                selected.add(pkg);
            }
        }
    }

    private void load() {
        final PackageManager pm = getPackageManager();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<Row> rows = new ArrayList<Row>();
                try {
                    List<ApplicationInfo> infos = pm.getInstalledApplications(PackageManager.MATCH_ALL);
                    for (int i = 0; i < infos.size(); i++) {
                        ApplicationInfo info = infos.get(i);
                        if (info == null || info.packageName == null) {
                            continue;
                        }
                        CharSequence label = info.packageName;
                        try {
                            label = pm.getApplicationLabel(info);
                        } catch (Throwable ignored) {
                        }
                        boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                        rows.add(new Row(label == null ? info.packageName : label.toString(), info.packageName, system));
                    }
                } catch (Throwable ignored) {
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            return;
                        }
                        all.clear();
                        all.addAll(rows);
                        rebuild();
                    }
                });
            }
        }, "kill-list").start();
    }

    private void rebuild() {
        String needle = search.getText() == null ? "" : search.getText().toString().trim().toLowerCase(new Locale("ru"));
        final ArrayList<Row> shown = new ArrayList<Row>();
        for (int i = 0; i < all.size(); i++) {
            Row row = all.get(i);
            boolean picked = selected.contains(row.pkg);
            if (!showSystem && row.system && !picked) {
                continue;
            }
            if (needle.length() > 0
                    && !row.label.toLowerCase(new Locale("ru")).contains(needle)
                    && !row.pkg.toLowerCase(Locale.US).contains(needle)) {
                continue;
            }
            shown.add(row);
        }
        Collections.sort(shown, new Comparator<Row>() {
            @Override
            public int compare(Row a, Row b) {
                boolean pa = selected.contains(a.pkg);
                boolean pb = selected.contains(b.pkg);
                if (pa != pb) {
                    return pa ? -1 : 1;
                }
                return a.label.toLowerCase(new Locale("ru")).compareTo(b.label.toLowerCase(new Locale("ru")));
            }
        });
        adapter.set(shown);
        paintCount();
    }

    private void paintCount() {
        count.setText(Tr.t("Выбрано: ") + selected.size());
    }

    private void toggle(String pkg, boolean on) {
        if (on) {
            selected.add(pkg);
        } else {
            selected.remove(pkg);
        }
        StringBuilder sb = new StringBuilder();
        for (String item : selected) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(item);
        }
        TargetStore.put(this, KillBack.KEY_PKGS, sb.toString());
        try {
            PrefsBus.send(this);
        } catch (Throwable ignored) {
        }
        paintCount();
        rebuild();
    }

    private int dp(int value) {
        return Screen.dp(this, value);
    }

    private final class RowAdapter extends android.widget.BaseAdapter {
        private final ArrayList<Row> rows = new ArrayList<Row>();

        void set(ArrayList<Row> next) {
            rows.clear();
            rows.addAll(next);
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Row getItem(int position) {
            return rows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convert, ViewGroup parent) {
            final Row row = getItem(position);
            LinearLayout line = new LinearLayout(KillListActivity.this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(android.view.Gravity.CENTER_VERTICAL);
            line.setPadding(0, dp(8), 0, dp(8));

            ImageView icon = new ImageView(KillListActivity.this);
            int size = dp(40);
            icon.setLayoutParams(new LinearLayout.LayoutParams(size, size));
            Drawable drawable = null;
            try {
                drawable = getPackageManager().getApplicationIcon(row.pkg);
            } catch (Throwable ignored) {
            }
            icon.setImageDrawable(drawable);

            LinearLayout text = new LinearLayout(KillListActivity.this);
            text.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            textLp.leftMargin = dp(12);
            TextView label = new TextView(KillListActivity.this);
            label.setText(row.label);
            label.setTextColor(Look.text);
            label.setTypeface(Look.face);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            TextView pkg = new TextView(KillListActivity.this);
            pkg.setText(row.pkg);
            pkg.setTextColor(Look.muted);
            pkg.setTypeface(Look.face);
            pkg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            text.addView(label);
            text.addView(pkg);

            final CheckBox box = new CheckBox(KillListActivity.this);
            box.setChecked(selected.contains(row.pkg));
            box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton button, boolean checked) {
                    if (checked == selected.contains(row.pkg)) {
                        return;
                    }
                    toggle(row.pkg, checked);
                }
            });
            line.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    box.setChecked(!box.isChecked());
                }
            });
            line.addView(icon);
            line.addView(text, textLp);
            line.addView(box);
            return line;
        }
    }

    private static final class Row {
        final String label;
        final String pkg;
        final boolean system;

        Row(String label, String pkg, boolean system) {
            this.label = label;
            this.pkg = pkg;
            this.system = system;
        }
    }
}
