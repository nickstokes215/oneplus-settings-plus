package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Список установленных приложений с иконкой запуска. */
public class AppPickerActivity extends Activity {

    public static final String EXTRA_KEY = "prefKey";
    public static final String EXTRA_TITLE = "title";

    private final List<Row> all = new ArrayList<>();
    private ArrayAdapter<Row> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        Look.apply(this);
        String key = getIntent().getStringExtra(EXTRA_KEY);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (key == null) {
            finish();
            return;
        }

        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Look.bg);
        root.setPadding(pad, pad, pad, 0);

        TextView header = new TextView(this);
        header.setText(title == null ? Tr.t("Приложение") : title);
        header.setTextColor(Look.text);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        header.setPadding(0, 0, 0, dp(12));
        root.addView(header);

        EditText search = new EditText(this);
        search.setHint(Tr.t("Поиск по имени или пакету"));
        search.setHintTextColor(Look.muted);
        search.setTextColor(Look.text);
        search.setSingleLine(true);
        search.setBackgroundColor(Look.card);
        search.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        loadApps();
        adapter = new ArrayAdapter<Row>(this, android.R.layout.simple_list_item_1, new ArrayList<>(all)) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout line = new LinearLayout(AppPickerActivity.this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                line.setPadding(0, dp(10), 0, dp(10));
                line.setGravity(android.view.Gravity.CENTER_VERTICAL);

                Row row = getItem(position);
                ImageView icon = new ImageView(AppPickerActivity.this);
                int size = dp(40);
                icon.setLayoutParams(new LinearLayout.LayoutParams(size, size));
                icon.setImageDrawable(row == null ? null : row.icon);

                LinearLayout text = new LinearLayout(AppPickerActivity.this);
                text.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textLp.leftMargin = dp(12);

                TextView label = new TextView(AppPickerActivity.this);
                label.setText(row == null ? "" : row.label);
                label.setTextColor(Look.text);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);

                TextView pkg = new TextView(AppPickerActivity.this);
                pkg.setText(row == null ? "" : row.packageName);
                pkg.setTextColor(Look.muted);
                pkg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);

                text.addView(label);
                text.addView(pkg);
                line.addView(icon);
                line.addView(text, textLp);
                return line;
            }
        };

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setDividerHeight(0);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Row row = adapter.getItem(position);
            if (row == null) {
                return;
            }
            TargetStore.put(this, key, row.packageName);
            finish();
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filter(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        Screen.apply(this, root);
        setContentView(root);
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent probe = new Intent(Intent.ACTION_MAIN);
        probe.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(probe, PackageManager.MATCH_ALL);
        for (int i = 0; i < infos.size(); i++) {
            ResolveInfo info = infos.get(i);
            if (info.activityInfo == null) {
                continue;
            }
            String pkg = info.activityInfo.packageName;
            CharSequence label = info.loadLabel(pm);
            Drawable icon = null;
            try {
                icon = info.loadIcon(pm);
            } catch (Throwable ignored) {
            }
            all.add(new Row(label == null ? pkg : label.toString(), pkg, icon));
        }
        Collections.sort(all, (a, b) -> a.label.toLowerCase(new Locale("ru"))
                .compareTo(b.label.toLowerCase(new Locale("ru"))));
    }

    private void filter(String query) {
        String needle = query.trim().toLowerCase(new Locale("ru"));
        adapter.clear();
        for (int i = 0; i < all.size(); i++) {
            Row row = all.get(i);
            if (needle.length() == 0
                    || row.label.toLowerCase(new Locale("ru")).contains(needle)
                    || row.packageName.toLowerCase(Locale.US).contains(needle)) {
                adapter.add(row);
            }
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class Row {
        final String label;
        final String packageName;
        final Drawable icon;

        Row(String label, String packageName, Drawable icon) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
        }
    }
}
