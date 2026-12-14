package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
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
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Отдельный слой одного раздела: не общая простыня главной. */
public class SectionActivity extends Activity {

    private String section = "";
    private final ArrayList<String> rows = new ArrayList<>();
    private LinearLayout list;
    private ScrollView scrollView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        section = getIntent().getStringExtra("section");
        if (!SectionMap.has(section)) {
            finish();
            return;
        }
        rows.clear();
        rows.addAll(SectionMap.parseLayout(section, TargetStore.get(this, SectionMap.layoutKey(section), "")));

        ScrollView scroll = new ScrollView(this);
        scrollView = scroll;
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF101114);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        root.addView(title(SectionMap.screenTitle(section), 26));
        TextView lead = body("Персонализация. Это отдельный слой раздела, не главная. Золотой отступ — граница карточки, как на телефоне. Тонкая линия между пунктами одной карточки рисуется системой. Кнопка «Отступ» начинает новую карточку, «Разделитель» вставляет свою строку внутрь. Пустой подзаголовок оставляет системный.");
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        Button gap = button("Отступ", 0xFF101114, 0xFFE7C36A);
        gap.setOnClickListener(v -> insert(HomeOrder.GAP));
        root.addView(gap, topGap());
        Button sep = button("Разделитель", 0xFFE6E6E6, 0xFF2A2D33);
        sep.setOnClickListener(v -> insert(SectionMap.sepToken("")));
        root.addView(sep, topGap());
        Button app = button("Своё приложение", 0xFF101114, 0xFF8ED45A);
        app.setOnClickListener(v -> {
            Intent intent = new Intent(this, AddEntryActivity.class);
            intent.putExtra("section", section);
            startActivity(intent);
        });
        root.addView(app, topGap());

        Button mesh = button("Сетка как на экране", 0xFFE7C36A, 0xFF1C1E22);
        mesh.setOnClickListener(v -> {
            rows.clear();
            rows.addAll(SectionMap.defaultLayout(section));
            saveLayout();
            paint();
            Toast.makeText(this, "Границы карточек снова как на экране", Toast.LENGTH_SHORT).show();
        });
        root.addView(mesh, topGap());

        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(0xFF101114);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Screen.apply(this, scroll);
        setContentView(frame);
        paint();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!SectionMap.has(section)) {
            return;
        }
        rows.clear();
        rows.addAll(SectionMap.parseLayout(section, TargetStore.get(this, SectionMap.layoutKey(section), "")));
        paint();
    }

    private void paint() {
        if (list == null) {
            return;
        }
        int y = scrollView == null ? 0 : scrollView.getScrollY();
        list.removeAllViews();
        for (int i = 0; i < rows.size(); i++) {
            list.addView(row(rows.get(i), i));
        }
        if (scrollView != null) {
            scrollView.post(() -> scrollView.scrollTo(0, y));
        }
    }

    private LinearLayout row(String token, int index) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1A1D22);
        bg.setCornerRadius(dp(16));
        box.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        box.setLayoutParams(lp);

        if (SectionMap.isBrk(token)) {
            GradientDrawable mark = new GradientDrawable();
            mark.setColor(0xFF2C261C);
            mark.setCornerRadius(dp(16));
            mark.setStroke(dp(1), 0xFFE7C36A);
            box.setBackground(mark);
            box.addView(label("Отступ. Здесь на телефоне кончается карточка"));
            TextView hint = body("Пункты выше и ниже живут в разных серых карточках. Убрать границу — склеить их, когда слой уже включён.");
            hint.setTextColor(0xFF8E96A3);
            box.addView(hint);
        } else if (HomeOrder.isGap(token)) {
            box.addView(label("Отступ, новая карточка"));
            box.addView(gapField(token, index));
        } else if (SectionMap.isSep(token)) {
            box.addView(label("Разделитель внутри карточки"));
            box.addView(sepField(token, index));
        } else if (HomeOrder.isUser(token)) {
            UserApps app = UserApps.find(UserApps.parse(TargetStore.get(this, SectionMap.appsKey(section), "")), token);
            box.addView(label("Своё приложение"));
            box.addView(title(app == null ? token : app.title, 18));
            if (app != null && app.pkg.length() > 0) {
                TextView pkg = body(app.pkg);
                pkg.setTextColor(0xFF8E96A3);
                box.addView(pkg);
            }
        } else {
            SectionMap.Item item = SectionMap.item(section, token);
            String kind = item == null ? "row" : item.kind;
            String original = item == null ? token : item.title;
            box.addView(label(kindLabel(kind)));
            String extra = SectionMap.note(token);
            if (extra.length() > 0) {
                TextView note = body(extra);
                note.setTextColor(0xFF8E96A3);
                note.setPadding(0, 0, 0, dp(6));
                box.addView(note);
            }
            String custom = TargetStore.get(this, SectionMap.titleKey(section, token), "");
            box.addView(nameField(token, custom.length() == 0 ? original : custom, original));
            String summary = TargetStore.get(this, SectionMap.summaryKey(section, token), "");
            box.addView(summaryField(token, summary));
            if ("1".equals(TargetStore.get(this, SectionMap.hideKey(section, token), ""))) {
                box.setAlpha(0.45f);
            }
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button up = tiny("Выше");
        up.setOnClickListener(v -> move(index, index - 1));
        Button down = tiny("Ниже");
        down.setOnClickListener(v -> move(index, index + 1));
        actions.addView(up);
        LinearLayout.LayoutParams downLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        downLp.leftMargin = dp(8);
        actions.addView(down, downLp);
        if (HomeOrder.isGap(token) || SectionMap.isSep(token) || SectionMap.isBrk(token) || HomeOrder.isUser(token)) {
            Button remove = tiny("Убрать");
            remove.setOnClickListener(v -> removeAt(index));
            LinearLayout.LayoutParams removeLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            removeLp.leftMargin = dp(8);
            actions.addView(remove, removeLp);
        } else {
            boolean hidden = "1".equals(TargetStore.get(this, SectionMap.hideKey(section, token), ""));
            Button hide = tiny(hidden ? "Показать" : "Скрыть");
            hide.setOnClickListener(v -> {
                boolean now = "1".equals(TargetStore.get(this, SectionMap.hideKey(section, token), ""));
                if (now) {
                    TargetStore.clear(this, SectionMap.hideKey(section, token));
                } else {
                    TargetStore.put(this, SectionMap.hideKey(section, token), "1");
                }
                markCustom();
                paint();
            });
            LinearLayout.LayoutParams hideLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hideLp.leftMargin = dp(8);
            actions.addView(hide, hideLp);
        }
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(8);
        box.addView(actions, actionsLp);
        return box;
    }

    private EditText nameField(String id, String value, String original) {
        EditText edit = field(value, "Имя");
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
        EditText edit = field(value, hint.length() == 0 ? "Подзаголовок" : hint);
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
        EditText edit = field(HomeOrder.gapTitle(token), "Подпись карточки");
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
        EditText edit = field(SectionMap.sepTitle(token), "Текст разделителя");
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
            if (!HomeOrder.isGap(id) && !SectionMap.isSep(id) && !SectionMap.isBrk(id)) {
                at = i;
                break;
            }
        }
        if (at < 0) {
            at = 0;
        }
        rows.add(at, token);
        saveLayout();
        paint();
        Toast.makeText(this, "Добавлено в этот раздел", Toast.LENGTH_SHORT).show();
    }

    private void move(int from, int to) {
        if (from < 0 || from >= rows.size() || to < 0 || to >= rows.size()) {
            return;
        }
        String token = rows.remove(from);
        rows.add(to, token);
        saveLayout();
        paint();
    }

    private void removeAt(int index) {
        if (index < 0 || index >= rows.size()) {
            return;
        }
        String token = rows.remove(index);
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
            return "Подпись над карточкой";
        }
        if ("block".equals(kind)) {
            return "Системный блок. Состав живой, подпись можно сменить";
        }
        return "Пункт";
    }

    private void saveLayout() {
        TargetStore.put(this, SectionMap.layoutKey(section), SectionMap.join(rows));
        markCustom();
    }

    private void markCustom() {
        TargetStore.put(this, SectionMap.customKey(section), "1");
    }

    private TextView label(String text) {
        TextView view = body(text);
        view.setTextColor(0xFF8E96A3);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setPadding(0, 0, 0, dp(6));
        return view;
    }

    private TextView title(String text, int sp) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xFFF4F6F8);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return view;
    }

    private TextView body(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xFFC5CBD4);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        return view;
    }

    private EditText field(String value, String hint) {
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setTextColor(0xFFF4F6F8);
        edit.setHintTextColor(0xFF7E8694);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF121418);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), 0xFF3A3E46);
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
        bg.setCornerRadius(dp(12));
        button.setBackground(bg);
        return button;
    }

    private Button tiny(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(0xFFE6E6E6);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        button.setMinWidth(dp(72));
        button.setMinimumHeight(dp(36));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF2A2D33);
        bg.setCornerRadius(dp(10));
        button.setBackground(bg);
        return button;
    }

    private LinearLayout.LayoutParams topGap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
