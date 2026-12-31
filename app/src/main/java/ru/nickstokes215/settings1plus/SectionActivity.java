package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Отдельный слой одного раздела: не общая простыня главной. */
public class SectionActivity extends Activity {

    private String section = "";
    private final ArrayList<String> rows = new ArrayList<>();
    private LinearLayout list;
    private ScrollView scrollView;
    private Button method1;
    private Button method2;
    private int dragFrom = -1;
    private int dragSlot = -1;
    private View dragRow;
    private float grabOffset;
    private float lastRawY;
    private int scrollAtStart;
    private int[] restTop = new int[0];
    private int[] restHeight = new int[0];
    private boolean dragMoved;
    /** Только что созданная строка. После одного касания подсветка гаснет. */
    private int freshAt = -1;
    private View freshBox;
    private Drawable freshWas;
    private Button freshOff;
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
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        section = getIntent().getStringExtra("section");
        boolean folder = HomeOrder.isFolder(section);
        if (!SectionMap.has(section) && !folder) {
            finish();
            return;
        }
        rows.clear();
        rows.addAll(SectionMap.parseLayout(section, TargetStore.get(this, SectionMap.layoutKey(section), "")));

        Look.apply(this);
        ScrollView scroll = new ScrollView(this);
        scrollView = scroll;
        scroll.setFillViewport(true);
        scroll.setSaveEnabled(false);
        scroll.setBackgroundColor(Look.bg);
        scroll.setFocusable(true);
        scroll.setFocusableInTouchMode(true);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        root.addView(title(folder ? UserFolders.titleOf(this, section) : SectionMap.screenTitle(section), 26));
        String leadText;
        if (folder) {
            leadText = Tr.t("На экране раздела будет только то, что добавлено здесь: имя, подзаголовок и текст отступа. Служебных подписей там нет.");
        } else if ("notify".equals(section)) {
            leadText = Tr.t("Экран уведомлений. Подзаголовок здесь не задаётся. Тяни за ⋮⋮. Золотая строка — граница карточки. Серая — живой список приложений. «Оповещения приложений» прячет Swiggy и Zomato на экране живых оповещений, отдельной кнопки там нет. У «Другие настройки уведомлений» есть «Состав экрана».");
        } else if (SectionMap.plain(section)) {
            leadText = Tr.t("Пункты этого экрана можно скрыть по одному. Подзаголовки не задаются и не создаются.");
        } else if ("developer".equals(section)) {
            leadText = Tr.t("Карта «Возможности разработчика» сейчас выключена. Oxygen роняет этот экран, как только модуль читает его список. Тумблеры журнала Wi-Fi, сглаживания, тёмной подмены и герц остаются в карточке модуля и список не трогают.");
        } else if ("wallpaper".equals(section) || "wall_aod".equals(section)) {
            leadText = Tr.t("Страница обоев — карусель и сетка, не обычный список. Скрыть и переименовать получится только у подписи, чей текст совпал с пунктом. Галерею, палитру и выбор шрифта этот слой не двигает. Чтобы подписи вообще слушались, в LSPosed отметь com.oplus.wallpapers и com.oplus.aod. Уже стоящий модуль новые галочки сам не ставит. У строки «Всегда включенный дисплей» есть «Состав экрана».");
        } else {
            leadText = Tr.t("Персонализация этого раздела. Тяни за ⋮⋮. Золотая строка без имени — граница карточки. Отступ с полем — название карточки и размер шрифта. Серая строка — живой блок, его состав не меняем. Пустой подзаголовок не затирает системный текст. Где статус живой, поля подзаголовка нет.");
        }
        TextView lead = body(leadText);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);
        if ("notify".equals(section) || "ntf_more".equals(section)) {
            root.addView(methodCard());
        }
        if ("system".equals(section)) {
            root.addView(updateHideCard());
        }

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);

        if (folder || !SectionMap.plain(section)) {
            Button gap = button(Tr.t("Отступ"), Look.onAccent, Look.accent);
            gap.setOnClickListener(v -> insert(HomeOrder.GAP));
            actions.addView(gap, topGap());
            Button sep = button(Tr.t("Разделитель"), Look.text, Look.chip);
            sep.setOnClickListener(v -> insert(SectionMap.sepToken("")));
            actions.addView(sep, topGap());
            Button app = button(Tr.t("Свой пункт"), Look.onAccent, Look.accent);
            app.setOnClickListener(v -> {
                Intent intent = new Intent(this, AddEntryActivity.class);
                intent.putExtra("section", section);
                startActivity(intent);
            });
            actions.addView(app, topGap());
        }

        if (!folder) {
            Button mesh = button(Tr.t("Сетка как на экране"), Look.accent, Look.card);
            mesh.setOnClickListener(v -> {
                rows.clear();
                rows.addAll(SectionMap.defaultLayout(section));
                saveLayout();
                paint();
                Toast.makeText(this, Tr.t("Границы карточек снова как на экране"), Toast.LENGTH_SHORT).show();
            });
            actions.addView(mesh, topGap());
        }

        Button restart = button(Tr.t("Перезапуск Настроек"), Look.onAccent, Look.accent);
        restart.setOnClickListener(v -> restartSettings());
        actions.addView(restart, topGap());
        TextView restartHint = body(Tr.t("От root. Гасит Настройки, беспроводные настройки и менеджер уведомлений. Процесс телефона не трогает, связь из-за этой кнопки не пропадает. Менеджер нужен, чтобы скрытие и имена на экране уведомлений перечитались."));
        restartHint.setTextColor(Look.muted);
        restartHint.setPadding(0, dp(8), 0, dp(12));
        actions.addView(restartHint);

        if (Screen.twoColumns(this)) {
            LinearLayout columns = new LinearLayout(this);
            columns.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
            columns.addView(list, listLp);
            LinearLayout.LayoutParams sideLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f);
            sideLp.leftMargin = dp(20);
            columns.addView(actions, sideLp);
            root.addView(columns);
        } else {
            root.addView(list);
            root.addView(actions);
        }

        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Look.bg);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Screen.apply(this, scroll);
        setContentView(frame);
        paint();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!SectionMap.has(section) && !HomeOrder.isFolder(section)) {
            return;
        }
        ArrayList<String> before = new ArrayList<>(rows);
        rows.clear();
        rows.addAll(SectionMap.parseLayout(section, TargetStore.get(this, SectionMap.layoutKey(section), "")));
        if (!before.isEmpty() && freshAt < 0) {
            for (int i = 0; i < rows.size(); i++) {
                if (!before.contains(rows.get(i))) {
                    freshAt = i;
                    break;
                }
            }
        }
        paint();
    }

    private void paint() {
        if (list == null) {
            return;
        }
        int y = scrollView == null ? 0 : scrollView.getScrollY();
        View focus = getCurrentFocus();
        if (focus != null) {
            focus.clearFocus();
        }
        list.removeAllViews();
        View born = null;
        for (int i = 0; i < rows.size(); i++) {
            LinearLayout made = row(rows.get(i), i);
            list.addView(made);
            if (i == freshAt) {
                born = made;
                dressFresh(made);
            }
        }
        keepPlace(scrollView, y, born);
    }

    /** Не улетает в начало. Новый пункт, если он есть, остаётся в кадре. */
    private void keepPlace(ScrollView scroll, int y, View show) {
        if (scroll == null) {
            return;
        }
        scroll.post(() -> scroll.post(() -> {
            View content = scroll.getChildCount() == 0 ? null : scroll.getChildAt(0);
            int max = 0;
            if (content != null) {
                max = Math.max(0, content.getHeight() - scroll.getHeight());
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
                if (top < target || bottom > target + scroll.getHeight()) {
                    target = Math.max(0, Math.min(top - dp(8), max));
                }
            }
            scroll.scrollTo(0, target);
        }));
    }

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

    private LinearLayout row(String token, int index) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(16));
        box.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        box.setLayoutParams(lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        head.addView(dragHandle(box));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        head.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(head);

        if (SectionMap.isDyn(token)) {
            GradientDrawable mark = new GradientDrawable();
            mark.setColor(Look.card);
            mark.setCornerRadius(dp(16));
            mark.setStroke(dp(1), Look.stroke);
            box.setBackground(mark);
            col.addView(label(Tr.t("Динамический элемент")));
            TextView hint = body(SectionMap.dynText(token));
            hint.setTextColor(Look.muted);
            col.addView(hint);
            return box;
        } else if (SectionMap.isCap(token)) {
            GradientDrawable mark = new GradientDrawable();
            mark.setColor(Look.mark);
            mark.setCornerRadius(dp(16));
            mark.setStroke(dp(1), Look.accent);
            box.setBackground(mark);
            String id = SectionMap.capId(token);
            box.addView(label("ntf_place".equals(id) ? Tr.t("Блок из трёх карточек") : Tr.t("Отступ")));
            String original = SectionMap.capDefaultTitle(id);
            String custom = TargetStore.get(this, SectionMap.titleKey(section, id), "");
            box.addView(nameField(id, custom.length() == 0 ? original : custom, original));
            box.addView(sizeLine(storedSize(id), size -> {
                TargetStore.put(SectionActivity.this, SectionMap.sizeKey(section, id), String.valueOf(size));
                markCustom();
            }));
            TextView hint = body(SectionMap.capNote(id));
            hint.setTextColor(Look.muted);
            hint.setPadding(0, dp(6), 0, 0);
            box.addView(hint);
            if ("1".equals(TargetStore.get(this, SectionMap.hideKey(section, id), ""))) {
                box.setAlpha(0.45f);
            }
        } else if (SectionMap.isBrk(token)) {
            GradientDrawable mark = new GradientDrawable();
            mark.setColor(Look.mark);
            mark.setCornerRadius(dp(16));
            mark.setStroke(dp(1), Look.accent);
            box.setBackground(mark);
            box.addView(label(Tr.t("Отступ. Здесь на телефоне кончается карточка")));
            TextView hint = body(Tr.t("Пункты выше и ниже живут в разных серых карточках. Убрать границу — склеить их, когда слой уже включён."));
            hint.setTextColor(Look.muted);
            box.addView(hint);
        } else if (HomeOrder.isGap(token)) {
            markAdded(box);
            box.addView(label(Tr.t("Отступ, новая карточка")));
            box.addView(gapField(token, index));
            box.addView(sizeLine(HomeOrder.gapSize(token), size -> {
                if (index < 0 || index >= rows.size() || !HomeOrder.isGap(rows.get(index))) {
                    return;
                }
                rows.set(index, HomeOrder.gapToken(HomeOrder.gapTitle(rows.get(index)), size));
                saveLayout();
            }));
        } else if (SectionMap.isSep(token)) {
            markAdded(box);
            box.addView(label(Tr.t("Разделитель внутри карточки")));
            box.addView(sepField(token, index));
        } else if (HomeOrder.isUser(token)) {
            markAdded(box);
            UserApps app = UserApps.find(UserApps.parse(TargetStore.get(this, SectionMap.appsKey(section), "")), token);
            box.addView(label(userKind(app)));
            String original = app == null ? token : app.title;
            String custom = TargetStore.get(this, SectionMap.titleKey(section, token), "");
            box.addView(nameField(token, custom.length() == 0 ? original : custom, original));
            if (app != null && app.pkg.length() > 0) {
                TextView pkg = body(userTarget(app));
                pkg.setTextColor(Look.muted);
                box.addView(pkg);
            }
            String summary = TargetStore.get(this, SectionMap.summaryKey(section, token), "");
            box.addView(summaryField(token, summary));
        } else {
            SectionMap.Item item = SectionMap.item(section, token);
            String kind = item == null ? "row" : item.kind;
            String original = item == null ? token : item.title;
            box.addView(label(kindLabel(kind)));
            String extra = SectionMap.note(token);
            if (extra.length() > 0) {
                TextView note = body(extra);
                note.setTextColor(0xFF7EB6FF);
                note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                note.setPadding(dp(8), dp(4), dp(8), dp(6));
                GradientDrawable chip = new GradientDrawable();
                chip.setColor(0x223DA5FF);
                chip.setCornerRadius(dp(8));
                note.setBackground(chip);
                box.addView(note);
            }
            String custom = TargetStore.get(this, SectionMap.titleKey(section, token), "");
            if (SectionMap.lockedName(token)) {
                if (custom.length() > 0) {
                    TargetStore.clear(this, SectionMap.titleKey(section, token));
                }
                String shown = "ntfm_bubble".equals(token) ? NotifyPatch.BUBBLE_TITLE : original;
                TextView fixed = body(shown);
                fixed.setTextColor(Look.text);
                fixed.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                box.addView(fixed);
                String lockNote = "ntfm_bubble".equals(token)
                        ? Tr.t("На телефоне было «Bubble-уведомления». Имя заменяется само, поле закрыто.")
                        : Tr.t("Имя системное. Здесь его не меняем.");
                TextView lockedNote = body(lockNote);
                lockedNote.setTextColor(Look.muted);
                lockedNote.setPadding(0, dp(6), 0, 0);
                box.addView(lockedNote);
            } else {
            String forced = SectionMap.forcedTitle(token);
            String baseline = forced.length() > 0 ? forced : original;
            String shown = custom.length() == 0 ? baseline : custom;
            box.addView(nameField(token, shown, baseline));
            if ("header".equals(kind)) {
                box.addView(sizeLine(storedSize(token), size -> {
                    TargetStore.put(SectionActivity.this, SectionMap.sizeKey(section, token), String.valueOf(size));
                    markCustom();
                }));
            } else if (SectionMap.bare(token)) {
                // Подзаголовок в уведомлениях не задаётся и не объясняется.
            } else if (SectionMap.noSubtitle(token)) {
                String lockedText;
                if ("bt_name".equals(token)) {
                    lockedText = Tr.t("Подзаголовок системный: имя устройства задают сами Настройки.");
                } else if (SectionMap.isPlainToggle(token)) {
                    lockedText = Tr.t("Это переключатель. Подзаголовок здесь не показываем.");
                } else if (SectionMap.isFixedRow(token)) {
                    lockedText = Tr.t("Подзаголовок у этого пункта не задаётся.");
                } else {
                    lockedText = Tr.t("Здесь живой статус. Его не заменяем, чтобы было видно реальное состояние.");
                }
                TextView locked = body(lockedText);
                locked.setTextColor(Look.muted);
                locked.setPadding(0, dp(6), 0, 0);
                box.addView(locked);
            } else {
                String summary = TargetStore.get(this, SectionMap.summaryKey(section, token), "");
                box.addView(summaryField(token, summary));
            }
            }
            if ("1".equals(TargetStore.get(this, SectionMap.hideKey(section, token), ""))) {
                box.setAlpha(0.45f);
            }
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        if (SectionMap.isCap(token)) {
            String id = SectionMap.capId(token);
            SectionMap.Item capItem = SectionMap.item(section, id);
            if (capItem != null && "header".equals(capItem.kind)) {
                addCanon(actions, id);
            }
        } else if (HomeOrder.isGap(token) || SectionMap.isSep(token) || SectionMap.isBrk(token) || HomeOrder.isUser(token)) {
            Button remove = tiny(Tr.t("Убрать"));
            remove.setMinWidth(dp(112));
            remove.setOnClickListener(v -> removeAt(index));
            actions.addView(remove);
        } else {
            addCanon(actions, token);
        }
        if (actions.getChildCount() > 0) {
            LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            actionsLp.topMargin = dp(8);
            box.addView(actions, actionsLp);
        }
        if ("ntf_other".equals(token) || "bat_level".equals(token) || "bat_save".equals(token) || "wall_aod".equals(token)) {
            Button door = button(Tr.t("Состав экрана"), Look.onAccent, Look.accent);
            door.setOnClickListener(v -> {
                Intent intent = new Intent(this, SectionActivity.class);
                String next = "ntf_more";
                if ("bat_level".equals(token)) {
                    next = "bat_level";
                } else if ("bat_save".equals(token)) {
                    next = "bat_save";
                } else if ("wall_aod".equals(token)) {
                    next = "wall_aod";
                }
                intent.putExtra("section", next);
                startActivity(intent);
            });
            box.addView(door, topGap());
        }
        return box;
    }

    private String userKind(UserApps app) {
        if (app != null && UserApps.isCmd(app.pkg)) {
            return Tr.t("Команда root");
        }
        if (app != null && UserApps.isGray(app.pkg)) {
            return Tr.t("Серый пункт");
        }
        if (app != null && UserApps.isLink(app.pkg)) {
            return Tr.t("Своя ссылка");
        }
        return Tr.t("Своё приложение");
    }

    private String userTarget(UserApps app) {
        if (UserApps.isCmd(app.pkg)) {
            return UserApps.commandOf(app.pkg);
        }
        if (UserApps.isGray(app.pkg)) {
            return Tr.t("Не нажимается. На телефоне строка серая.");
        }
        if (UserApps.isLink(app.pkg)) {
            return app.pkg;
        }
        return app.pkg;
    }

    /** Прячет только карточку обновления системы, если стоит чужой модуль. */
    private LinearLayout updateHideCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        card.addView(label(Tr.t("Обновления")));
        TextView note = body(Tr.t("Пункт «Обновление программного обеспечения» стоит отдельной карточкой, без подписи. Если модуль отключения обновлений установлен, отметь это: строка спрячется. Остальной раздел не трогается."));
        note.setTextColor(Look.muted);
        card.addView(note);
        String key = SectionMap.hideKey(section, "sys_update");
        boolean on = "1".equals(TargetStore.get(this, key, ""));
        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setText(on ? Tr.t("Модуль отключения установлен") : Tr.t("Модуль отключения не отмечен"));
        toggle.setTextColor(Look.text);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        toggle.setPadding(0, dp(10), 0, 0);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            if (checked) {
                TargetStore.put(this, key, "1");
            } else {
                TargetStore.clear(this, key);
            }
            button.setText(checked ? Tr.t("Модуль отключения установлен") : Tr.t("Модуль отключения не отмечен"));
            markCustom();
            paint();
        });
        card.addView(toggle);
        return card;
    }

    /** Свой отступ, разделитель и своё приложение. Золото, не серый системный пункт. */
    private void markAdded(LinearLayout box) {
        GradientDrawable mark = new GradientDrawable();
        mark.setColor(Look.mark);
        mark.setCornerRadius(dp(16));
        mark.setStroke(dp(2), Look.accent);
        box.setBackground(mark);
    }

    private int storedSize(String id) {
        String raw = TargetStore.get(this, SectionMap.sizeKey(section, id), "");
        if (raw.length() == 0) {
            return HomeOrder.TEXT_DEFAULT;
        }
        return HomeOrder.clampSize(raw);
    }

    private LinearLayout sizeLine(int initial, final SizePick pick) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(8), 0, 0);
        TextView caption = body(Tr.t("Шрифт названия"));
        caption.setTextColor(Look.muted);
        line.addView(caption, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final int[] size = new int[] {HomeOrder.clampSize(initial)};
        final TextView value = body(String.valueOf(size[0]));
        value.setTextColor(Look.text);
        value.setGravity(Gravity.CENTER);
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

    private EditText nameField(String id, String value, String original) {
        EditText edit = field(value, Tr.t("Имя"));
        edit.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s == null ? "" : s.toString().trim();
                if (text.length() == 0 || text.equals(original)) {
                    TargetStore.clear(SectionActivity.this, SectionMap.titleKey(section, id));
                } else {
                    TargetStore.put(SectionActivity.this, SectionMap.titleKey(section, id), text);
                }
                markCustom();
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        return edit;
    }

    private EditText summaryField(String id, String value) {
        String hint = SectionMap.summaryHint(id);
        EditText edit = field(value, hint.length() == 0 ? Tr.t("Подзаголовок") : hint);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        edit.setLayoutParams(lp);
        edit.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s == null ? "" : s.toString().trim();
                if (text.length() == 0) {
                    TargetStore.clear(SectionActivity.this, SectionMap.summaryKey(section, id));
                } else {
                    TargetStore.put(SectionActivity.this, SectionMap.summaryKey(section, id), text);
                }
                markCustom();
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        return edit;
    }

    private EditText gapField(String token, int index) {
        EditText edit = field(HomeOrder.gapTitle(token), Tr.t("Подпись карточки"));
        edit.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (index < 0 || index >= rows.size() || !HomeOrder.isGap(rows.get(index))) {
                    return;
                }
                rows.set(index, HomeOrder.gapToken(s == null ? "" : s.toString(), HomeOrder.gapSize(rows.get(index))));
                saveLayout();
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        return edit;
    }

    private EditText sepField(String token, int index) {
        EditText edit = field(SectionMap.sepTitle(token), Tr.t("Текст разделителя"));
        edit.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (index < 0 || index >= rows.size() || !SectionMap.isSep(rows.get(index))) {
                    return;
                }
                rows.set(index, SectionMap.sepToken(s == null ? "" : s.toString()));
                saveLayout();
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        return edit;
    }

    private void insert(String token) {
        int at = rows.size();
        for (int i = rows.size() - 1; i >= 0; i--) {
            String id = rows.get(i);
            if (!HomeOrder.isGap(id) && !SectionMap.isSep(id) && !SectionMap.isBrk(id)
                    && !SectionMap.isCap(id) && !SectionMap.isDyn(id)) {
                at = i;
                break;
            }
        }
        if (at < 0) {
            at = 0;
        }
        rows.add(at, token);
        freshAt = at;
        saveLayout();
        paint();
        Toast.makeText(this, Tr.t("Добавлено в этот раздел"), Toast.LENGTH_SHORT).show();
    }

    private void move(int from, int to) {
        if (from < 0 || from >= rows.size() || to < 0 || to >= rows.size()) {
            return;
        }
        String token = rows.remove(from);
        rows.add(to, token);
        freshAt = shifted(from, to);
        saveLayout();
        paint();
    }

    private void removeAt(int index) {
        if (index < 0 || index >= rows.size()) {
            return;
        }
        String token = rows.remove(index);
        if (index == freshAt) {
            freshAt = -1;
        } else if (freshAt > index) {
            freshAt--;
        }
        if (HomeOrder.isUser(token)) {
            ArrayList<UserApps> apps = UserApps.parse(TargetStore.get(this, SectionMap.appsKey(section), ""));
            ArrayList<UserApps> left = new ArrayList<>();
            for (int i = 0; i < apps.size(); i++) {
                if (!apps.get(i).id.equals(token)) {
                    left.add(apps.get(i));
                }
            }
            TargetStore.put(this, SectionMap.appsKey(section), UserApps.join(left));
        }
        saveLayout();
        paint();
    }

    private String kindLabel(String kind) {
        if ("header".equals(kind)) {
            return Tr.t("Отступ");
        }
        if ("block".equals(kind)) {
            return Tr.t("Системный блок. Состав живой, подпись можно сменить");
        }
        return Tr.t("Пункт");
    }

    /** Сначала «Сброс», потом «Скрыть». Ширина одна, места не меняются. */
    private void addCanon(LinearLayout actions, String id) {
        Button reset = tiny(Tr.t("Сброс"));
        reset.setMinWidth(dp(112));
        reset.setOnClickListener(v -> resetText(id));
        actions.addView(reset);
        boolean hidden = "1".equals(TargetStore.get(this, SectionMap.hideKey(section, id), ""));
        Button hide = tiny(hidden ? Tr.t("Показать") : Tr.t("Скрыть"));
        hide.setMinWidth(dp(112));
        hide.setOnClickListener(v -> {
            boolean now = "1".equals(TargetStore.get(this, SectionMap.hideKey(section, id), ""));
            if (now) {
                TargetStore.clear(this, SectionMap.hideKey(section, id));
            } else {
                TargetStore.put(this, SectionMap.hideKey(section, id), "1");
            }
            markCustom();
            paint();
        });
        LinearLayout.LayoutParams hideLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hideLp.leftMargin = dp(8);
        actions.addView(hide, hideLp);
    }

    private void saveLayout() {
        TargetStore.put(this, SectionMap.layoutKey(section), SectionMap.join(rows));
        markCustom();
    }

    private void resetText(String id) {
        TargetStore.clear(this, SectionMap.titleKey(section, id));
        TargetStore.clear(this, SectionMap.summaryKey(section, id));
        TargetStore.clear(this, SectionMap.sizeKey(section, id));
        markCustom();
        paint();
    }

    private void markCustom() {
        TargetStore.put(this, SectionMap.customKey(section), "1");
    }

    private TextView label(String text) {
        TextView view = body(text);
        view.setTextColor(Look.muted);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setPadding(0, 0, 0, dp(6));
        return view;
    }

    private TextView title(String text, int sp) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(Look.text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return view;
    }

    private TextView body(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(Look.body);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        return view;
    }

    private EditText field(String value, String hint) {
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setSaveEnabled(false);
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

    private Button button(String text, int textColor, int fill) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(textColor);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        button.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), Look.stroke);
        button.setBackground(bg);
        return button;
    }

    private Button tiny(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(Look.text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        button.setMinWidth(dp(72));
        button.setMinimumHeight(dp(36));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.chip);
        bg.setCornerRadius(dp(18));
        button.setBackground(bg);
        return button;
    }

    private LinearLayout.LayoutParams topGap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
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
        handle.setPadding(dp(4), dp(4), dp(8), dp(4));
        handle.setTag(row);
        handle.setOnTouchListener(this::onDragTouch);
        return handle;
    }

    private boolean onDragTouch(View handle, android.view.MotionEvent event) {
        try {
            Object tagged = handle.getTag();
            if (!(tagged instanceof View) || list == null) {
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
            return true;
        }
    }

    private void beginDrag(View row, float rawY) {
        dragRow = row;
        dragFrom = list.indexOfChild(row);
        dragSlot = dragFrom;
        dragMoved = false;
        lastRawY = rawY;
        int[] at = new int[2];
        row.getLocationOnScreen(at);
        grabOffset = rawY - at[1];
        scrollAtStart = scrollView == null ? 0 : scrollView.getScrollY();
        int count = list.getChildCount();
        restTop = new int[count];
        restHeight = new int[count];
        for (int i = 0; i < count; i++) {
            View child = list.getChildAt(i);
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
        dragSlot = target;
        dragMoved = true;
        int span = dragRow.getHeight();
        ViewGroup.LayoutParams raw = dragRow.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) raw;
            span += margins.topMargin + margins.bottomMargin;
        }
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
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
    }

    private void finishDrag() {
        if (scrollView != null) {
            scrollView.removeCallbacks(dragScroller);
        }
        int from = dragFrom;
        int to = dragSlot;
        boolean moved = dragMoved && from >= 0 && to >= 0 && from != to;
        dragRow = null;
        dragFrom = -1;
        dragSlot = -1;
        dragMoved = false;
        if (list != null) {
            for (int i = 0; i < list.getChildCount(); i++) {
                View child = list.getChildAt(i);
                child.animate().cancel();
                child.setTranslationY(0f);
                child.setTranslationZ(0f);
                child.setAlpha(1f);
            }
        }
        if (!moved || from >= rows.size()) {
            return;
        }
        if (to > rows.size()) {
            to = rows.size();
        }
        String token = rows.remove(from);
        rows.add(to, token);
        freshAt = shifted(from, to);
        saveLayout();
        paint();
    }

    /** Куда переехала жёлтая строка, если список подвинули. */
    private int shifted(int from, int to) {
        if (freshAt < 0) {
            return -1;
        }
        if (freshAt == from) {
            return to;
        }
        if (freshAt > from && freshAt <= to) {
            return freshAt - 1;
        }
        if (freshAt < from && freshAt >= to) {
            return freshAt + 1;
        }
        return freshAt;
    }

    private LinearLayout methodCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        card.addView(label(Tr.t("Режим работы")));
        TextView note = body(Tr.t("Оба метода ничего не прячут сами. Прячет кнопка «Скрыть» у пункта. Метод 1 узнаёт экран уведомлений: так скрытие сработало после перезапуска менеджера уведомлений. Метод 2 прячет те же строки по самому тексту, если экран не узнался. По умолчанию метод 1."));
        note.setTextColor(Look.muted);
        card.addView(note);
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setPadding(0, dp(10), 0, 0);
        method1 = button(Tr.t("Метод 1"), Look.text, Look.chip);
        method2 = button(Tr.t("Метод 2"), Look.text, Look.chip);
        method1.setOnClickListener(v -> saveMode(false));
        method2.setOnClickListener(v -> saveMode(true));
        line.addView(method1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        second.leftMargin = dp(8);
        line.addView(method2, second);
        card.addView(line);
        paintMode();
        return card;
    }

    private void saveMode(boolean second) {
        if (second) {
            TargetStore.put(this, "notify_hide_mode", "2");
        } else {
            TargetStore.clear(this, "notify_hide_mode");
        }
        paintMode();
    }

    private void paintMode() {
        boolean second = "2".equals(TargetStore.get(this, "notify_hide_mode", ""));
        styleMode(method1, !second);
        styleMode(method2, second);
    }

    private void styleMode(Button button, boolean on) {
        if (button == null) {
            return;
        }
        button.setTextColor(on ? Look.bg : Look.text);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(on ? Look.accent : Look.chip);
        bg.setCornerRadius(dp(24));
        button.setBackground(bg);
    }

    private void restartSettings() {
        Toast.makeText(this, Tr.t("Перезапуск Настроек от root…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String error = execRoot(
                    "am force-stop com.android.settings || true\n"
                    + "am force-stop com.oplus.wirelesssettings || true\n"
                    + "am force-stop com.oplus.notificationmanager || true\n");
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
                    details.append(bin).append(Tr.t(": таймаут\n"));
                    continue;
                }
                if (process.exitValue() == 0) {
                    return null;
                }
                details.append(bin).append(Tr.t(" код ")).append(process.exitValue()).append('\n');
            } catch (Throwable t) {
                details.append(bin).append(Tr.t(": нет\n"));
            }
        }
        return Tr.t("Root не дан. Разреши «Настройки 1+» в KernelSU.\n") + details;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
