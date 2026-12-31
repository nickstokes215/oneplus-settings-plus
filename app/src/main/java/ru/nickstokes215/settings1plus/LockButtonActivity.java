package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Левая кнопка экрана блокировки: телефон или любое приложение. */
public final class LockButtonActivity extends Activity {

    private static final int PICK_FILE = 51;
    private static final int PICK_APP_ICON = 52;
    private static final int PICK_PACK_ICON = 53;
    private LinearLayout host;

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
        host = new LinearLayout(this);
        host.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(host, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
        refill();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refill();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        String encoded = data.getStringExtra(IconSourceActivity.EXTRA_ICON);
        if ((encoded == null || encoded.length() == 0) && data.getData() != null) {
            encoded = IconEncode.fromUri(this, data.getData());
        }
        if (encoded == null || encoded.length() == 0 || encoded.length() > 60000) {
            android.widget.Toast.makeText(this, Tr.t("Картинка не подошла"), android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (requestCode == PICK_FILE || requestCode == PICK_APP_ICON || requestCode == PICK_PACK_ICON) {
            TargetStore.put(this, LockLeft.ICON, encoded);
            refill();
        }
    }

    private void refill() {
        host.removeAllViews();
        host.addView(text(Tr.t("Кнопка блокировки"), 24, true, Look.text));
        TextView lead = text(Tr.t("Левая кнопка внизу экрана блокировки. Справа камера остаётся как была. После смены нажми «Интерфейс» внизу модуля."), 14, false, Look.body);
        lead.setPadding(0, dp(8), 0, dp(12));
        host.addView(lead);
        String mode = TargetStore.get(this, LockLeft.MODE, "off");
        host.addView(choice(Tr.t("Как в системе"), "off", mode));
        host.addView(choice(Tr.t("Телефон"), "phone", mode));
        host.addView(choice(Tr.t("Своё приложение"), "app", mode));
        if ("phone".equals(mode)) {
            host.addView(gapText("Откроется Телефон от Google. Если его нет, откроется обычный набор номера. На кнопке белая трубка."));
            ImageView preview = preview();
            preview.setImageBitmap(Glyph.phone());
            host.addView(preview);
        }
        if ("app".equals(mode)) {
            String pkg = TargetStore.get(this, LockLeft.PKG, "");
            host.addView(gapText(pkg.length() == 0 ? Tr.t("Приложение ещё не выбрано.") : pkg));
            Button pick = button(Tr.t("Выбрать приложение"));
            pick.setOnClickListener(v -> {
                Intent intent = new Intent(this, AppPickerActivity.class);
                intent.putExtra(AppPickerActivity.EXTRA_KEY, LockLeft.PKG);
                intent.putExtra(AppPickerActivity.EXTRA_TITLE, "Кнопка блокировки");
                startActivity(intent);
            });
            host.addView(pick, gap());
            host.addView(gapText("Значок. Если не выбирать, будет значок самого приложения."));
            Button file = button(Tr.t("Из файла"));
            file.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("image/*");
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(intent, Tr.t("Значок")), PICK_FILE);
            });
            host.addView(file, gap());
            Button apps = button(Tr.t("Из приложений"));
            apps.setOnClickListener(v -> startActivityForResult(source("apps"), PICK_APP_ICON));
            host.addView(apps, gap());
            Button packs = button(Tr.t("Из иконопака"));
            packs.setOnClickListener(v -> startActivityForResult(source("packs"), PICK_PACK_ICON));
            host.addView(packs, gap());
            String encoded = TargetStore.get(this, LockLeft.ICON, "");
            if (encoded.length() > 0) {
                ImageView preview = preview();
                try {
                    byte[] raw = Base64.decode(encoded, Base64.DEFAULT);
                    preview.setImageDrawable(new BitmapDrawable(getResources(), BitmapFactory.decodeByteArray(raw, 0, raw.length)));
                } catch (Throwable ignored) {
                }
                host.addView(preview);
                Button clear = button(Tr.t("Значок приложения"));
                clear.setOnClickListener(v -> {
                    TargetStore.clear(this, LockLeft.ICON);
                    refill();
                });
                host.addView(clear, gap());
            }
        }
    }

    private Button choice(String label, String value, String current) {
        boolean on = value.equals(current);
        Button view = button(label);
        view.setTextColor(on ? Look.onAccent : Look.text);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(on ? Look.accent : Look.chip);
        bg.setCornerRadius(dp(24));
        view.setBackground(bg);
        view.setOnClickListener(v -> {
            TargetStore.put(this, LockLeft.MODE, value);
            refill();
        });
        LinearLayout.LayoutParams lp = gap();
        view.setLayoutParams(lp);
        return view;
    }

    private Intent source(String mode) {
        Intent intent = new Intent(this, IconSourceActivity.class);
        intent.putExtra(IconSourceActivity.EXTRA_MODE, mode);
        return intent;
    }

    private ImageView preview() {
        ImageView view = new ImageView(this);
        int size = dp(64);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.topMargin = dp(12);
        view.setLayoutParams(lp);
        return view;
    }

    private TextView gapText(String value) {
        TextView view = text(value, 14, false, Look.body);
        view.setPadding(0, dp(12), 0, 0);
        return view;
    }

    private Button button(String label) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(Tr.t(label));
        view.setTextColor(Look.text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.chip);
        bg.setCornerRadius(dp(24));
        view.setBackground(bg);
        return view;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(Tr.t(value));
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
