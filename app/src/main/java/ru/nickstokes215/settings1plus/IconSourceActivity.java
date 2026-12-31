package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Значок из установленного приложения или из иконопака. */
public final class IconSourceActivity extends Activity {

    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_ICON = "icon";

    private LinearLayout host;
    private final ArrayList<Pack> packs = new ArrayList<Pack>();
    private final ArrayList<String> drawables = new ArrayList<String>();
    private String packPkg = "";
    private Resources packRes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        Look.apply(this);
        String mode = getIntent().getStringExtra(EXTRA_MODE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        int pad = dp(16);
        scroll.setPadding(pad, pad, pad, pad);
        scroll.setBackgroundColor(Look.bg);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        boolean apps = !"packs".equals(mode);
        root.addView(text(apps ? Tr.t("Значок приложения") : Tr.t("Иконопак"), 22, true, Look.text));
        EditText search = new EditText(this);
        search.setHint(apps ? Tr.t("Поиск") : Tr.t("Имя значка"));
        search.setSingleLine(true);
        search.setTextColor(Look.text);
        search.setHintTextColor(Look.muted);
        search.setBackgroundColor(Look.card);
        search.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.topMargin = dp(12);
        searchLp.bottomMargin = dp(12);
        root.addView(search, searchLp);
        host = new LinearLayout(this);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
        if (apps) {
            showApps("");
            search.addTextChangedListener(watch(s -> showApps(s)));
        } else {
            loadPacks();
            if (packs.size() == 0) {
                host.addView(text(Tr.t("Установленных иконопаков не найдено."), 15, false, Look.body));
            } else {
                showPacks("");
                search.addTextChangedListener(watch(s -> {
                    if (packPkg.length() == 0) {
                        showPacks(s);
                    } else {
                        showDrawables(s);
                    }
                }));
            }
        }
    }

    private void showApps(String query) {
        host.removeAllViews();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        PackageManager pm = getPackageManager();
        Intent probe = new Intent(Intent.ACTION_MAIN);
        probe.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(probe, PackageManager.MATCH_ALL);
        Collections.sort(infos, (a, b) -> String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm))));
        int shown = 0;
        for (int i = 0; i < infos.size() && shown < 250; i++) {
            ResolveInfo info = infos.get(i);
            String label = String.valueOf(info.loadLabel(pm));
            String pkg = info.activityInfo == null ? "" : info.activityInfo.packageName;
            if (needle.length() > 0 && !label.toLowerCase(Locale.ROOT).contains(needle)
                    && !pkg.toLowerCase(Locale.ROOT).contains(needle)) {
                continue;
            }
            LinearLayout row = row();
            ImageView icon = iconView();
            try {
                icon.setImageDrawable(info.loadIcon(pm));
            } catch (Throwable ignored) {
            }
            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            text.addView(text(label, 16, true, Look.text));
            text.addView(text(pkg, 12, false, Look.muted));
            row.addView(icon);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> finishWith(IconEncode.fromDrawable(info.loadIcon(pm))));
            host.addView(row);
            shown++;
        }
    }

    private void loadPacks() {
        packs.clear();
        LinkedHashSet<String> seen = new LinkedHashSet<String>();
        PackageManager pm = getPackageManager();
        String[] actions = {
                "com.novalauncher.THEME",
                "org.adw.launcher.THEMES",
                "com.gau.go.launcherex.theme"
        };
        for (int i = 0; i < actions.length; i++) {
            addPacks(pm, pm.queryIntentActivities(new Intent(actions[i]), 0), seen);
        }
        String[] categories = {
                "com.fede.launcher.THEME_ICONPACK",
                "com.anddoes.launcher.THEME",
                "com.teslacoilsw.launcher.THEME"
        };
        for (int i = 0; i < categories.length; i++) {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(categories[i]);
            addPacks(pm, pm.queryIntentActivities(intent, 0), seen);
        }
    }

    private void addPacks(PackageManager pm, List<ResolveInfo> infos, LinkedHashSet<String> seen) {
        if (infos == null) {
            return;
        }
        for (int i = 0; i < infos.size(); i++) {
            ResolveInfo info = infos.get(i);
            if (info.activityInfo == null) {
                continue;
            }
            String pkg = info.activityInfo.packageName;
            if (!seen.add(pkg)) {
                continue;
            }
            Pack pack = new Pack();
            pack.pkg = pkg;
            pack.label = String.valueOf(info.loadLabel(pm));
            try {
                pack.icon = info.loadIcon(pm);
            } catch (Throwable ignored) {
            }
            packs.add(pack);
        }
    }

    private void showPacks(String query) {
        packPkg = "";
        host.removeAllViews();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < packs.size(); i++) {
            Pack pack = packs.get(i);
            if (needle.length() > 0 && !pack.label.toLowerCase(Locale.ROOT).contains(needle)
                    && !pack.pkg.toLowerCase(Locale.ROOT).contains(needle)) {
                continue;
            }
            LinearLayout row = row();
            ImageView icon = iconView();
            icon.setImageDrawable(pack.icon);
            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            text.addView(text(pack.label, 16, true, Look.text));
            text.addView(text(pack.pkg, 12, false, Look.muted));
            row.addView(icon);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> openPack(pack.pkg));
            host.addView(row);
        }
    }

    private void openPack(String pkg) {
        packPkg = pkg;
        drawables.clear();
        try {
            packRes = getPackageManager().getResourcesForApplication(pkg);
            LinkedHashSet<String> names = new LinkedHashSet<String>();
            readAssets(names);
            readXml(names);
            drawables.addAll(names);
        } catch (Throwable ignored) {
        }
        if (drawables.size() == 0) {
            host.removeAllViews();
            host.addView(text(Tr.t("В этом пакете нет списка значков."), 15, false, Look.body));
            return;
        }
        showDrawables("");
    }

    private void readAssets(LinkedHashSet<String> names) {
        InputStream in = null;
        try {
            in = packRes.getAssets().open("appfilter.xml");
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(in, "utf-8");
            pull(parser, names);
        } catch (Throwable ignored) {
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void readXml(LinkedHashSet<String> names) {
        int id = packRes.getIdentifier("appfilter", "xml", packPkg);
        if (id == 0) {
            return;
        }
        XmlResourceParser parser = null;
        try {
            parser = packRes.getXml(id);
            pull(parser, names);
        } catch (Throwable ignored) {
        } finally {
            if (parser != null) {
                parser.close();
            }
        }
    }

    private void pull(XmlPullParser parser, LinkedHashSet<String> names) throws Exception {
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT && names.size() < 480) {
            if (event != XmlPullParser.START_TAG) {
                continue;
            }
            String drawable = parser.getAttributeValue(null, "drawable");
            if (drawable == null || drawable.length() == 0) {
                continue;
            }
            if (drawable.startsWith("@drawable/")) {
                drawable = drawable.substring("@drawable/".length());
            }
            if (drawable.startsWith("@mipmap/")) {
                drawable = drawable.substring("@mipmap/".length());
            }
            if (drawable.indexOf('/') < 0 && drawable.indexOf(':') < 0) {
                names.add(drawable);
            }
        }
    }

    private void showDrawables(String query) {
        host.removeAllViews();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        LinearLayout line = null;
        int cell = 0;
        int shown = 0;
        for (int i = 0; i < drawables.size() && shown < 240; i++) {
            String name = drawables.get(i);
            if (needle.length() > 0 && !name.toLowerCase(Locale.ROOT).contains(needle)) {
                continue;
            }
            if (cell % 4 == 0) {
                line = new LinearLayout(this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                host.addView(line);
            }
            ImageView icon = iconView();
            int id = packRes.getIdentifier(name, "drawable", packPkg);
            if (id == 0) {
                id = packRes.getIdentifier(name, "mipmap", packPkg);
            }
            if (id != 0) {
                try {
                    icon.setImageDrawable(packRes.getDrawable(id, null));
                } catch (Throwable ignored) {
                }
            }
            final int found = id;
            icon.setOnClickListener(v -> {
                if (found == 0) {
                    return;
                }
                try {
                    finishWith(IconEncode.fromDrawable(packRes.getDrawable(found, null)));
                } catch (Throwable ignored) {
                    finishWith(null);
                }
            });
            line.addView(icon);
            cell++;
            shown++;
        }
    }

    private void finishWith(String encoded) {
        if (encoded == null || encoded.length() == 0 || encoded.length() > 60000) {
            android.widget.Toast.makeText(this, Tr.t("Картинка не подошла"), android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        Intent data = new Intent();
        data.putExtra(EXTRA_ICON, encoded);
        setResult(RESULT_OK, data);
        finish();
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        return row;
    }

    private ImageView iconView() {
        ImageView icon = new ImageView(this);
        int size = dp(48);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.rightMargin = dp(12);
        icon.setLayoutParams(lp);
        return icon;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        return view;
    }

    private android.text.TextWatcher watch(java.util.function.Consumer<String> consumer) {
        return new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                consumer.accept(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        };
    }

    private int dp(int value) {
        return Screen.dp(this, value);
    }

    private static final class Pack {
        String pkg;
        String label;
        Drawable icon;
    }
}
