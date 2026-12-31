package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;

/** Новый пункт главной: имя, пакет и один из готовых значков. */
public class AddEntryActivity extends Activity {

    private static final String DRAFT = "draft_user_pkg";
    private EditText nameField;
    private EditText linkField;
    private EditText cmdField;
    private TextView cmdHint;
    private Button cmdHelp;
    private TextView pkgView;
    private Button pick;
    private Button appMode;
    private Button linkMode;
    private Button grayMode;
    private Button cmdMode;
    private String icon;
    private String mode = "app";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        Look.apply(this);
        TargetStore.clear(this, DRAFT);
        String kind = getIntent().getStringExtra("kind");
        boolean folderMode = "folder".equals(kind);
        icon = IconPack.asset(folderMode ? "ic_neon_sys_folder.png" : "ic_neon_sys_apps.png");
        if ("cmd".equals(kind)) {
            mode = "cmd";
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Look.bg);

        TextView header = new TextView(this);
        header.setText(folderMode ? Tr.t("Новый раздел") : Tr.t("Новый пункт"));
        header.setTextColor(Look.text);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        root.addView(header);

        String sectionNow = getIntent().getStringExtra("section");
        boolean forSection = SectionMap.has(sectionNow) || HomeOrder.isFolder(sectionNow);
        TextView lead = new TextView(this);
        lead.setText(folderMode
                ? Tr.t("Имя и значок папки на главной Настроек. Внутри пункты добавляются через «Персонализация». После сохранения перезапусти Настройки.")
                : forSection
                ? Tr.t("Имя пункта в этом разделе. Можно открыть приложение, ссылку, команду root или оставить серую строку. После сохранения перезапусти Настройки.")
                : Tr.t("Имя на главной Настроек. Можно открыть приложение, ссылку, команду root или оставить серую строку. Значок — у приложения, ссылки и команды. После сохранения перезапусти Настройки."));
        lead.setTextColor(Look.body);
        lead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        lead.setPadding(0, dp(8), 0, dp(16));
        root.addView(lead);

        nameField = new EditText(this);
        nameField.setHint(Tr.t("Название"));
        nameField.setHintTextColor(Look.muted);
        nameField.setTextColor(Look.text);
        nameField.setSingleLine(true);
        nameField.setPadding(dp(12), dp(10), dp(12), dp(10));
        nameField.setBackgroundColor(Look.card);
        root.addView(nameField);

        if (!folderMode) {
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        modes.setPadding(0, dp(12), 0, 0);
        Button appMode = modeButton(Tr.t("Приложение"));
        Button linkMode = modeButton("Ссылка");
        Button grayMode = modeButton("Серый");
        Button cmdMode = modeButton("Команда");
        this.appMode = appMode;
        this.linkMode = linkMode;
        this.grayMode = grayMode;
        this.cmdMode = cmdMode;
        appMode.setOnClickListener(v -> {
            mode = "app";
            paintMode();
        });
        linkMode.setOnClickListener(v -> {
            mode = "link";
            paintMode();
        });
        grayMode.setOnClickListener(v -> {
            mode = "gray";
            paintMode();
        });
        cmdMode.setOnClickListener(v -> {
            mode = "cmd";
            paintMode();
        });
        modes.addView(appMode, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mid.leftMargin = dp(8);
        modes.addView(linkMode, mid);
        LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        end.leftMargin = dp(8);
        modes.addView(grayMode, end);
        LinearLayout.LayoutParams cmdLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cmdLp.leftMargin = dp(8);
        modes.addView(cmdMode, cmdLp);
        root.addView(modes);

        pick = new Button(this);
        pick.setAllCaps(false);
        pick.setText(Tr.t("Выбрать приложение"));
        pick.setTextColor(Look.onAccent);
        pick.setBackground(roundFill(Look.accent));
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pickLp.topMargin = dp(12);
        pick.setOnClickListener(v -> {
            Intent intent = new Intent(this, AppPickerActivity.class);
            intent.putExtra(AppPickerActivity.EXTRA_KEY, DRAFT);
            intent.putExtra(AppPickerActivity.EXTRA_TITLE, "Приложение пункта");
            startActivity(intent);
        });
        root.addView(pick, pickLp);

        linkField = new EditText(this);
        linkField.setHint("https://");
        linkField.setHintTextColor(Look.muted);
        linkField.setTextColor(Look.text);
        linkField.setSingleLine(true);
        linkField.setPadding(dp(12), dp(10), dp(12), dp(10));
        linkField.setBackgroundColor(Look.card);
        LinearLayout.LayoutParams linkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        linkLp.topMargin = dp(12);
        root.addView(linkField, linkLp);

        cmdField = new EditText(this);
        cmdField.setHint(Tr.t("одна команда, без кавычек, ; и |"));
        cmdField.setHintTextColor(Look.muted);
        cmdField.setTextColor(Look.text);
        cmdField.setSingleLine(true);
        cmdField.setText("");
        cmdField.setPadding(dp(12), dp(10), dp(12), dp(10));
        cmdField.setBackgroundColor(Look.card);
        LinearLayout cmdLine = new LinearLayout(this);
        cmdLine.setOrientation(LinearLayout.HORIZONTAL);
        cmdLine.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams cmdFieldLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cmdLine.addView(cmdField, cmdFieldLp);
        cmdHelp = new Button(this);
        cmdHelp.setAllCaps(false);
        cmdHelp.setText("?");
        cmdHelp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        cmdHelp.setTextColor(Look.onAccent);
        cmdHelp.setBackground(roundFill(Look.accent));
        cmdHelp.setPadding(0, 0, 0, 0);
        cmdHelp.setMinWidth(dp(36));
        cmdHelp.setMinHeight(dp(36));
        cmdHelp.setMinimumWidth(dp(36));
        cmdHelp.setMinimumHeight(dp(36));
        cmdHelp.setOnClickListener(v -> showCommands());
        LinearLayout.LayoutParams helpLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        helpLp.leftMargin = dp(8);
        cmdLine.addView(cmdHelp, helpLp);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lineLp.topMargin = dp(12);
        root.addView(cmdLine, lineLp);
        cmdHint = new TextView(this);
        cmdHint.setText(Tr.t("Поле пустое. Маленькая «?» справа подставляет готовую команду, в том числе редкие экраны. Одна строка, без кавычек, ; и |. Команда уходит в модуль, Настройки сами root не получают."));
        cmdHint.setTextColor(Look.muted);
        cmdHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cmdHint.setPadding(0, dp(8), 0, dp(8));
        root.addView(cmdHint);

        pkgView = new TextView(this);
        pkgView.setText(Tr.t("Пакет не выбран"));
        pkgView.setTextColor(Look.muted);
        pkgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        pkgView.setPadding(0, dp(8), 0, dp(12));
        root.addView(pkgView);
        paintMode();
        }

        if (!forSection) {
        TextView icons = new TextView(this);
        icons.setText(Tr.t("Значок"));
        icons.setTextColor(Look.body);
        icons.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        root.addView(icons);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(0, dp(8), 0, dp(8));
        final ImageView[] views = new ImageView[IconPack.FILES.length];
        int screen = getResources().getDisplayMetrics().widthPixels;
        int gap = dp(8);
        int side = dp(20);
        int minCell = dp(72);
        int columns = Math.max(4, (screen - side * 2) / (minCell + gap));
        if (columns > 8) {
            columns = 8;
        }
        int cell = Math.max(minCell, (screen - side * 2 - gap * (columns - 1)) / columns);
        LinearLayout line = null;
        for (int i = 0; i < IconPack.FILES.length; i++) {
            if (i % columns == 0) {
                line = new LinearLayout(this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(line, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            final String asset = IconPack.asset(IconPack.FILES[i]);
            ImageView view = new ImageView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cell, cell);
            if (i % columns != columns - 1) {
                lp.rightMargin = gap;
            }
            lp.bottomMargin = gap;
            view.setLayoutParams(lp);
            int inset = Math.max(dp(8), cell / 7);
            view.setPadding(inset, inset, inset, inset);
            view.setScaleType(ImageView.ScaleType.FIT_CENTER);
            view.setImageBitmap(load(asset));
            view.setBackgroundColor(asset.equals(icon) ? Look.mark : Look.card);
            views[i] = view;
            view.setOnClickListener(v -> {
                icon = asset;
                for (int n = 0; n < views.length; n++) {
                    views[n].setBackgroundColor(IconPack.asset(IconPack.FILES[n]).equals(icon)
                            ? Look.mark : Look.card);
                }
            });
            line.addView(view);
        }
        root.addView(grid);
        }

        Button save = new Button(this);
        save.setAllCaps(false);
        save.setText(Tr.t("Добавить"));
        save.setTextColor(Look.onAccent);
        save.setBackground(roundFill(Look.accent));
        save.setOnClickListener(v -> saveEntry());
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.topMargin = dp(12);
        root.addView(save, saveLp);

        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Look.bg);
        frame.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Screen.apply(this, page);
        setContentView(frame);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String pkg = TargetStore.get(this, DRAFT, "");
        if (pkgView != null) {
            pkgView.setText(pkg.length() == 0 ? Tr.t("Пакет не выбран") : pkg);
        }
    }

    private void saveEntry() {
        String title = nameField.getText() == null ? "" : nameField.getText().toString().trim();
        if ("folder".equals(getIntent().getStringExtra("kind"))) {
            if (title.length() == 0) {
                Toast.makeText(this, Tr.t("Нужно название"), Toast.LENGTH_SHORT).show();
                return;
            }
            ArrayList<UserFolders> folders = UserFolders.parse(TargetStore.get(this, UserFolders.KEY, ""));
            String id = "folder_" + Long.toString(System.currentTimeMillis(), 36);
            folders.add(new UserFolders(id, title, icon));
            TargetStore.put(this, UserFolders.KEY, UserFolders.join(folders));
            ArrayList<String> home = HomeOrder.parseLayout(TargetStore.get(this, HomeOrder.LAYOUT, ""));
            if (!home.contains(id)) {
                home.add(id);
            }
            TargetStore.put(this, HomeOrder.LAYOUT, HomeOrder.join(home));
            TargetStore.put(this, HomeOrder.CUSTOM, "1");
            Toast.makeText(this, Tr.t("Раздел добавлен"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        String target = targetOf();
        if (title.length() == 0 || target == null) {
            Toast.makeText(this, modeHint(), Toast.LENGTH_SHORT).show();
            return;
        }
        String section = getIntent().getStringExtra("section");
        if (section != null && (SectionMap.has(section) || HomeOrder.isFolder(section))) {
            ArrayList<UserApps> sectionApps = UserApps.parse(TargetStore.get(this, SectionMap.appsKey(section), ""));
            String sectionId = "app_" + Long.toString(System.currentTimeMillis(), 36);
            sectionApps.add(new UserApps(sectionId, title, target, ""));
            TargetStore.put(this, SectionMap.appsKey(section), UserApps.join(sectionApps));
            ArrayList<String> sectionRows = SectionMap.parseLayout(section, TargetStore.get(this, SectionMap.layoutKey(section), ""));
            if (!sectionRows.contains(sectionId)) {
                sectionRows.add(sectionId);
            }
            TargetStore.put(this, SectionMap.layoutKey(section), SectionMap.join(sectionRows));
            TargetStore.put(this, SectionMap.customKey(section), "1");
            TargetStore.clear(this, DRAFT);
            Toast.makeText(this, Tr.t("Пункт добавлен в раздел"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        ArrayList<UserApps> list = UserApps.parse(TargetStore.get(this, UserApps.KEY, ""));
        String id = "app_" + Long.toString(System.currentTimeMillis(), 36);
        list.add(new UserApps(id, title, target, icon));
        TargetStore.put(this, UserApps.KEY, UserApps.join(list));
        ArrayList<String> rows = HomeOrder.parseLayout(TargetStore.get(this, HomeOrder.LAYOUT, ""));
        if (!rows.contains(id)) {
            rows.add(id);
        }
        TargetStore.put(this, HomeOrder.LAYOUT, HomeOrder.join(rows));
        TargetStore.put(this, HomeOrder.CUSTOM, "1");
        TargetStore.clear(this, DRAFT);
        Toast.makeText(this, Tr.t("Пункт добавлен"), Toast.LENGTH_SHORT).show();
        finish();
    }

    private Bitmap load(String asset) {
        try {
            InputStream in = getAssets().open(asset.startsWith("assets/") ? asset.substring(7) : asset);
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            in.close();
            return bitmap;
        } catch (Throwable t) {
            return null;
        }
    }

    private void paintMode() {
        if (pick != null) {
            pick.setVisibility("app".equals(mode) ? View.VISIBLE : View.GONE);
        }
        if (pkgView != null) {
            pkgView.setVisibility("app".equals(mode) ? View.VISIBLE : View.GONE);
        }
        if (linkField != null) {
            linkField.setVisibility("link".equals(mode) ? View.VISIBLE : View.GONE);
        }
        if (cmdField != null) {
            cmdField.setVisibility("cmd".equals(mode) ? View.VISIBLE : View.GONE);
        }
        if (cmdHint != null) {
            cmdHint.setVisibility("cmd".equals(mode) ? View.VISIBLE : View.GONE);
        }
        if (cmdHelp != null) {
            cmdHelp.setVisibility("cmd".equals(mode) ? View.VISIBLE : View.GONE);
        }
        paintModeButton(appMode, "app");
        paintModeButton(linkMode, "link");
        paintModeButton(grayMode, "gray");
        paintModeButton(cmdMode, "cmd");
    }

    private void showCommands() {
        final String[] lines = {
                "am start --user 0 -n com.oplus.aod/com.oplus.aod.activity.AodHomeActivity",
                "am start --user 0 -a android.settings.SETTINGS",
                "am start --user 0 -a android.settings.WIFI_SETTINGS",
                "am start --user 0 -a android.settings.BLUETOOTH_SETTINGS",
                "am start --user 0 -a android.settings.DISPLAY_SETTINGS",
                "am start --user 0 -a android.settings.SOUND_SETTINGS",
                "am start --user 0 -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS",
                "am start --user 0 -a android.settings.LOCATION_SOURCE_SETTINGS",
                "am start --user 0 -a android.settings.APPLICATION_SETTINGS",
                "am start --user 0 -a android.settings.BATTERY_SAVER_SETTINGS",
                "am start --user 0 -a android.settings.DEVICE_INFO_SETTINGS",
                "am start --user 0 -a android.settings.DREAM_SETTINGS",
                "am start --user 0 -a android.settings.NIGHT_DISPLAY_SETTINGS",
                "am start --user 0 -a android.settings.REDUCE_BRIGHT_COLORS_SETTINGS",
                "am start --user 0 -a android.settings.AUTO_ROTATE_SETTINGS",
                "am start --user 0 -a android.settings.ACCESSIBILITY_SETTINGS",
                "am start --user 0 -a android.settings.CAPTIONING_SETTINGS",
                "am start --user 0 -a android.settings.ZEN_MODE_SETTINGS",
                "am start --user 0 -a android.settings.NOTIFICATION_SETTINGS",
                "am start --user 0 -a android.settings.ALL_APPS_NOTIFICATION_SETTINGS",
                "am start --user 0 -a android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS",
                "am start --user 0 -a android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS",
                "am start --user 0 -a android.settings.NFC_SETTINGS",
                "am start --user 0 -a android.settings.VPN_SETTINGS",
                "am start --user 0 -a android.settings.APN_SETTINGS",
                "am start --user 0 -a android.settings.NETWORK_OPERATOR_SETTINGS",
                "am start --user 0 -a android.settings.DATA_USAGE_SETTINGS",
                "am start --user 0 -a android.settings.DATA_ROAMING_SETTINGS",
                "am start --user 0 -a android.settings.WIFI_IP_SETTINGS",
                "am start --user 0 -a android.settings.LOCALE_SETTINGS",
                "am start --user 0 -a android.settings.DATE_SETTINGS",
                "am start --user 0 -a android.settings.INPUT_METHOD_SETTINGS",
                "am start --user 0 -a android.settings.USER_SETTINGS",
                "am start --user 0 -a android.settings.SYNC_SETTINGS",
                "am start --user 0 -a android.settings.ADD_ACCOUNT_SETTINGS",
                "am start --user 0 -a android.settings.CAST_SETTINGS",
                "am start --user 0 -a android.settings.INTERNAL_STORAGE_SETTINGS",
                "am start --user 0 -a android.settings.PRIVACY_SETTINGS",
                "am start --user 0 -a android.settings.SECURITY_SETTINGS",
                "am start --user 0 -a android.settings.FINGERPRINT_ENROLL",
                "am start --user 0 -a android.settings.BIOMETRIC_ENROLL",
                "am start --user 0 -a android.settings.MANAGE_DEFAULT_APPS_SETTINGS",
                "am start --user 0 -a android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS",
                "am start --user 0 -a android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION",
                "am start --user 0 -a android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS",
                "am start --user 0 -a android.settings.action.MANAGE_OVERLAY_PERMISSION",
                "am start --user 0 -a android.settings.action.MANAGE_WRITE_SETTINGS",
                "am start --user 0 -a android.settings.WEBVIEW_SETTINGS",
                "am start --user 0 -a android.settings.panel.action.INTERNET_CONNECTIVITY",
                "am start --user 0 -a android.settings.panel.action.VOLUME"
        };
        final String[] titles = {
                "Always on Display",
                Tr.t("Настройки"),
                "Wi-Fi",
                "Bluetooth",
                Tr.t("Экран"),
                Tr.t("Звук"),
                Tr.t("Для разработчиков"),
                "Геолокация",
                Tr.t("Приложения"),
                Tr.t("Батарея"),
                "О телефоне",
                "Заставка",
                "Ночной свет",
                "Экстра-затемнение",
                Tr.t("Автоповорот"),
                "Спецвозможности",
                "Субтитры",
                Tr.t("Не беспокоить"),
                Tr.t("Уведомления"),
                "Уведомления приложений",
                "Службы уведомлений",
                "Доступ «Не беспокоить»",
                "NFC",
                "VPN",
                "Точки доступа APN",
                "Оператор сети",
                Tr.t("Трафик"),
                "Роуминг данных",
                "IP-адрес Wi-Fi",
                "Языки",
                "Дата и время",
                "Клавиатуры",
                "Пользователи",
                "Синхронизация",
                "Добавить аккаунт",
                "Трансляция",
                "Память",
                "Конфиденциальность",
                "Безопасность",
                "Отпечаток",
                "Биометрия",
                "Приложения по умолчанию",
                "Все приложения",
                "Доступ ко всем файлам",
                "Оптимизация батареи",
                "Поверх других окон",
                "Изменение системных настроек",
                "WebView",
                "Панель интернета",
                "Панель громкости"
        };
        String[] labels = new String[titles.length];
        for (int i = 0; i < titles.length; i++) {
            labels[i] = titles[i];
        }
        new AlertDialog.Builder(this)
                .setTitle(Tr.t("Команды"))
                .setItems(labels, (dialog, which) -> copyCommand(lines[which], titles[which]))
                .setNegativeButton(Tr.t("Закрыть"), null)
                .show();
    }

    private void copyCommand(String line, String title) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("command", line));
        }
        if (cmdField != null) {
            cmdField.setText(line);
        }
        Toast.makeText(this, Tr.t("Скопировано: ") + title, Toast.LENGTH_SHORT).show();
    }

    private void paintModeButton(Button button, String value) {
        if (button == null) {
            return;
        }
        boolean on = value.equals(mode);
        button.setBackground(roundFill(on ? Look.accent : Look.card));
        button.setTextColor(on ? Look.onAccent : Look.text);
    }

    private String targetOf() {
        if ("cmd".equals(mode)) {
            String raw = cmdField == null || cmdField.getText() == null ? "" : cmdField.getText().toString().trim();
            if (!raw.matches("^[A-Za-z0-9_./:@= \\-]{1,220}$")) {
                return null;
            }
            return "cmd:" + raw;
        }
        if ("gray".equals(mode)) {
            return "gray";
        }
        if ("link".equals(mode)) {
            String url = linkField == null || linkField.getText() == null ? "" : linkField.getText().toString().trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                return null;
            }
            return url;
        }
        String pkg = TargetStore.get(this, DRAFT, "").trim();
        return pkg.length() == 0 ? null : pkg;
    }

    private String modeHint() {
        if ("cmd".equals(mode)) {
            return Tr.t("Нужны название и одна команда без ; и |");
        }
        if ("link".equals(mode)) {
            return Tr.t("Нужны название и ссылка http или https");
        }
        if ("gray".equals(mode)) {
            return Tr.t("Нужно название");
        }
        return Tr.t("Нужны название и приложение");
    }

    private Button modeButton(String label) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(Tr.t(label));
        button.setTextColor(Look.text);
        button.setBackground(roundFill(Look.card));
        return button;
    }

    private GradientDrawable roundFill(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(24));
        return bg;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
