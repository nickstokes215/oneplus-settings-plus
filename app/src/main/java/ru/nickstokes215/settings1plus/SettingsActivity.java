package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;

import java.io.InputStream;

/**
 * Экран модуля. Открывается из меню приложений и из карточки LSPosed.
 */
public class SettingsActivity extends Activity {

    private static final int REQ_ICON = 42;

    private String pendingIconId;
    private TextView superuserPackage;
    private View statusLive;
    private TextView xposedPackage;
    private ScrollView scrollView;
    private int scrollKeep;
    private float scrollFrac = -1f;
    private boolean scrollHold;
    private boolean builtSplit;
    private int freshAt = -1;
    private View freshBox;
    private android.graphics.drawable.Drawable freshWas;
    private LinearLayout userHost;
    private LinearLayout modulePrimary;
    private LinearLayout moduleSecondary;
    private String moduleShown = "";

    private int bgColor = 0xFF000000;
    private int cardColor = 0xFF141414;
    private int titleColor = 0xFFFFFFFF;
    private int bodyColor = 0xFFB5B5B5;
    private int fieldColor = 0xFF0C0C0C;
    private int fieldStroke = 0xFF2A2A2A;
    private int dividerColor = 0xFF2A2A2A;
    private Switch airplaneSwitch;
    private final java.util.Map<String, LinearLayout> iconRows = new java.util.HashMap<>();
    private final java.util.Map<String, Button> galleryButtons = new java.util.HashMap<>();
    private final java.util.Map<ImageView, Bitmap> rawPresets = new java.util.HashMap<>();
    private final java.util.Map<String, ImageView> colorButtons = new java.util.HashMap<>();
    private final java.util.ArrayList<String> homeRows = new java.util.ArrayList<>();
    private LinearLayout orderList;
    private int dragFrom = -1;
    private int dragSlot = -1;
    private View dragRow;
    private float grabOffset;
    private float lastRawY;
    private int scrollAtStart;
    private int[] restTop = new int[0];
    private int[] restHeight = new int[0];
    private boolean dragMoved;
    private final Runnable dragScroller = new Runnable() {
        @Override
        public void run() {
            if (dragRow == null || scrollView == null) {
                return;
            }
            int[] origin = new int[2];
            scrollView.getLocationOnScreen(origin);
            int edge = dp(72);
            int step = 0;
            if (lastRawY < origin[1] + edge) {
                step = -dp(16);
            } else if (lastRawY > origin[1] + scrollView.getHeight() - edge) {
                step = dp(16);
            }
            if (step != 0) {
                scrollView.scrollBy(0, step);
                stickToFinger(lastRawY);
                moveSlot(lastRawY);
            }
            scrollView.postDelayed(this, 16);
        }
    };

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Look.scaled(base));
        Tr.attach(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        applyTheme();
        applyDrawerIcon(!"0".equals(TargetStore.get(this, "drawer_icon", "1")));

        ScrollView scroll = new ScrollView(this);
        scrollView = scroll;
        scrollKeep = storedScroll();
        scrollFrac = storedFrac();
        scroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> {
            if (scrollHold) {
                return;
            }
            if (sy == 0 && oy > 80) {
                scroll.postDelayed(() -> {
                    if (!scrollHold && scroll.getScrollY() == 0) {
                        scrollKeep = 0;
                        scrollFrac = 0f;
                        TargetStore.put(SettingsActivity.this, "ui_scroll", "0");
                        TargetStore.put(SettingsActivity.this, "ui_frac", "0");
                    }
                }, 280);
                return;
            }
            scrollKeep = sy;
            float frac = fractionNow();
            if (frac >= 0f) {
                scrollFrac = frac;
            }
        });
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (scrollHold) {
                return;
            }
            if (scrollFrac > 0.02f && scroll.getScrollY() < 8) {
                keepFraction(scroll, scrollFrac);
            } else if (scrollKeep > 48 && scroll.getScrollY() < 8) {
                keepScroll(scroll, scrollKeep);
            }
        });
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(bgColor);
        scroll.setFocusable(true);
        scroll.setFocusableInTouchMode(true);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // На раскрытом внутреннем экране Open две колонки. На внешнем и в flex — одна.
        LinearLayout primary = new LinearLayout(this);
        primary.setOrientation(LinearLayout.VERTICAL);
        LinearLayout secondary = new LinearLayout(this);
        secondary.setOrientation(LinearLayout.VERTICAL);
        modulePrimary = primary;
        moduleSecondary = secondary;

        if (!systemHome()) {
            fillModuleColumns();
            askOwnAccess();
        } else {
            orderCard(primary);
            userHost = new LinearLayout(this);
            userHost.setOrientation(LinearLayout.VERTICAL);
            if (Screen.twoColumns(this)) {
                secondary.addView(userHost);
            } else {
                primary.addView(userHost);
            }
        }

        if (Screen.twoColumns(this)) {
            LinearLayout columns = new LinearLayout(this);
            columns.setOrientation(LinearLayout.HORIZONTAL);
            Fold.fillRow(this, columns, primary, secondary, false);
            root.addView(columns);
        } else {
            root.addView(primary);
            root.addView(secondary);
        }

        if (!systemHome()) {
            Button resetAll = button(Tr.t("Сбросить все настройки модуля"), 0xFFFFD6D6, 0xFF8C2F2F);
            resetAll.setOnClickListener(v -> confirmResetAll());
            LinearLayout.LayoutParams resetAllLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            resetAllLp.topMargin = dp(14);
            root.addView(resetAll, resetAllLp);
        }

        if (systemHome()) {
            TextView hint = plain(Tr.t("Чтобы имена, значки и порядок в Настройках вступили в силу, перезапусти Настройки. Лаунчер и Интерфейс эта кнопка не трогает."));
            hint.setPadding(0, dp(12), 0, dp(4));
            root.addView(hint);
            Button kill = button(Tr.t("Перезапустить Настройки"), Look.onAccent, Look.accent);
            kill.setOnClickListener(v -> restartSettings());
            LinearLayout.LayoutParams killLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            killLp.topMargin = dp(8);
            root.addView(kill, killLp);
        }

        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(bgColor);
        EditText search = field("");
        search.setHint(Tr.t("Поиск по настройкам"));
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterCards(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.bottomMargin = dp(8);
        searchLp.topMargin = dp(4);
        boolean pinSearch = !"0".equals(TargetStore.get(this, "search_pin", "1"));
        if (pinSearch) {
            screen.addView(search, searchLp);
        } else {
            root.addView(search, 0, searchLp);
        }
        TextView header = title(systemHome() ? Tr.t("Системные настройки") : Tr.t("Настройки 1+"), 26, true);
        header.setGravity(Gravity.CENTER);
        header.setPadding(dp(12), dp(8), dp(12), dp(6));
        root.addView(header, pinSearch ? 0 : 1);
        screen.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(bgColor);
        frame.addView(screen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        Screen.apply(this, screen);
        builtSplit = Screen.twoColumns(this);
        setContentView(frame);
        if (savedInstanceState != null && savedInstanceState.containsKey("frac")) {
            keepFraction(scroll, savedInstanceState.getFloat("frac"));
        } else if (scrollFrac >= 0f) {
            keepFraction(scroll, scrollFrac);
        } else if (savedInstanceState != null) {
            int y = savedInstanceState.getInt("scroll", -1);
            if (y < 0) {
                y = storedScroll();
            }
            keepScroll(scroll, y);
        } else {
            keepScroll(scroll, storedScroll());
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        float frac = fractionNow();
        if (frac < 0f) {
            frac = scrollFrac >= 0f ? scrollFrac : storedFrac();
        } else {
            scrollFrac = frac;
            TargetStore.put(this, "ui_frac", Float.toString(frac));
        }
        boolean split = Screen.twoColumns(this);
        scrollHold = true;
        super.onConfigurationChanged(newConfig);
        if (split != builtSplit) {
            recreate();
            return;
        }
        keepFraction(scrollView, frac);
        if (scrollView != null) {
            scrollView.postDelayed(() -> scrollHold = false, 900);
        } else {
            scrollHold = false;
        }
    }

    private int storedScroll() {
        try {
            return Integer.parseInt(TargetStore.get(this, "ui_scroll", "0"));
        } catch (Throwable t) {
            return 0;
        }
    }

    private float storedFrac() {
        try {
            String raw = TargetStore.get(this, "ui_frac", "");
            if (raw == null || raw.length() == 0) {
                return -1f;
            }
            return Float.parseFloat(raw);
        } catch (Throwable t) {
            return -1f;
        }
    }

    /** Доля прокрутки от высоты списка, а не сырые пиксели: на повороте список меняет рост. */
    private float fractionNow() {
        if (scrollView == null || scrollView.getChildCount() == 0 || scrollView.getHeight() <= 0) {
            return -1f;
        }
        View content = scrollView.getChildAt(0);
        int max = content.getHeight() - scrollView.getHeight();
        if (max <= 8) {
            return scrollFrac;
        }
        return Math.max(0f, Math.min(1f, scrollView.getScrollY() / (float) max));
    }

    private void keepFraction(ScrollView scroll, float frac) {
        if (scroll == null || frac < 0f) {
            return;
        }
        final float part = Math.max(0f, Math.min(1f, frac));
        scroll.post(new Runnable() {
            private int tries;

            @Override
            public void run() {
                View content = scroll.getChildCount() == 0 ? null : scroll.getChildAt(0);
                int max = 0;
                if (content != null && scroll.getHeight() > 0) {
                    max = Math.max(0, content.getHeight() - scroll.getHeight());
                }
                if (max <= 8 && tries++ < 24) {
                    scroll.postDelayed(this, 40);
                    return;
                }
                int y = Math.round(part * max);
                scroll.scrollTo(0, Math.min(y, max));
                scrollKeep = scroll.getScrollY();
                scrollFrac = part;
            }
        });
    }

    /** Ждёт, пока список реально вырастет, и только потом возвращает место. */
    private void keepScroll(ScrollView scroll, int y) {
        if (scroll == null || y <= 0) {
            return;
        }
        scroll.post(new Runnable() {
            private int tries;

            @Override
            public void run() {
                View content = scroll.getChildCount() == 0 ? null : scroll.getChildAt(0);
                int max = 0;
                if (content != null && scroll.getHeight() > 0) {
                    max = Math.max(0, content.getHeight() - scroll.getHeight());
                }
                if (max < y && tries++ < 20) {
                    scroll.postDelayed(this, 40);
                    return;
                }
                scroll.scrollTo(0, Math.min(y, max));
            }
        });
    }

    private void filterCards(String raw) {
        String query = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        filterHost(modulePrimary, query);
        filterHost(moduleSecondary, query);
    }

    private void filterHost(LinearLayout host, String query) {
        if (host == null) {
            return;
        }
        for (int i = 0; i < host.getChildCount(); i++) {
            View child = host.getChildAt(i);
            if (child == userHost && child instanceof LinearLayout) {
                filterHost((LinearLayout) child, query);
                child.setVisibility(View.VISIBLE);
                continue;
            }
            if (query.length() == 0) {
                child.setVisibility(View.VISIBLE);
                continue;
            }
            String text = cardText(child);
            child.setVisibility(text.contains(query) ? View.VISIBLE : View.GONE);
        }
    }

    private String cardText(View view) {
        StringBuilder out = new StringBuilder();
        collectText(view, out);
        return out.toString().toLowerCase(java.util.Locale.ROOT);
    }

    private void collectText(View view, StringBuilder out) {
        if (view instanceof EditText) {
            return;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.length() > 0) {
                out.append(text).append('\n');
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectText(group.getChildAt(i), out);
            }
        }
    }

    private void paintUsers() {
        if (userHost == null) {
            return;
        }
        userHost.removeAllViews();
        LinearLayout card = card();
        card.addView(label(Tr.t("Свои пункты")));
        card.addView(title(Tr.t("Добавить приложение"), 20, true));
        Button add = button(Tr.t("Добавить приложение"), Look.onAccent, Look.accent);
        add.setOnClickListener(v -> startActivity(new Intent(this, AddEntryActivity.class)));
        card.addView(add, topGap());
        card.addView(body(Tr.t("Новая строка на главной Настроек. Следующий экран берёт имя, значок и приложение. Нажатие на эту строку открывает выбранное приложение.")));
        Button addFolder = button(Tr.t("Добавить раздел"), Look.onAccent, Look.accent);
        addFolder.setOnClickListener(v -> {
            Intent intent = new Intent(this, AddEntryActivity.class);
            intent.putExtra("kind", "folder");
            startActivity(intent);
        });
        card.addView(addFolder, topGap());
        card.addView(body(Tr.t("Новая папка на главной Настроек. Внутри неё свои пункты добавляются отдельно, через персонализацию этого раздела.")));
        Button addCmd = button(Tr.t("Добавить команду"), Look.onAccent, Look.accent);
        addCmd.setOnClickListener(v -> {
            Intent intent = new Intent(this, AddEntryActivity.class);
            intent.putExtra("kind", "cmd");
            startActivity(intent);
        });
        card.addView(addCmd, topGap());
        card.addView(body(Tr.t("Команда выполняется от root через модуль. Поле на следующем экране пустое. Кнопка «?» подставляет готовую строку, например открытие Always on Display. Сами Настройки root не получают.")));
        userHost.addView(card, cardGap());
    }

    private boolean systemHome() {
        return getIntent() != null && getIntent().getBooleanExtra("system_home", false);
    }

    private LinearLayout systemHomeCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Система")));
        card.addView(title(Tr.t("Системные настройки"), 20, true));
        card.addView(body(Tr.t("Порядок пунктов на главной Настроек, свои приложения, разделы, отступы и разделители. Список читается при открытии Настроек и рисуется вместо штатного порядка. Остальные опции модуля остаются на этом экране.")));
        addPreview(card, "system");
        Button open = button(Tr.t("Открыть"), Look.onAccent, Look.accent);
        open.setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            intent.putExtra("system_home", true);
            startActivity(intent);
        });
        card.addView(open, topGap());
        return card;
    }

    private void removeUser(String id) {
        java.util.ArrayList<UserApps> apps = UserApps.parse(TargetStore.get(this, UserApps.KEY, ""));
        for (int i = apps.size() - 1; i >= 0; i--) {
            if (apps.get(i).id.equals(id)) {
                apps.remove(i);
            }
        }
        TargetStore.put(this, UserApps.KEY, UserApps.join(apps));
        homeRows.clear();
        homeRows.addAll(HomeOrder.parseLayout(TargetStore.get(this, HomeOrder.LAYOUT, "")));
        homeRows.remove(id);
        TargetStore.put(this, HomeOrder.LAYOUT, HomeOrder.join(HomeOrder.sanitize(homeRows)));
        TargetStore.put(this, HomeOrder.CUSTOM, "1");
        paintOrder();
        paintUsers();
    }

    private void removeFolder(String id) {
        java.util.ArrayList<UserFolders> folders = UserFolders.parse(TargetStore.get(this, UserFolders.KEY, ""));
        for (int i = folders.size() - 1; i >= 0; i--) {
            if (folders.get(i).id.equals(id)) {
                folders.remove(i);
            }
        }
        TargetStore.put(this, UserFolders.KEY, UserFolders.join(folders));
        homeRows.clear();
        homeRows.addAll(HomeOrder.parseLayout(TargetStore.get(this, HomeOrder.LAYOUT, "")));
        homeRows.remove(id);
        TargetStore.put(this, HomeOrder.LAYOUT, HomeOrder.join(HomeOrder.sanitize(homeRows)));
        TargetStore.put(this, HomeOrder.CUSTOM, "1");
        paintOrder();
        paintUsers();
    }

    @Override
    protected void onPause() {
        if (scrollView != null && !scrollHold) {
            int y = scrollView.getScrollY();
            if (y > 0) {
                scrollKeep = y;
            }
            float frac = fractionNow();
            if (frac >= 0f) {
                scrollFrac = frac;
                TargetStore.put(this, "ui_frac", Float.toString(frac));
            }
            TargetStore.put(this, "ui_scroll", String.valueOf(scrollKeep));
        }
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        int y = scrollKeep;
        if (scrollView != null && scrollView.getScrollY() > 0) {
            y = scrollView.getScrollY();
        }
        outState.putInt("scroll", y);
        float frac = fractionNow();
        if (frac < 0f) {
            frac = scrollFrac;
        }
        if (frac >= 0f) {
            outState.putFloat("frac", frac);
            TargetStore.put(this, "ui_frac", Float.toString(frac));
        }
        TargetStore.put(this, "ui_scroll", String.valueOf(y));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshModuleCards();
        reloadOrder();
        paintUsers();
    }

    /** Список выше читается заново: новый раздел иначе остаётся только в блоке удаления. */
    private void reloadOrder() {
        java.util.ArrayList<String> before = new java.util.ArrayList<>(homeRows);
        boolean had = !before.isEmpty();
        homeRows.clear();
        homeRows.addAll(HomeOrder.parseLayout(TargetStore.get(this, HomeOrder.LAYOUT, "")));
        homeRows.remove("account");
        java.util.ArrayList<UserFolders> folders = UserFolders.parse(TargetStore.get(this, UserFolders.KEY, ""));
        boolean repair = false;
        for (int i = 0; i < folders.size(); i++) {
            if (!homeRows.contains(folders.get(i).id)) {
                homeRows.add(folders.get(i).id);
                repair = true;
            }
        }
        if (repair) {
            saveLayout();
        }
        if (had && freshAt < 0) {
            freshAt = newer(before, homeRows);
        }
        paintOrder();
    }

    /** Индекс строки, которой не было в прошлом списке. Одинаковые отступы считает по штукам. */
    private int newer(java.util.ArrayList<String> before, java.util.ArrayList<String> now) {
        boolean[] used = new boolean[before.size()];
        for (int i = 0; i < now.size(); i++) {
            String id = now.get(i);
            boolean found = false;
            for (int j = 0; j < before.size(); j++) {
                if (!used[j] && id.equals(before.get(j))) {
                    used[j] = true;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_ICON || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (pendingIconId == null) {
            return;
        }
        try {
            IconFit.save(this, data.getData(), pendingIconId);
            TargetStore.put(this, "iconmode_" + pendingIconId, "custom");
            paintOrder();
            Toast.makeText(this, Tr.t("Своя иконка сохранена"), Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Не удалось прочитать картинку"), Toast.LENGTH_LONG).show();
        }
    }

    private TextView slot(LinearLayout root, String id, String original, String fallbackPkg,
                          String asset, String altAsset, String alt2Asset) {
        LinearLayout card = card();
        card.addView(label(Tr.t("Пункт")));
        card.addView(title(original, 20, true));

        card.addView(caption(Tr.t("Оригинальное имя")));
        card.addView(body(original));

        card.addView(caption(Tr.t("Новое имя")));
        EditText name = field(TargetStore.get(this, "title_" + id, original));
        card.addView(name);
        Button saveName = button(Tr.t("Сохранить имя"), Look.onAccent, Look.accent);
        saveName.setOnClickListener(v -> {
            String text = name.getText() == null ? "" : name.getText().toString().trim();
            if (text.length() == 0 || text.equals(original)) {
                TargetStore.clear(this, "title_" + id);
                name.setText(original);
            } else {
                TargetStore.put(this, "title_" + id, text);
            }
            Toast.makeText(this, Tr.t("Имя сохранено"), Toast.LENGTH_SHORT).show();
        });
        card.addView(saveName, topGap());

        card.addView(caption(Tr.t("Приложение")));
        TextView value = body("…");
        card.addView(value);

        Button pick = button(Tr.t("Выбрать приложение"), Look.onAccent, Look.accent);
        pick.setOnClickListener(v -> {
            Intent intent = new Intent(this, AppPickerActivity.class);
            intent.putExtra(AppPickerActivity.EXTRA_KEY, "pkg_" + id);
            intent.putExtra(AppPickerActivity.EXTRA_TITLE, original);
            startActivity(intent);
        });
        card.addView(pick, topGap());

        Button reset = button(Tr.t("Сбросить пакет"), Look.text, Look.chip);
        reset.setOnClickListener(v -> {
            TargetStore.clear(this, "pkg_" + id);
            bindPackage(value, "pkg_" + id, fallbackPkg);
        });
        card.addView(reset, topGap());

        card.addView(caption(Tr.t("Значок")));
        card.addView(body(Tr.t("Файл 192×192 px, прозрачный фон. На экране он сожмётся до размера шестерёнки, около 24 dp. 45×45 — это пиксели скриншота, не размер файла.")));
        String mode = TargetStore.get(this, "iconmode_" + id, "default");
        LinearLayout icons = new LinearLayout(this);
        icons.setOrientation(LinearLayout.HORIZONTAL);
        icons.setPadding(0, dp(10), 0, 0);
        icons.addView(preset(id, "default", asset, "default".equals(mode) || mode.length() == 0));
        icons.addView(preset(id, "alt", altAsset, "alt".equals(mode)));
        icons.addView(preset(id, "alt2", alt2Asset, "alt2".equals(mode)));
        icons.addView(colorButton(id));
        iconRows.put(id, icons);
        card.addView(icons);

        Button gallery = button("custom".equals(mode) ? Tr.t("Своя картинка · выбрана") : Tr.t("Своя картинка"),
                Look.text, Look.chip);
        gallery.setOnClickListener(v -> {
            pendingIconId = id;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_ICON);
        });
        galleryButtons.put(id, gallery);
        card.addView(gallery, topGap());

        root.addView(card, cardGap());
        return value;
    }

    private void renameOnly(LinearLayout root) {
        LinearLayout card = card();
        card.addView(label(Tr.t("Чужой пункт")));
        card.addView(title("Oxygen Customizer", 20, true));
        card.addView(caption(Tr.t("Оригинальное имя")));
        card.addView(body("Oxygen Customizer"));
        card.addView(caption(Tr.t("Новое имя")));
        String current = TargetStore.get(this, "title_oxygen", "Кастомизация");
        EditText name = field(current);
        card.addView(name);
        Button save = button(Tr.t("Сохранить имя"), Look.onAccent, Look.accent);
        save.setOnClickListener(v -> {
            String text = name.getText() == null ? "" : name.getText().toString().trim();
            if (text.length() == 0) {
                text = "Кастомизация";
                name.setText(text);
            }
            TargetStore.put(this, "title_oxygen", text);
            Toast.makeText(this, Tr.t("Имя сохранено"), Toast.LENGTH_SHORT).show();
        });
        card.addView(save, topGap());
        root.addView(card, cardGap());
    }

    private static final String MODULE_ORDER = "module_card_order";
    private static final String[] MODULE_IDS = {
            "mode", "intro", "airplane", "system", "icons", "backup", "qs", "island", "aod", "rings", "dev", "desk", "pct", "sticky", "actions", "ticker", "avatar", "traffic", "status", "nav", "volume", "killback", "recents", "lock", "shade", "cast", "side", "alias", "idle", "restart", "vpn", "watchdog", "play", "launcher", "diag", "order", "prefs", "theme", "lang", "reboots", "about"
    };

    private String moduleName(String id) {
        if ("airplane".equals(id)) return Tr.t("Подтверждение") + " · " + Tr.t("авиарежим и радио");
        if ("system".equals(id)) return Tr.t("Системные настройки") + " · " + Tr.t("имена и порядок");
        if ("icons".equals(id)) return Tr.t("Пакет значков") + " · " + Tr.t("свои картинки");
        if ("qs".equals(id)) return Tr.t("Названия быстрых настроек") + " · " + Tr.t("подписи плиток");
        if ("island".equals(id)) return Tr.t("Капсула") + " · " + Tr.t("слова острова");
        if ("mode".equals(id)) return Tr.t("Режим отображения") + " · " + Tr.t("простой и подробный");
        if ("intro".equals(id)) return Tr.t("О модуле") + " · " + Tr.t("что он делает");
        if ("aod".equals(id)) return Tr.t("Экран AOD") + " · " + Tr.t("календарь на погашенном");
        if ("rings".equals(id)) return Tr.t("Кольца на AOD") + " · " + Tr.t("вырез и уведомления");
        if ("dev".equals(id)) return Tr.t("Параметры разработчика") + " · " + Tr.t("отладка и команды");
        if ("desk".equals(id)) return Tr.t("Рабочий стол") + " · " + Tr.t("двойной тап");
        if ("pct".equals(id)) return Tr.t("Проценты шкал") + " · " + Tr.t("яркость и громкость");
        if ("sticky".equals(id)) return Tr.t("Не смахивать") + " · " + Tr.t("уведомления");
        if ("actions".equals(id)) return Tr.t("Кнопки уведомлений") + " · " + Tr.t("размер");
        if ("ticker".equals(id)) return Tr.t("Тикер") + " · " + Tr.t("бегущая строка");
        if ("avatar".equals(id)) return Tr.t("Аватар и питание") + " · " + Tr.t("шапка");
        if ("traffic".equals(id)) return Tr.t("Мобильный трафик") + " · " + Tr.t("значок");
        if ("status".equals(id)) return Tr.t("Статус-бар") + " · " + Tr.t("полоса и значки");
        if ("nav".equals(id)) return Tr.t("Кнопки навигации") + " · " + Tr.t("жесты и клавиши");
        if ("volume".equals(id)) return Tr.t("Громкость") + " · " + Tr.t("клавиши");
        if ("killback".equals(id)) return Tr.t("Закрытие кнопкой «Назад»") + " · " + Tr.t("удержание");
        if ("recents".equals(id)) return Tr.t("Недавние") + " · " + Tr.t("карточки");
        if ("diag".equals(id)) return Tr.t("Диагностика") + " · " + Tr.t("терминал");
        if ("lock".equals(id)) return Tr.t("Экран блокировки") + " · " + Tr.t("календарь");
        if ("shade".equals(id)) return Tr.t("Дата в шторке") + " · " + Tr.t("шапка");
        if ("cast".equals(id)) return Tr.t("Трансляция экрана") + " · " + Tr.t("значок");
        if ("side".equals(id)) return Tr.t("Боковая панель") + " · " + Tr.t("смарт-сайдбар");
        if ("alias".equals(id)) return Tr.t("Имена и значки") + " · " + Tr.t("приложения");
        if ("idle".equals(id)) return Tr.t("Простой приложений") + " · " + Tr.t("повтор");
        if ("restart".equals(id)) return Tr.t("Перезапуск приложения") + " · " + Tr.t("по кнопке назад");
        if ("vpn".equals(id)) return Tr.t("Без VPN") + " · " + Tr.t("проверка страны");
        if ("watchdog".equals(id)) return Tr.t("Сетевой сторож") + " · " + Tr.t("зависшие сокеты");
        if ("play".equals(id)) return Tr.t("Play Защита") + " · " + Tr.t("четыре ключа");
        if ("theme".equals(id)) return Tr.t("Оформление") + " · " + Tr.t("тема и отклик");
        if ("lang".equals(id)) return Tr.t("Язык") + " · " + Tr.t("подписи модуля");
        if ("about".equals(id)) return Tr.t("О приложении") + " · " + Tr.t("версия и автор");
        if ("launcher".equals(id)) return Tr.t("Иконка в лаунчере") + " · " + Tr.t("меню приложений");
        if ("order".equals(id)) return Tr.t("Порядок сегментов") + " · " + Tr.t("этот список");
        if ("reboots".equals(id)) return Tr.t("Перезапуск") + " · " + Tr.t("настройки, лаунчер, интерфейс");
        if ("backup".equals(id)) return Tr.t("Резервное копирование") + " · " + Tr.t("файл настроек");
        if ("prefs".equals(id)) return Tr.t("Настройки") + " · " + Tr.t("отклик кнопок");
        return id;
    }

    private boolean moduleKnown(String id) {
        for (int i = 0; i < MODULE_IDS.length; i++) {
            if (MODULE_IDS[i].equals(id)) {
                return true;
            }
        }
        return false;
    }

    private java.util.ArrayList<String> moduleOrder() {
        java.util.ArrayList<String> order = new java.util.ArrayList<String>();
        String raw = TargetStore.get(this, MODULE_ORDER, "");
        if (raw.length() > 0) {
            String[] parts = raw.split(",");
            for (int i = 0; i < parts.length; i++) {
                String id = parts[i].trim();
                if (moduleKnown(id) && !order.contains(id)) {
                    order.add(id);
                }
            }
        }
        for (int i = 0; i < MODULE_IDS.length; i++) {
            if (!order.contains(MODULE_IDS[i])) {
                order.add(MODULE_IDS[i]);
            }
        }
        boolean rawOrder = raw.length() > 0;
        if (rawOrder && raw.indexOf("traffic") < 0) {
            placeAfter(order, "ticker", "traffic");
        }
        if (rawOrder && raw.indexOf("shade") < 0) {
            placeAfter(order, "traffic", "shade");
        }
        if (rawOrder && raw.indexOf("side") < 0) {
            placeAfter(order, "cast", "side");
        }
        if (rawOrder && raw.indexOf("alias") < 0) {
            placeAfter(order, "side", "alias");
        }
        if (rawOrder && raw.indexOf("idle") < 0) {
            placeAfter(order, "alias", "idle");
        }
        if (rawOrder && raw.indexOf("restart") < 0) {
            placeAfter(order, "idle", "restart");
        }
        if (rawOrder && raw.indexOf("vpn") < 0) {
            placeAfter(order, "restart", "vpn");
        }
        if (rawOrder && raw.indexOf("watchdog") < 0) {
            placeAfter(order, "vpn", "watchdog");
        }
        if (rawOrder && raw.indexOf("play") < 0) {
            placeAfter(order, "watchdog", "play");
        }
        if (rawOrder && raw.indexOf("aod") < 0) {
            placeAfter(order, "island", "aod");
        }
        if (rawOrder && raw.indexOf("dev") < 0) {
            placeAfter(order, "aod", "dev");
        }
        if (rawOrder && raw.indexOf("desk") < 0) {
            placeAfter(order, "dev", "desk");
        }
        if (rawOrder && raw.indexOf("avatar") < 0) {
            placeAfter(order, "ticker", "avatar");
        }
        if (rawOrder && raw.indexOf("rings") < 0) {
            placeAfter(order, "aod", "rings");
        }
        if (rawOrder && raw.indexOf("status") < 0) {
            placeAfter(order, "traffic", "status");
        }
        if (rawOrder && raw.indexOf("nav") < 0) {
            placeAfter(order, "status", "nav");
        }
        if (rawOrder && raw.indexOf("killback") < 0) {
            placeAfter(order, "nav", "killback");
        }
        if (rawOrder && raw.indexOf("recents") < 0) {
            placeAfter(order, "killback", "recents");
        }
        if (rawOrder && raw.indexOf("diag") < 0) {
            placeAfter(order, "order", "diag");
        }
        if (rawOrder && raw.indexOf("lock") < 0) {
            placeAfter(order, "nav", "lock");
        }
        if (!"1".equals(TargetStore.get(this, "order_tail_v2", "0"))) {
            order.remove("prefs");
            order.remove("reboots");
            order.remove("theme");
            order.remove("lang");
            order.remove("about");
            order.add("prefs");
            order.add("theme");
            order.add("lang");
            order.add("reboots");
            order.add("about");
            TargetStore.put(this, "order_tail_v2", "1");
            saveModuleOrder(order);
        }
        if (!"1".equals(TargetStore.get(this, "order_head_v68", "0"))) {
            order.remove("mode");
            order.remove("intro");
            order.add(0, "mode");
            order.add(1, "intro");
            TargetStore.put(this, "order_head_v68", "1");
            saveModuleOrder(order);
        }
        return order;
    }

    private static void placeAfter(java.util.ArrayList<String> order, String after, String id) {
        order.remove(id);
        int at = order.indexOf(after);
        if (at < 0) {
            order.add(id);
        } else {
            order.add(at + 1, id);
        }
    }

    private void saveModuleOrder(java.util.ArrayList<String> order) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(order.get(i));
        }
        TargetStore.put(this, MODULE_ORDER, sb.toString());
    }

    private void moveModule(String id, int dir) {
        java.util.ArrayList<String> order = moduleOrder();
        int at = order.indexOf(id);
        int to = at + dir;
        if (at < 0 || to < 0 || to >= order.size()) {
            return;
        }
        order.remove(at);
        order.add(to, id);
        saveModuleOrder(order);
        recreate();
    }

    private LinearLayout moduleCard(String id) {
        if ("airplane".equals(id)) return airplaneCard();
        if ("mode".equals(id)) return modeCard();
        if ("intro".equals(id)) return introCard();
        if ("system".equals(id)) return systemHomeCard();
        if ("icons".equals(id)) return iconPackCard();
        if ("backup".equals(id)) return backupCard();
        if ("qs".equals(id)) return qsNamesEntry();
        if ("island".equals(id)) return islandEntry();
        if ("aod".equals(id)) return aodCard();
        if ("rings".equals(id)) return ringsCard();
        if ("dev".equals(id)) return devCard();
        if ("desk".equals(id)) return deskCard();
        if ("pct".equals(id)) return pctCard();
        if ("sticky".equals(id)) return stickyEntry();
        if ("actions".equals(id)) return actionCard();
        if ("ticker".equals(id)) return tickerCard();
        if ("avatar".equals(id)) return avatarCard();
        if ("traffic".equals(id)) return trafficCard();
        if ("status".equals(id)) return statusCard();
        if ("nav".equals(id)) return navCard();
        if ("volume".equals(id)) return volumeCard();
        if ("killback".equals(id)) return killBackCard();
        if ("recents".equals(id)) return recentsCard();
        if ("diag".equals(id)) return diagCard();
        if ("lock".equals(id)) return lockCard();
        if ("shade".equals(id)) return shadeDateCard();
        if ("cast".equals(id)) return castCard();
        if ("side".equals(id)) return sideCard();
        if ("alias".equals(id)) return aliasCard();
        if ("idle".equals(id)) return idleCard();
        if ("restart".equals(id)) return restartCard();
        if ("vpn".equals(id)) return vpnCard();
        if ("watchdog".equals(id)) return WatchdogCard.build(this);
        if ("play".equals(id)) return playCard();
        if ("theme".equals(id)) return themeCard();
        if ("prefs".equals(id)) return prefsCard();
        if ("lang".equals(id)) return langCard();
        if ("about".equals(id)) return aboutCard();
        if ("launcher".equals(id)) return launcherIconCard();
        if ("order".equals(id)) return moduleOrderEntry();
        if ("reboots".equals(id)) return rebootsCard();
        return card();
    }

    /** Карточки модуля заново, без перезапуска экрана. Сброс и перезапуск остаются под ними. */
    private void fillModuleColumns() {
        if (modulePrimary == null || moduleSecondary == null) {
            return;
        }
        modulePrimary.removeAllViews();
        moduleSecondary.removeAllViews();
        java.util.ArrayList<String> order = moduleOrder();
        boolean split = Screen.twoColumns(this);
        for (int i = 0; i < order.size(); i++) {
            boolean heavy = "aod".equals(order.get(i)) || "rings".equals(order.get(i))
                    || "status".equals(order.get(i)) || "dev".equals(order.get(i));
            LinearLayout host = !split || heavy ? modulePrimary : moduleSecondary;
            host.addView(moduleCard(order.get(i)), cardGap());
        }
        moduleShown = joinModule(order);
    }

    private void refreshModuleCards() {
        if (systemHome() || modulePrimary == null) {
            return;
        }
        String now = joinModule(moduleOrder());
        if (now.equals(moduleShown)) {
            return;
        }
        int y = scrollView == null ? 0 : scrollView.getScrollY();
        fillModuleColumns();
        if (scrollView != null) {
            scrollView.post(() -> scrollView.scrollTo(0, y));
        }
    }

    private String joinModule(java.util.ArrayList<String> order) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(order.get(i));
        }
        return sb.toString();
    }

    private LinearLayout aodCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Выключенный экран")));
        card.addView(title(Tr.t("Экран AOD"), 20, true));
        card.addView(body(Tr.t("Дополнительный рисунок поверх уже открытого экрана AOD. Прошивка не отдаёт список своих тем наружу, поэтому календарь не становится отдельным циферблатом: он рисуется на холсте Интерфейса, когда экран погашен, в дремоте или на очень тусклой блокировке. «Поверх» кладёт блок на чужой рисунок и не закрашивает холст. «Вместо всего» заливает холст чёрным и оставляет только этот блок.")));
        card.addView(new AodPreview(this), topGap());
        Button fullPreview = button(Tr.t("Календарь на весь экран"), Look.text, Look.chip);
        fullPreview.setOnClickListener(v -> AodPreview.showFull(this));
        card.addView(fullPreview, topGap());
        card.addView(body(Tr.t("Окно выше повторяет часы, дату, размер и сетку по текущим тумблерам. Это не сам AOD. «На весь экран» открывает то же самое без карточки вокруг, чтобы оценить место.")));
        choiceRow(card, Tr.t("Календарь"), "aod_cal", "0",
                new String[] {"0", "1", "2"},
                new String[] {Tr.t("Выкл"), Tr.t("Поверх"), Tr.t("Вместо всего")});
        card.addView(body(Tr.t("Часы, день недели и дата — отдельные строки своего блока. У каждой свой выключатель, размер и, где нужно, шаблон SimpleDateFormat. Пустое поле возвращает пример. HH — часы, mm — минуты, d — число, MMMM — месяц словом, yyyy — год.")));
        card.addView(devSwitch("aod_part_time", Tr.t("Часы в блоке календаря"), "1"));
        card.addView(body(Tr.t("Включено — модуль рисует свои часы над сеткой. Выключено — этой строки нет, штатные часы AOD, если они включены в системе, остаются.")));
        choiceRow(card, Tr.t("Размер часов"), "aod_time_scale", "160",
                new String[] {"80", "100", "120", "130", "160", "190", "220", "240"},
                new String[] {"80%", "100%", "120%", "130%", "160%", "190%", "220%", "240%"});
        textPref(card, Tr.t("Формат часов"), "aod_time_pat", "HH:mm", "HH:mm");
        card.addView(devSwitch("aod_part_week", Tr.t("День недели"), "1"));
        card.addView(body(Tr.t("Отдельная строка словами, например «понедельник». Это не шапка таблицы Пн–Вс.")));
        choiceRow(card, Tr.t("Размер дня недели"), "aod_week_scale", "130",
                new String[] {"80", "100", "120", "130", "150", "160", "190", "220"},
                new String[] {"80%", "100%", "120%", "130%", "150%", "160%", "190%", "220%"});
        card.addView(devSwitch("aod_part_date", Tr.t("Дата"), "1"));
        card.addView(body(Tr.t("Число, месяц и год под днём недели. День недели сюда лучше не писать, иначе он будет дважды.")));
        choiceRow(card, Tr.t("Размер даты"), "aod_date_scale", "140",
                new String[] {"80", "100", "130", "140", "160", "170", "200", "230"},
                new String[] {"80%", "100%", "130%", "140%", "160%", "170%", "200%", "230%"});
        textPref(card, Tr.t("Формат даты"), "aod_date_pat", "d MMMM yyyy", "d MMMM yyyy");
        card.addView(devSwitch("aod_part_grid", Tr.t("Сетка месяца"), "1"));
        card.addView(body(Tr.t("Таблица чисел текущего месяца. Выключено — остаются только включённые строки выше, без клеток.")));
        choiceRow(card, Tr.t("Размер календаря"), "aod_cal_scale", "60",
                new String[] {"34", "38", "42", "46", "50", "60", "75", "100", "125", "150", "180", "200"},
                new String[] {"34%", "38%", "42%", "46%", "50%", "60%", "75%", "100%", "125%", "150%", "180%", "200%"});
        choiceRow(card, Tr.t("Место календаря"), "aod_cal_anchor", "under",
                new String[] {"opp", "slot", "over", "under", "texts", "low", "moji", "corners"},
                new String[] {Tr.t("Напротив"), Tr.t("На месте часов"), Tr.t("Над часами"), Tr.t("Под часами"), Tr.t("Под текстом"), Tr.t("Под значками"), Tr.t("Под стикером"), Tr.t("По углам")});
        card.addView(body(Tr.t("«Напротив» смотрит, где стоит штатный блок AOD. Если он в нижней половине, календарь модуля встаёт сверху. Если штатный блок сверху, календарь уходит вниз. Так они не лежат друг на друге. «Вместо всего» всё равно закрашивает холст и рисует часы заново раз в минуту, в полночь дата меняется сама.")));
        choiceRow(card, Tr.t("Дополнительный сдвиг вниз"), "aod_cal_shift", "0",
                new String[] {"0", "16", "32", "48", "72", "110", "160", "220"},
                new String[] {"0", "16", "32", "48", "72", "110", "160", "220"});
        card.addView(devSwitch("aod_dodge", Tr.t("Обходить занятое место"), "1"));
        card.addView(body(Tr.t("Обход опускает календарь ниже уже занятых видов, в том числе стикера Bitmoji, если его высота не на весь экран. Вид, который рисует только в холст и не создаёт отдельную вью, этим обходом не сдвигается: тогда место задаётся вручную.")));
        card.addView(devSwitch("aod_plate", Tr.t("Тёмная подложка"), "0"));
        card.addView(body(Tr.t("Прямоугольник под календарём, чтобы цифры читались на пёстром фоне. На чужой текст она тоже ляжет, поэтому по умолчанию выключена.")));
        card.addView(title(Tr.t("Сетка"), 18, true));
        card.addView(body(Tr.t("Клетка — квадрат. Число стоит в его середине по чернилам цифры, не по пустому ящику шрифта. Шапка Пн–Вс — это не строка «понедельник» над часами.")));
        card.addView(devSwitch("aod_grid_border", Tr.t("Границы клеток"), "0"));
        card.addView(body(Tr.t("Тонкая рамка вокруг каждой клетки. Нужна, чтобы видеть, где середина. На сам AOD её можно выключить, когда место уже понятно.")));
        card.addView(devSwitch("aod_num_center", Tr.t("Числа по центру клетки"), "1"));
        choiceRow(card, Tr.t("Вид сетки"), "aod_grid_style", "full",
                new String[] {"full", "nohead", "week", "dots", "round", "cross", "solo", "frame", "mono", "work",
                        "past", "near", "col", "lines", "ticks", "big", "plus", "two", "iso", "hollow",
                        "sunday", "bar", "corners", "meter", "tight", "fade", "wend", "spine", "row", "quiet"},
                new String[] {Tr.t("Месяц"), Tr.t("Без шапки"), Tr.t("Неделя"), Tr.t("Точки"), Tr.t("Круги"), Tr.t("Крест"), Tr.t("Одно"), Tr.t("Обод"), Tr.t("Ровно"), Tr.t("Будни"),
                        Tr.t("Прошлое"), Tr.t("Рядом"), Tr.t("Столбец"), Tr.t("Линии"), Tr.t("Шкала"), Tr.t("Крупно"), Tr.t("Плюс"), Tr.t("Две"), Tr.t("Номера"), Tr.t("Контур"),
                        Tr.t("Вс"), Tr.t("Планка"), Tr.t("Углы"), Tr.t("Доля"), Tr.t("Плотно"), Tr.t("Дальше"), Tr.t("Выходные"), Tr.t("Ось"), Tr.t("Ряд"), Tr.t("Тихо")});
        card.addView(body(Tr.t("Месяц — вся таблица. Без шапки убирает Пн–Вс. Неделя и Ряд оставляют строку сегодня. Точки — числа у сегодня и выходных. Круги обводят клетки. Крест — строка и столбец сегодня. Одно — только сегодня. Обод — рамка вокруг месяца. Ровно красит все дни одинаково. Будни прячет выходные. Прошлое тускнит уже прошедшие дни. Рядом показывает сегодня и два дня в обе стороны, остальное точками. Столбец оставляет числа только в колонке сегодняшнего дня недели. Линии рисуют черту под каждым рядом. Шкала — полоска «какой сегодня день месяца». Крупно увеличивает сегодня. Плюс — сегодня и четыре соседние клетки. Две — эта неделя и следующая. Номера пишет номер недели слева. Контур рисует цифры обводкой. Вс красит только воскресенье. Планка рисует голубую черту под шапкой Пн–Вс. Углы — первое, последнее и сегодня. Доля — та же полоска с подписью «день / дней». Плотно сдвигает ряды. Дальше тускнит ещё не наступившие дни. Выходные оставляет субботу, воскресенье и сегодня. Ось проводит линию по столбцу сегодня. Тихо оставляет все числа, но ярко только сегодня.")));
        choiceRow(card, Tr.t("Отступ сетки от краёв"), "aod_cal_inset", "0",
                new String[] {"0", "12", "24", "40"},
                new String[] {Tr.t("Плотно"), "12", "24", "40"});
        card.addView(body(Tr.t("Пустое поле слева и справа от всей таблицы. «Плотно» — таблица шире.")));
        choiceRow(card, Tr.t("Зазор строк сетки"), "aod_row_gap", "86",
                new String[] {"70", "86", "100", "120"},
                new String[] {Tr.t("Плотнее"), Tr.t("Как сейчас"), Tr.t("Свободнее"), Tr.t("Широко")});
        card.addView(body(Tr.t("Расстояние между рядами чисел. «Как сейчас» — прежняя плотность.")));
        choiceRow(card, Tr.t("Зазор столбцов"), "aod_col_gap", "0",
                new String[] {"0", "2", "4", "8"},
                new String[] {Tr.t("Нет"), "2", "4", "8"});
        card.addView(body(Tr.t("Дополнительный промежуток между столбцами Пн–Вс, в dp. Ноль — клетки вплотную.")));
        choiceRow(card, Tr.t("Подъём шапки Пн–Вс"), "aod_week_lift", "6",
                new String[] {"0", "6", "12", "18"},
                new String[] {Tr.t("Нет"), Tr.t("Чуть выше"), Tr.t("Выше"), Tr.t("Ещё выше")});
        card.addView(body(Tr.t("Поднимает буквы Пн–Вс над первым рядом чисел. Это шапка таблицы, не день недели словами.")));
        choiceRow(card, Tr.t("Размер шапки Пн–Вс"), "aod_head_scale", "100",
                new String[] {"80", "100", "120", "140"},
                new String[] {Tr.t("Мельче"), Tr.t("Как есть"), Tr.t("Крупнее"), Tr.t("Крупно")});
        choiceRow(card, Tr.t("Начертание чисел"), "aod_day_weight", "normal",
                new String[] {"light", "normal", "bold"},
                new String[] {Tr.t("Тонкие"), Tr.t("Обычные"), Tr.t("Жирные")});
        choiceRow(card, Tr.t("Размер чисел"), "aod_day_size", "100",
                new String[] {"50", "70", "80", "100", "120", "130", "160", "190"},
                new String[] {"50%", "70%", "80%", "100%", "120%", "130%", "160%", "190%"});
        choiceRow(card, Tr.t("Сегодня"), "aod_today", "ring",
                new String[] {"ring", "fill", "cell", "square", "invert", "bar", "dot", "none"},
                new String[] {Tr.t("Кольцо"), Tr.t("Круг"), Tr.t("Клетка"), Tr.t("Рамка"), Tr.t("Белое"), Tr.t("Полоса"), Tr.t("Точка"), Tr.t("Нет")});
        card.addView(body(Tr.t("Метка только у сегодняшнего числа. Кольцо — обводка круга. Круг — голубая заливка кругом: на чёрном AOD цифра за краем круга пропадает. Клетка заливает весь квадрат клетки, цифра чёрная и рисуется поверх, целиком. Рамка — обводка квадрата. Белое заливает клетку белым, цифра чёрная. Полоса — черта под числом. Точка — метка у нижнего края клетки. Раз в минуту блок чуть сдвигается, чтобы не выжигать один пиксель. Кольцо камеры не сдвигается.")));
        addPreview(card, "grid");
        View noteSplit = new View(this);
        noteSplit.setBackgroundColor(Look.line);
        LinearLayout.LayoutParams noteSplitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        noteSplitLp.topMargin = dp(16);
        noteSplitLp.bottomMargin = dp(8);
        card.addView(noteSplit, noteSplitLp);
        card.addView(title(Tr.t("Уведомления на AOD"), 18, true));
        card.addView(body(Tr.t("Дополнительный слой значков поверх того, что уже рисует система. Штатная полоса при этом не прячется: оба слоя видны сразу, поэтому значки могут лечь друг на друга.")));
        TextView noteThought = body(Tr.t("Штатные новые уведомления на AOD можно отключить в системных настройках всегда включённого экрана, а уже висящие смахнуть вручную. Тогда останется только слой модуля, и наложения не будет. Это не тумблер модуля, а способ совместить два источника."));
        noteThought.setTypeface(Typeface.defaultFromStyle(Typeface.ITALIC));
        card.addView(noteThought);
        choiceRow(card, Tr.t("Значки уведомлений"), "aod_notes", "0",
                new String[] {"0", "1"},
                new String[] {Tr.t("Выкл"), Tr.t("Поверх")});
        choiceRow(card, Tr.t("Ряды значков"), "aod_notes_rows", "3",
                new String[] {"2", "3"},
                new String[] {Tr.t("2 ряда"), Tr.t("3 ряда")});
        choiceRow(card, Tr.t("Место значков"), "aod_notes_at", "bottom",
                new String[] {"bottom", "clock", "free"},
                new String[] {Tr.t("Внизу"), Tr.t("Под часами"), Tr.t("В свободном месте")});
        card.addView(body(Tr.t("Значки берутся у слушателя уведомлений Интерфейса. «Поверх» рисует их дополнительно, штатные при этом не прячутся. Пустые пакеты ниже можно исключить.")));
        textPref(card, Tr.t("Не рисовать пакеты"), "aod_note_skip", "", "com.android.mms, com.whatsapp");
        card.addView(body(Tr.t("Имена пакетов через запятую. Эти уведомления модуль на AOD не рисует. Пусто — рисуются все, что висят.")));
        addPreview(card, "aodnotes");
        Button batt = button(Tr.t("Не ограничивать батарею модуля"), Look.text, Look.chip);
        batt.setOnClickListener(v -> SelfPower.ask(this));
        card.addView(batt, topGap());
        Button restart = button(Tr.t("Перезапустить SystemUI (Интерфейс)"), Look.onAccent, Look.accent);
        restart.setOnClickListener(v -> restartSystemUi());
        card.addView(restart, topGap());
        return card;
    }

    private LinearLayout ringsCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Выключенный экран")));
        card.addView(title(Tr.t("Кольца на AOD"), 20, true));
        boolean profi = appInstalled("com.lonelycatgames.PM");
        card.addView(body(Tr.t("Кольцо вокруг выреза, пока экран погашен. Голубое — пропущенный звонок только от телефона. Зелёное — непрочитанное SMS только от приложения сообщений, не от мессенджеров. Пурпурное — письмо Gmail. Фиолетовое — ProfiMail Go, блок появляется, когда это приложение установлено, код из модуля не убран. Жёлтое — Telegram, пакет по умолчанию ir.p2021.telegraph, его можно заменить. «Друг за другом» кладёт кольца одно внутри другого: отступ и толщина каждого свои. «Долями» берёт одно кольцо и режет его по числу уведомлений: одно уведомление — целый круг, два — две дуги. Тумблер «Прятать штатный значок» убирает системную иконку этого уведомления с AOD, кольцо при этом остаётся. Если в этом процессе очередь уведомлений пустая, кольцо не из чего рисовать: в журнале будет строка «кольца AOD без данных».")));
        addPreview(card, "rings");
        card.addView(devSwitch("aod_miss", Tr.t("Пропущенный звонок"), "0"));
        card.addView(devSwitch("aod_sms", Tr.t("Непрочитанное SMS"), "0"));
        card.addView(devSwitch("aod_gmail", Tr.t("Непрочитанное письмо Gmail"), "0"));
        if (profi) {
            card.addView(devSwitch("aod_profi", Tr.t("Непрочитанное письмо ProfiMail Go"), "0"));
        }
        card.addView(devSwitch("aod_tg", Tr.t("Уведомление Telegram"), "0"));
        textPref(card, Tr.t("Пакет Telegram"), "aod_tg_pkg", "ir.p2021.telegraph", "ir.p2021.telegraph");
        choiceRow(card, Tr.t("Как рисовать несколько"), "aod_ring_mode", "nest",
                new String[]{"nest", "split"},
                new String[]{Tr.t("Друг за другом"), Tr.t("Долями")});
        choiceRow(card, Tr.t("Мигание"), "aod_ring_blink", "0",
                new String[]{"0", "5", "10", "15", "30"},
                new String[]{Tr.t("Горит ровно"), Tr.t("Раз в 5 с"), Tr.t("Раз в 10 с"), Tr.t("Раз в 15 с"), Tr.t("Раз в 30 с")});
        choiceRow(card, Tr.t("Плавность затухания"), "aod_ring_fade", "600",
                new String[]{"0", "300", "600", "1200", "2000"},
                new String[]{Tr.t("Резко"), Tr.t("Быстро"), Tr.t("Плавно"), Tr.t("Медленно"), Tr.t("Очень плавно")});
        card.addView(body(Tr.t("Ноль оставляет кольцо горящим. Период — полный круг: загорелось, погасло. Плавность — сколько миллисекунд занимает край, не весь период. Кольцо по-прежнему рисуется только если в этом процессе есть уведомление или значок. Если данных нет, в журнале строка «кольца AOD без данных».")));
        card.addView(devSwitch("aod_ring_hide", Tr.t("Прятать штатный значок на AOD"), "0"));
        card.addView(body(Tr.t("Отступ считается от края выреза, не от центра экрана. Толщина — ширина линии. На обычном экране полосы ниже рисуют те же круги вокруг настоящего выреза, ждать погашенный экран не нужно.")));
        Button live = button(Tr.t("Кольца на этом экране"), 0xFFFFFFFF, 0xFF2563EB);
        live.setOnClickListener(v -> RingLive.show(this));
        card.addView(live, topGap());
        return card;
    }

    private LinearLayout statusCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Верхняя полоса")));
        card.addView(title(Tr.t("Статус-бар"), 20, true));
        card.addView(devSwitch("sb_stock", Tr.t("Полоса как в системе"), "0"));
        card.addView(body(Tr.t("Включённый тумблер выключает весь мод полосы: значки не двигаются, предел уведомлений не поднимается, свой GPS, подписи оператора и Wi-Fi, сдвиг часов и перенос своих приложений в ряд индикаторов не применяются. Полоса остаётся такой, какой её сделала прошивка. Шкалы ниже в этом режиме не действуют.")));
        card.addView(body(Tr.t("Макет ниже показывает видимую полосу и серую зону за её краем. Если точка ушла в серое, на телефоне значок тоже за пределами экрана: крути вертикаль обратно к нулю или смотри подпись под макетом. Минус по горизонтали у уведомлений тянет их влево, к часам и к вырезу камеры, в том числе в двух строках.")));
        statusLive = new StatusBoard(this);
        card.addView(statusLive, topGap());
        scale(card, Tr.t("Размер уведомлений"), "sb_note_scale", 40, 220, 100, "%");
        scale(card, Tr.t("Отступ уведомлений"), "sb_note_gap", -80, 48, 0, " dp");
        scale(card, Tr.t("Уведомления влево или вправо"), "sb_note_dx", -220, 80, 0, " dp");
        scale(card, Tr.t("Уведомления вверх или вниз"), "sb_note_dy", -80, 80, 0, " dp");
        scale(card, Tr.t("Промежуток рядов уведомлений"), "sb_note_vgap", -150, 72, 8, " dp");
        scale(card, Tr.t("Размер индикаторов"), "sb_sys_scale", 40, 220, 100, "%");
        scale(card, Tr.t("Отступ индикаторов"), "sb_sys_gap", -48, 48, 0, " dp");
        scale(card, Tr.t("Индикаторы влево или вправо"), "sb_sys_dx", -160, 80, 0, " dp");
        scale(card, Tr.t("Индикаторы вверх или вниз"), "sb_sys_dy", -80, 80, 0, " dp");
        scale(card, Tr.t("Промежуток рядов индикаторов"), "sb_sys_vgap", -150, 72, 8, " dp");
        scale(card, Tr.t("Вся полоса вверх или вниз"), "sb_shift_y", -48, 48, 0, " dp");
        scale(card, Tr.t("Часы и дата влево или вправо"), "sb_clock_dx", -180, 180, 0, " dp");
        card.addView(body(Tr.t("Месячного календаря в статус-баре нет: эта шкала сдвигает часы и дату, чтобы центр не попадал в вырез камеры. Минус — влево, плюс — вправо.")));
        Button wipe = button(Tr.t("Сбросить все шкалы"), Look.text, Look.chip);
        wipe.setOnClickListener(v -> confirmScales());
        card.addView(wipe, topGap());
        Button stock = button(Tr.t("Вернуть полосу как в системе"), Look.text, Look.chip);
        stock.setOnClickListener(v -> confirmStock());
        card.addView(stock, topGap());
        card.addView(body(Tr.t("«Как в системе» выключает две строки, забывает ряды и закреп и больше не двигает индикаторы. Пока шкалы индикаторов на нуле и две строки выключены, модуль их не трогает, кроме значков, которые закреплены слева, справа или по центру: они всё равно встают на выбранное место, а сосед сдвигается. Уведомления при включённом тумблере ниже рисуются значками, а не точкой. Точка появляется только когда они уже не входят даже во второй ряд. Если значков по-прежнему три, нажми «Перезапустить строку состояния»: предел прошивки читается заново.")));
        card.addView(devSwitch("sb_two", Tr.t("Две строки"), "0"));
        card.addView(devSwitch("sb_notes_all", Tr.t("Все уведомления, без точки"), "1"));
        card.addView(body(Tr.t("Выключено — снова три значка и точка, как в прошивке. Включено — значки вместо точки, пока они входят в полосу. Тумблер сам решает, поднимать ли предел. Раньше предел поднимался на каждом измерении полосы, даже когда тумблер был выключен. Если точка не вернулась сразу, нажми «Перезапустить строку состояния» один раз: Интерфейс заново прочитает флаг.")));
        choiceRow(card, Tr.t("Ширина слота уведомления"), "sb_note_slot", "0",
                new String[]{"0", "14", "18", "22", "28"},
                new String[]{Tr.t("Как есть"), "14 dp", "18 dp", "22 dp", "28 dp"});
        card.addView(body(Tr.t("«Как есть» берёт ширину системной клетки, она часто огромная, и значки разъезжаются. Остальные значения сажают их плотнее. Минус у отступа сверху сдвигает их ещё ближе, вплоть до наложения.")));
        choiceRow(card, Tr.t("При капсуле оставить"), "sb_island_keep", "3",
                new String[]{"0", "1", "2", "3", "4", "5"},
                new String[]{Tr.t("Не прятать"), "1", "2", "3", "4", "5"});
        card.addView(body(Tr.t("Когда капсула раскрыта, слева остаётся столько значков, остальные под ней прячутся. В двух строках столько же в каждом ряду, например 3 и 3.")));
        choiceRow(card, Tr.t("Зазор у выреза"), "sb_cut_gap", "16",
                new String[]{"0", "8", "16", "24", "32"},
                new String[]{Tr.t("Нет"), "8 dp", "16 dp", "24 dp", "32 dp"});
        card.addView(devSwitch("sb_cross_hole", Tr.t("Можно заходить за вырез"), "0"));
        card.addView(body(Tr.t("Пока выключено, уведомления и индикаторы не пересекают вырез камеры и не сливаются друг с другом. В двух строках зазор не держится: ряды и так выше и ниже выреза. Тумблер разрешает заходить за вырез и в одной строке.")));
        choiceRow(card, Tr.t("Что в две строки"), "sb_two_what", "both",
                new String[]{"both", "notes", "icons"},
                new String[]{Tr.t("Всё"), Tr.t("Только уведомления"), Tr.t("Только индикаторы")});
        choiceRow(card, Tr.t("Порядок уведомлений"), "sb_note_order", "seq",
                new String[]{"seq", "odd"},
                new String[]{Tr.t("Подряд"), Tr.t("Через один")});
        choiceRow(card, Tr.t("Сотовые значки"), "sb_sim", "both",
                new String[]{"both", "1", "2"},
                new String[]{Tr.t("Обе SIM"), Tr.t("Только первая"), Tr.t("Только вторая")});
        card.addView(devSwitch("sb_keep_ends", Tr.t("Часы и батарею не трогать"), "1"));
        card.addView(body(Tr.t("Индикатор без своего ряда остаётся сверху. «Обе клетки» вынимает его из двойной полосы. Пункт «Уведомления» в списке рядов — это вся левая группа. Отдельное приложение, например CF.lumen, добавляется там же кнопкой снизу: поставь ему «Справа», и значок уйдёт к индикаторам. Ключ VPN — это пункт VPN, ему тоже можно поставить «Справа». Сброс сдвига есть у каждой такой шкалы.")));
        Button rows = button(Tr.t("Ряды и исключения индикаторов"), Look.onAccent, Look.accent);
        rows.setOnClickListener(v -> startActivity(new Intent(this, StatusIconsActivity.class)));
        card.addView(rows, topGap());
        Button restartBar = button(Tr.t("Перезапустить строку состояния"), Look.onAccent, Look.accent);
        restartBar.setOnClickListener(v -> restartSystemUi());
        card.addView(restartBar, topGap());
        card.addView(devSwitch("sb_gps_old", Tr.t("Старая иконка GPS"), "0"));
        card.addView(body(Tr.t("Мишень из Android 4 вместо системного значка геолокации. Пока приёмник ищет, мишень без точки и моргает. Когда координаты есть, в центре горит точка и моргание прекращается.")));
        return card;
    }

    private LinearLayout navCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Навигация")));
        card.addView(title(Tr.t("Кнопки навигации"), 20, true));
        card.addView(body(Tr.t("«Не трогать» стоит первым у каждого жеста: клавиша остаётся системной, модуль её не забирает. «Ничего» — жест модуля выключен, но соседние варианты этой же кнопки, если заданы, по-прежнему могут её перехватить. «Обычное «Домой»» пропускает короткое нажатие. Удержание «Назад» со значением «Закрыть приложение» гасит приложение в фокусе: короткое нажатие остаётся обычным «Назад».")));
        addPreview(card, "nav");
        choiceRow(card, Tr.t("Удержание «Недавние»"), "nav_recent", "none",
                new String[]{"pass", "none", "shade", "qs", "power", "settings", "camera", "sleep"},
                new String[]{Tr.t("Не трогать"), Tr.t("Ничего"), Tr.t("Уведомления"), Tr.t("Быстрые"), Tr.t("Питание"), Tr.t("Настройки"), Tr.t("Камера"), Tr.t("Сон")});
        choiceRow(card, Tr.t("Обычное «Домой»"), "nav_home", "home",
                new String[]{"pass", "home", "shade", "qs", "power", "settings", "camera", "sleep", "recents", "circle"},
                new String[]{Tr.t("Не трогать"), Tr.t("Обычное «Домой»"), Tr.t("Уведомления"), Tr.t("Быстрые"), Tr.t("Питание"), Tr.t("Настройки"), Tr.t("Камера"), Tr.t("Сон"), Tr.t("Недавние"), Tr.t("Обведи и найди")});
        choiceRow(card, Tr.t("Двойной тап «Домой»"), "nav_home2", "none",
                new String[]{"pass", "none", "shade", "qs", "power", "settings", "camera", "sleep", "recents"},
                new String[]{Tr.t("Не трогать"), Tr.t("Ничего"), Tr.t("Уведомления"), Tr.t("Быстрые"), Tr.t("Питание"), Tr.t("Настройки"), Tr.t("Камера"), Tr.t("Сон"), Tr.t("Недавние")});
        choiceRow(card, Tr.t("Удержание «Домой»"), "nav_home_hold", "none",
                new String[]{"pass", "none", "shade", "qs", "power", "settings", "camera", "sleep", "recents", "circle"},
                new String[]{Tr.t("Не трогать"), Tr.t("Ничего"), Tr.t("Уведомления"), Tr.t("Быстрые"), Tr.t("Питание"), Tr.t("Настройки"), Tr.t("Камера"), Tr.t("Сон"), Tr.t("Недавние"), Tr.t("Обведи и найди")});
        choiceRow(card, Tr.t("Удержание «Назад»"), "nav_back_hold", "none",
                new String[]{"pass", "none", "kill", "shade", "qs", "power", "settings", "camera", "sleep", "recents", "circle"},
                new String[]{Tr.t("Не трогать"), Tr.t("Ничего"), Tr.t("Закрыть приложение"), Tr.t("Уведомления"), Tr.t("Быстрые"), Tr.t("Питание"), Tr.t("Настройки"), Tr.t("Камера"), Tr.t("Сон"), Tr.t("Недавние"), Tr.t("Обведи и найди")});
        choiceRow(card, Tr.t("Сколько держать «Назад»"), KillBack.KEY_MS, "300",
                new String[]{"300", "500", "700", "1000"},
                new String[]{Tr.t("300 мс"), Tr.t("500 мс"), Tr.t("700 мс"), Tr.t("1 с")});
        Button killList = button(Tr.t("Белый список «Назад»"), Look.onAccent, Look.accent);
        killList.setOnClickListener(v -> startActivity(new Intent(this, KillListActivity.class)));
        card.addView(killList, topGap());
        card.addView(body(Tr.t("Уведомления раскрывают шторку. Быстрые — панель переключателей. Питание — меню выключения, если Интерфейс его отдаёт, иначе панель переключателей. Настройки и камера открывают свой экран. Сон гасит экран. Недавние доступны на двойном тапе «Домой». «Обведи и найди» открывает жест Google.")));
        View vibeLine = new View(this);
        vibeLine.setBackgroundColor(dividerColor);
        LinearLayout.LayoutParams vibeGap = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        vibeGap.topMargin = dp(18);
        vibeGap.bottomMargin = dp(6);
        card.addView(vibeLine, vibeGap);
        card.addView(title(Tr.t("Вибрация"), 16, true));
        card.addView(body(Tr.t("Отдельный отклик клавиш. Обычное «Домой» — один удар. Своё действие — три удара подряд, заметно сильнее. Ноль на шкале выключает вибрацию.")));
        slider(card, Tr.t("Вибрация обычного «Домой»"), "nav_buzz_home", 60);
        slider(card, Tr.t("Вибрация своего действия"), "nav_buzz_act", 80);
        return card;
    }

    private LinearLayout killBackCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Навигация")));
        card.addView(title(Tr.t("Закрытие кнопкой «Назад»"), 20, true));
        card.addView(body(Tr.t("Тот же порог, что в карточке «Кнопки навигации». Тумблер ниже включает закрытие, даже если в списке «Удержание «Назад»» стоит «Ничего» или «Не трогать». Белый список общий. Короткое нажатие не перехватывается.")));
        addPreview(card, "killback");
        card.addView(devSwitch(KillBack.KEY_ON, Tr.t("Закрывать удержанием «Назад»"), "0"));
        choiceRow(card, Tr.t("Сколько держать"), KillBack.KEY_MS, "300",
                new String[]{"300", "500", "700", "1000"},
                new String[]{Tr.t("300 мс"), Tr.t("500 мс"), Tr.t("700 мс"), Tr.t("1 с")});
        card.addView(body(Tr.t("Белый список и защита системных пакетов закрытие отменяют и пишут свою надпись. Системный тост этот мод не показывает. Надпись та же, что у «Без VPN»: снизу по центру, своим текстом.")));
        choiceRow(card, Tr.t("Сколько держать надпись"), "plate_sec", "4",
                new String[]{"2", "4", "6", "8"},
                new String[]{Tr.t("2 с"), Tr.t("4 с"), Tr.t("6 с"), Tr.t("8 с")});
        choiceRow(card, Tr.t("Где рисовать"), "plate_at", "bottom",
                new String[]{"bottom", "top", "mid"},
                new String[]{Tr.t("Снизу по центру"), Tr.t("Сверху по центру"), Tr.t("По центру")});
        choiceRow(card, Tr.t("Рамка"), "plate_frame", "1",
                new String[]{"1", "0"},
                new String[]{Tr.t("Есть"), Tr.t("Нет")});
        choiceRow(card, Tr.t("Вид"), "plate_look", "dark",
                new String[]{"dark", "light", "graphite", "blue", "green", "red", "amber"},
                new String[]{Tr.t("Тёмная"), Tr.t("Светлая"), Tr.t("Графит"), Tr.t("Синяя"), Tr.t("Зелёная"), Tr.t("Красная"), Tr.t("Янтарная")});
        choiceRow(card, Tr.t("Размер текста"), "plate_size", "15",
                new String[]{"11", "13", "15", "17", "20", "22"},
                new String[]{"11", "13", "15", "17", "20", "22"});
        choiceRow(card, Tr.t("Обводка букв"), "plate_ink", "0",
                new String[]{"0", "1", "2"},
                new String[]{Tr.t("Нет"), Tr.t("Тонкая"), Tr.t("Жирная")});
        choiceRow(card, Tr.t("Скругление"), "plate_round", "20",
                new String[]{"8", "20", "28"},
                new String[]{Tr.t("Почти квадрат"), Tr.t("Как системная"), Tr.t("Сильнее")});
        card.addView(devSwitch("plate_bold", Tr.t("Жирный текст надписи"), "0"));
        card.addView(body(Tr.t("В тексте {name} заменяется именем приложения. Пустое поле вернёт фразу «Приложение {name} закрыто.». Время и место общие с надписью «Без VPN».")));
        EditText toastText = field(TargetStore.get(this, "kill_toast", ""));
        toastText.setSingleLine(false);
        toastText.setMinLines(2);
        toastText.setHint(Tr.t("Приложение {name} закрыто."));
        remember(toastText, "kill_toast");
        card.addView(toastText, topGap());
        Button list = button(Tr.t("Белый список приложений"), Look.onAccent, Look.accent);
        list.setOnClickListener(v -> startActivity(new Intent(this, KillListActivity.class)));
        card.addView(list, topGap());
        String creditText = "Эта часть модуля портирована из KillAppNow. Оригинал: https://github.com/samahmed/KillAppNow";
        String link = "https://github.com/samahmed/KillAppNow";
        SpannableString creditSpan = new SpannableString(creditText);
        int linkAt = creditText.indexOf(link);
        if (linkAt >= 0) {
            creditSpan.setSpan(new android.text.style.UnderlineSpan(), linkAt, linkAt + link.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        TextView credit = new TextView(this);
        credit.setText(creditSpan);
        credit.setTextColor(bodyColor);
        credit.setTypeface(Look.face, Typeface.ITALIC);
        credit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        credit.setPadding(0, dp(14), 0, 0);
        credit.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link)));
            } catch (Throwable ignored) {
            }
        });
        card.addView(credit);
        return card;
    }

    private LinearLayout lockCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Блокировка")));
        card.addView(title(Tr.t("Экран блокировки"), 20, true));
        card.addView(body(Tr.t("Календарь месяца встаёт над часами блокировки. Пальцем его можно сдвинуть, место запоминается. Имя сети пишется, пока экран включён.")));
        addPreview(card, "lock");
        choiceRow(card, Tr.t("Календарь"), "lock_cal", "off",
                new String[]{"off", "month"},
                new String[]{Tr.t("Нет"), Tr.t("Месяц")});
        card.addView(devSwitch("lock_cal_head", Tr.t("Название месяца"), "1"));
        card.addView(devSwitch("lock_cal_week", Tr.t("Дни недели"), "1"));
        card.addView(devSwitch("lock_cal_mark", Tr.t("Выделить сегодня"), "1"));
        card.addView(devSwitch("lock_cal_frame", Tr.t("Рамка вокруг календаря"), "1"));
        card.addView(devSwitch("lock_cal_aod", Tr.t("Показывать этот календарь на AOD"), "0"));
        choiceRow(card, Tr.t("Размер"), "lock_cal_scale", "100",
                new String[]{"70", "85", "100", "120", "150"},
                new String[]{"70%", "85%", "100%", "120%", "150%"});
        slider(card, Tr.t("Предел хода на AOD, dp"), "lock_cal_roam", 16);
        scale(card, Tr.t("Календарь влево или вправо"), "lock_cal_dx", -180, 180, 0, " dp");
        card.addView(body(Tr.t("Шкала сдвигает календарь блокировки влево или вправо. Холст перечитывает число примерно раз в секунду, перезапуск Интерфейса для этого не нужен. Если сдвиг всё же застыл, кнопка ниже перезапускает SystemUI. На AOD отдельный календарь погашенного экрана сам гуляет по ширине. Кольца вокруг выреза с места не сходят.")));
        Button restartLock = button(Tr.t("Перезапустить Интерфейс"), Look.onAccent, Look.accent);
        restartLock.setOnClickListener(v -> restartSystemUi());
        card.addView(restartLock, topGap());
        card.addView(devSwitch("lock_hide_clock", Tr.t("Скрыть часы в полосе на блокировке"), "0"));
        card.addView(body(Tr.t("Часы в статус-баре на заблокированном экране иногда всплывают поверх своих. Тумблер прячет именно их и только пока экран заблокирован. На открытом экране часы остаются.")));
        card.addView(body(Tr.t("Имя сети текущего Wi-Fi на обычной блокировке. На AOD оно не пишется. «Рядом» ставит его правее оператора. «Под оператором» и «Под полосой» пишут имя уже ниже полосы, не внутри неё. «Правее» отодвигает текст от оператора. «Размер» и «Выше» поджимают строку, если она всё ещё наползает.")));
        choiceRow(card, Tr.t("Имя Wi-Fi"), "lock_wifi", "off",
                new String[]{"off", "beside", "under", "top"},
                new String[]{Tr.t("Нет"), Tr.t("Рядом"), Tr.t("Под оператором"), Tr.t("Под полосой")});
        choiceRow(card, Tr.t("Правее"), "lock_wifi_dx", "18",
                new String[]{"8", "18", "32", "48"},
                new String[]{"8 dp", "18 dp", "32 dp", "48 dp"});
        choiceRow(card, Tr.t("Размер имени"), "lock_wifi_sp", "11",
                new String[]{"9", "11", "13"},
                new String[]{Tr.t("Мельче"), Tr.t("Обычно"), Tr.t("Крупнее")});
        choiceRow(card, Tr.t("Выше"), "lock_wifi_up", "0",
                new String[]{"0", "6", "12"},
                new String[]{"0", "6 dp", "12 dp"});
        return card;
    }

    private LinearLayout devCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Для разработчиков")));
        card.addView(title(Tr.t("Параметры разработчика"), 20, true));
        card.addView(body(Tr.t("Ниже то, что прошивка сбрасывает после перезагрузки. Через 8 секунд после загрузки команда уходит, если тумблер здесь включён. Выключенный при загрузке ничего не пишет. Если тумблер здесь отключить, обратное действие уходит сразу. Первые два пункта — отладка по USB и отладка по Wi-Fi. Заводская разблокировка этим списком не включается.")));
        card.addView(devSwitch("dev_adb", Tr.t("Отладка по USB"), "1"));
        card.addView(body(Tr.t("Включает меню разработчика и отладку по USB. Если тумблер оставлен включённым, та же команда уходит через 8 секунд после загрузки. Первый кабель всё равно показывает окно разрешения компьютера. Выключение сразу пишет adb_enabled 0 и не трогает остальные пункты разработчика. Это не отладка по Wi-Fi и не заводская разблокировка.")));
        card.addView(mono("# " + Tr.t("включение") + "\n" + DevHold.usbOnScript() + "# " + Tr.t("выключение") + "\n" + DevHold.usbOffScript()));
        addPreview(card, "usb");
        card.addView(devSwitch("dev_adb_wifi", Tr.t("Отладка по Wi-Fi"), "0"));
        card.addView(body(Tr.t("Включает отладку по Wi-Fi без окна подтверждения. Адрес точки берётся из текущей сети, а если его нет — из запасного. По умолчанию выключено. Выключение сразу гасит adb_wifi_enabled и снимает отдельный порт, если он был задан. Отладка по USB после этого остаётся такой, какой её держит первый тумблер. Ниже две команды: без отдельного порта и с портом 5555. Какая уйдёт, решает переключатель «Способ», и только если этот тумблер включён.")));
        card.addView(mono("# " + Tr.t("без отдельного порта") + "\n" + DevHold.wifiPairScript() + "# " + Tr.t("порт 5555") + "\n" + DevHold.wifiPortScript()));
        addPreview(card, "adb");
        choiceRow(card, Tr.t("Способ"), "dev_adb_wifi_mode", "pair",
                new String[]{"pair", "5555"},
                new String[]{Tr.t("Без отдельного порта"), Tr.t("Порт 5555")});
        card.addView(body(Tr.t("«Без отдельного порта» вызывает службу adb и возвращает прежнее состояние отладки по USB. «Порт 5555» поднимает adbd на этом порту и оставляет отладку по USB включённой. Смена способа сразу применяется, только если отладка по Wi-Fi уже включена.")));
        TextView portOut = body(Tr.t("Проверка ещё не запускалась."));
        Button port = button(Tr.t("Проверить порт 5555"), Look.onAccent, Look.accent);
        port.setOnClickListener(v -> {
            portOut.setText(Tr.t("Смотрю порт…"));
            new Thread(() -> {
                String text;
                try {
                    text = DevHold.adbPort();
                } catch (Throwable ignored) {
                    text = Tr.t("Проверка порта не ответила.");
                }
                final String shown = text;
                runOnUiThread(() -> {
                    if (!isFinishing()) {
                        portOut.setText(shown);
                    }
                });
            }, "dev-port").start();
        });
        card.addView(port, topGap());
        card.addView(portOut);
        card.addView(devSwitch("dev_wifi", Tr.t("Подробный журнал Wi-Fi"), "0"));
        card.addView(body(Tr.t("В списке сетей у строки виден уровень сигнала в дБм и иногда частота. Это подробный журнал Wi-Fi, не выключатель сети и не пароль. Уже открытый список подхватит после выхода и входа.")));
        card.addView(mono("# " + Tr.t("включение") + "\n" + DevHold.wifiLogOnScript() + "# " + Tr.t("выключение") + "\n" + DevHold.wifiLogOffScript()));
        addPreview(card, "wifi");
        card.addView(devSwitch("dev_msaa", "4x MSAA", "0"));
        card.addView(body(Tr.t("Просит приложения на старом OpenGL ES 2.0 сглаживать края в четыре прохода. Уже открытую игру это не перерисует, пока её не закрыть. На Vulkan и на новый OpenGL обычно не действует.")));
        card.addView(mono("# " + Tr.t("включение") + "\n" + DevHold.msaaOnScript() + "# " + Tr.t("выключение") + "\n" + DevHold.msaaOffScript()));
        addPreview(card, "msaa");
        card.addView(devSwitch("dev_dark", Tr.t("Переопределение тёмной темы"), "0"));
        card.addView(body(Tr.t("Режим «Всегда включено» из пункта разработчика: приложения, у которых нет своей тёмной темы, рисуются тёмными принудительно. Это не тумблер «Тёмная тема» на экране яркости. Уже запущенные приложения подхватят после своего перезапуска.")));
        card.addView(mono("# " + Tr.t("включение") + "\n" + DevHold.darkOnScript() + "# " + Tr.t("выключение") + "\n" + DevHold.darkOffScript()));
        addPreview(card, "dark");
        card.addView(devSwitch("dev_hz", Tr.t("Показывать частоту обновления"), "0"));
        card.addView(body(Tr.t("В углу экрана видны текущие герцы. Саму частоту это не меняет: если система стоит на 60, цифра будет 60. Выключение убирает эту цифру, частоту не трогает.")));
        card.addView(mono("# " + Tr.t("включение") + "\n" + DevHold.hzOnScript() + "# " + Tr.t("выключение") + "\n" + DevHold.hzOffScript()));
        addPreview(card, "hz");
        return card;
    }

    private LinearLayout deskCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Лаунчер")));
        card.addView(title(Tr.t("Рабочий стол"), 20, true));
        card.addView(body(Tr.t("Двойное нажатие по пустому месту любой страницы рабочего стола открывает список недавних. Меню приложений, значок, папка, виджет и док не считаются. Одно нажатие и перелистывание страниц не перехватываются. Пока тумблер отключён, штатный жест не трогается. Когда тумблер включён, блокировка экрана этим жестом пропускается: пустое место отдаёт недавние.")));
        addPreview(card, "desk");
        card.addView(devSwitch("desk_recents", Tr.t("Двойное нажатие: недавние"), "0"));
        card.addView(body(Tr.t("Жест читается с любого пустого места страницы, не только с одной нижней зоны. Касание смотрит, что под пальцем: если это значок, папка, виджет или док, жест пропускается. Два касания подряд по пустому вызывают список недавних.")));
        Button launcher = button(Tr.t("Перезапустить лаунчер"), Look.onAccent, Look.accent);
        launcher.setOnClickListener(v -> restartLauncher());
        card.addView(launcher, topGap());
        return card;
    }

    private Switch devSwitch(String key, String title, String fallback) {
        boolean on = "1".equals(TargetStore.get(this, key, fallback));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(on ? title + Tr.t(": включено") : title + Tr.t(": отключено"));
        toggle.setTextColor(titleColor);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        toggle.setPadding(0, dp(8), 0, 0);
        armUi(toggle);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, key, checked ? "1" : "0");
            button.setText(checked ? title + Tr.t(": включено") : title + Tr.t(": отключено"));
            try {
                PrefsBus.send(this);
            } catch (Throwable ignored) {
            }
            if (key.startsWith("dev_")) {
                new Thread(() -> {
                    boolean ok = false;
                    try {
                        ok = DevHold.applyRoot(SettingsActivity.this, key);
                    } catch (Throwable ignored) {
                        ok = false;
                    }
                    final boolean sent = ok;
                    runOnUiThread(() -> {
                        if (isFinishing()) {
                            return;
                        }
                        android.widget.Toast.makeText(SettingsActivity.this,
                                sent ? Tr.t("Команда ушла. Экран настроек от этого не открывается.")
                                        : Tr.t("Тумблер сохранён. Сразу команда не ушла, после перезагрузки включённый пункт применится."),
                                android.widget.Toast.LENGTH_LONG).show();
                    });
                }, "dev-hold").start();
            }
        });
        return toggle;
    }

    /** Лёгкий тик шкалы. ui_haptic = 0 глушит. Чаще 45 мс не трясём. */
    private long sliderTickAt;

    private void sliderTick(boolean fromUser) {
        if (!fromUser || !uiHaptic()) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - sliderTickAt < 45L) {
            return;
        }
        sliderTickAt = now;
        try {
            android.os.Vibrator vibrator = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator == null) {
                return;
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                vibrator.vibrate(android.os.VibrationEffect.createPredefined(
                        android.os.VibrationEffect.EFFECT_TICK));
            } else if (android.os.Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(
                        12, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(12);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Своя шкала 0–100, не набор готовых значений. */
    private void slider(LinearLayout card, String title, String key, int fallback) {
        int now = fallback;
        try {
            now = Integer.parseInt(TargetStore.get(this, key, String.valueOf(fallback)));
        } catch (Throwable ignored) {
        }
        if (now < 0) {
            now = 0;
        }
        if (now > 100) {
            now = 100;
        }
        TextView label = body(title + ": " + now);
        card.addView(label);
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(100);
        bar.setProgress(now);
        bar.setPadding(0, dp(8), 0, dp(8));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                label.setText(title + ": " + progress);
                TargetStore.put(SettingsActivity.this, key, String.valueOf(progress));
                sliderTick(fromUser);
                try {
                    PrefsBus.send(SettingsActivity.this);
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
                if (!key.startsWith("nav_buzz")) {
                    return;
                }
                try {
                    android.os.Vibrator vibrator = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
                    if (vibrator == null) {
                        return;
                    }
                    int level = seekBar.getProgress();
                    boolean custom = "nav_buzz_act".equals(key);
                    int amp = Math.min(255, custom ? 160 + level : 100 + level * 3 / 2);
                    int ms = custom ? 30 + level * 2 : 20 + level;
                    if (level == 0 || android.os.Build.VERSION.SDK_INT < 26) {
                        vibrator.vibrate(Math.max(1, ms));
                        return;
                    }
                    if (!custom) {
                        vibrator.vibrate(android.os.VibrationEffect.createOneShot(ms, amp));
                        return;
                    }
                    vibrator.vibrate(android.os.VibrationEffect.createWaveform(
                            new long[] {0L, ms, 35L, ms, 35L, ms},
                            new int[] {0, amp, 0, amp, 0, amp},
                            -1));
                } catch (Throwable ignored) {
                }
            }
        });
        card.addView(bar);
    }

    /** Шкала от min до max, включая минус. Движение сразу видно на макете полосы. */
    private void scale(LinearLayout card, String title, String key, int min, int max, int fallback, String unit) {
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
        TextView label = body(title + ": " + now + unit);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        head.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button reset = tiny(Tr.t("Сброс"));
        head.addView(reset);
        card.addView(head);
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(Math.max(1, max - min));
        bar.setProgress(now - min);
        bar.setPadding(0, dp(6), 0, dp(6));
        reset.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Сбросить шкалу?"))
                .setMessage("«" + title + Tr.t("» вернётся к ") + fallback + unit + ".")
                .setNegativeButton(Tr.t("Отмена"), null)
                .setPositiveButton(Tr.t("Сбросить"), (dialog, which) -> {
                    TargetStore.put(this, key, String.valueOf(fallback));
                    try {
                        PrefsBus.send(this);
                    } catch (Throwable ignored) {
                    }
                    bar.setProgress(fallback - min);
                    label.setText(title + ": " + fallback + unit);
                    if (statusLive != null) {
                        statusLive.invalidate();
                    }
                })
                .show());
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                int value = min + progress;
                label.setText(title + ": " + value + unit);
                TargetStore.put(SettingsActivity.this, key, String.valueOf(value));
                sliderTick(fromUser);
                try {
                    PrefsBus.send(SettingsActivity.this);
                } catch (Throwable ignored) {
                }
                if (statusLive != null) {
                    statusLive.invalidate();
                }
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
            }
        });
        card.addView(bar);
    }

    private void confirmScales() {
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Сбросить все шкалы?"))
                .setMessage(Tr.t("Размеры, отступы и сдвиги статус-бара вернутся к началу. Ряды индикаторов это не трогает."))
                .setNegativeButton(Tr.t("Отмена"), null)
                .setPositiveButton(Tr.t("Сбросить"), (dialog, which) -> {
                    String[][] back = {
                            {"sb_note_scale", "100"}, {"sb_note_gap", "0"}, {"sb_note_dx", "0"},
                            {"sb_note_dy", "0"}, {"sb_note_vgap", "8"},
                            {"sb_sys_scale", "100"}, {"sb_sys_gap", "0"}, {"sb_sys_dx", "0"},
                            {"sb_sys_dy", "0"}, {"sb_sys_vgap", "8"}, {"sb_shift_y", "0"},
                            {"sb_op_sp", "11"}, {"sb_op_w", "400"}, {"sb_op_dx", "0"}, {"sb_op_dy", "0"},
                            {"sb_wifi_sp", "11"}, {"sb_wifi_w", "400"}, {"sb_wifi_dx", "0"}, {"sb_wifi_dy", "0"}
                    };
                    for (int i = 0; i < back.length; i++) {
                        TargetStore.put(this, back[i][0], back[i][1]);
                    }
                    try {
                        PrefsBus.send(this);
                    } catch (Throwable ignored) {
                    }
                    recreate();
                })
                .show();
    }

    private void confirmStock() {
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Вернуть полосу как в системе?"))
                .setMessage(Tr.t("Две строки выключатся. Ряды, закреп и сдвиги индикаторов сотрутся. Индикаторы снова встанут так, как их ставит прошивка."))
                .setNegativeButton(Tr.t("Отмена"), null)
                .setPositiveButton(Tr.t("Вернуть"), (dialog, which) -> {
                    String[] keys = {
                            "sb_two", "sb_note_scale", "sb_note_gap", "sb_note_dx", "sb_note_dy", "sb_note_vgap",
                            "sb_sys_scale", "sb_sys_gap", "sb_sys_dx", "sb_sys_dy", "sb_sys_vgap", "sb_shift_y",
                            "sb_icon_order", "sb_row_note", "sb_pin_note", "sb_fix_note_x"
                    };
                    String[] values = {
                            "0", "100", "0", "0", "0", "8",
                            "100", "0", "0", "0", "8", "0",
                            "", "", "", "0"
                    };
                    for (int i = 0; i < keys.length; i++) {
                        TargetStore.put(this, keys[i], values[i]);
                    }
                    String[] ids = {
                            "wifi", "mobile", "gps", "bt", "alarm", "plane", "volte", "vowifi", "mute",
                            "nfc", "headset", "saver", "perf", "dnd", "vpn", "speed", "other"
                    };
                    for (int i = 0; i < ids.length; i++) {
                        TargetStore.put(this, "sb_row_" + ids[i], "");
                        TargetStore.put(this, "sb_pin_" + ids[i], "");
                        TargetStore.put(this, "sb_fix_" + ids[i] + "_x", "0");
                        TargetStore.put(this, "sb_ex_" + ids[i] + "_x", "0");
                        TargetStore.put(this, "sb_ex_" + ids[i] + "_y", "0");
                        TargetStore.put(this, "sb_ex_" + ids[i] + "_s", "100");
                    }
                    try {
                        PrefsBus.send(this);
                    } catch (Throwable ignored) {
                    }
                    recreate();
                })
                .show();
    }

    /** Вход в отдельный экран порядка. Сам список живёт не на главной. */
    private LinearLayout moduleOrderEntry() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Модуль")));
        card.addView(title(Tr.t("Порядок сегментов"), 20, true));
        card.addView(body(Tr.t("Тяни пункт за ⋮⋮. Порядок пишется сразу, главный экран модуля перестраивается без своего перезапуска. Сброс и перезапуск остаются внизу. Имя пункта — заголовок и подзаголовок карточки.")));
        addPreview(card, "order");
        Button open = button(Tr.t("Открыть"), Look.onAccent, Look.accent);
        open.setOnClickListener(v -> startActivity(new Intent(this, ModuleOrderActivity.class)));
        card.addView(open, topGap());
        return card;
    }

    private void confirmDrop(String id, String title) {
        String what = HomeOrder.isFolder(id) ? Tr.t("раздел") : Tr.t("пункт");
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Убрать ") + what + "?")
                .setMessage("«" + title + Tr.t("» исчезнет с главной Настроек. Это не сброс всего модуля."))
                .setNegativeButton(Tr.t("Отмена"), null)
                .setPositiveButton(Tr.t("Убрать"), (dialog, which) -> {
                    if (HomeOrder.isFolder(id)) {
                        removeFolder(id);
                    } else {
                        removeUser(id);
                    }
                })
                .show();
    }

    /** Отдельный список: любые разделы самого модуля можно поменять местами. */
    private LinearLayout moduleOrderCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Модуль")));
        card.addView(title(Tr.t("Порядок сегментов"), 20, true));
        card.addView(body(Tr.t("Сегменты этого экрана. Стрелки меняют их местами. Перезапуск и номер версии остаются внизу.")));
        java.util.ArrayList<String> order = moduleOrder();
        for (int i = 0; i < order.size(); i++) {
            final String id = order.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView name = body(moduleName(id));
            name.setPadding(0, dp(8), dp(8), dp(8));
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button up = tiny(Tr.t("Выше"));
            Button down = tiny(Tr.t("Ниже"));
            up.setEnabled(i > 0);
            down.setEnabled(i < order.size() - 1);
            up.setOnClickListener(v -> moveModule(id, -1));
            down.setOnClickListener(v -> moveModule(id, 1));
            row.addView(up);
            LinearLayout.LayoutParams downLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            downLp.leftMargin = dp(8);
            row.addView(down, downLp);
            card.addView(row);
        }
        return card;
    }

    private void orderCard(LinearLayout root) {
        LinearLayout card = card();
        card.addView(label(Tr.t("Главная")));
        card.addView(title(Tr.t("Порядок пунктов"), 20, true));
        card.addView(body(Tr.t("Аккаунт зафиксирован сверху. Ниже — первый отступ. Остальные пункты тяни за ⋮⋮. У каждого: своё имя, сброс, значок из пакета и цвет. Если известен системный экран или пакет, он написан под именем. У Wi-Fi, Bluetooth, подключения, местоположения, экрана, звука, уведомлений и системы под строкой своя карточка «Персонализация»: дверь в слой этого раздела, не общий список. У мобильной сети такой двери нет.")));
        homeRows.clear();
        homeRows.addAll(HomeOrder.parseLayout(TargetStore.get(this, HomeOrder.LAYOUT, "")));
        homeRows.remove("account");
        card.addView(updateBannerBlock());
        View between = new View(this);
        between.setBackgroundColor(Look.muted);
        LinearLayout.LayoutParams betweenLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        betweenLp.topMargin = dp(10);
        betweenLp.bottomMargin = dp(10);
        card.addView(between, betweenLp);
        card.addView(accountBlock());
        card.addView(firstGapBlock());
        orderList = new LinearLayout(this);
        orderList.setOrientation(LinearLayout.VERTICAL);
        orderList.setPadding(0, dp(8), 0, 0);
        card.addView(orderList);
        paintOrder();
        Button addGap = button(Tr.t("Добавить отступ"), Look.text, Look.chip);
        addGap.setOnClickListener(v -> addGap());
        card.addView(addGap, topGap());
        Button addSep = button(Tr.t("Добавить разделитель"), Look.text, Look.chip);
        addSep.setOnClickListener(v -> addSep());
        card.addView(addSep, topGap());
        Button reset = button(Tr.t("Сбросить порядок"), Look.text, Look.chip);
        reset.setOnClickListener(v -> confirmResetOrder());
        card.addView(reset, topGap());
        root.addView(card, cardGap());
    }

    /** Аккаунт всегда сверху и отдельно от списка пунктов. Название — категория над карточкой. */
    private LinearLayout accountBlock() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(4), 0, dp(6));
        box.addView(caption(Tr.t("Аккаунт")));
        box.addView(body(Tr.t("Динамическая карточка профиля. Зафиксирована сверху. Текст пишется только надписью над ней, почта внутри карточки не меняется.")));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        String custom = TargetStore.get(this, "title_account", "");
        EditText name = field(custom);
        name.setHint(Tr.t("Название над аккаунтом (можно пустым)"));
        name.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s == null ? "" : s.toString().trim();
                if (text.length() == 0) {
                    TargetStore.clear(SettingsActivity.this, "title_account");
                } else {
                    TargetStore.put(SettingsActivity.this, "title_account", text);
                }
                TargetStore.put(SettingsActivity.this, HomeOrder.CUSTOM, "1");
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] hidden = new boolean[] {"1".equals(TargetStore.get(this, "hide_account", ""))};
        final Button hide = tiny(hidden[0] ? Tr.t("Показать") : Tr.t("Скрыть"));
        if (hidden[0]) {
            row.setAlpha(0.45f);
        }
        hide.setOnClickListener(v -> {
            hidden[0] = !hidden[0];
            if (hidden[0]) {
                TargetStore.put(this, "hide_account", "1");
                hide.setText(Tr.t("Показать"));
                row.setAlpha(0.45f);
            } else {
                TargetStore.clear(this, "hide_account");
                hide.setText(Tr.t("Скрыть"));
                row.setAlpha(1f);
            }
            TargetStore.put(this, HomeOrder.CUSTOM, "1");
        });
        LinearLayout.LayoutParams hideLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hideLp.leftMargin = dp(8);
        row.addView(hide, hideLp);
        box.addView(row);
        box.addView(sizeLine(HomeOrder.clampSize(TargetStore.get(this, "title_account_size", "14")), size -> {
            TargetStore.put(this, "title_account_size", String.valueOf(size));
            TargetStore.put(this, HomeOrder.CUSTOM, "1");
        }));
        frame(box);
        return box;
    }

    /** Карточка обновления может встать над аккаунтом. Её можно убрать и запретить насовсем. */
    private LinearLayout updateBannerBlock() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(4), 0, dp(6));
        box.addView(caption(Tr.t("Обновление системы")));
        box.addView(body(Tr.t("Карточка «Обновление программного обеспечения» иногда появляется над аккаунтом OnePlus. Скрыть убирает её. Никогда не даёт ей показаться снова, даже если система захочет.")));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final boolean[] hidden = new boolean[] {"1".equals(TargetStore.get(this, "hide_home_ota", ""))};
        final boolean[] never = new boolean[] {"1".equals(TargetStore.get(this, "home_ota_never", ""))};
        final Button hide = tiny(hidden[0] || never[0] ? Tr.t("Показать") : Tr.t("Скрыть"));
        final Button ban = tiny(never[0] ? Tr.t("Можно показывать") : Tr.t("Никогда"));
        if (hidden[0] || never[0]) {
            row.setAlpha(0.45f);
        }
        hide.setOnClickListener(v -> {
            if (never[0]) {
                never[0] = false;
                TargetStore.clear(this, "home_ota_never");
                ban.setText(Tr.t("Никогда"));
            }
            hidden[0] = !hidden[0];
            if (hidden[0]) {
                TargetStore.put(this, "hide_home_ota", "1");
                hide.setText(Tr.t("Показать"));
                row.setAlpha(0.45f);
            } else {
                TargetStore.clear(this, "hide_home_ota");
                hide.setText(Tr.t("Скрыть"));
                row.setAlpha(1f);
            }
            TargetStore.put(this, HomeOrder.CUSTOM, "1");
        });
        ban.setOnClickListener(v -> {
            never[0] = !never[0];
            if (never[0]) {
                hidden[0] = true;
                TargetStore.put(this, "home_ota_never", "1");
                TargetStore.put(this, "hide_home_ota", "1");
                hide.setText(Tr.t("Показать"));
                ban.setText(Tr.t("Можно показывать"));
                row.setAlpha(0.45f);
            } else {
                TargetStore.clear(this, "home_ota_never");
                ban.setText(Tr.t("Никогда"));
            }
            TargetStore.put(this, HomeOrder.CUSTOM, "1");
        });
        row.addView(hide);
        LinearLayout.LayoutParams banLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        banLp.leftMargin = dp(8);
        row.addView(ban, banLp);
        box.addView(row);
        frame(box);
        return box;
    }

    /** Первый отступ зафиксирован сразу под аккаунтом. */
    private LinearLayout firstGapBlock() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(4), 0, dp(10));
        box.addView(caption(Tr.t("Первый отступ")));
        box.addView(body(Tr.t("Зафиксирован под аккаунтом. Открывает первую серую карточку. Имя и размер шрифта задаются здесь.")));
        EditText head = field(TargetStore.get(this, HomeOrder.HEAD, ""));
        head.setHint(Tr.t("Можно оставить пустым"));
        head.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                TargetStore.put(SettingsActivity.this, HomeOrder.HEAD, s == null ? "" : s.toString());
                TargetStore.put(SettingsActivity.this, HomeOrder.CUSTOM, "1");
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        box.addView(head);
        box.addView(sizeLine(HomeOrder.clampSize(TargetStore.get(this, HomeOrder.HEAD_SIZE, "14")), size -> {
            TargetStore.put(this, HomeOrder.HEAD_SIZE, String.valueOf(size));
            TargetStore.put(this, HomeOrder.CUSTOM, "1");
        }));
        return box;
    }

    private void paintOrder() {
        if (orderList == null) {
            return;
        }
        final int y = scrollView == null ? 0 : scrollView.getScrollY();
        View focus = getCurrentFocus();
        if (focus != null) {
            focus.clearFocus();
        }
        View born = null;
        try {
            orderList.removeAllViews();
            for (int i = 0; i < homeRows.size(); i++) {
                if (orderList.getChildCount() > 0) {
                    View divider = new View(this);
                    divider.setBackgroundColor(dividerColor);
                    divider.setTag("order-divider");
                    LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                    dividerLp.topMargin = dp(10);
                    dividerLp.bottomMargin = dp(8);
                    dividerLp.leftMargin = dp(6);
                    dividerLp.rightMargin = dp(6);
                    orderList.addView(divider, dividerLp);
                }
                String token = homeRows.get(i);
                View made;
                if (HomeOrder.isGap(token)) {
                    made = gapRow(token);
                    orderList.addView(made, gapRowLayout());
                } else if (isSep(token)) {
                    made = sepRow(token);
                    orderList.addView(made);
                } else {
                    made = itemRow(token);
                    orderList.addView(made);
                }
                if (i == freshAt) {
                    born = made;
                    dressFresh(made);
                }
            }
        } catch (Throwable t) {
            Toast.makeText(this, Tr.t("Список порядка не собрался"), Toast.LENGTH_LONG).show();
        }
        keepPlace(y, born);
    }

    private void keepPlace(int y, View show) {
        if (scrollView == null) {
            return;
        }
        scrollView.post(() -> scrollView.post(() -> {
            View content = scrollView.getChildCount() == 0 ? null : scrollView.getChildAt(0);
            int max = 0;
            if (content != null) {
                max = Math.max(0, content.getHeight() - scrollView.getHeight());
            }
            int target = Math.min(Math.max(0, y), max);
            if (show != null && content != null) {
                int top = show.getTop();
                View walk = show.getParent() instanceof View ? (View) show.getParent() : null;
                while (walk != null && walk != content) {
                    top += walk.getTop();
                    walk = walk.getParent() instanceof View ? (View) walk.getParent() : null;
                }
                int bottom = top + show.getHeight();
                if (top < target || bottom > target + scrollView.getHeight()) {
                    target = Math.max(0, Math.min(top - dp(8), max));
                }
            }
            scrollView.scrollTo(0, target);
        }));
    }

    private Button freshOff;

    private void dressFresh(View box) {
        freshBox = box;
        freshWas = box.getBackground();
        GradientDrawable hot = new GradientDrawable();
        hot.setColor(Look.light ? 0x1AFFF1A8 : 0x1AF6C445);
        hot.setCornerRadius(dp(16));
        hot.setStroke(dp(1), 0x66B8860B);
        box.setBackground(hot);
        if (box instanceof LinearLayout) {
            Button off = tiny(Tr.t("Убрать выделение"));
            off.setOnClickListener(v -> settleFresh());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            ((LinearLayout) box).addView(off, lp);
            freshOff = off;
        }
    }

    private void settleFresh() {
        if (freshAt < 0) {
            return;
        }
        freshAt = -1;
        if (freshOff != null && freshOff.getParent() instanceof ViewGroup) {
            ((ViewGroup) freshOff.getParent()).removeView(freshOff);
        }
        freshOff = null;
        if (freshBox != null && freshWas != null) {
            freshBox.setBackground(freshWas);
        }
        freshBox = null;
        freshWas = null;
    }

    private LinearLayout itemRow(final String id) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(12), 0, dp(14));
        if (HomeOrder.isUser(id) || HomeOrder.isFolder(id)) {
            GradientDrawable mine = new GradientDrawable();
            mine.setColor(Look.mark);
            mine.setCornerRadius(dp(12));
            mine.setStroke(dp(1), Look.accent);
            row.setBackground(mine);
            row.addView(checkerStrip(), 0);
        }

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        head.addView(dragHandle(row));
        final String original = HomeOrder.isFolder(id)
                ? UserFolders.titleOf(this, id)
                : HomeOrder.isUser(id)
                ? userTitle(id)
                : HomeOrder.titleOf(id);
        String custom = TargetStore.get(this, "title_" + id, "");
        final EditText name = field(custom.length() == 0 ? original : custom);
        name.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s == null ? "" : s.toString().trim();
                if (text.length() == 0 || text.equals(original)) {
                    TargetStore.clear(SettingsActivity.this, "title_" + id);
                } else {
                    TargetStore.put(SettingsActivity.this, "title_" + id, text);
                }
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        name.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && name.getText() != null && name.getText().toString().trim().length() == 0) {
                name.setText(original);
            }
        });
        head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(kindMark(HomeOrder.isUser(id) || HomeOrder.isFolder(id), "oxygen".equals(id)));
        row.addView(head);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(4);
        final boolean accountTile = "oplus_account".equals(id);
        Button reset = tiny(Tr.t("Сброс"));
        reset.setMinWidth(dp(112));
        reset.setOnClickListener(v -> {
            TargetStore.clear(this, "title_" + id);
            TargetStore.clear(this, "iconmode_" + id);
            TargetStore.clear(this, "iconfile_" + id);
            TargetStore.clear(this, "color_" + id);
            name.setText(original);
            View slot = row.findViewWithTag("icon-slot");
            if (slot instanceof ImageView) {
                showSlot((ImageView) slot, id);
            }
            ImageView swatch = colorButtons.get(id);
            if (swatch != null) {
                paintColorButton(swatch, 0);
            }
            Toast.makeText(this, Tr.t("Имя и значок сброшены"), Toast.LENGTH_SHORT).show();
        });
        actions.addView(reset);
        final boolean[] hidden = new boolean[] {
                accountTile
                        ? !"0".equals(TargetStore.get(this, "hide_oplus_account", "1"))
                        : "1".equals(TargetStore.get(this, "hide_" + id, ""))
        };
        final Button hide = tiny(hidden[0] ? Tr.t("Показать") : Tr.t("Скрыть"));
        hide.setMinWidth(dp(112));
        if (hidden[0]) {
            row.setAlpha(0.45f);
        }
        hide.setOnClickListener(v -> {
            hidden[0] = !hidden[0];
            if (accountTile) {
                TargetStore.put(this, "hide_oplus_account", hidden[0] ? "1" : "0");
            } else if (hidden[0]) {
                TargetStore.put(this, "hide_" + id, "1");
            } else {
                TargetStore.clear(this, "hide_" + id);
            }
            hide.setText(hidden[0] ? Tr.t("Показать") : Tr.t("Скрыть"));
            row.setAlpha(hidden[0] ? 0.45f : 1f);
            TargetStore.put(this, HomeOrder.CUSTOM, "1");
        });
        LinearLayout.LayoutParams hideLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hideLp.leftMargin = dp(8);
        actions.addView(hide, hideLp);
        row.addView(actions, actionsLp);
        if (HomeOrder.isFolder(id) || HomeOrder.isUser(id)) {
            LinearLayout dropRow = new LinearLayout(this);
            dropRow.setOrientation(LinearLayout.HORIZONTAL);
            dropRow.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            Button drop = tiny(HomeOrder.isFolder(id) ? Tr.t("Убрать раздел") : Tr.t("Убрать"));
            drop.setMinWidth(dp(112));
            drop.setOnClickListener(v -> confirmDrop(id, original));
            LinearLayout.LayoutParams dropLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dropLp.topMargin = dp(8);
            dropRow.addView(drop, dropLp);
            row.addView(dropRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        String path = itemPath(id);
        if (path.length() > 0) {
            TextView where = body(path);
            where.setTextColor(Look.muted);
            where.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            where.setPadding(dp(48), dp(2), 0, dp(4));
            row.addView(where);
        }
        row.addView(iconPicker(id));
        if ("mobile".equals(id) || "battery".equals(id) || "wallpaper".equals(id) || "developer".equals(id)) {
            LinearLayout.LayoutParams banLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            banLp.topMargin = dp(12);
            row.addView("developer".equals(id) ? developerBan() : mobileBan(), banLp);
        } else if (SectionMap.has(id) || HomeOrder.isFolder(id)) {
            LinearLayout door = new LinearLayout(this);
            door.setOrientation(LinearLayout.VERTICAL);
            door.setPadding(dp(12), dp(12), dp(12), dp(12));
            GradientDrawable doorBg = new GradientDrawable();
            doorBg.setColor(Look.mark);
            doorBg.setCornerRadius(dp(16));
            doorBg.setStroke(dp(1), Look.accent);
            door.setBackground(doorBg);
            TextView doorCap = body(HomeOrder.isFolder(id)
                    ? Tr.t("Папка на главной. Внутри только пункты, которые добавишь здесь.")
                    : Tr.t("Отдельная карточка этого пункта, не продолжение строки."));
            doorCap.setTextColor(Look.muted);
            doorCap.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            door.addView(doorCap);
            Button doorBtn = button(Tr.t("Персонализация"), Look.accent, cardColor);
            doorBtn.setOnClickListener(v -> {
                Intent intent = new Intent(this, SectionActivity.class);
                intent.putExtra("section", id);
                startActivity(intent);
            });
            door.addView(doorBtn, topGap());
            LinearLayout.LayoutParams doorLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            doorLp.topMargin = dp(12);
            row.addView(door, doorLp);
        }
        return row;
    }

    private LinearLayout iconPicker(final String id) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(android.view.Gravity.CENTER);
        line.setPadding(0, dp(6), 0, 0);
        final ImageView slot = iconView(false);
        slot.setTag("icon-slot");
        fitRowIcon(slot);
        showSlot(slot, id);
        slot.setOnClickListener(v -> {
            TargetStore.clear(this, "iconmode_" + id);
            TargetStore.clear(this, "iconfile_" + id);
            showSlot(slot, id);
        });
        line.addView(slot);
        ImageView catalog = iconView(false);
        fitRowIcon(catalog);
        catalog.setImageBitmap(uiGlyph("folder"));
        catalog.setOnClickListener(v -> openCatalog(id, slot));
        line.addView(catalog);
        ImageView color = colorButton(id);
        fitRowIcon(color);
        LinearLayout.LayoutParams colorLp = (LinearLayout.LayoutParams) color.getLayoutParams();
        colorLp.leftMargin = 0;
        colorLp.rightMargin = dp(10);
        line.addView(color);
        ImageView file = iconView(false);
        fitRowIcon(file);
        file.setImageBitmap(uiGlyph("search"));
        file.setOnClickListener(v -> {
            pendingIconId = id;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_ICON);
        });
        line.addView(file);
        return line;
    }

    private void showSlot(ImageView slot, String id) {
        String mode = TargetStore.get(this, "iconmode_" + id, "");
        if ("pack".equals(mode) || "custom".equals(mode)) {
            Bitmap bitmap = previewBitmap(id);
            if (bitmap != null) {
                slot.setImageBitmap(bitmap);
                return;
            }
        }
        slot.setImageBitmap(uiGlyph("system"));
    }

    private Bitmap previewBitmap(String id) {
        String mode = TargetStore.get(this, "iconmode_" + id, "");
        if ("pack".equals(mode)) {
            Bitmap raw = assetBitmap(TargetStore.get(this, "iconfile_" + id, ""));
            if (raw != null) {
                return colored(raw, id);
            }
        }
        if ("custom".equals(mode)) {
            try {
                Bitmap raw = BitmapFactory.decodeFile(IconFit.file(this, id).getAbsolutePath());
                if (raw != null) {
                    return colored(raw, id);
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private void openCatalog(final String id, final ImageView slot) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout grid = null;
        int columns = Screen.iconColumns(this);
        for (int i = 0; i <= IconPack.FILES.length; i++) {
            if (i % columns == 0) {
                grid = new LinearLayout(this);
                grid.setOrientation(LinearLayout.HORIZONTAL);
                box.addView(grid);
            }
            final boolean system = i == 0;
            final String asset = system ? "" : IconPack.FILES[i - 1];
            ImageView view = iconView(false);
            view.setImageBitmap(system ? uiGlyph("system") : assetBitmap(asset));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(72), dp(72));
            lp.setMargins(dp(6), dp(6), dp(6), dp(6));
            view.setLayoutParams(lp);
            view.setOnClickListener(v -> {
                if (system) {
                    TargetStore.clear(this, "iconmode_" + id);
                    TargetStore.clear(this, "iconfile_" + id);
                } else {
                    TargetStore.put(this, "iconmode_" + id, "pack");
                    TargetStore.put(this, "iconfile_" + id, asset);
                }
                showSlot(slot, id);
                if (catalogDialog != null) {
                    catalogDialog.dismiss();
                }
            });
            grid.addView(view);
        }
        scroll.addView(box);
        catalogDialog = new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Значок"))
                .setView(scroll)
                .setNegativeButton(Tr.t("Закрыть"), null)
                .show();
    }

    private android.app.AlertDialog catalogDialog;

    private void confirmResetOrder() {
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Сбросить порядок?"))
                .setMessage(Tr.t("Главная Настроек вернётся к системному порядку. Свои перестановки, отступы и разделители на этом экране пропадут. Имена, значки, цвета и остальные настройки модуля не трогаются."))
                .setNegativeButton(Tr.t("Отмена"), null)
                .setPositiveButton(Tr.t("Сбросить"), (dialog, which) -> {
                    TargetStore.clear(this, HomeOrder.CUSTOM);
                    TargetStore.clear(this, HomeOrder.LAYOUT);
                    homeRows.clear();
                    homeRows.addAll(HomeOrder.defaultLayout());
                    paintOrder();
                    Toast.makeText(this, Tr.t("Порядок сброшен"), Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void confirmResetAll() {
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Сбросить все настройки модуля?"))
                .setMessage(Tr.t("Пропадёт всё, что настроено в модуле: порядок пунктов и свои имена, отступы и разделители, значки и цвета, подписи капсулы и плиток, список несвайпаемых уведомлений, размер кнопок шторки, тема и скрытие значка. Сам модуль не удаляется. Вернуть это можно только из копии, если она была."))
                .setNegativeButton(Tr.t("Отмена"), null)
                .setPositiveButton(Tr.t("Сбросить"), (dialog, which) -> resetAll())
                .show();
    }

    private void resetAll() {
        TargetStore.prefs(this).edit().clear().commit();
        TargetStore.expose(this);
        java.io.File[] files = getFilesDir().listFiles();
        if (files != null) {
            for (int i = 0; i < files.length; i++) {
                String name = files[i].getName();
                if (name.startsWith("icon_") && name.endsWith(".png")) {
                    files[i].delete();
                }
            }
        }
        homeRows.clear();
        homeRows.addAll(HomeOrder.defaultLayout());
        paintOrder();
        paintUsers();
        if (airplaneSwitch != null) {
            airplaneSwitch.setOnCheckedChangeListener(null);
            airplaneSwitch.setChecked(true);
            airplaneSwitch.setText(Tr.t("Диалог включён"));
            airplaneSwitch.setOnCheckedChangeListener((button, checked) -> saveAirplaneConfirm(checked));
        }
        Toast.makeText(this, Tr.t("Настройки модуля сброшены"), Toast.LENGTH_LONG).show();
    }

    /** У «Мобильная сеть» слоя нет. Обычная строка, без кривых букв. */
    private LinearLayout mobileBan() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(14), dp(12), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.mark);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), Look.stroke);
        card.setBackground(bg);
        TextView line = body(Tr.t("Персонализация данного раздела невозможна"));
        line.setTextColor(Look.text);
        line.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        line.setGravity(android.view.Gravity.CENTER);
        card.setGravity(android.view.Gravity.CENTER);
        card.addView(line, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private LinearLayout developerBan() {
        LinearLayout card = mobileBan();
        TextView note = body(Tr.t("Экран открывается, но список его пунктов модуль не читает: Oxygen роняет его, как только карта касается строк. Скрыть и переименовать там нельзя."));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setTextColor(Look.muted);
        note.setGravity(android.view.Gravity.CENTER);
        note.setPadding(0, dp(8), 0, 0);
        card.addView(note);
        return card;
    }

    private String itemPath(String id) {
        if (HomeOrder.isFolder(id)) {
            return Tr.t("Свой раздел");
        }
        if (HomeOrder.isUser(id)) {
            UserApps app = UserApps.find(UserApps.parse(TargetStore.get(this, UserApps.KEY, "")), id);
            if (app == null || app.pkg.length() == 0) {
                return "";
            }
            if (UserApps.isCmd(app.pkg)) {
                return Tr.t("Команда: ") + UserApps.commandOf(app.pkg);
            }
            return Tr.t("Пакет: ") + app.pkg;
        }
        String activity = HomeOrder.activityOf(id);
        if ("homescreen".equals(id)) {
            return Tr.t("Пакет: com.android.launcher");
        }
        if ("oplus_account".equals(id)) {
            return "com.oneplus.account / com.platform.account.market.open";
        }
        if (activity.length() == 0) {
            return "";
        }
        return Tr.t("Активити: ") + activity;
    }

    private android.widget.HorizontalScrollView iconStrip(final String id) {
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout icons = new LinearLayout(this);
        icons.setOrientation(LinearLayout.HORIZONTAL);
        icons.setPadding(dp(40), dp(4), 0, 0);
        String mode = TargetStore.get(this, "iconmode_" + id, "");
        String file = TargetStore.get(this, "iconfile_" + id, "");
        ImageView system = iconView(mode.length() == 0 || "system".equals(mode));
        system.setImageBitmap(letterBitmap("SYS"));
        system.setOnClickListener(v -> {
            TargetStore.clear(this, "iconmode_" + id);
            TargetStore.clear(this, "iconfile_" + id);
            paintOrder();
        });
        icons.addView(system);
        for (int i = 0; i < IconPack.FILES.length; i++) {
            String asset = IconPack.FILES[i];
            boolean on = "pack".equals(mode) && asset.equals(file);
            ImageView view = iconView(on);
            Bitmap raw = assetBitmap(asset);
            view.setImageBitmap(colored(raw, id));
            view.setOnClickListener(v -> {
                TargetStore.put(this, "iconmode_" + id, "pack");
                TargetStore.put(this, "iconfile_" + id, asset);
                paintOrder();
            });
            icons.addView(view);
        }
        icons.addView(colorButton(id));
        Button gallery = tiny("custom".equals(mode) ? Tr.t("Своя") : Tr.t("Файл"));
        gallery.setOnClickListener(v -> {
            pendingIconId = id;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_ICON);
        });
        icons.addView(gallery);
        scroll.addView(icons);
        return scroll;
    }

    private Bitmap letterBitmap(String text) {
        Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Look.muted);
        paint.setTextAlign(android.graphics.Paint.Align.CENTER);
        paint.setTextSize(28f);
        canvas.drawText(text, 48f, 58f, paint);
        return bitmap;
    }

    private LinearLayout iconPackCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Пакет иконок")));
        card.addView(title(Tr.t("Значки 192×192"), 20, true));
        card.addView(body(Tr.t("Разноцветные значки 192×192 со скруглением. В строке пункта папка открывает весь набор, слева виден выбранный значок. Системный пункт свой файл сам не подставляет: значок берётся отсюда и кладётся в строку модулем.")));
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout icons = new LinearLayout(this);
        icons.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < IconPack.FILES.length; i++) {
            ImageView view = iconView(false);
            view.setImageBitmap(assetBitmap(IconPack.FILES[i]));
            icons.addView(view);
        }
        scroll.addView(icons);
        card.addView(scroll);
        card.setLayoutParams(cardGap());
        return card;
    }

    private LinearLayout backupCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Резервное копирование")));
        card.addView(title(Tr.t("Экспорт и импорт"), 20, true));
        card.addView(body(Tr.t("Все имена, порядок, значки и цвета модуля в один файл. Экспорт пишет ") + Backup.PATH + Tr.t(". Импорт читает этот файл и сразу раскладывает главный экран. Сам модуль при сбросе настроек не удаляется.")));
        Button export = button(Tr.t("Экспорт"), Look.onAccent, Look.accent);
        export.setOnClickListener(v -> {
            try {
                Backup.export(this);
                Toast.makeText(this, Tr.t("Сохранено: ") + Backup.PATH, Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(this, Tr.t("Не удалось записать файл. Разреши root или доступ ко всем файлам."), Toast.LENGTH_LONG).show();
            }
        });
        card.addView(export, topGap());
        Button restore = button(Tr.t("Импорт"), Look.text, Look.chip);
        restore.setOnClickListener(v -> {
            try {
                Backup.restore(this);
                homeRows.clear();
                homeRows.addAll(HomeOrder.parseLayout(TargetStore.get(this, HomeOrder.LAYOUT, "")));
                paintOrder();
                paintUsers();
                Toast.makeText(this, Tr.t("Настройки восстановлены"), Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(this, Tr.t("Файл не прочитан: ") + Backup.PATH, Toast.LENGTH_LONG).show();
            }
        });
        card.addView(restore, topGap());
        LinearLayout.LayoutParams lp = cardGap();
        card.setLayoutParams(lp);
        return card;
    }

    private String userTitle(String id) {
        UserApps app = UserApps.find(UserApps.parse(TargetStore.get(this, UserApps.KEY, "")), id);
        if (app == null || app.title.length() == 0) {
            return id;
        }
        return app.title;
    }

    private LinearLayout gapRow(final String token) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.mark);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Look.accent);
        row.setBackground(bg);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView handle = dragHandle(row);
        head.addView(handle);
        TextView name = body(Tr.t("отступ"));
        name.setTextColor(Look.accent);
        head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button remove = tiny(Tr.t("убрать"));
        remove.setOnClickListener(v -> removeGap(row));
        head.addView(remove);
        head.addView(kindMark(true));
        row.addView(head);

        EditText title = field(HomeOrder.gapTitle(token));
        title.setHint(Tr.t("Название карточки ниже"));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(6);
        title.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                int index = rowIndex(row);
                if (index < 0 || index >= homeRows.size() || !HomeOrder.isGap(homeRows.get(index))) {
                    return;
                }
                homeRows.set(index, HomeOrder.gapToken(s == null ? "" : s.toString(),
                        HomeOrder.gapSize(homeRows.get(index))));
                TargetStore.put(SettingsActivity.this, HomeOrder.LAYOUT, HomeOrder.join(homeRows));
                TargetStore.put(SettingsActivity.this, HomeOrder.CUSTOM, "1");
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        row.addView(title, titleLp);
        row.addView(sizeLine(HomeOrder.gapSize(token), size -> {
            int index = rowIndex(row);
            if (index < 0 || index >= homeRows.size() || !HomeOrder.isGap(homeRows.get(index))) {
                return;
            }
            String current = homeRows.get(index);
            homeRows.set(index, HomeOrder.gapToken(HomeOrder.gapTitle(current), size));
            TargetStore.put(this, HomeOrder.LAYOUT, HomeOrder.join(homeRows));
            TargetStore.put(this, HomeOrder.CUSTOM, "1");
        }));
        return row;
    }

    private LinearLayout sizeLine(int initial, final SizePick pick) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(6), 0, 0);
        TextView label = body(Tr.t("Шрифт названия"));
        label.setTextColor(Look.muted);
        line.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final int[] size = new int[] {HomeOrder.clampSize(initial)};
        final TextView value = body(String.valueOf(size[0]));
        value.setTextColor(titleColor);
        value.setGravity(android.view.Gravity.CENTER);
        value.setMinWidth(dp(36));
        Button minus = tiny("−");
        Button plus = tiny("+");
        minus.setOnClickListener(v -> {
            if (size[0] <= 11) {
                return;
            }
            size[0] = size[0] - 1;
            value.setText(String.valueOf(size[0]));
            pick.onSize(size[0]);
        });
        plus.setOnClickListener(v -> {
            if (size[0] >= 28) {
                return;
            }
            size[0] = size[0] + 1;
            value.setText(String.valueOf(size[0]));
            pick.onSize(size[0]);
        });
        line.addView(minus);
        line.addView(value);
        LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plusLp.leftMargin = dp(6);
        line.addView(plus, plusLp);
        return line;
    }

    private interface SizePick {
        void onSize(int size);
    }

    private LinearLayout.LayoutParams gapRowLayout() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        return lp;
    }

    private TextView dragHandle(View row) {
        TextView handle = new TextView(this);
        handle.setText("⋮⋮");
        handle.setTextColor(Look.muted);
        handle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        handle.setGravity(android.view.Gravity.CENTER);
        handle.setMinWidth(dp(48));
        handle.setMinHeight(dp(48));
        handle.setPadding(dp(6), dp(8), dp(10), dp(8));
        handle.setTag(row);
        handle.setOnTouchListener(this::onDragTouch);
        return handle;
    }

    private boolean onDragTouch(View handle, android.view.MotionEvent event) {
        try {
            Object tagged = handle.getTag();
            if (!(tagged instanceof View) || orderList == null) {
                return false;
            }
            View row = (View) tagged;
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    beginDrag(row, event.getRawY());
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (dragRow == null) {
                        return false;
                    }
                    lastRawY = event.getRawY();
                    if (scrollView != null) {
                        scrollView.requestDisallowInterceptTouchEvent(true);
                    }
                    stickToFinger(lastRawY);
                    moveSlot(lastRawY);
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    finishDrag();
                    return true;
                default:
                    return false;
            }
        } catch (Throwable t) {
            finishDrag();
            Toast.makeText(this, Tr.t("Не удалось перетащить"), Toast.LENGTH_SHORT).show();
            return true;
        }
    }

    private void beginDrag(View row, float rawY) {
        dragRow = row;
        dragFrom = orderList.indexOfChild(row);
        dragSlot = dragFrom;
        dragMoved = false;
        lastRawY = rawY;
        int[] at = new int[2];
        row.getLocationOnScreen(at);
        grabOffset = rawY - at[1];
        scrollAtStart = scrollView == null ? 0 : scrollView.getScrollY();
        int count = orderList.getChildCount();
        restTop = new int[count];
        restHeight = new int[count];
        for (int i = 0; i < count; i++) {
            View child = orderList.getChildAt(i);
            int[] loc = new int[2];
            child.getLocationOnScreen(loc);
            restTop[i] = loc[1];
            restHeight[i] = Math.max(child.getHeight(), dp(48));
            child.animate().cancel();
            child.setTranslationY(0f);
        }
        row.setTranslationZ(dp(12));
        row.setAlpha(0.96f);
        if (scrollView != null) {
            scrollView.requestDisallowInterceptTouchEvent(true);
            scrollView.removeCallbacks(dragScroller);
            scrollView.postDelayed(dragScroller, 16);
        }
        buzz(true);
    }

    private void stickToFinger(float rawY) {
        if (dragRow == null) {
            return;
        }
        int[] at = new int[2];
        dragRow.getLocationOnScreen(at);
        float desired = rawY - grabOffset;
        dragRow.setTranslationY(dragRow.getTranslationY() + (desired - at[1]));
    }

    private void moveSlot(float rawY) {
        if (dragRow == null || dragFrom < 0 || restTop.length == 0) {
            return;
        }
        float center = rawY - grabOffset + dragRow.getHeight() / 2f;
        int scrolled = scrollView == null ? 0 : scrollView.getScrollY() - scrollAtStart;
        int target = dragFrom;
        if (center >= restTop[dragFrom] - scrolled + restHeight[dragFrom] / 2f) {
            for (int i = dragFrom + 1; i < restTop.length; i++) {
                float mid = restTop[i] - scrolled + restHeight[i] / 2f;
                if (center > mid) {
                    target = i;
                }
            }
        } else {
            for (int i = dragFrom - 1; i >= 0; i--) {
                float mid = restTop[i] - scrolled + restHeight[i] / 2f;
                if (center < mid) {
                    target = i;
                }
            }
        }
        if (target == dragSlot) {
            return;
        }
        dragSlot = snapOffDivider(target);
        dragMoved = true;
        int span = dragRow.getHeight();
        ViewGroup.LayoutParams raw = dragRow.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) raw;
            span += margins.topMargin + margins.bottomMargin;
        }
        for (int i = 0; i < orderList.getChildCount(); i++) {
            View child = orderList.getChildAt(i);
            if (child == dragRow) {
                continue;
            }
            float shift = 0f;
            if (dragFrom < dragSlot && i > dragFrom && i <= dragSlot) {
                shift = -span;
            } else if (dragFrom > dragSlot && i >= dragSlot && i < dragFrom) {
                shift = span;
            }
            child.animate().cancel();
            child.setTranslationY(shift);
        }
        buzz(false);
    }

    private void finishDrag() {
        if (scrollView != null) {
            scrollView.removeCallbacks(dragScroller);
        }
        View row = dragRow;
        int from = dragFrom;
        int to = dragSlot;
        boolean moved = dragMoved && from >= 0 && to >= 0 && from != to;
        dragRow = null;
        dragFrom = -1;
        dragSlot = -1;
        dragMoved = false;
        if (orderList != null) {
            for (int i = 0; i < orderList.getChildCount(); i++) {
                View child = orderList.getChildAt(i);
                child.animate().cancel();
                child.setTranslationY(0f);
                child.setTranslationZ(0f);
                child.setAlpha(1f);
            }
        }
        if (row != null) {
            row.setAlpha(1f);
            row.setTranslationZ(0f);
        }
        if (!moved) {
            return;
        }
        buzz(true);
        int dataFrom = rowIndexAt(from);
        int dataTo = rowIndexAt(to);
        if (dataFrom < 0 || dataTo < 0 || dataFrom == dataTo || dataFrom >= homeRows.size()) {
            return;
        }
        int mark = freshAt;
        String token = homeRows.remove(dataFrom);
        if (dataTo > homeRows.size()) {
            dataTo = homeRows.size();
        }
        homeRows.add(dataTo, token);
        freshAt = followFresh(mark, dataFrom, dataTo);
        saveLayout();
        paintOrder();
    }

    /** Жёлтая строка едет вместе с пунктом, а не остаётся на старом номере. */
    private int followFresh(int mark, int from, int to) {
        if (mark < 0) {
            return -1;
        }
        if (mark == from) {
            return to;
        }
        if (mark > from) {
            mark--;
        }
        if (mark >= to) {
            mark++;
        }
        return mark;
    }

    /** Индекс в данных, не в списке с полосками между строками. Полоска индекс сдвигала, низ списка не ехал. */
    private int rowIndex(View row) {
        if (orderList == null || row == null) {
            return -1;
        }
        int data = 0;
        for (int i = 0; i < orderList.getChildCount(); i++) {
            View child = orderList.getChildAt(i);
            if ("order-divider".equals(child.getTag())) {
                continue;
            }
            if (child == row) {
                return data;
            }
            data++;
        }
        return -1;
    }

    private int rowIndexAt(int viewIndex) {
        if (orderList == null || viewIndex < 0) {
            return -1;
        }
        int data = -1;
        int last = Math.min(viewIndex, orderList.getChildCount() - 1);
        for (int i = 0; i <= last; i++) {
            if (!"order-divider".equals(orderList.getChildAt(i).getTag())) {
                data++;
            }
        }
        return data;
    }

    /** Куда переехала жёлтая строка. Считается до того, как строку вынули из списка. */
    private int shifted(int from, int to) {
        if (freshAt < 0) {
            return -1;
        }
        if (freshAt == from) {
            return to > from ? to - 1 : to;
        }
        if (freshAt > from && freshAt <= to) {
            return freshAt - 1;
        }
        if (freshAt < from && freshAt >= to) {
            return freshAt + 1;
        }
        return freshAt;
    }

    /** Полоска между строками не цель перетаскивания. Иначе палец садится на разделитель и строка не едет. */
    private int snapOffDivider(int index) {
        if (orderList == null || index < 0 || index >= orderList.getChildCount()) {
            return index;
        }
        if (!"order-divider".equals(orderList.getChildAt(index).getTag())) {
            return index;
        }
        int dir = index >= dragFrom ? 1 : -1;
        for (int step = 1; step < orderList.getChildCount(); step++) {
            int next = index + dir * step;
            if (next < 0 || next >= orderList.getChildCount()) {
                break;
            }
            if (!"order-divider".equals(orderList.getChildAt(next).getTag())) {
                return next;
            }
        }
        return dragFrom;
    }

    private TextView kindMark(boolean mine) {
        return kindMark(mine, false);
    }

    private TextView kindMark(boolean mine, boolean module) {
        TextView mark = new TextView(this);
        mark.setText(module ? Tr.t("модуль") : (mine ? Tr.t("новое") : Tr.t("система")));
        mark.setTextColor(mine || module ? Look.accent : Look.muted);
        mark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        mark.setPadding(dp(8), 0, 0, 0);
        return mark;
    }

    private ImageView checkerStrip() {
        ImageView view = new ImageView(this);
        int height = dp(10);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        lp.bottomMargin = dp(8);
        view.setLayoutParams(lp);
        view.setScaleType(ImageView.ScaleType.FIT_XY);
        view.setImageBitmap(checkerBitmap(dp(120), height));
        return view;
    }

    private android.graphics.Bitmap checkerBitmap(int width, int height) {
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(
                Math.max(1, width), Math.max(1, height), android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
        android.graphics.Paint paint = new android.graphics.Paint();
        int cell = Math.max(1, dp(5));
        for (int y = 0; y < bitmap.getHeight(); y += cell) {
            for (int x = 0; x < bitmap.getWidth(); x += cell) {
                boolean dark = ((x / cell) + (y / cell)) % 2 == 0;
                paint.setColor(dark ? Look.accent : 0xFF1A1408);
                canvas.drawRect(x, y, x + cell, y + cell, paint);
            }
        }
        return bitmap;
    }

    private void buzz(boolean strong) {
        try {
            android.os.Vibrator vibrator = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator == null) {
                haptic(strong);
                return;
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                vibrator.vibrate(android.os.VibrationEffect.createPredefined(
                        strong ? android.os.VibrationEffect.EFFECT_CLICK : android.os.VibrationEffect.EFFECT_TICK));
            } else if (android.os.Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(
                        strong ? 28 : 12, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(strong ? 28 : 12);
            }
            haptic(strong);
        } catch (Throwable ignored) {
            haptic(strong);
        }
    }

    private void haptic(boolean strong) {
        try {
            View view = dragRow != null ? dragRow : scrollView;
            if (view != null) {
                view.performHapticFeedback(strong
                        ? android.view.HapticFeedbackConstants.LONG_PRESS
                        : android.view.HapticFeedbackConstants.CLOCK_TICK);
            }
        } catch (Throwable ignored) {
        }
    }

    private void addGap() {
        java.util.ArrayList<String> before = new java.util.ArrayList<>(homeRows);
        int at = homeRows.size();
        for (int i = homeRows.size() - 1; i >= 0; i--) {
            if (!HomeOrder.isGap(homeRows.get(i))) {
                at = i;
                break;
            }
        }
        if (at <= 0) {
            at = 1;
        }
        homeRows.add(at, HomeOrder.GAP);
        saveLayout();
        freshAt = newer(before, homeRows);
        paintOrder();
    }

    private void addSep() {
        java.util.ArrayList<String> before = new java.util.ArrayList<>(homeRows);
        int at = homeRows.size();
        for (int i = homeRows.size() - 1; i >= 0; i--) {
            if (!HomeOrder.isGap(homeRows.get(i)) && !isSep(homeRows.get(i))) {
                at = i;
                break;
            }
        }
        if (at < 0) {
            at = 0;
        }
        homeRows.add(at, "sep");
        saveLayout();
        freshAt = newer(before, homeRows);
        paintOrder();
    }

    private boolean isSep(String token) {
        return token != null && (token.equals("sep") || token.startsWith("sep:"));
    }

    private LinearLayout sepRow(final String token) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Look.line);
        row.setBackground(bg);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        head.addView(dragHandle(row));
        TextView name = body(Tr.t("разделитель"));
        name.setTextColor(Look.accent);
        head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button remove = tiny(Tr.t("убрать"));
        remove.setOnClickListener(v -> removeSep(row));
        head.addView(remove);
        row.addView(head);
        EditText title = field(sepTitle(token));
        title.setHint(Tr.t("Подпись линии, можно пусто"));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(6);
        title.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                int index = rowIndex(row);
                if (index < 0 || index >= homeRows.size() || !isSep(homeRows.get(index))) {
                    return;
                }
                homeRows.set(index, sepToken(s == null ? "" : s.toString()));
                TargetStore.put(SettingsActivity.this, HomeOrder.LAYOUT, HomeOrder.join(homeRows));
                TargetStore.put(SettingsActivity.this, HomeOrder.CUSTOM, "1");
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        row.addView(title, titleLp);
        return row;
    }

    private void removeSep(View row) {
        int index = rowIndex(row);
        if (index < 0 || index >= homeRows.size() || !isSep(homeRows.get(index))) {
            return;
        }
        homeRows.remove(index);
        if (freshAt == index) {
            freshAt = -1;
        } else if (freshAt > index) {
            freshAt--;
        }
        saveLayout();
        paintOrder();
    }

    private String sepTitle(String token) {
        if (token == null || !token.startsWith("sep:")) {
            return "";
        }
        try {
            return java.net.URLDecoder.decode(token.substring(4), "UTF-8");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private String sepToken(String title) {
        if (title == null || title.trim().length() == 0) {
            return "sep";
        }
        try {
            return "sep:" + java.net.URLEncoder.encode(title.trim(), "UTF-8");
        } catch (Throwable ignored) {
            return "sep";
        }
    }

    private void removeGap(View row) {
        if (orderList == null) {
            return;
        }
        int index = rowIndex(row);
        if (index < 0 || index >= homeRows.size() || !HomeOrder.isGap(homeRows.get(index))) {
            return;
        }
        homeRows.remove(index);
        saveLayout();
        paintOrder();
    }

    private void saveLayout() {
        java.util.ArrayList<String> clean = HomeOrder.sanitize(homeRows);
        homeRows.clear();
        homeRows.addAll(clean);
        TargetStore.put(this, HomeOrder.LAYOUT, HomeOrder.join(homeRows));
        TargetStore.put(this, HomeOrder.CUSTOM, "1");
    }

    private int indexAt(float rawY) {
        int count = orderList.getChildCount();
        if (count == 0) {
            return -1;
        }
        int[] origin = new int[2];
        orderList.getLocationOnScreen(origin);
        float y = rawY - origin[1];
        int acc = 0;
        for (int i = 0; i < count; i++) {
            View child = orderList.getChildAt(i);
            int height = child.getHeight();
            if (height <= 0) {
                height = dp(48);
            }
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                height += ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
            }
            if (y < acc + height / 2f) {
                return i;
            }
            acc += height;
        }
        return count - 1;
    }

    private void autoScroll(float rawY) {
        if (scrollView == null) {
            return;
        }
        int[] origin = new int[2];
        scrollView.getLocationOnScreen(origin);
        int edge = dp(64);
        if (rawY < origin[1] + edge) {
            scrollView.scrollBy(0, -dp(18));
        } else if (rawY > origin[1] + scrollView.getHeight() - edge) {
            scrollView.scrollBy(0, dp(18));
        }
    }

    /** Рамка, чтобы блок не сливался со списком пунктов. */
    private void frame(LinearLayout box) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.field);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), Look.muted);
        box.setBackground(bg);
        int pad = dp(12);
        box.setPadding(pad, pad, pad, pad);
    }

    private Button tiny(String text) {
        Button button = new Button(this);
        button.setText(Tr.t(text));
        button.setAllCaps(false);
        button.setTextColor(Look.text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        button.setMinWidth(dp(64));
        button.setMinimumHeight(dp(36));
        button.setPadding(dp(8), 0, dp(8), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.chip);
        bg.setCornerRadius(dp(18));
        button.setBackground(bg);
        return button;
    }

    private ImageView preset(String id, String mode, String asset, boolean selected) {
        ImageView view = iconView(selected);
        view.setTag(mode);
        Bitmap raw = assetBitmap(asset);
        rawPresets.put(view, raw);
        view.setImageBitmap(colored(raw, id));
        view.setOnClickListener(v -> {
            TargetStore.put(this, "iconmode_" + id, mode);
            showMode(id, mode);
        });
        return view;
    }

    private ImageView colorButton(String id) {
        ImageView view = iconView(false);
        view.setTag("color");
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) view.getLayoutParams();
        lp.leftMargin = dp(16);
        view.setLayoutParams(lp);
        paintColorButton(view, storedColor(id));
        view.setOnClickListener(v -> openPalette(id));
        colorButtons.put(id, view);
        return view;
    }

    private void openPalette(String id) {
        int[] colors = {
                0xFF56B062, 0xFF2E7D32, 0xFF8BC34A, 0xFF26A69A, 0xFF00ACC1,
                0xFF3A6FE0, 0xFF1E88E5, 0xFF5C6BC0, 0xFF8E24AA, 0xFFD81B60,
                0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF6D4C41, 0xFF78909C,
                0xFFECEFF1, 0xFFB0BEC5, 0xFF455A64, 0xFFFFFFFF, 0xFF212121
        };
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(8));
        LinearLayout row = null;
        for (int i = 0; i < colors.length; i++) {
            if (i % 5 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                box.addView(row);
            }
            int color = colors[i];
            View swatch = new View(this);
            int size = dp(44);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(dp(6), dp(6), dp(6), dp(6));
            swatch.setLayoutParams(lp);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(color);
            dot.setStroke(dp(1), 0x33000000);
            swatch.setBackground(dot);
            swatch.setOnClickListener(v -> {
                TargetStore.put(this, "color_" + id, String.format("#%06X", color & 0xFFFFFF));
                applyIconColor(id);
            });
            row.addView(swatch);
        }
        Button reset = button(Tr.t("Как было"), Look.text, Look.chip);
        reset.setOnClickListener(v -> {
            TargetStore.clear(this, "color_" + id);
            applyIconColor(id);
        });
        box.addView(reset, topGap());
        scroll.addView(box);
        android.app.AlertDialog[] dialog = new android.app.AlertDialog[1];
        for (int i = 0; i < box.getChildCount(); i++) {
            View child = box.getChildAt(i);
            if (!(child instanceof LinearLayout)) {
                continue;
            }
            LinearLayout line = (LinearLayout) child;
            for (int j = 0; j < line.getChildCount(); j++) {
                View swatch = line.getChildAt(j);
                swatch.setOnClickListener(v -> {
                    int color = ((GradientDrawable) swatch.getBackground()).getColor().getDefaultColor();
                    TargetStore.put(this, "color_" + id, String.format("#%06X", color & 0xFFFFFF));
                    applyIconColor(id);
                    if (dialog[0] != null) {
                        dialog[0].dismiss();
                    }
                });
            }
        }
        reset.setOnClickListener(v -> {
            TargetStore.clear(this, "color_" + id);
            applyIconColor(id);
            if (dialog[0] != null) {
                dialog[0].dismiss();
            }
        });
        dialog[0] = new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Цвет значка"))
                .setView(scroll)
                .setNegativeButton(Tr.t("Закрыть"), null)
                .show();
    }

    private void applyIconColor(String id) {
        LinearLayout row = iconRows.get(id);
        if (row != null) {
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (!(child instanceof ImageView)) {
                    continue;
                }
                Bitmap raw = rawPresets.get(child);
                if (raw != null) {
                    ((ImageView) child).setImageBitmap(colored(raw, id));
                }
            }
        }
        ImageView button = colorButtons.get(id);
        if (button != null) {
            paintColorButton(button, storedColor(id));
        }
    }

    private Bitmap colored(Bitmap source, String id) {
        int color = storedColor(id);
        if (source == null || color == 0) {
            return source;
        }
        Bitmap out = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(out);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setColorFilter(new android.graphics.PorterDuffColorFilter(
                color, android.graphics.PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(source, 0, 0, paint);
        return out;
    }

    private int storedColor(String id) {
        String raw = TargetStore.get(this, "color_" + id, "");
        if (raw.length() == 0) {
            return 0;
        }
        try {
            return android.graphics.Color.parseColor(raw);
        } catch (Throwable t) {
            return 0;
        }
    }

    private void paintColorButton(ImageView view, int color) {
        int size = dp(40);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        float cx = size / 2f;
        float radius = size / 2f - dp(2);
        if (color == 0) {
            int[] slices = {0xFF56B062, 0xFF3A6FE0, 0xFFE53935, 0xFFFDD835};
            android.graphics.RectF oval = new android.graphics.RectF(cx - radius, cx - radius, cx + radius, cx + radius);
            for (int i = 0; i < slices.length; i++) {
                paint.setColor(slices[i]);
                canvas.drawArc(oval, i * 90f, 90f, true, paint);
            }
        } else {
            paint.setColor(color);
            canvas.drawCircle(cx, cx, radius, paint);
        }
        view.setImageBitmap(bitmap);
    }

    /** Подсветка выбранного значка без пересоздания экрана, чтобы не прыгать наверх. */
    private void showMode(String id, String mode) {
        LinearLayout row = iconRows.get(id);
        if (row != null) {
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child instanceof ImageView && !"color".equals(String.valueOf(child.getTag()))) {
                    paintIconFrame((ImageView) child, mode.equals(String.valueOf(child.getTag())));
                }
            }
        }
        Button gallery = galleryButtons.get(id);
        if (gallery != null) {
            gallery.setText("custom".equals(mode) ? Tr.t("Своя картинка · выбрана") : Tr.t("Своя картинка"));
        }
    }

    private void paintIconFrame(ImageView view, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fieldColor);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(selected ? 2 : 1), selected ? 0xFFEB0028 : Look.stroke);
        view.setBackground(bg);
    }

    private ImageView customPreset(String id, boolean selected) {
        ImageView view = iconView(selected);
        Bitmap bitmap = null;
        if (IconFit.file(this, id).isFile()) {
            bitmap = BitmapFactory.decodeFile(IconFit.file(this, id).getAbsolutePath());
        }
        if (bitmap != null) {
            view.setImageBitmap(bitmap);
        } else {
            view.setImageBitmap(assetBitmap("ic_super_alt.png"));
            view.setAlpha(0.35f);
        }
        view.setOnClickListener(v -> {
            if (!IconFit.file(this, id).isFile()) {
                pendingIconId = id;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                startActivityForResult(intent, REQ_ICON);
                return;
            }
            TargetStore.put(this, "iconmode_" + id, "custom");
            recreate();
        });
        return view;
    }

    private ImageView iconView(boolean selected) {
        ImageView view = new ImageView(this);
        int size = dp(64);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.rightMargin = dp(10);
        view.setLayoutParams(lp);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fieldColor);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(selected ? 2 : 1), selected ? 0xFFEB0028 : Look.stroke);
        view.setBackground(bg);
        return view;
    }

    private Bitmap assetBitmap(String name) {
        try {
            InputStream in = getAssets().open(name);
            try {
                return BitmapFactory.decodeStream(in);
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private void bindPackage(TextView value, String key, String fallback) {
        if (value == null) {
            return;
        }
        String pkg = TargetStore.get(this, key, fallback);
        String label = labelOf(pkg);
        boolean custom = !pkg.equals(fallback);
        value.setText((custom ? Tr.t("Выбрано: ") : Tr.t("Сейчас: ")) + label + "\n" + pkg);
    }

    private String labelOf(String packageName) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (Throwable t) {
            return Tr.t("не установлено");
        }
    }

    private void fitRowIcon(ImageView view) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) view.getLayoutParams();
        int size = dp(52);
        lp.width = size;
        lp.height = size;
        lp.rightMargin = dp(10);
        view.setPadding(dp(6), dp(6), dp(6), dp(6));
        view.setLayoutParams(lp);
    }

    /** Шестерёнка — системный значок, папка — каталог, лупа — свой файл. */
    private Bitmap uiGlyph(String kind) {
        Bitmap bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(android.graphics.Paint.Style.STROKE);
        paint.setStrokeWidth(14f);
        paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        paint.setColor(0xFFE7ECF2);
        if ("folder".equals(kind)) {
            android.graphics.Path path = new android.graphics.Path();
            path.moveTo(34f, 78f);
            path.lineTo(34f, 56f);
            path.lineTo(84f, 56f);
            path.lineTo(100f, 76f);
            path.lineTo(158f, 76f);
            path.lineTo(158f, 146f);
            path.lineTo(34f, 146f);
            path.close();
            canvas.drawPath(path, paint);
        } else if ("search".equals(kind)) {
            canvas.drawCircle(84f, 84f, 38f, paint);
            canvas.drawLine(112f, 112f, 154f, 154f, paint);
        } else {
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(0xFFE8EDF2);
            android.graphics.Path gear = new android.graphics.Path();
            gear.setFillType(android.graphics.Path.FillType.EVEN_ODD);
            int teeth = 8;
            float cx = 96f;
            float cy = 96f;
            float outer = 78f;
            float valley = 56f;
            for (int i = 0; i < teeth; i++) {
                double base = -Math.PI / 2.0 + i * 2.0 * Math.PI / teeth;
                double[] deltas = {-0.26, -0.08, 0.08, 0.26};
                float[] radii = {valley, outer, outer, valley};
                for (int k = 0; k < deltas.length; k++) {
                    double angle = base + deltas[k];
                    float x = cx + (float) Math.cos(angle) * radii[k];
                    float y = cy + (float) Math.sin(angle) * radii[k];
                    if (i == 0 && k == 0) {
                        gear.moveTo(x, y);
                    } else {
                        gear.lineTo(x, y);
                    }
                }
            }
            gear.close();
            gear.addCircle(cx, cy, 22f, android.graphics.Path.Direction.CW);
            canvas.drawPath(gear, paint);
        }
        return bitmap;
    }

    private void restartLauncher() {
        Toast.makeText(this, Tr.t("Перезапуск лаунчера от root…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String error = execRoot(
                    "am force-stop com.android.launcher || true\n"
                    + "am force-stop com.oplus.launcher || true\n"
                    + "am start -a android.intent.action.MAIN -c android.intent.category.HOME\n");
            runOnUiThread(() -> {
                if (error != null) {
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void restartIslandOnly() {
        Toast.makeText(this, Tr.t("Перезапуск острова от root…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String error = execRoot(
                    "am force-stop com.oplus.pantanal.ums || true\n"
                            + "am force-stop com.oplus.exsystemservice || true\n"
                            + "am force-stop com.oplus.metis || true\n"
                            + "am force-stop com.oplus.deepthinker || true\n"
                            + "am force-stop com.oplus.seedling || true\n"
                            + "am force-stop com.oplus.systemui || true\n");
            runOnUiThread(() -> {
                if (error != null) {
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void restartSystemUi() {
        Toast.makeText(this, Tr.t("Перезапуск SystemUI (Интерфейс) от root…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String error = execRoot("killall com.android.systemui || am crash com.android.systemui\n");
            runOnUiThread(() -> {
                if (error != null) {
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void restartSettings() {
        Toast.makeText(this, Tr.t("Перезапуск Настроек от root…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String error = execRoot(
                    "am force-stop com.android.settings || true\n"
                    + "am force-stop com.oplus.wirelesssettings || true\n"
                    + "am force-stop com.oplus.notificationmanager || true\n"
                    + "am force-stop com.oplus.battery || true\n"
                    + "am force-stop com.oplus.powermanager || true\n"
                    + "am force-stop com.coloros.oppoguardelf || true\n");
            runOnUiThread(() -> {
                if (error != null) {
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                    return;
                }
                Intent intent = new Intent(android.provider.Settings.ACTION_SETTINGS);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                try {
                    startActivity(intent);
                } catch (Throwable t) {
                    Toast.makeText(this, Tr.t("Настройки остановлены, но не открылись"), Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    /** Пишет команды в stdin su. Так понимает и KernelSU, и Magisk. */
    private String execRoot(String script) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        StringBuilder details = new StringBuilder();
        for (int i = 0; i < bins.length; i++) {
            String bin = bins[i];
            try {
                Process process = new ProcessBuilder(bin).redirectErrorStream(true).start();
                java.io.OutputStream raw = process.getOutputStream();
                raw.write(script.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                raw.write("exit\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                raw.flush();
                raw.close();
                boolean finished = process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    details.append(bin).append(": таймаут. Нажми «Разрешить» в KernelSU и повтори\n");
                    continue;
                }
                int code = process.exitValue();
                if (code == 0) {
                    return null;
                }
                details.append(bin).append(Tr.t(" код ")).append(code).append('\n');
            } catch (Throwable t) {
                details.append(bin).append(Tr.t(": нет\n"));
            }
        }
        return Tr.t("Root не дан. Разреши «Настройки 1+» в KernelSU.\n") + details;
    }

    private LinearLayout qsNamesEntry() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Шторка")));
        card.addView(title(Tr.t("Названия быстрых настроек"), 20, true));
        card.addView(body(Tr.t("Свои подписи плиток быстрых настроек и общий размер текста. Пишешь название как в шторке и каким оно должно стать. Подмена ищется по тексту плитки в момент раскладки панели.")));
        addPreview(card, "qs");
        Button open = button(Tr.t("Открыть список"), Look.onAccent, Look.accent);
        open.setOnClickListener(v -> startActivity(new Intent(this, QsNamesActivity.class)));
        card.addView(open, topGap());
        return card;
    }

    private LinearLayout islandEntry() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Капсула")));
        card.addView(title(Tr.t("Динамический остров"), 20, true));
        card.addView(body(Tr.t("Короткие слова капсулы сверху: звонок, вибрация, тишина и низкий заряд. Каждое можно назвать самому. Для «Батарея» и «Зарядка» капсула расширяется примерно на две буквы вправо, текст сдвигается внутрь плашки. Подпись подставляется в текст капсулы, когда Интерфейс её рисует.")));
        Button open = button(Tr.t("Открыть список"), Look.onAccent, Look.accent);
        open.setOnClickListener(v -> startActivity(new Intent(this, IslandActivity.class)));
        card.addView(open, topGap());
        Button restartIsland = button(Tr.t("Перезапустить остров"), Look.onAccent, Look.accent);
        restartIsland.setOnClickListener(v -> restartIslandOnly());
        card.addView(restartIsland, topGap());
        card.addView(body(Tr.t("Кнопка перезапускает службы острова, не SystemUI. Мод короткого тапа по музыке убран: он так и открывал приложение вместо окна.")));
        return card;
    }

    private LinearLayout stickyEntry() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Уведомления")));
        card.addView(title(Tr.t("Не смахивать"), 20, true));
        card.addView(body(Tr.t("Белый список уведомлений, которые нельзя смахнуть, в том числе закреплённые. Модуль предлагает то, что сейчас видит в шторке, и можно дописать пакет руками. Жест смахивания у такого уведомления перехватывается и не уходит в удаление.")));
        addPreview(card, "sticky");
        Button open = button(Tr.t("Открыть список"), Look.onAccent, Look.accent);
        open.setOnClickListener(v -> startActivity(new Intent(this, StickyActivity.class)));
        card.addView(open, topGap());
        return card;
    }

    private LinearLayout actionCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Шторка")));
        card.addView(title(Tr.t("Кнопки уведомлений"), 20, true));
        card.addView(body(Tr.t("Кнопки под обычным уведомлением делят ширину карточки и заканчиваются выше скругления, рамка остаётся целиком. Размер — проценты от первого увеличенного шага, не от системного. «Как было» оставляет системный размер. Кнопки входящего звонка не трогаются. Новый процент читается при раскладке ряда, уже открытая шторка берёт его после перезапуска Интерфейса.")));
        addPreview(card, "actions");
        choiceRow(card, Tr.t("Режим"), "ntf_action_pace", "light",
                new String[] {"full", "light"},
                new String[] {Tr.t("Полный"), Tr.t("Лёгкий")});
        TextView full = body(Tr.t("Полный. Обрабатывается каждая карточка. Кнопки растягиваются стабильно. Если уведомлений много, шторка может отвечать медленнее."));
        full.setTypeface(Look.face, android.graphics.Typeface.ITALIC);
        card.addView(full);
        TextView light = body(Tr.t("Лёгкий. Свёрнутые карточки пропускаются, шторка почти не тормозит. Кнопки могут растянуться не сразу и не у каждой карточки. Это режим по умолчанию."));
        light.setTypeface(Look.face, android.graphics.Typeface.ITALIC);
        card.addView(light);
        choiceRow(card, Tr.t("Размер"), "ntf_action_dp", "48",
                new String[] {"0", "48", "56", "64"},
                new String[] {Tr.t("Как было"), "100%", "117%", "133%"});
        choiceRow(card, Tr.t("Текст"), "ntf_action_sp", "0",
                new String[] {"0", "15", "17", "19"},
                new String[] {Tr.t("Как было"), "100%", "113%", "127%"});
        Button restart = button(Tr.t("Перезапустить SystemUI (Интерфейс)"), Look.onAccent, Look.accent);
        restart.setOnClickListener(v -> restartSystemUi());
        card.addView(restart, topGap());
        return card;
    }

    private LinearLayout pctCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Шторка")));
        card.addView(title(Tr.t("Проценты шкал"), 20, true));
        card.addView(body(Tr.t("Цифра на ползунке яркости и громкости: 0%, 1%, 10%, 100%. Тумблеры доходят до шторки сразу, перезапуск не обязателен. На тонкой полоске громкости цифру не рисуем: там она не помещается. Слово и процент одного цвета. «Только пока двигаешь» прячет цифру, когда палец отпущен.")));
        addPreview(card, "pct");
        card.addView(pctSwitch("qs_pct_bright", Tr.t("Проценты яркости")));
        card.addView(pctSwitch("qs_pct_vol", Tr.t("Проценты громкости")));
        card.addView(pctSwitch("qs_pct_drag", Tr.t("Только пока двигаешь")));
        choiceRow(card, Tr.t("Размер цифр"), "qs_pct_scale", "100", new String[]{"100", "75", "50"}, new String[]{"100%", "75%", "50%"});
        card.addView(body(Tr.t("Окошко узкой полоски громкости. Интервал — сколько оно висит. «Только с панелью» гасит окошко сразу, как только узкая полоска ушла с экрана.")));
        choiceRow(card, Tr.t("Интервал окошка"), "qs_pct_bubble", "4",
                new String[]{"1", "2", "4", "6", "8", "panel"},
                new String[]{Tr.t("1 с"), Tr.t("2 с"), Tr.t("4 с"), Tr.t("6 с"), Tr.t("8 с"), Tr.t("Только с панелью")});
        card.addView(pctSwitch("qs_word_on", Tr.t("Слова Яркость и Громкость")));
        choiceRow(card, Tr.t("Место слова"), "qs_word_pos", "top", new String[]{"top", "mid", "bot"}, new String[]{Tr.t("Сверху"), Tr.t("Середина"), Tr.t("Снизу")});
        choiceRow(card, Tr.t("Размер слова"), "qs_word_scale", "100", new String[]{"100", "75", "50"}, new String[]{"100%", "75%", "50%"});
        return card;
    }

    private Switch pctSwitch(String key, String title) {
        boolean on = !"0".equals(TargetStore.get(this, key,
                "qs_pct_drag".equals(key) ? "0" : "1"));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(on ? title + Tr.t(": включено") : title + Tr.t(": отключено"));
        toggle.setTextColor(titleColor);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        toggle.setPadding(0, dp(8), 0, 0);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, key, checked ? "1" : "0");
            button.setText(checked ? title + Tr.t(": включено") : title + Tr.t(": отключено"));
            try {
                PrefsBus.send(this);
            } catch (Throwable ignored) {
            }
        });
        return toggle;
    }

    private void choiceRow(LinearLayout card, String title, String key, String fallback, String[] values, String[] labels) {
        card.addView(caption(title));
        String current = TargetStore.get(this, key, fallback);
        boolean grid = "aod_grid_style".equals(key);
        boolean roomy = "qs_pct_bubble".equals(key) || IdleDup.KEY.equals(key);
        int per = grid || values.length >= 20 ? 5 : chipColumns(labels);
        int longest = 0;
        for (int n = 0; n < labels.length; n++) {
            if (labels[n] != null && labels[n].length() > longest) {
                longest = labels[n].length();
            }
        }
        boolean pair = !grid && !roomy && per <= 2 && longest >= 16;
        LinearLayout row = null;
        for (int i = 0; i < values.length; i++) {
            if (i % per == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setTag(key);
                card.addView(row);
            }
            final String value = values[i];
            final LinearLayout chips = row;
            boolean picked = value.equals(current);
            Button item = button(labels[i], picked ? Look.onAccent : Look.text, picked ? Look.accent : Look.chip);
            int h;
            if (grid) {
                item.setSingleLine(true);
                item.setMaxLines(1);
                item.setEllipsize(android.text.TextUtils.TruncateAt.END);
                item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                item.setAutoSizeTextTypeUniformWithConfiguration(6, 9, 1, TypedValue.COMPLEX_UNIT_SP);
                h = dp(30);
                item.setMinHeight(h);
                item.setMinimumHeight(h);
                item.setPadding(dp(1), 0, dp(1), 0);
            } else if (roomy) {
                item.setSingleLine(false);
                item.setMaxLines(2);
                item.setEllipsize(android.text.TextUtils.TruncateAt.END);
                item.setGravity(Gravity.CENTER);
                item.setIncludeFontPadding(false);
                item.setMinWidth(0);
                item.setMinimumWidth(0);
                item.setAutoSizeTextTypeWithDefaults(0);
                item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                h = dp(56);
                item.setMinHeight(h);
                item.setMinimumHeight(h);
                item.setPadding(dp(6), 0, dp(6), 0);
            } else if (pair) {
                item.setSingleLine(false);
                item.setMaxLines(2);
                item.setEllipsize(android.text.TextUtils.TruncateAt.END);
                item.setGravity(Gravity.CENTER);
                item.setIncludeFontPadding(false);
                item.setMinWidth(0);
                item.setMinimumWidth(0);
                item.setAutoSizeTextTypeWithDefaults(0);
                item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                h = dp(56);
                item.setMinHeight(h);
                item.setMinimumHeight(h);
                item.setPadding(dp(6), 0, dp(6), 0);
            } else {
                item.setAutoSizeTextTypeWithDefaults(0);
                item.setGravity(Gravity.CENTER);
                item.setIncludeFontPadding(false);
                item.setMinWidth(0);
                item.setMinimumWidth(0);
                boolean wrap = longest > 18;
                if (wrap) {
                    item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    item.setSingleLine(false);
                    item.setMaxLines(2);
                    item.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    h = dp(56);
                    item.setPadding(dp(4), 0, dp(4), 0);
                } else {
                    item.setTextSize(TypedValue.COMPLEX_UNIT_SP, per >= 4 ? 13 : 14);
                    item.setSingleLine(true);
                    item.setMaxLines(1);
                    item.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    h = dp(44);
                    item.setPadding(dp(6), 0, dp(6), 0);
                }
                item.setMinHeight(h);
                item.setMinimumHeight(h);
            }
            item.setTag(key);
            item.setOnClickListener(v -> {
                TargetStore.put(this, key, value);
                PrefsBus.send(this);
                if ("dev_adb_wifi_mode".equals(key) && "1".equals(TargetStore.get(this, "dev_adb_wifi", "0"))) {
                    new Thread(() -> {
                        boolean ok = false;
                        try {
                            ok = DevHold.applyRoot(SettingsActivity.this, "dev_adb_wifi_mode");
                        } catch (Throwable ignored) {
                            ok = false;
                        }
                        final boolean sent = ok;
                        runOnUiThread(() -> {
                            if (isFinishing()) {
                                return;
                            }
                            android.widget.Toast.makeText(SettingsActivity.this,
                                    sent ? Tr.t("Команда ушла. Экран настроек от этого не открывается.")
                                            : Tr.t("Тумблер сохранён. Сразу команда не ушла, после перезагрузки включённый пункт применится."),
                                    android.widget.Toast.LENGTH_LONG).show();
                        });
                    }, "dev-hold").start();
                }
                if (statusLive != null) {
                    statusLive.invalidate();
                }
                if ("theme_mode".equals(key) || "theme_font".equals(key) || "theme_scale".equals(key)
                        || "lang_mode".equals(key)) {
                    recreate();
                    return;
                }
                android.view.ViewParent host = chips.getParent();
                if (host instanceof ViewGroup) {
                    ViewGroup box = (ViewGroup) host;
                    mirrorNumber(box, key, value);
                    for (int r = 0; r < box.getChildCount(); r++) {
                        View line = box.getChildAt(r);
                        if (!(line instanceof LinearLayout) || !key.equals(line.getTag())) {
                            continue;
                        }
                        LinearLayout lineBox = (LinearLayout) line;
                        for (int c = 0; c < lineBox.getChildCount(); c++) {
                            View child = lineBox.getChildAt(c);
                            if (child instanceof Button && key.equals(child.getTag())) {
                                boolean on = child == v;
                                GradientDrawable bg = new GradientDrawable();
                                bg.setColor(on ? Look.accent : Look.chip);
                                bg.setCornerRadius(dp(24));
                                bg.setStroke(dp(1), Look.stroke);
                                child.setBackground(bg);
                                ((Button) child).setTextColor(on ? Look.onAccent : Look.text);
                            }
                        }
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, h, 1f);
            if (i % per != 0) {
                lp.leftMargin = dp(per >= 4 ? 4 : 8);
            }
            lp.topMargin = dp(6);
            row.addView(item, lp);
        }
    }

    /** Короткие числа и проценты стоят по четыре в ряд, длинные подписи — по две. */
    private int chipColumns(String[] labels) {
        if (labels == null || labels.length <= 2) {
            return labels == null ? 1 : Math.max(1, labels.length);
        }
        int max = 0;
        for (int i = 0; i < labels.length; i++) {
            if (labels[i] != null && labels[i].length() > max) {
                max = labels[i].length();
            }
        }
        if (max <= 8 && labels.length >= 4) {
            return 4;
        }
        if (max <= 14 && labels.length == 3) {
            return 3;
        }
        return 2;
    }

    private LinearLayout airplaneCard() {
        LinearLayout stack = new LinearLayout(this);
        stack.setOrientation(LinearLayout.VERTICAL);
        LinearLayout air = card();
        air.addView(label(Tr.t("Авиарежим")));
        air.addView(title(Tr.t("Что отключать"), 20, true));
        air.addView(body(Tr.t("Если авиарежим будет включён, вместе с ним отключатся отмеченные пункты. Неотмеченные останутся работать. Тот же список стоит в диалоге Настроек, и выбор оттуда запоминается сразу.")));
        addPreview(air, "airplane");
        air.addView(airSwitch("air_cell", Tr.t("Сотовая связь")), topGap());
        air.addView(airSwitch("air_wifi", "Wi-Fi"), topGap());
        air.addView(airSwitch("air_bt", "Bluetooth"), topGap());
        air.addView(airSwitch("air_nfc", "NFC"), topGap());
        stack.addView(air, cardGap());
        LinearLayout ask = card();
        ask.addView(label(Tr.t("Подтверждение")));
        ask.addView(title(Tr.t("Спрашивать перед переключением"), 20, true));
        ask.addView(body(Tr.t("Отдельный вопрос на каждый пункт Настроек. Включено — перед сменой появляется диалог. Выключено — пункт переключается сразу. Пустой выбор берёт прежнее общее значение.")));
        addPreview(ask, "confirm");
        ask.addView(confirmSwitch("confirm_air", Tr.t("Авиарежим")), topGap());
        ask.addView(confirmSwitch("confirm_wifi", "Wi-Fi"), topGap());
        ask.addView(confirmSwitch("confirm_bt", "Bluetooth"), topGap());
        ask.addView(confirmSwitch("confirm_gps", Tr.t("Геолокация")), topGap());
        ask.addView(confirmSwitch("confirm_nfc", "NFC"), topGap());
        stack.addView(ask, cardGap());
        LinearLayout passCard = card();
        passCard.addView(label(Tr.t("Сеть")));
        passCard.addView(title(Tr.t("Пароль Wi-Fi"), 20, true));
        passCard.addView(body(Tr.t("Строка «Пароль» на экране сохранённой сети. По умолчанию включена. Отключённая строка не показывается и пароль не читает. К авиарежиму и подтверждениям это не относится.")));
        addPreview(passCard, "pass");
        boolean passOn = !"0".equals(TargetStore.get(this, "wifi_pass_show", "1"));
        Switch pass = new Switch(this);
        pass.setChecked(passOn);
        pass.setText(passOn ? Tr.t("Строка включена") : Tr.t("Строка отключена"));
        pass.setTextColor(titleColor);
        pass.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        pass.setPadding(0, dp(8), 0, dp(8));
        pass.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "wifi_pass_show", checked ? "1" : "0");
            pass.setText(checked ? Tr.t("Строка включена") : Tr.t("Строка отключена"));
        });
        passCard.addView(pass, topGap());
        stack.addView(passCard, cardGap());
        return stack;
    }

    private Switch confirmSwitch(String key, String title) {
        String own = TargetStore.get(this, key, "");
        boolean on = own.length() == 0
                ? !"0".equals(TargetStore.get(this, "airplane_confirm", "1"))
                : !"0".equals(own);
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(title);
        toggle.setTextColor(titleColor);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        toggle.setOnCheckedChangeListener((button, checked) -> TargetStore.put(this, key, checked ? "1" : "0"));
        return toggle;
    }

    private Switch airSwitch(String key, String title) {
        boolean on = !"0".equals(TargetStore.get(this, key, "1"));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(title);
        toggle.setTextColor(titleColor);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        toggle.setPadding(0, dp(8), 0, 0);
        toggle.setOnCheckedChangeListener((button, checked) -> TargetStore.put(this, key, checked ? "1" : "0"));
        return toggle;
    }

    private void saveAirplaneConfirm(boolean checked) {
        TargetStore.put(this, "airplane_confirm", checked ? "1" : "0");
        if (airplaneSwitch != null) {
            airplaneSwitch.setText(checked ? Tr.t("Диалог включён") : Tr.t("Диалог отключён"));
        }
    }

    private boolean appInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int inner = dp(16);
        card.setPadding(inner, inner, inner, inner);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(cardColor);
        bg.setCornerRadius(dp(18));
        card.setBackground(bg);
        return card;
    }

    private TextView label(String text) {
        TextView view = body(text);
        view.setText(view.getText().toString().toUpperCase(java.util.Locale.ROOT));
        view.setTextColor(Look.accent);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setLetterSpacing(0.08f);
        return view;
    }

    private TextView caption(String text) {
        TextView view = body(text);
        view.setTextColor(Look.muted);
        view.setPadding(0, dp(12), 0, dp(4));
        return view;
    }

    private TextView title(String text, int sp, boolean bold) {
        TextView view = new TextView(this);
        view.setText(Tr.t(text));
        view.setTextColor(titleColor);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp + 2);
        if (bold) {
            view.setTypeface(android.graphics.Typeface.create(Look.face, android.graphics.Typeface.BOLD));
        } else {
            view.setTypeface(Look.face);
        }
        return view;
    }



    /** Батарея и уведомления самого модуля. Хуки живут в других процессах, это только чтобы приложение не усыпили. */
    private void askOwnAccess() {
        if ("1".equals(TargetStore.get(this, "asked_power", "0"))) {
            return;
        }
        TargetStore.put(this, "asked_power", "1");
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                Intent intent = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(android.net.Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 71);
            }
        } catch (Throwable ignored) {
        }
    }

    private void addPreview(LinearLayout card, String kind) {
        int fill = Look.light ? 0xFFD8F3DC : 0xFF1E3D2F;
        int ink = Look.light ? 0xFF14532D : 0xFFD1FAE5;
        Button view = button(Tr.t("Демонстрация"), ink, fill);
        view.setOnClickListener(v -> ScenePreview.show(this, kind));
        card.addView(view, topGap());
    }

    private boolean detailed() {
        return "1".equals(TargetStore.get(this, "ui_verbose", "0"));
    }

    /** Простой прячет длинные абзацы. Подробный оставляет их и дописывает, зачем пункт нужен. */
    private LinearLayout modeCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Модуль")));
        card.addView(title(Tr.t("Режим отображения"), 20, true));
        card.addView(body(Tr.t("Простой прячет длинные пояснения, тумблеры и кнопки остаются. Подробный оставляет текст и дописывает, зачем пункт нужен и чего он не делает. Это только экран модуля, системные Настройки не меняются.")));
        card.addView(modeRow());
        return card;
    }

    /** Коротко, что умеет модуль сейчас. Длинный абзац прячется в простом режиме. */
    private LinearLayout introCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Модуль")));
        card.addView(title(Tr.t("О модуле"), 20, true));
        card.addView(body(Tr.t("Модуль для этого телефона: полоса, шторка, остров, блокировка и AOD.")));
        card.addView(body(Tr.t("Настройки 1+ для этого OxygenOS 15: полоса, шторка, капсула, экран блокировки и погашенный экран. «Полоса как в системе» глушит правки статус-бара. Кольца на AOD можно оставить горящими или заставить мигать. Календарь блокировки сдвигается шкалой сразу. Сетевой сторож смотрит зависшие сокеты выбранного пакета. Play Защита держит четыре ключа выключенными, пока её тумблер включён. Модуль делался под русский. В English свои карточки переводятся, часть строк внутри системных Настроек может остаться русской.")));
        return card;
    }

    private LinearLayout modeRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        boolean full = detailed();
        Button simple = button(Tr.t("Простой"), full ? Look.text : Look.onAccent, full ? Look.chip : Look.accent);
        Button hard = button(Tr.t("Подробный"), full ? Look.onAccent : Look.text, full ? Look.accent : Look.chip);
        simple.setOnClickListener(v -> {
            if (detailed()) {
                TargetStore.put(this, "ui_verbose", "0");
                recreate();
            }
        });
        hard.setOnClickListener(v -> {
            if (!detailed()) {
                TargetStore.put(this, "ui_verbose", "1");
                recreate();
            }
        });
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        left.topMargin = dp(8);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        right.topMargin = dp(8);
        right.leftMargin = dp(8);
        row.addView(simple, left);
        row.addView(hard, right);
        return row;
    }

    private TextView plain(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(bodyColor);
        view.setTypeface(Look.face);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        return view;
    }

    private TextView body(String text) {
        TextView view = new TextView(this);
        view.setTextColor(bodyColor);
        view.setTypeface(Look.face);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        boolean story = text != null && text.length() > 80;
        if (!detailed() && story) {
            view.setVisibility(View.GONE);
            view.setText("");
            return view;
        }
        String shown = text == null ? "" : text;
        if (detailed() && story) {
            String extra = more(shown);
            if (extra.length() > 0) {
                shown = Tr.t(shown) + "\n\n" + Tr.t(extra);
                view.setText(shown);
                return view;
            }
        }
        view.setText(Tr.t(shown));
        return view;
    }

    /** Дополнение только для подробного режима. Короткое, по теме абзаца, без повтора тумблера. */
    private String more(String text) {
        if (text == null) {
            return "";
        }
        if (text.contains("VPN") || text.contains("туннел")) {
            return "Проверка не выдаёт права и не меняет страну сама. Она только смотрит, отвечает ли адрес. Если пинг молчит, дальше решает выбранный режим: короткая надпись, закрытие приложения или перезапуск клиента VPN через root.";
        }
        if (text.contains("уведомл") || text.matches("(?s).*[^а-яёА-ЯЁ]точк.*")) {
            return "Точка — это не отдельный значок приложения, а переполнение полосы. Пока тумблер выключен, предел прошивки не поднимается. Включённый режим рисует сами значки, пока они входят в ширину, и не прячет чужие системные индикаторы.";
        }
        if (text.contains("шрифт") || text.contains("Тема") || text.contains("тем")) {
            return "Тема и шрифт касаются только экрана этого модуля. Системные Настройки, шторка и погашенный экран остаются со своими цветами и своим шрифтом. Смена применяется сразу, список карточек открывается заново на том же месте.";
        }
        if (text.contains("язык") || text.contains("Русск") || text.contains("English")) {
            return "Русский остаётся запасным текстом. Если английской строки нет, показывается русская. Имена пакетов, команды root и подписи прошивки не переводятся: по ним модуль узнаёт чужой экран.";
        }
        if (text.contains("root") || text.contains("Root")) {
            return "Команда уходит в su и не хранит пароль. Если root не ответил, пункт остаётся выключенным, чужие настройки не затираются.";
        }
        return "В простом режиме этот абзац спрятан. Тумблер и кнопки под ним работают так же. Подробный режим нужен, когда надо понять, что пункт меняет и чего он не трогает.";
    }

    private EditText field(String value) {
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setSingleLine(true);
        edit.setTextColor(titleColor);
        edit.setHintTextColor(Look.muted);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fieldColor);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), fieldStroke);
        edit.setBackground(bg);
        edit.setSaveEnabled(false);
        return edit;
    }

    /** Своя строка шаблона. Пишется сразу, AOD читает её без перезапуска модуля. */
    private void textPref(LinearLayout card, String title, String key, String fallback, String hint) {
        card.addView(caption(title));
        String current = TargetStore.get(this, key, "");
        EditText edit = field(current.length() == 0 ? fallback : current);
        edit.setHint(Tr.t(hint));
        edit.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s == null ? "" : s.toString().trim();
                if (text.length() == 0 || text.equals(fallback)) {
                    TargetStore.clear(SettingsActivity.this, key);
                } else {
                    TargetStore.put(SettingsActivity.this, key, text);
                }
                try {
                    PrefsBus.send(SettingsActivity.this);
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        card.addView(edit);
    }

    private Button button(String text, int textColor, int fill) {
        Button button = new Button(this);
        button.setText(Tr.t(text));
        button.setAllCaps(false);
        button.setTextColor(textColor);
        button.setTypeface(Look.face);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(8), dp(6), dp(8), dp(6));
        button.setMaxLines(1);
        button.setAutoSizeTextTypeUniformWithConfiguration(10, 16, 1, TypedValue.COMPLEX_UNIT_SP);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), Look.stroke);
        button.setBackground(bg);
        armUi(button);
        return button;
    }

    private boolean uiHaptic() {
        return !"0".equals(TargetStore.get(this, "ui_haptic", "1"));
    }

    private void armUi(View view) {
        view.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == android.view.MotionEvent.ACTION_DOWN && uiHaptic()) {
                try {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
                } catch (Throwable ignored) {
                }
                v.animate().cancel();
                v.setAlpha(0.55f);
                v.animate().alpha(1f).setDuration(140).start();
            }
            return false;
        });
    }

    private void applyTheme() {
        Look.apply(this);
        bgColor = Look.bg;
        cardColor = Look.card;
        titleColor = Look.text;
        bodyColor = Look.body;
        fieldColor = Look.field;
        fieldStroke = Look.stroke;
        dividerColor = Look.line;
    }

    private LinearLayout themeCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Оформление")));
        card.addView(title(Tr.t("Тема"), 20, true));
        card.addView(body(Tr.t("Тёмная, светлая или как в системе. Цвета карточек, текста и кнопок берутся из выбранного режима и применяются сразу, без отдельного экрана.")));
        String current = TargetStore.get(this, "theme_mode", "dark");
        choiceRow(card, Tr.t("Тема"), "theme_mode", "dark",
                new String[]{"system", "light", "dark"},
                new String[]{Tr.t("Системная"), Tr.t("Светлая"), Tr.t("Тёмная")});
        card.addView(body(Tr.t("Динамические цвета берут фон, карточки и акцент с обоев, как Material You на Android 12 и новее. Выключено — сдержанная своя палитра. На Android 11 и ниже всегда она.")));
        Switch dynamic = devSwitch("theme_dynamic", Tr.t("Динамические цвета Material You"), "1");
        dynamic.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "theme_dynamic", checked ? "1" : "0");
            try {
                PrefsBus.send(this);
            } catch (Throwable ignored) {
            }
            button.setText(Tr.t("Динамические цвета Material You") + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
            recreate();
        });
        card.addView(dynamic);
        card.addView(body(Tr.t("Шрифт и размер только этого модуля. Системные Настройки, шторка и AOD остаются со своим шрифтом. Смена применяется сразу, экран модуля открывается заново.")));
        choiceRow(card, Tr.t("Шрифт модуля"), "theme_font", "system",
                new String[]{"system", "sans", "serif", "mono", "cond"},
                new String[]{Tr.t("Системный"), Tr.t("Средний"), Tr.t("С засечками"), Tr.t("Моно"), Tr.t("Узкий")});
        choiceRow(card, Tr.t("Размер шрифта"), "theme_scale", "100",
                new String[]{"85", "100", "115", "130"},
                new String[]{"85%", "100%", "115%", "130%"});
        card.addView(body(Tr.t("Поиск по настройкам по умолчанию закреплён над списком и не уезжает при прокрутке. Выключи тумблер, если строка не нужна сверху: она встанет под заголовком и уйдёт вместе со страницей.")));
        Switch pin = devSwitch("search_pin", Tr.t("Закрепить поиск"), "1");
        pin.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "search_pin", checked ? "1" : "0");
            button.setText(Tr.t("Закрепить поиск") + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
            recreate();
        });
        card.addView(pin);
        return card;
    }

    /** Отклик кнопок и тумблеров. Отдельный сегмент, как «Настройки» в двух других приложениях. */
    private LinearLayout prefsCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Модуль")));
        card.addView(title(Tr.t("Настройки"), 20, true));
        card.addView(body(Tr.t("Короткий щелчок и лёгкая вспышка на кнопках и тумблерах этого модуля. Выключи, если отклик мешает. Поиск и тема остаются в карточке оформления.")));
        Switch haptic = devSwitch("ui_haptic", Tr.t("Виброотклик кнопок и тумблеров"), "1");
        haptic.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "ui_haptic", checked ? "1" : "0");
            button.setText(Tr.t("Виброотклик кнопок и тумблеров") + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
        });
        card.addView(haptic);
        return card;
    }

    /** Перезапуски только на экране модуля. В системных Настройках остаётся одна кнопка. */
    private LinearLayout rebootsCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Служебное")));
        card.addView(title(Tr.t("Перезапуск"), 20, true));
        card.addView(body(Tr.t("Команда идёт от root. «Настройки» гасит системные Настройки и снова открывает их. «Лаунчер» гасит лаунчер и открывает домашний экран. «Интерфейс» перезапускает SystemUI целиком: шторку и полосу. Остров эта кнопка не гасит отдельно. «Перезагрузка» с первого нажатия только меняет подпись, со второго в течение четырёх секунд перезагружает телефон.")));
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        Button settings = button(Tr.t("Настройки"), Look.onAccent, Look.accent);
        Button launcher = button(Tr.t("Лаунчер"), Look.text, Look.chip);
        Button ui = button(Tr.t("Интерфейс"), Look.text, Look.chip);
        settings.setOnClickListener(v -> restartSettings());
        launcher.setOnClickListener(v -> restartLauncher());
        ui.setOnClickListener(v -> restartSystemUi());
        row1.addView(settings, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gap1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gap1.leftMargin = dp(8);
        row1.addView(launcher, gap1);
        LinearLayout.LayoutParams gapUi = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gapUi.leftMargin = dp(8);
        row1.addView(ui, gapUi);
        card.addView(row1, topGap());
        Button reboot = button(Tr.t("Перезагрузка"), 0xFFFFD6D6, 0xFF8C2F2F);
        reboot.setOnClickListener(v -> armReboot(reboot));
        card.addView(reboot, topGap());
        return card;
    }

    private long rebootArm;

    private void armReboot(Button reboot) {
        long now = android.os.SystemClock.uptimeMillis();
        if (rebootArm != 0L && now - rebootArm < 4000L) {
            rebootArm = 0L;
            reboot.setText(Tr.t("Перезагрузка"));
            TaskReboot.reboot(this);
            return;
        }
        rebootArm = now;
        reboot.setText(Tr.t("Ещё раз — перезагрузка"));
        reboot.postDelayed(() -> {
            if (!isFinishing() && rebootArm != 0L && android.os.SystemClock.uptimeMillis() - rebootArm >= 3900L) {
                rebootArm = 0L;
                reboot.setText(Tr.t("Перезагрузка"));
            }
        }, 4000L);
    }

    private TextView mono(String text) {
        TextView view = new TextView(this);
        view.setText(text == null ? "" : text);
        view.setTextColor(titleColor);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        view.setTextIsSelectable(true);
        view.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fieldColor);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), fieldStroke);
        view.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        view.setLayoutParams(lp);
        return view;
    }

    /** Русский по умолчанию, английский по выбору. Стоит сразу под оформлением. */
    private LinearLayout langCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Оформление")));
        card.addView(title(Tr.t("Язык"), 20, true));
        card.addView(body(Tr.t("Русский стоит по умолчанию, даже если система на английском. English переводит подписи кнопок и пояснения этого модуля. «Как в системе» берёт язык Android. Модуль делался под русскоязычных: при английском интерфейсе часть строк, которые модуль вписывает в системные Настройки и в полосу, может остаться по-русски или перевестись криво. Имена пакетов, команды root и подписи прошивки не переводятся.")));
        choiceRow(card, Tr.t("Язык модуля"), "lang_mode", "ru",
                new String[]{"ru", "en", "system"},
                new String[]{Tr.t("Русский"), "English", Tr.t("Как в системе")});
        return card;
    }

    /** Последний сегмент: версия, ссылка и автор. Оформление и язык стоят сразу над ним. */
    private LinearLayout aboutCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Модуль")));
        TextView name = title(Tr.t("Настройки 1+"), 22, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(8), 0, 0);
        card.addView(name);
        TextView version = plain(versionLine());
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(8), 0, 0);
        card.addView(version);
        TextView link = plain("");
        link.setText(repoLine());
        link.setGravity(Gravity.CENTER);
        link.setMovementMethod(LinkMovementMethod.getInstance());
        link.setPadding(0, dp(4), 0, 0);
        card.addView(link);
        TextView author = plain(Tr.t("Автор: Константин Смирнов"));
        author.setGravity(Gravity.CENTER);
        author.setPadding(0, dp(4), 0, dp(4));
        card.addView(author);
        return card;
    }

    /** Значок в меню. Отключается только вход MenuActivity, карточка LSPosed остаётся. */
    private LinearLayout launcherIconCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Меню приложений")));
        card.addView(title(Tr.t("Иконка модуля"), 20, true));
        card.addView(body(Tr.t("Значок «Настройки 1+» в меню приложений. Отключение прячет только этот вход. Экран модуля при этом остаётся. Лаунчер подхватывает смену после своего обновления списка.")));
        Switch toggle = launcherIconSwitch();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        card.addView(toggle, lp);
        return card;
    }

    private Switch launcherIconSwitch() {
        boolean shown = !"0".equals(TargetStore.get(this, "drawer_icon", "1"));
        Switch toggle = new Switch(this);
        toggle.setChecked(shown);
        toggle.setText(shown ? Tr.t("Включено") : Tr.t("Отключено"));
        toggle.setTextColor(titleColor);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "drawer_icon", checked ? "1" : "0");
            applyDrawerIcon(checked);
            button.setText(checked ? Tr.t("Включено") : Tr.t("Отключено"));
            restartLauncher();
        });
        return toggle;
    }

    /** Тикер текущего приложения и автоподтверждение трансляции экрана. */
    private LinearLayout tickerCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Шторка")));
        card.addView(title(Tr.t("Тикер"), 20, true));
        card.addView(body(Tr.t("Только шапка шторки, не статус-бар. Имя обычного размера. В обычной шторке две строки: уведомление важнее, музыка ждёт второй строкой. Третья выходит только на раскрытой панели. На внутреннем экране строки остаются слева, не по центру.")));
        addPreview(card, "ticker");
        card.addView(flagSwitch("ticker_app", Tr.t("Тикер")), topGap());
        card.addView(flagSwitch("ticker_note", Tr.t("Уведомление под именем")), topGap());
        card.addView(flagSwitch("ticker_music", Tr.t("Музыка под именем")), topGap());
        return card;
    }

    private LinearLayout avatarCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Шторка")));
        card.addView(title(Tr.t("Аватар"), 20, true));
        card.addView(body(Tr.t("Удержание кружка пользователя в шапке раскрытой шторки открывает меню питания. Короткий тап не меняется. Жест вешается на вид аватара в шапке панели.")));
        addPreview(card, "avatar");
        card.addView(devSwitch("qs_avatar_power", Tr.t("Долгое нажатие на аватар: меню питания"), "0"));
        return card;
    }

    private LinearLayout trafficCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Строка состояния")));
        card.addView(title(Tr.t("Мобильный трафик"), 20, true));
        card.addView(body(Tr.t("Правая строка на раскрытой панели быстрых настроек, не в верхней полосе. «Как есть» не трогает системный текст. «День» и «Месяц» оставляют одно число. «Оба» собирает их в одну строку, «2 строки» раскладывает. «Скрыть» убирает блок. Подписи перед числами правятся ниже.")));
        addPreview(card, "traffic");
        choiceRow(card, Tr.t("Что показать"), "traffic_mode", "off",
                new String[] {"off", "day", "month", "both", "lines", "hide"},
                new String[] {Tr.t("Как есть"), Tr.t("День"), Tr.t("Месяц"), Tr.t("Оба"), Tr.t("2 строки"), Tr.t("Скрыть")});
        card.addView(caption(Tr.t("Текст дня")));
        EditText day = field(TargetStore.get(this, "traffic_day", Tr.t("Трафик. Сегодня: ")));
        remember(day, "traffic_day");
        card.addView(day, topGap());
        card.addView(caption(Tr.t("Текст месяца")));
        EditText month = field(TargetStore.get(this, "traffic_month", Tr.t("В этом месяце: ")));
        remember(month, "traffic_month");
        card.addView(month, topGap());
        return card;
    }

    private LinearLayout shadeDateCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Шторка")));
        card.addView(title(Tr.t("Дата"), 20, true));
        card.addView(body(Tr.t("Короткая дата в шапке шторки меняется на полную. К тикеру и к часам не относится. Свой текст пишется шаблоном SimpleDateFormat, по умолчанию «EEEE, d MMMM». Пустое поле возвращает этот шаблон.")));
        addPreview(card, "shade");
        card.addView(flagSwitch("shade_date", Tr.t("Полная дата")), topGap());
        card.addView(caption(Tr.t("Свой шаблон")));
        EditText pattern = field(TargetStore.get(this, "shade_date_pat", "EEEE, d MMMM"));
        pattern.setHint("EEEE, d MMMM");
        remember(pattern, "shade_date_pat");
        card.addView(pattern, topGap());
        card.addView(body(Tr.t("EEEE — день целиком, вторник. EEE — коротко, вт. d — число. MMMM — месяц целиком, декабря. MMM — коротко, дек. MM — месяц числом. yyyy — год.")));
        return card;
    }

    private LinearLayout aliasCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Приложения")));
        card.addView(title(Tr.t("Имена и значки"), 20, true));
        card.addView(body(Tr.t("Имя и значок для боковой панели, недавних и рабочего стола. Алфавит лаунчера берёт новое имя. Список в системных Настройках может остаться со старым именем: это другой процесс, его этот пункт не переписывает. Значок берётся из файла, из приложений или из иконопака. Файл лучше 192×192, прозрачный фон.")));
        addPreview(card, "alias");
        Button open = button(Tr.t("Открыть список"), Look.onAccent, Look.accent);
        open.setOnClickListener(v -> startActivity(new Intent(this, AppAliasActivity.class)));
        card.addView(open, topGap());
        return card;
    }

    private LinearLayout restartCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Страница приложения")));
        card.addView(title(Tr.t("Перезапуск"), 20, true));
        card.addView(body(Tr.t("На экране «О приложении», сразу под рядом «Открыть», «Остановить» и «Удалить» или «Отключить», одна кнопка во всю ширину. Сверху круговая стрелка в той же линейной манере, что соседние значки. Подпись «Перезапуск» тем же шрифтом, размером и цветом, что «Открыть». Фон и скругление берутся у соседней кнопки.")));
        card.addView(body(Tr.t("Нажатие не даёт root процессу Настроек. Модуль через KernelSU гасит приложение и связанные пакеты, ждёт 2 секунды и открывает его заново. По пути три тоста: гашение, пауза, результат. Если открыть не удалось, последний тост пишет причину, а не «готово».")));
        addPreview(card, "restart");
        card.addView(body(Tr.t("Как лучше оставить. Кнопка включена. «Гасить связанные пакеты» включено. Поле связок пустое: для Gemini строка уже вшита.")));
        TextView ideal = body("com.google.android.apps.bard=com.google.android.googlequicksearchbox");
        ideal.setTypeface(Typeface.MONOSPACE);
        ideal.setTextColor(titleColor);
        ideal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        card.addView(ideal, topGap());
        TextView how = body(Tr.t("Это значит: на карточке Gemini гасятся сам Gemini и приложение Google, пауза 2 секунды, затем открывается только Gemini. Свою строку пиши, если нужно другое приложение: слева пакет с карточки, справа через знак равенства пакеты через запятую. Своя строка заменяет встроенную только для этого пакета. com.google.android.gms не пиши, он всё равно пропускается. Для android, Интерфейса, самих Настроек и телефона кнопки нет."));
        how.setTypeface(Typeface.defaultFromStyle(Typeface.ITALIC));
        card.addView(how);
        card.addView(devSwitch(RestartWork.KEY_ON, Tr.t("Кнопка на экране «О приложении»"), "1"));
        card.addView(body(Tr.t("Отключить кнопку можно здесь. Уже открытую страницу приложения нужно закрыть и открыть снова.")));
        card.addView(devSwitch(RestartWork.KEY_TOAST, Tr.t("Тосты при перезапуске"), "1"));
        card.addView(body(Tr.t("Выключено — тихие шаги и успешный итог не показываются. Если погасить или открыть не удалось, тост с ошибкой всё равно остаётся.")));
        card.addView(devSwitch(RestartWork.KEY_LINKS, Tr.t("Гасить связанные пакеты"), "1"));
        card.addView(body(Tr.t("Для Gemini (com.google.android.apps.bard) вместе с ним гасится приложение Google (com.google.android.googlequicksearchbox): часть ассистента живёт там. После паузы открывается снова только то приложение, на карточке которого нажали кнопку. com.google.android.gms не гасится, даже если дописать его в список.")));
        card.addView(caption(Tr.t("Свои связки")));
        EditText bundles = field(TargetStore.get(this, RestartWork.KEY_BUNDLES, ""));
        bundles.setSingleLine(false);
        bundles.setMinLines(4);
        bundles.setHint(Tr.t("пакет=связанный1, связанный2"));
        card.addView(bundles);
        card.addView(body(Tr.t("Одна строка — одно приложение. Слева пакет с карточки, справа через знак равенства пакеты через запятую: их тоже погасить. Своя строка заменяет встроенную для этого пакета. Пусто справа — гасить только его. Пустое поле оставляет встроенную связку Gemini. Эти пункты входят в резервную копию и в сброс настроек.")));
        Button save = button(Tr.t("Сохранить связки"), Look.onAccent, Look.accent);
        save.setOnClickListener(v -> {
            String raw = bundles.getText() == null ? "" : bundles.getText().toString();
            String error = RestartWork.checkBundles(raw);
            if (error.length() > 0) {
                new android.app.AlertDialog.Builder(this)
                        .setTitle(Tr.t("Связка не записана"))
                        .setMessage(error)
                        .setPositiveButton(Tr.t("Закрыть"), null)
                        .show();
                return;
            }
            TargetStore.put(this, RestartWork.KEY_BUNDLES, raw.trim());
            try {
                PrefsBus.send(this);
            } catch (Throwable ignored) {
            }
            Toast.makeText(this, Tr.t("Связки сохранены"), Toast.LENGTH_SHORT).show();
        });
        card.addView(save, topGap());
        return card;
    }

    private LinearLayout idleCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Настройки")));
        card.addView(title(Tr.t("Простой приложений"), 20, true));
        card.addView(body(Tr.t("Два пункта про одно и то же ограничение. «Остановить работу приложения при простое» на странице «О приложении» виден всегда. «Приостановить работу в неактивный период» в разрешениях — тот же тумблер другими словами, и этой страницы может не быть, если приложение само такие права не просит. По умолчанию прячется пункт в разрешениях. Если нужен другой, выбери «При простое».")));
        choiceRow(card, Tr.t("Что спрятать"), IdleDup.KEY, "1",
                new String[] {"0", "idle", "1"},
                new String[] {Tr.t("Ничего"), Tr.t("При простое"), Tr.t("Неактивный период (рекомендуется)")});
        addPreview(card, "idle");
        return card;
    }

    private LinearLayout recentsCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Навигация")));
        card.addView(title(Tr.t("Недавние"), 20, true));
        card.addView(body(Tr.t("После загрузки недавние очищаются так же, как штатной кнопкой «Закрыть все». Открытое в этот момент приложение обычно остаётся. Карточка, закрытая удержанием «Назад», снимается отдельно: номер задачи берётся из Task{#}, а не из порядкового Recent #0.")));
        card.addView(flagSwitch(RecentsClear.KEY, Tr.t("Очищать недавние при загрузке")));
        card.addView(flagSwitch("hide_float_window", Tr.t("Убрать «Плавающее окно» из меню карточки")));
        card.addView(body(Tr.t("На раскрытом экране у карточки три точки. Этот тумблер прячет пункт «Плавающее окно». «Разделение экрана» и «Закрыть» остаются. После смены открой недавние ещё раз.")));
        addPreview(card, "recents");
        Button now = button(Tr.t("Очистить недавние сейчас"), Look.text, Look.chip);
        now.setOnClickListener(v -> {
            now.setEnabled(false);
            new Thread(() -> {
                RecentsClear.wipeFromApp(SettingsActivity.this);
                runOnUiThread(() -> {
                    now.setEnabled(true);
                    Toast.makeText(SettingsActivity.this,
                            Tr.t("Готово. Открытый экран остаётся, остальные карточки уходят."),
                            Toast.LENGTH_LONG).show();
                });
            }, "s1p-recents").start();
        });
        card.addView(now, topGap());
        card.addView(body(Tr.t("«Демонстрация» только схема. «Очистить сейчас» делает это по-настоящему, без перезагрузки, той же командой, что и загрузка.")));
        return card;
    }

    private LinearLayout volumeCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Клавиши")));
        card.addView(title(Tr.t("Громкость"), 20, true));
        card.addView(body(Tr.t("Физические «громче» и «тише» можно поменять местами отдельно для каждого положения. Телефон в альбоме кладётся на одну грань или на другую: кнопки оказываются то сверху, то снизу, и это разные карты. «Громкость +» на клавише вверх ничего не перехватывает. «Громкость −» на клавише вверх крутит тише. Пока тумблер выключен или направление естественное, клавиша штатная. Старые «медиа», «яркость» и «глотать» тоже не перехватываются. Демонстрация рисует все шесть исходов.")));
        card.addView(flagSwitch("vol_on", Tr.t("Менять громкость + и − местами")));
        addPreview(card, "volume");
        String[] volValues = new String[] {"plus", "minus"};
        String[] volLabels = new String[] {Tr.t("Громкость +"), "Громкость −"};
        card.addView(title(Tr.t("Внешний экран"), 16, true));
        card.addView(body(Tr.t("На крышке в портрете качель слева. Поворот на 270° кладёт её сверху, на 90° — снизу. Если отдельная грань ещё не выбрана, берётся прежняя общая настройка альбома.")));
        choiceRow(card, Tr.t("Портрет, клавиша вверх"), "vol_port_up", "plus", volValues, volLabels);
        choiceRow(card, Tr.t("Портрет, клавиша вниз"), "vol_port_down", "minus", volValues, volLabels);
        choiceRow(card, Tr.t("Альбом 270°, кнопки сверху, вверх"), "vol_land270_up",
                TargetStore.get(this, "vol_land_up", "plus"), volValues, volLabels);
        choiceRow(card, Tr.t("Альбом 270°, кнопки сверху, вниз"), "vol_land270_down",
                TargetStore.get(this, "vol_land_down", "minus"), volValues, volLabels);
        choiceRow(card, Tr.t("Альбом 90°, кнопки снизу, вверх"), "vol_land90_up",
                TargetStore.get(this, "vol_land_up", "plus"), volValues, volLabels);
        choiceRow(card, Tr.t("Альбом 90°, кнопки снизу, вниз"), "vol_land90_down",
                TargetStore.get(this, "vol_land_down", "minus"), volValues, volLabels);
        card.addView(title(Tr.t("Внутренний экран"), 16, true));
        card.addView(body(Tr.t("Раскрытый экран — когда меньшая сторона от 600 dp. Клавиши те же физические, но система считает ориентацию уже внутреннего экрана. У каждой грани своя пара.")));
        choiceRow(card, Tr.t("Портрет, клавиша вверх"), "vol_in_port_up", "plus", volValues, volLabels);
        choiceRow(card, Tr.t("Портрет, клавиша вниз"), "vol_in_port_down", "minus", volValues, volLabels);
        choiceRow(card, Tr.t("Альбом 270°, кнопки сверху, вверх"), "vol_in_land270_up",
                TargetStore.get(this, "vol_in_land_up", "plus"), volValues, volLabels);
        choiceRow(card, Tr.t("Альбом 270°, кнопки сверху, вниз"), "vol_in_land270_down",
                TargetStore.get(this, "vol_in_land_down", "minus"), volValues, volLabels);
        choiceRow(card, Tr.t("Альбом 90°, кнопки снизу, вверх"), "vol_in_land90_up",
                TargetStore.get(this, "vol_in_land_up", "plus"), volValues, volLabels);
        choiceRow(card, Tr.t("Альбом 90°, кнопки снизу, вниз"), "vol_in_land90_down",
                TargetStore.get(this, "vol_in_land_down", "minus"), volValues, volLabels);
        return card;
    }

    /** Play Защита. Удержание выключено, пока сам не включишь. Скрытый режим тоже. */
    private LinearLayout playCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Защита")));
        card.addView(title(Tr.t("Play Защита"), 20, true));
        card.addView(body(Tr.t("Четыре ключа Play Защиты на этом телефоне.")));
        card.addView(body(Tr.t("A и B не гасят красную плашку. Скрытый режим выключен.")));
        card.addView(body(Tr.t("Новые пакеты LSPosed сам не отмечает. Отметь их и перезагрузи телефон.")));
        card.addView(body(Tr.t("Уровень A не даёт записать согласие иначе как −1 и три остальных ключа иначе как 0. Это user 0 и user 10, сразу, через 8 секунд после загрузки и ещё раз примерно через минуту. Уровень B жмёт «Отклонить» в окне Play Защиты, если оно нарисовано. Уровень C врёт чужим приложениям, что защита включена. Маркет, службы Google и сам модуль видят правду. Красная плашка от A и B не обязана пропасть. Скрытый режим экспериментальный и на этом телефоне не доказан.")));
        card.addView(playHoldSwitch());
        card.addView(flagSwitch(PlayProtect.KEY_CLEAR, Tr.t("Сбрасывать данные Маркета")));
        card.addView(body(Tr.t("Сброс Маркета только если защита была включена и тумблер сброса включён.")));
        card.addView(flagSwitch(PlayProtect.KEY_STEALTH, Tr.t("Скрывать отключение")));
        TextView status = mono(Tr.t("Ключи ещё не читал."));
        card.addView(status);
        Runnable reload = () -> new Thread(() -> {
            String text;
            try {
                text = PlayProtect.panel(SettingsActivity.this);
            } catch (Throwable ignored) {
                text = Tr.t("Статус Play Защиты не прочитался.");
            }
            final String shown = text;
            runOnUiThread(() -> {
                if (!isFinishing()) {
                    status.setText(shown);
                }
            });
        }, "play-panel").start();
        reload.run();
        Button off = button(Tr.t("Принудительно отключить"), Look.onAccent, Look.accent);
        off.setOnClickListener(v -> {
            off.setEnabled(false);
            new Thread(() -> {
                try {
                    PlayProtect.enforce(SettingsActivity.this, true);
                } catch (Throwable ignored) {
                }
                runOnUiThread(() -> {
                    off.setEnabled(true);
                    reload.run();
                });
            }, "play-off").start();
        });
        card.addView(off, topGap());
        Button wipe = button(Tr.t("Сбросить данные Маркета"), Look.text, Look.chip);
        wipe.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Сбросить данные Маркета?"))
                .setMessage(Tr.t("Сброс сотрёт кеш Маркета. Он пойдёт только если защита сейчас включена и тумблер сброса включён."))
                .setNegativeButton(Tr.t("Отмена"), null)
                .setPositiveButton(Tr.t("Сбросить"), (dialog, which) -> new Thread(() -> {
                    try {
                        PlayProtect.clearMarketNow(SettingsActivity.this);
                    } catch (Throwable ignored) {
                    }
                    runOnUiThread(reload);
                }, "play-clear").start())
                .show());
        card.addView(wipe, topGap());
        Button test = button(Tr.t("Тест 30 секунд"), Look.onAccent, Look.accent);
        test.setOnClickListener(v -> {
            test.setEnabled(false);
            test.setText(Tr.t("Тест идёт…"));
            new Thread(() -> {
                String poke;
                try {
                    PlayProtect.armTest(SettingsActivity.this);
                    poke = PlayProtect.pokeWindow();
                } catch (Throwable t) {
                    poke = "";
                }
                final String opened = poke == null ? "" : poke;
                runOnUiThread(() -> {
                    if (!isFinishing()) {
                        status.setText(Tr.t("Тест 30 секунд. Автоклик на паузе.") + "\n" + opened);
                    }
                });
                try {
                    Thread.sleep(30000L);
                } catch (InterruptedException ignored) {
                }
                try {
                    PlayProtect.endTest(SettingsActivity.this);
                } catch (Throwable ignored) {
                }
                runOnUiThread(() -> {
                    test.setEnabled(true);
                    test.setText(Tr.t("Тест 30 секунд"));
                    reload.run();
                });
            }, "play-test").start();
        });
        card.addView(test, topGap());
        card.addView(body(Tr.t("Тест на 30 секунд снимает блок, ставит 0 и 1, потом возвращает ключи.")));
        Button synth = button(Tr.t("Синтетическая проверка"), Look.text, Look.chip);
        synth.setOnClickListener(v -> {
            PlayProtect.synth(this);
            Toast.makeText(this, Tr.t("Запрос ушёл. Кнопку не нажимаю. Обнови статус через пару секунд."), Toast.LENGTH_LONG).show();
            status.postDelayed(reload, 1600L);
        });
        card.addView(synth, topGap());
        card.addView(body(Tr.t("Синтетика не жмёт кнопку. Пишет класс, окно и нашлась ли «Отклонить».")));
        Button market = button(Tr.t("Открыть Play Защиту"), Look.text, Look.chip);
        market.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/protect"));
                intent.setPackage(PlayProtect.PKG_VENDING);
                startActivity(intent);
            } catch (Throwable ignored) {
                Toast.makeText(this, Tr.t("Маркет не открылся."), Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(market, topGap());
        Button secure = button(Tr.t("Открыть настройки безопасности"), Look.text, Look.chip);
        secure.setOnClickListener(v -> {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
            } catch (Throwable ignored) {
                Toast.makeText(this, Tr.t("Экран безопасности не открылся."), Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(secure, topGap());
        Button copy = button(Tr.t("Скопировать журнал Play"), Look.text, Look.chip);
        copy.setOnClickListener(v -> {
            String text = PlayProtect.log(this);
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                    getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("play", text));
            }
            Toast.makeText(this, Tr.t("Журнал Play скопирован."), Toast.LENGTH_SHORT).show();
        });
        card.addView(copy, topGap());
        Button again = button(Tr.t("Обновить статус"), Look.onAccent, Look.accent);
        again.setOnClickListener(v -> reload.run());
        card.addView(again, topGap());
        return card;
    }

    private Switch playHoldSwitch() {
        String key = PlayProtect.KEY_HOLD;
        String title = Tr.t("Удерживать выключенной");
        boolean on = "1".equals(TargetStore.get(this, key, "0"));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(title + (on ? Tr.t(": включено") : Tr.t(": отключено")));
        toggle.setTextColor(titleColor);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        armUi(toggle);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, key, checked ? "1" : "0");
            try {
                PrefsBus.send(this);
            } catch (Throwable ignored) {
            }
            button.setText(title + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
            if (!checked) {
                return;
            }
            new Thread(() -> {
                try {
                    PlayProtect.enforce(SettingsActivity.this, true);
                } catch (Throwable ignored) {
                }
            }, "play-hold-ui").start();
        });
        return toggle;
    }

    private LinearLayout diagCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Модуль")));
        card.addView(title(Tr.t("Диагностика"), 20, true));
        card.addView(body(Tr.t("Журнал модуля: процессы, сторож и последние строки.")));
        card.addView(body(Tr.t("Сверху видно, какие процессы подняли модуль. Дальше состояние сторожа, последняя строка Play Защиты и до 24 строк без шума про двухсекундный счётчик. Полный журнал по-прежнему пишется в файл, если тумблер включён. Кнопка logcat снимает свежие строки SettingsPlus через root.")));
        card.addView(flagSwitch(Diag.KEY_FILE, Tr.t("Писать /sdcard/Backup/Settings1+.log")));
        TextView termTitle = title(Tr.t("Терминал"), 18, true);
        termTitle.setGravity(Gravity.CENTER);
        termTitle.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        LinearLayout.LayoutParams termTitleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        termTitleLp.topMargin = dp(14);
        card.addView(termTitle, termTitleLp);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setNestedScrollingEnabled(true);
        android.graphics.drawable.GradientDrawable plate = new android.graphics.drawable.GradientDrawable();
        plate.setColor(0xFF0C110E);
        plate.setCornerRadius(dp(12));
        scroll.setBackground(plate);
        TextView term = new TextView(this);
        term.setTypeface(android.graphics.Typeface.MONOSPACE);
        term.setTextColor(0xFFD7FFE4);
        term.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        term.setPadding(dp(10), dp(10), dp(10), dp(10));
        term.setTextIsSelectable(true);
        scroll.addView(term);
        LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(280));
        box.topMargin = dp(8);
        card.addView(scroll, box);
        Runnable refresh = () -> {
            String text = Diag.digest(SettingsActivity.this, Diag.read(SettingsActivity.this));
            term.setText(text);
            scroll.scrollTo(0, 0);
        };
        refresh.run();
        Button update = button(Tr.t("Обновить"), Look.onAccent, Look.accent);
        update.setOnClickListener(v -> {
            refresh.run();
            scrollPageTo(termTitle);
        });
        card.addView(update, topGap());
        Button cat = button(Tr.t("Снять logcat"), Look.text, Look.chip);
        cat.setOnClickListener(v -> {
            cat.setEnabled(false);
            cat.setText(Tr.t("Снимаю logcat…"));
            new Thread(() -> {
                String dumped;
                try {
                    dumped = RootCmd.output("logcat -d -t 300 | grep -F SettingsPlus | tail -n 60\nexit 0\n");
                } catch (Throwable ignored) {
                    dumped = "";
                }
                final String shown = dumped == null || dumped.trim().length() == 0
                        ? Tr.t("logcat пуст или root не ответил") : dumped.trim();
                runOnUiThread(() -> {
                    cat.setEnabled(true);
                    cat.setText(Tr.t("Снять logcat"));
                    if (isFinishing()) {
                        return;
                    }
                    term.setText(Diag.digest(SettingsActivity.this, Diag.read(SettingsActivity.this))
                            + "\nlogcat\n" + shown);
                });
            }, "s1p-logcat").start();
        });
        card.addView(cat, topGap());
        Button copy = button(Tr.t("Копировать"), Look.text, Look.chip);
        copy.setOnClickListener(v -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                    getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Settings1+", term.getText()));
            }
            Toast.makeText(this, Tr.t("Журнал скопирован."), Toast.LENGTH_SHORT).show();
        });
        card.addView(copy, topGap());
        Button wipe = button(Tr.t("Очистить журнал"), Look.text, Look.chip);
        wipe.setOnClickListener(v -> {
            Diag.clear(this);
            refresh.run();
        });
        card.addView(wipe, topGap());
        return card;
    }

    /** Тост, если открыто приложение из списка, а VPN не включён. Проверка идёт из Интерфейса. */
    private LinearLayout vpnCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Сеть")));
        card.addView(title(Tr.t("Без VPN"), 20, true));
        card.addView(body(Tr.t("Если на экране приложение из списка, а VPN не включён, всплывает своя надпись. Текст ниже заменяет фразу по умолчанию. Пустой список ничего не проверяет. Пакеты пишутся по одному в строке или через запятую. Сами приложения в область модуля добавлять не нужно: смотрит Интерфейс.")));
        card.addView(body(Tr.t("Примеры. Gemini — com.google.android.apps.bard. Если Grok стоит отдельным приложением, его пакет часто ai.x.grok. Стоит внутри X — бери пакет X. Чужое имя пиши так, как оно у приложения.")));
        EditText toastText = field(TargetStore.get(this, "vpn_toast", ""));
        toastText.setSingleLine(false);
        toastText.setMinLines(2);
        toastText.setHint(Tr.t("Без VPN это приложение не заработает. Включи VPN и открой его снова."));
        remember(toastText, "vpn_toast");
        card.addView(toastText, topGap());
        choiceRow(card, Tr.t("Сколько держать надпись"), "plate_sec", "4",
                new String[]{"2", "4", "6", "8"},
                new String[]{Tr.t("2 с"), Tr.t("4 с"), Tr.t("6 с"), Tr.t("8 с")});
        card.addView(body(Tr.t("Время общее с надписью закрытия кнопкой «Назад». По умолчанию 4 секунды.")));
        EditText pkgs = field(TargetStore.get(this, "vpn_pkgs", ""));
        pkgs.setSingleLine(false);
        pkgs.setMinLines(4);
        pkgs.setHint("com.google.android.apps.bard\nai.x.grok");
        remember(pkgs, "vpn_pkgs");
        card.addView(pkgs, topGap());
        card.addView(flagSwitch("vpn_mask", Tr.t("Маскировка")));
        card.addView(body(Tr.t("Маскировка тоже пишет, что происходит. Приложение из списка принудительно закрывается, открывается VPN-клиент, и об этом есть надпись. Когда туннель поднялся, то же приложение открывается снова, и это тоже пишется. По умолчанию клиент — AdGuard VPN, com.adguard.vpn. Happ — su.happ.proxyutility. Свой пакет пишется одним именем.")));
        EditText client = field(TargetStore.get(this, "vpn_client", "com.adguard.vpn"));
        client.setHint("com.adguard.vpn");
        remember(client, "vpn_client");
        card.addView(client, topGap());
        boolean copyOn = !"0".equals(TargetStore.get(this, "vpn_copy", "1"));
        Switch copy = new Switch(this);
        copy.setChecked(copyOn);
        copy.setText(Tr.t("Копировать строку перед закрытием") + (copyOn ? Tr.t(": включено") : Tr.t(": отключено")));
        copy.setTextColor(titleColor);
        copy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        copy.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, "vpn_copy", checked ? "1" : "0");
            PrefsBus.send(this);
            button.setText(Tr.t("Копировать строку перед закрытием") + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
        });
        card.addView(copy);
        card.addView(body(Tr.t("Текст из строки ввода кладётся в буфер до закрытия. Ниже список пакетов, у которых строка есть: Grok, Gemini и другие. Пустой список копирует у всех, кого закрывает маскировка. Парольные поля не копируются.")));
        EditText copyPkgs = field(TargetStore.get(this, "vpn_copy_pkgs", ""));
        copyPkgs.setSingleLine(false);
        copyPkgs.setMinLines(2);
        copyPkgs.setHint("ai.x.grok\ncom.google.android.apps.bard");
        remember(copyPkgs, "vpn_copy_pkgs");
        card.addView(copyPkgs, topGap());
        Button access = button(Tr.t("Служба «Строка ввода»"), Look.onAccent, Look.accent);
        access.setOnClickListener(v -> {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Throwable ignored) {
            }
        });
        card.addView(access, topGap());
        card.addView(body(Tr.t("Порядок такой. Сначала копируется строка, потом приложение закрывается и открывается VPN-клиент. Страну выбираешь сам, если ниже не включено своё подключение. Когда туннель поднялся, модуль ждёт и открывает приложение. Проверка адреса выключена, пока не включишь тумблер ниже: ICMP через туннель часто молчит, даже если сайт открывается.")));
        choiceRow(card, Tr.t("После включения VPN ждать"), "vpn_settle", "5",
                new String[]{"3", "5", "8", "10"},
                new String[]{Tr.t("3 с"), Tr.t("5 с"), Tr.t("8 с"), Tr.t("10 с")});
        card.addView(devSwitch("vpn_ping_on", Tr.t("Проверять адрес перед возвратом"), "0"));
        card.addView(devSwitch("vpn_ping_live", Tr.t("Подробный пинг"), "1"));
        card.addView(body(Tr.t("Подробный пинг пишет попытку и секунды ожидания. Сколько попыток — ниже, по умолчанию три, своё число от 1 до 30. Столько же молчаний подряд закрывают текущий VPN и открывают запасной. Если сейчас Happ, запасной будет AdGuard, и наоборот. Ещё столько же — окно с советами и две кнопки: подождать или открыть с предупреждением.")));
        choiceRow(card, Tr.t("Попыток на один VPN"), "vpn_tries", "3",
                new String[]{"3", "5", "10"},
                new String[]{"3", "5", "10"});
        EditText triesOwn = field(TargetStore.get(this, "vpn_tries", "3"));
        triesOwn.setTag("vpn_tries");
        triesOwn.setHint(Tr.t("своё число, 1–30"));
        triesOwn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        triesOwn.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s == null ? "" : s.toString().trim();
                if (text.length() == 0) {
                    return;
                }
                TargetStore.put(SettingsActivity.this, "vpn_tries", text);
                try {
                    PrefsBus.send(SettingsActivity.this);
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        card.addView(triesOwn, topGap());
        EditText alt = field(TargetStore.get(this, "vpn_client_alt", ""));
        alt.setSingleLine(true);
        alt.setHint(Tr.t("пусто — Happ или AdGuard, какой не основной"));
        remember(alt, "vpn_client_alt");
        card.addView(alt, topGap());
        card.addView(body(Tr.t("Выключено — после паузы приложение просто открывается, без проверки. Включено — перед открытием модуль сам спрашивает адрес из своего процесса, не из Интерфейса и не через ICMP: туннель пинг не возит. Grok и YouTube — короткий HTTPS, любой код от 100 до 599 значит, что сайт открывается. Gemini смотрит страну, которую вписал сам Google, и отдельно стучится в мобильный бэкенд. Пустой список адресов для Grok берёт grok.com, для YouTube — www.youtube.com и youtubei.googleapis.com.")));
        choiceRow(card, Tr.t("Пинг не дольше"), "vpn_ping_sec", "5",
                new String[]{"3", "5", "8"},
                new String[]{Tr.t("3 с"), Tr.t("5 с"), Tr.t("8 с")});
        choiceRow(card, Tr.t("Пауза между адресами"), "vpn_ping_gap", "1",
                new String[]{"0", "1", "2"},
                new String[]{Tr.t("Без паузы"), Tr.t("1 с"), Tr.t("2 с")});
        choiceRow(card, Tr.t("Подключение"), "vpn_auto", "0",
                new String[]{"0", "1"},
                new String[]{Tr.t("Выбираю страну сам"), Tr.t("Своя команда после открытия")});
        card.addView(body(Tr.t("«Выбираю страну сам» — страну выбираешь руками. «Своя команда» — после открытия клиента можно нажать точку на экране. Первое число — пиксели слева, второе — сверху. Пример: input tap 540 1600. Пустое поле ничего не нажимает.")));
        EditText auto = field(TargetStore.get(this, "vpn_auto_cmd", ""));
        auto.setSingleLine(true);
        auto.setHint(Tr.t("касание, если нужно"));
        remember(auto, "vpn_auto_cmd");
        card.addView(auto, topGap());
        card.addView(body(Tr.t("Адреса пишутся по одному в строке или через запятую. Кнопка ниже открывает их по HTTPS из этого приложения. Код 200, 301 или 403 значит, что маршрут живой. «Молчит» — туннель до сайта не дошёл.")));
        EditText ping = field(TargetStore.get(this, "vpn_ping", ""));
        ping.setSingleLine(false);
        ping.setMinLines(2);
        ping.setHint("grok.com");
        remember(ping, "vpn_ping");
        card.addView(ping, topGap());
        Button probe = button(Tr.t("Проверить адреса сейчас"), Look.onAccent, Look.accent);
        probe.setOnClickListener(v -> {
            String hosts = ping.getText() == null ? "" : ping.getText().toString();
            probe.setEnabled(false);
            probe.setText(Tr.t("Проверяю…"));
            new Thread(() -> {
                String report;
                try {
                    report = VpnToast.report(SettingsActivity.this, hosts);
                } catch (Throwable t) {
                    report = "Проверка не запустилась.";
                }
                String text = report;
                runOnUiThread(() -> {
                    probe.setEnabled(true);
                    probe.setText(Tr.t("Проверить адреса сейчас"));
                    if (isFinishing()) {
                        return;
                    }
                    new android.app.AlertDialog.Builder(this)
                            .setTitle(Tr.t("Проверка адресов"))
                            .setMessage(text)
                            .setPositiveButton(Tr.t("Закрыть"), null)
                            .show();
                });
            }, "s1p-probe").start();
        });
        card.addView(probe, topGap());
        card.addView(title(Tr.t("Если VPN уже включён"), 18, true));
        card.addView(body(Tr.t("Пока режим выключен, уже поднятый туннель не проверяется: приложение просто открывается. «Короткие надписи» при запуске из списка всё равно делают проверку, пинг и, если пинг прошёл и включён замер, скорость. Всё тостами, приложение не закрывается. «Ещё и действие» при молчащем пинге делает то, что выбрано ниже: только надпись, закрыть как без VPN или перезапустить клиент через root.")));
        choiceRow(card, Tr.t("Когда VPN уже есть"), "vpn_up_mode", "0",
                new String[]{"0", "toast", "act"},
                new String[]{Tr.t("Не проверять"), Tr.t("Короткие надписи"), Tr.t("Ещё и действие")});
        choiceRow(card, Tr.t("Если пинг не прошёл"), "vpn_up_fail", "toast",
                new String[]{"toast", "close", "restart"},
                new String[]{Tr.t("Только надпись"), Tr.t("Закрыть как без VPN"), Tr.t("Перезапуск через root")});
        card.addView(body(Tr.t("Перезапуск через root гасит пакет клиента и открывает его снова. Страну он не выбирает. «Закрыть как без VPN» повторяет обычную маскировку: приложение из списка закрывается, открывается клиент, после туннеля приложение возвращается.")));
        card.addView(title("Grok", 18, true));
        card.addView(body(Tr.t("Grok. Официальный клиент и любой пакет, в имени которого есть grok, ловятся так же, как YouTube: без VPN закрываются, клиент VPN, проверка, потом приложение снова. Клон без слова grok пишется ниже. Тумблеры этого блока решают, ловить ли такие пакеты и спрашивать ли grok.com. Общий список пакетов выше от этого не зависит.")));
        card.addView(devSwitch("vpn_grok_on", Tr.t("Ловить клиенты Grok"), "1"));
        card.addView(devSwitch("vpn_check_grok", Tr.t("Проверять Grok"), "1"));
        EditText grokPkgs = field(TargetStore.get(this, "vpn_grok_pkgs", ""));
        grokPkgs.setSingleLine(false);
        grokPkgs.setMinLines(2);
        grokPkgs.setHint("ai.x.grok");
        remember(grokPkgs, "vpn_grok_pkgs");
        card.addView(grokPkgs, topGap());
        card.addView(title("Gemini", 18, true));
        card.addView(devSwitch("vpn_check_gemini", Tr.t("Проверять Gemini"), "1"));
        card.addView(devSwitch("vpn_gemini_both", Tr.t("Вместе с Gemini гасить Google"), "1"));
        card.addView(body(Tr.t("Gemini. Проверка ждёт 3,5 секунды, пока туннель устаканится, и спрашивает страну у самого VPN: Cloudflare, затем country.is и ipwho.is. Запросы идут через сеть VPN, а не мимо неё. Если IP остался российским, это Split Tunneling: модуль «Настройки 1+» не пущен в туннель. Если страна VPN нормальная, а веб Google ещё пишет RUS или 429, это не отказ: мобильный API важнее. Белый список необязателен. Пусто — годится любая, кроме RUS, BLR, CHN, HKG, MAC, IRN, PRK, SYR и CUB. Пример: USA, DEU, NLD.")));
        EditText allow = field(TargetStore.get(this, "vpn_gemini_allow", ""));
        allow.setSingleLine(false);
        allow.setMinLines(2);
        allow.setHint("USA, DEU, NLD");
        remember(allow, "vpn_gemini_allow");
        card.addView(allow, topGap());
        Button gemini = button(Tr.t("Проверить Gemini сейчас"), Look.onAccent, Look.accent);
        gemini.setOnClickListener(v -> {
            gemini.setEnabled(false);
            gemini.setText(Tr.t("Ждём стабилизацию VPN…"));
            new Thread(() -> {
                String report;
                try {
                    report = GeminiProbe.report(SettingsActivity.this);
                } catch (Throwable t) {
                    report = "Проверка не запустилась.";
                }
                String text = report;
                runOnUiThread(() -> {
                    gemini.setEnabled(true);
                    gemini.setText(Tr.t("Проверить Gemini сейчас"));
                    if (isFinishing()) {
                        return;
                    }
                    new android.app.AlertDialog.Builder(this)
                            .setTitle("Gemini")
                            .setMessage(text)
                            .setPositiveButton(Tr.t("Закрыть"), null)
                            .show();
                });
            }, "s1p-gemini").start();
        });
        card.addView(gemini, topGap());
        card.addView(title("YouTube", 18, true));
        card.addView(body(Tr.t("YouTube. Официальный клиент и любой пакет, в имени которого есть youtube, без VPN закрываются так же, как Grok: клиент VPN, проверка, потом приложение снова. Свой клиент без слова youtube, например NewPipe, пишется ниже. Проверка качает кусок потока и смотрит, не режет ли его замедление. Оба тумблера относятся только к этому блоку.")));
        card.addView(devSwitch("vpn_yt_on", Tr.t("Ловить клиенты YouTube"), "1"));
        card.addView(devSwitch("vpn_check_yt", Tr.t("Проверять YouTube"), "1"));
        EditText ytPkgs = field(TargetStore.get(this, "vpn_yt_pkgs", ""));
        ytPkgs.setSingleLine(false);
        ytPkgs.setMinLines(2);
        ytPkgs.setHint("com.google.android.youtube\norg.schabi.newpipe");
        remember(ytPkgs, "vpn_yt_pkgs");
        card.addView(ytPkgs, topGap());
        Button youtube = button(Tr.t("Проверить YouTube сейчас"), Look.onAccent, Look.accent);
        youtube.setOnClickListener(v -> {
            youtube.setEnabled(false);
            youtube.setText(Tr.t("Проверяю YouTube…"));
            new Thread(() -> {
                String report;
                try {
                    report = YouTubeProbe.report(SettingsActivity.this);
                } catch (Throwable t) {
                    report = "Проверка не запустилась.";
                }
                String text = report;
                runOnUiThread(() -> {
                    youtube.setEnabled(true);
                    youtube.setText(Tr.t("Проверить YouTube сейчас"));
                    if (isFinishing()) {
                        return;
                    }
                    new android.app.AlertDialog.Builder(this)
                            .setTitle("YouTube")
                            .setMessage(text)
                            .setPositiveButton(Tr.t("Закрыть"), null)
                            .show();
                });
            }, "s1p-youtube-ui").start();
        });
        card.addView(youtube, topGap());
        card.addView(devSwitch("vpn_speed_on", Tr.t("После удачной проверки замерить скорость"), "0"));
        card.addView(body(Tr.t("Если страна подошла, перед открытием приложения качается около мегабайта и в надписи пишется скорость. Выключено по умолчанию. Неудачный замер приложение не держит.")));
        card.addView(title("Telegram", 18, true));
        card.addView(body(Tr.t("Только надпись, ничего не закрывается. По умолчанию выключено. Пустое имя для тоста остаётся ir.p2021.telegraph. Проверка канала официальный пакет сама не ищет.")));
        card.addView(devSwitch("vpn_tg_on", Tr.t("Надпись при запуске Telegram"), "0"));
        EditText tgPkg = field(TargetStore.get(this, "vpn_tg_pkgs", ""));
        tgPkg.setHint(Tr.t("пакет своего клиента"));
        remember(tgPkg, "vpn_tg_pkgs");
        card.addView(tgPkg, topGap());
        Button pickTg = button(Tr.t("Выбрать клиент Telegram"), Look.onAccent, Look.accent);
        pickTg.setOnClickListener(v -> pickTelegramClient(tgPkg));
        card.addView(pickTg, topGap());
        EditText tgText = field(TargetStore.get(this, "vpn_tg_text", ""));
        tgText.setSingleLine(false);
        tgText.setMinLines(2);
        tgText.setHint(Tr.t("Telegram в России не ходит напрямую. Нужен VPN, прокси или tgwsproxy."));
        remember(tgText, "vpn_tg_text");
        card.addView(tgText, topGap());
        choiceRow(card, Tr.t("Размер этой надписи"), "vpn_tg_size", "15",
                new String[]{"13", "15", "17", "20", "22"},
                new String[]{"13", "15", "17", "20", "22"});
        card.addView(devSwitch("vpn_tg_italic", Tr.t("Курсив этой надписи"), "0"));
        choiceRow(card, Tr.t("Цвет текста"), "vpn_tg_color", "",
                new String[]{"", "FFFFFFFF", "FF111111", "FFD1FAE5", "FFFFF4D6"},
                new String[]{Tr.t("Как у вида"), Tr.t("Белый"), Tr.t("Чёрный"), Tr.t("Зелёный"), Tr.t("Янтарный")});
        choiceRow(card, Tr.t("Вид этой надписи"), "vpn_tg_look", "",
                new String[]{"", "dark", "light", "graphite", "blue", "green", "red", "amber"},
                new String[]{Tr.t("Общий"), Tr.t("Тёмная"), Tr.t("Светлая"), Tr.t("Графит"), Tr.t("Синяя"), Tr.t("Зелёная"), Tr.t("Красная"), Tr.t("Янтарная")});
        addTelegramCheck(card);
        return card;
    }

    /** Список клиентов, в имени которых есть telegram и похожие форки. Официальный пакет не обязателен. */
    private void pickTelegramClient(EditText target) {
        java.util.ArrayList<String> pkgs = new java.util.ArrayList<String>();
        java.util.ArrayList<String> labels = new java.util.ArrayList<String>();
        try {
            java.util.List<android.content.pm.PackageInfo> all = getPackageManager().getInstalledPackages(0);
            for (int i = 0; i < all.size(); i++) {
                android.content.pm.PackageInfo info = all.get(i);
                if (info == null || info.packageName == null) {
                    continue;
                }
                String pkg = info.packageName;
                String label = pkg;
                try {
                    if (info.applicationInfo != null) {
                        CharSequence shown = info.applicationInfo.loadLabel(getPackageManager());
                        if (shown != null && shown.length() > 0) {
                            label = shown.toString();
                        }
                    }
                } catch (Throwable ignored) {
                }
                String low = (pkg + " " + label).toLowerCase(java.util.Locale.US);
                if (low.contains("telegram") || low.contains("telegraph") || low.contains("nagram")
                        || low.contains("nekogram") || low.contains("extera") || low.contains("forkgram")
                        || low.contains("plusmess")) {
                    pkgs.add(pkg);
                    labels.add(label + " — " + pkg);
                }
            }
        } catch (Throwable ignored) {
        }
        if (pkgs.isEmpty()) {
            Toast.makeText(this, Tr.t("Клиентов Telegram на телефоне не видно."), Toast.LENGTH_LONG).show();
            return;
        }
        final String[] rows = labels.toArray(new String[labels.size()]);
        new android.app.AlertDialog.Builder(this)
                .setTitle(Tr.t("Клиент Telegram"))
                .setItems(rows, (dialog, which) -> {
                    String pkg = pkgs.get(which);
                    TargetStore.put(this, "vpn_tg_pkgs", pkg);
                    try {
                        PrefsBus.send(this);
                    } catch (Throwable ignored) {
                    }
                    target.setText(pkg);
                })
                .setNegativeButton(Tr.t("Отмена"), null)
                .show();
    }

    /** Свой прокси не кладётся в общие настройки: их рассылка уходит в Интерфейс. */
    private void addTelegramCheck(LinearLayout card) {
        card.addView(title(Tr.t("Проверка Telegram"), 18, true));
        card.addView(body(Tr.t("Три режима. Авто: если ссылка прокси вписана, проверяется она, иначе канал до дата-центров Telegram, напрямую или через VPN. «Только мой прокси» не смотрит голый канал. «Через VPN / напрямую» игнорирует ссылку. Адрес, пароль и секрет остаются на телефоне и в журнал не пишутся. На экране хост закрыт.")));
        String nowMode = TelegramProbe.mode(this);
        choiceRow(card, Tr.t("Режим проверки"), "tg_probe_mode", "auto",
                new String[]{"auto", "proxy", "direct"},
                new String[]{Tr.t("Авто"), Tr.t("Только мой прокси"), Tr.t("Через VPN / напрямую")});
        // choiceRow пишет в TargetStore. Режим прокси дублируем в закрытый файл, без секрета.
        card.addView(body(Tr.t("Ссылка tg://proxy, t.me/proxy, tg://socks, socks5://логин:пароль@хост:порт или 127.0.0.1:1443 для tg-ws-proxy. По умолчанию скрыта.")));
        final EditText proxy = field(TelegramProbe.savedRaw(this));
        proxy.setSingleLine(false);
        proxy.setMinLines(2);
        proxy.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        proxy.setHint("tg://proxy?server=…");
        proxy.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                TelegramProbe.saveRaw(SettingsActivity.this, s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        card.addView(proxy, topGap());
        final TextView masked = body("");
        Runnable paintMask = () -> {
            TelegramProbe.Proxy parsed = TelegramProbe.parse(proxy.getText() == null ? "" : proxy.getText().toString());
            String mode = TargetStore.get(this, "tg_probe_mode", "auto");
            TelegramProbe.saveMode(this, mode);
            String pkg = TelegramProbe.packageName(this);
            String who = pkg.length() == 0 ? Tr.t("клиент не выбран") : pkg;
            masked.setText((parsed == null ? Tr.t("Прокси не задан") : TelegramProbe.mask(parsed))
                    + "\n" + who + " — " + TelegramProbe.packageState(this, pkg));
        };
        paintMask.run();
        card.addView(masked);
        Button eye = button(Tr.t("Показать или скрыть ссылку"), Look.text, Look.chip);
        eye.setOnClickListener(v -> {
            int type = proxy.getInputType();
            boolean hidden = (type & android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
                    == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;
            proxy.setInputType(hidden
                    ? android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    : android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                    | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            proxy.setSelection(proxy.getText() == null ? 0 : proxy.getText().length());
        });
        card.addView(eye, topGap());
        final TextView result = body(Tr.t("Проверка ещё не запускалась."));
        Button now = button(Tr.t("Проверить сейчас"), Look.onAccent, Look.accent);
        now.setOnClickListener(v -> {
            paintMask.run();
            now.setEnabled(false);
            now.setText(Tr.t("Проверяю Telegram…"));
            new Thread(() -> {
                String text;
                try {
                    text = TelegramProbe.report(this);
                } catch (Throwable t) {
                    text = Tr.t("Проверка Telegram не запустилась.");
                }
                final String shown = text;
                runOnUiThread(() -> {
                    now.setEnabled(true);
                    now.setText(Tr.t("Проверить сейчас"));
                    result.setText(shown);
                    if (!isFinishing()) {
                        Toast.makeText(this, shown, Toast.LENGTH_LONG).show();
                    }
                });
            }, "s1p-tg").start();
        });
        card.addView(now, topGap());
        card.addView(result);
        card.addView(body(Tr.t("Источники резервных прокси, по одному URL в строке. Это публичные списки, не твой секрет. t.me/s/ откроется только если сайт Telegram сейчас доступен.")));
        final EditText sources = field(TelegramProbe.sources(this));
        sources.setSingleLine(false);
        sources.setMinLines(2);
        sources.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                TelegramProbe.saveSources(SettingsActivity.this, s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        card.addView(sources, topGap());
        Button hunt = button(Tr.t("Найти резервный прокси"), Look.text, Look.chip);
        hunt.setOnClickListener(v -> {
            hunt.setEnabled(false);
            hunt.setText(Tr.t("Ищу живые…"));
            new Thread(() -> {
                java.util.ArrayList<TelegramProbe.Proxy> found;
                try {
                    found = TelegramProbe.hunt(this);
                } catch (Throwable t) {
                    found = new java.util.ArrayList<TelegramProbe.Proxy>();
                }
                final java.util.ArrayList<TelegramProbe.Proxy> top = found;
                runOnUiThread(() -> {
                    hunt.setEnabled(true);
                    hunt.setText(Tr.t("Найти резервный прокси"));
                    if (isFinishing()) {
                        return;
                    }
                    if (top.isEmpty()) {
                        Toast.makeText(this, Tr.t("Живых прокси в источниках не нашлось"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    String[] labels = new String[top.size()];
                    for (int i = 0; i < top.size(); i++) {
                        TelegramProbe.Proxy item = top.get(i);
                        labels[i] = TelegramProbe.mask(item) + " · " + item.pass + " " + Tr.t("мс");
                    }
                    new android.app.AlertDialog.Builder(this)
                            .setTitle(Tr.t("Резервные прокси"))
                            .setMessage(Tr.t("Публичные MTProto-прокси могут добавлять спонсорский канал и быстро устаревать."))
                            .setItems(labels, (dialog, which) -> {
                                TelegramProbe.Proxy item = top.get(which);
                                new android.app.AlertDialog.Builder(this)
                                        .setTitle(TelegramProbe.mask(item))
                                        .setPositiveButton(Tr.t("Применить в Telegram"), (d, w) ->
                                                TelegramProbe.openClient(this, item.uri))
                                        .setNeutralButton(Tr.t("Использовать для проверки"), (d, w) -> {
                                            proxy.setText(item.uri);
                                            TelegramProbe.saveRaw(this, item.uri);
                                            paintMask.run();
                                        })
                                        .setNegativeButton(Tr.t("Отмена"), null)
                                        .show();
                            })
                            .setNegativeButton(Tr.t("Закрыть"), null)
                            .show();
                });
            }, "s1p-tg-hunt").start();
        });
        card.addView(hunt, topGap());
        Button openTg = button(Tr.t("Открыть клиент"), Look.text, Look.chip);
        openTg.setOnClickListener(v -> TelegramProbe.openClient(this, ""));
        card.addView(openTg, topGap());
    }

    private LinearLayout sideCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Экран")));
        card.addView(title(Tr.t("Боковая панель"), 20, true));
        card.addView(body(Tr.t("Кнопка «Все» внизу умной боковой панели. По умолчанию её нет: модуль прячет её, пока тумблер не вернёт. Подписи у кнопок можно сделать мельче или чуть крупнее. Размер читается, когда панель раскладывается заново.")));
        addPreview(card, "side");
        boolean hide = !"0".equals(TargetStore.get(this, "side_all_hide", "1"));
        Switch toggle = new Switch(this);
        toggle.setChecked(hide);
        toggle.setText(Tr.t("Убрать кнопку «Все»"));
        toggle.setTextColor(titleColor);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        toggle.setPadding(0, dp(8), 0, 0);
        toggle.setOnCheckedChangeListener((button, checked) ->
                TargetStore.put(this, "side_all_hide", checked ? "1" : "0"));
        card.addView(toggle, topGap());
        choiceRow(card, Tr.t("Подписи"), "side_label_pct", "100",
                new String[] {"70", "80", "90", "100", "115"},
                new String[] {"70%", "80%", "90%", Tr.t("Как есть"), Tr.t("Крупнее")});
        return card;
    }

    private LinearLayout castCard() {
        LinearLayout card = card();
        card.addView(label(Tr.t("Экран")));
        card.addView(title(Tr.t("Трансляция экрана"), 20, true));
        card.addView(body(Tr.t("Если программа просит показать экран, системный запрос подтверждается сам: выбирается весь экран и нажимается «Начать». Так спрашивают Связь с Windows, AnyDesk и любые другие приложения с этим же диалогом. По умолчанию отключено. Без компьютера это проверяется видеозвонком в Telegram или WhatsApp: пункт «Поделиться экраном». Должен всплыть системный диалог, и модуль закроет его сам. Чужой диалог, не этот, модуль не нажимает.")));
        addPreview(card, "cast");
        card.addView(flagSwitch("cast_auto", Tr.t("Подтверждать самой")), topGap());
        return card;
    }

    private void remember(EditText edit, final String key) {
        edit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                TargetStore.put(SettingsActivity.this, key, s == null ? "" : s.toString());
                try {
                    PrefsBus.send(SettingsActivity.this);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** «Обновить» в диагностике ведёт к заголовку терминала, не к началу модуля. */
    private void scrollPageTo(View target) {
        if (scrollView == null || target == null) {
            return;
        }
        scrollView.post(() -> {
            int y = 0;
            View walk = target;
            while (walk != null && walk != scrollView) {
                y += walk.getTop();
                if (!(walk.getParent() instanceof View)) {
                    break;
                }
                walk = (View) walk.getParent();
            }
            int max = 0;
            if (scrollView.getChildCount() > 0) {
                max = Math.max(0, scrollView.getChildAt(0).getHeight() - scrollView.getHeight());
            }
            scrollView.smoothScrollTo(0, Math.max(0, Math.min(max, y - dp(8))));
        });
    }

    /** Кнопка «3 / 5 / 10» пишет то же число в соседнее поле. */
    private void mirrorNumber(ViewGroup box, String key, String value) {
        if (box == null || key == null) {
            return;
        }
        for (int i = 0; i < box.getChildCount(); i++) {
            View child = box.getChildAt(i);
            if (child instanceof EditText && key.equals(child.getTag())) {
                EditText edit = (EditText) child;
                String now = edit.getText() == null ? "" : edit.getText().toString();
                if (!value.equals(now)) {
                    edit.setText(value);
                }
            }
        }
    }

    private Switch flagSwitch(String key, String title) {
        boolean on = "1".equals(TargetStore.get(this, key, "0"));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(title + (on ? Tr.t(": включено") : Tr.t(": отключено")));
        toggle.setTextColor(titleColor);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        armUi(toggle);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(this, key, checked ? "1" : "0");
            PrefsBus.send(this);
            button.setText(title + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
        });
        return toggle;
    }

    private void applyDrawerIcon(boolean show) {
        try {
            getPackageManager().setComponentEnabledSetting(
                    new ComponentName(this, "ru.nickstokes215.settings1plus.MenuActivity"),
                    show ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
        } catch (Throwable ignored) {
        }
    }

    private String versionLine() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (name != null && name.length() > 0) {
                return Tr.t("Настройки 1+ · ") + name;
            }
        } catch (Throwable ignored) {
        }
        return Tr.t("Настройки 1+");
    }

    /** Пакет, версии, targetSdk и UID. Тап копирует одну строку. */
    private String techLine() {
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            int target = getApplicationInfo().targetSdkVersion;
            int uid = android.os.Process.myUid();
            long code = info.getLongVersionCode();
            String name = info.versionName == null ? "?" : info.versionName;
            return getPackageName() + "\n" + name + " / " + code + "   target " + target + "   uid " + uid;
        } catch (Throwable t) {
            return getPackageName();
        }
    }

    // Подвал: «Ссылка: GitHub», слово GitHub ведёт в репозиторий, сырой адрес не пишется.
    private SpannableString repoLine() {
        String label = "Ссылка: GitHub";
        SpannableString span = new SpannableString(label);
        int start = label.indexOf("GitHub");
        int end = start + "GitHub".length();
        span.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/nickstokes215/oneplus-settings-plus")));
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void updateDrawState(android.text.TextPaint paint) {
                paint.setColor(Look.accent);
                paint.setUnderlineText(true);
            }
        }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new ForegroundColorSpan(Look.accent), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return span;
    }

    private LinearLayout.LayoutParams topGap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private LinearLayout.LayoutParams cardGap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        return lp;
    }

    private int dp(int value) {
        return Screen.dp(this, value);
    }
}
