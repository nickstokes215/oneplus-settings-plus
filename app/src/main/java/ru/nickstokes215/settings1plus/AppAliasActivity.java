package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;

/** Имя и значок приложения для системы, не только для рабочего стола. */
public final class AppAliasActivity extends Activity {

    private static final int PICK_ICON = 42;
    private final ArrayList<AppAlias.Row> rows = new ArrayList<AppAlias.Row>();
    private LinearLayout host;
    private int iconAt = -1;
    private boolean filling;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Look.apply(this);
        rows.addAll(AppAlias.parseRows(TargetStore.get(this, AppAlias.KEY, "")));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        int pad = dp(20);
        scroll.setPadding(pad, pad, pad, pad);
        scroll.setBackgroundColor(Look.bg);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(text("Имена и значки", 24, true, Look.text));
        TextView lead = text("Имя подменяется в Настройках, боковой панели, недавних и на рабочем столе лаунчера. Лаунчер больше не оставляют с его собственной подписью, если она совпадает с настоящим именем. После обновления смахни Настройки и нажми «Лаунчер» внизу модуля. Чтобы имя дошло до всех остальных программ, один раз перезагрузи телефон.", 14, false, Look.body);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);
        host = new LinearLayout(this);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);
        Button add = button("Добавить приложение", Look.onAccent, Look.accent);
        add.setOnClickListener(v -> {
            Intent intent = new Intent(this, AppPickerActivity.class);
            intent.putExtra(AppPickerActivity.EXTRA_KEY, "alias_pick");
            intent.putExtra(AppPickerActivity.EXTRA_TITLE, "Приложение");
            startActivity(intent);
        });
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addLp.topMargin = dp(12);
        root.addView(add, addLp);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
        refill();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String pkg = TargetStore.get(this, "alias_pick", "");
        if (pkg.length() == 0) {
            return;
        }
        TargetStore.clear(this, "alias_pick");
        for (int i = 0; i < rows.size(); i++) {
            if (pkg.equals(rows.get(i).pkg)) {
                return;
            }
        }
        AppAlias.Row row = new AppAlias.Row();
        row.pkg = pkg;
        row.original = realName(pkg);
        row.name = row.original;
        rows.add(row);
        persist();
        refill();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_ICON || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (iconAt < 0 || iconAt >= rows.size()) {
            return;
        }
        String encoded = encode(data.getData());
        if (encoded == null) {
            android.widget.Toast.makeText(this, "Картинка не подошла", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (encoded.length() > 60000) {
            android.widget.Toast.makeText(this, "Картинка слишком большая", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        rows.get(iconAt).icon = encoded;
        persist();
        refill();
    }

    private void refill() {
        filling = true;
        host.removeAllViews();
        for (int i = 0; i < rows.size(); i++) {
            addRow(i);
        }
        filling = false;
    }

    private void addRow(int index) {
        AppAlias.Row row = rows.get(index);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(12);
        card.addView(text(row.original.length() == 0 ? row.pkg : row.original, 16, true, Look.text));
        card.addView(text(row.pkg, 12, false, Look.muted));
        EditText name = new EditText(this);
        name.setText(row.name);
        name.setHint("Новое имя");
        name.setSingleLine(true);
        name.setTextColor(Look.text);
        name.setHintTextColor(Look.muted);
        name.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable field = new GradientDrawable();
        field.setColor(Look.field);
        field.setCornerRadius(dp(12));
        field.setStroke(dp(1), Look.stroke);
        name.setBackground(field);
        name.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                if (filling) {
                    return;
                }
                row.name = s == null ? "" : s.toString().trim();
                persist();
            }
        });
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = dp(8);
        card.addView(name, nameLp);
        Button icon = button(row.icon.length() == 0 ? "Свой значок" : "Заменить значок", Look.text, Look.chip);
        icon.setOnClickListener(v -> {
            iconAt = index;
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(intent, "Значок"), PICK_ICON);
        });
        card.addView(icon, gap());
        if (row.icon.length() > 0) {
            Button clear = button("Убрать значок", Look.text, Look.chip);
            clear.setOnClickListener(v -> {
                row.icon = "";
                persist();
                refill();
            });
            card.addView(clear, gap());
        }
        Button remove = button("Удалить", Look.text, Look.chip);
        remove.setOnClickListener(v -> {
            rows.remove(row);
            persist();
            refill();
        });
        card.addView(remove, gap());
        host.addView(card, cardLp);
    }

    private String realName(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            if (info.nonLocalizedLabel != null) {
                return info.nonLocalizedLabel.toString();
            }
            if (info.labelRes != 0) {
                return pm.getResourcesForApplication(info).getString(info.labelRes);
            }
        } catch (Throwable ignored) {
        }
        return pkg;
    }

    private String encode(Uri uri) {
        InputStream in = null;
        try {
            in = getContentResolver().openInputStream(uri);
            Bitmap src = BitmapFactory.decodeStream(in);
            if (src == null) {
                return null;
            }
            int max = 96;
            int width = src.getWidth();
            int height = src.getHeight();
            float scale = Math.min(1f, max / (float) Math.max(width, height));
            Bitmap out = src;
            if (scale < 1f) {
                out = Bitmap.createScaledBitmap(src, Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)), true);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            out.compress(Bitmap.CompressFormat.PNG, 100, bytes);
            return Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void persist() {
        if (filling) {
            return;
        }
        TargetStore.put(this, AppAlias.KEY, AppAlias.format(rows));
    }

    private Button button(String label, int text, int fill) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(label);
        view.setTextColor(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(24));
        view.setBackground(bg);
        return view;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        return view;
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
