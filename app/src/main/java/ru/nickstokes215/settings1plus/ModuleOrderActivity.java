package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Отдельный экран: порядок сегментов самого модуля. Тянется за ⋮⋮, без перезапуска. */
public final class ModuleOrderActivity extends Activity {

    private static final String KEY = "module_card_order";
    private static final String[] IDS = {
            "mode", "intro", "airplane", "system", "icons", "backup", "qs", "island", "aod", "rings", "dev", "desk", "pct", "sticky", "actions", "ticker", "avatar", "traffic", "status", "nav", "volume", "killback", "recents", "lock", "shade", "cast", "side", "alias", "idle", "restart", "vpn", "watchdog", "play", "launcher", "diag", "order", "prefs", "theme", "lang", "reboots", "about"
    };

    private ScrollView scroll;
    private LinearLayout list;
    private View dragRow;
    private int dragFrom = -1;
    private int dragSlot = -1;
    private boolean dragMoved;
    private float grabOffset;
    private float lastRawY;
    private int scrollAtStart;
    private int[] restTop = new int[0];
    private int[] restHeight = new int[0];

    private final Runnable dragScroller = new Runnable() {
        @Override
        public void run() {
            if (dragRow == null || scroll == null) {
                return;
            }
            int[] origin = new int[2];
            scroll.getLocationOnScreen(origin);
            int edge = dp(64);
            if (lastRawY < origin[1] + edge) {
                scroll.scrollBy(0, -dp(18));
            } else if (lastRawY > origin[1] + scroll.getHeight() - edge) {
                scroll.scrollBy(0, dp(18));
            }
            stick(lastRawY);
            slot(lastRawY);
            scroll.postDelayed(this, 16);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Look.apply(this);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Look.bg);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(Tr.t("Порядок сегментов"), 26, true, Look.text);
        root.addView(title);
        TextView lead = text(Tr.t("Держи ⋮⋮ и тащи, как в списке Настроек. Главный экран модуля меняется сразу, перезапускать его не нужно. Сброс и перезапуск остаются под карточками."), 15, false, Look.body);
        lead.setPadding(0, dp(8), 0, dp(12));
        root.addView(lead);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(22));
        list.setBackground(bg);
        java.util.ArrayList<String> order = order();
        for (int i = 0; i < order.size(); i++) {
            list.addView(row(order.get(i)));
        }
        root.addView(list);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Screen.apply(this, scroll);
    }

    private LinearLayout row(String id) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setTag(id);
        TextView handle = new TextView(this);
        handle.setText("⋮⋮");
        handle.setTextColor(Look.muted);
        handle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        handle.setGravity(Gravity.CENTER);
        handle.setMinWidth(dp(48));
        handle.setMinHeight(dp(48));
        handle.setPadding(dp(6), dp(8), dp(10), dp(8));
        handle.setTag(row);
        handle.setOnTouchListener(this::onDrag);
        row.addView(handle);
        TextView name = text(nameOf(id), 16, false, Look.text);
        name.setPadding(0, dp(8), dp(8), dp(8));
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private boolean onDrag(View handle, MotionEvent event) {
        Object tagged = handle.getTag();
        if (!(tagged instanceof View)) {
            return false;
        }
        View row = (View) tagged;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                begin(row, event.getRawY());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragRow == null) {
                    return false;
                }
                lastRawY = event.getRawY();
                scroll.requestDisallowInterceptTouchEvent(true);
                stick(lastRawY);
                slot(lastRawY);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                endDrag();
                return true;
            default:
                return false;
        }
    }

    private void begin(View row, float rawY) {
        dragRow = row;
        dragFrom = list.indexOfChild(row);
        dragSlot = dragFrom;
        dragMoved = false;
        lastRawY = rawY;
        int[] at = new int[2];
        row.getLocationOnScreen(at);
        grabOffset = rawY - at[1];
        scrollAtStart = scroll.getScrollY();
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
        row.setTranslationZ(dp(8));
        row.setAlpha(0.92f);
        scroll.requestDisallowInterceptTouchEvent(true);
        scroll.removeCallbacks(dragScroller);
        scroll.postDelayed(dragScroller, 16);
    }

    private void stick(float rawY) {
        if (dragRow == null) {
            return;
        }
        int[] at = new int[2];
        dragRow.getLocationOnScreen(at);
        float desired = rawY - grabOffset;
        dragRow.setTranslationY(dragRow.getTranslationY() + (desired - at[1]));
    }

    private void slot(float rawY) {
        if (dragRow == null || dragFrom < 0 || restTop.length == 0) {
            return;
        }
        float center = rawY - grabOffset + dragRow.getHeight() / 2f;
        int scrolled = scroll.getScrollY() - scrollAtStart;
        int target = dragFrom;
        if (center >= restTop[dragFrom] - scrolled + restHeight[dragFrom] / 2f) {
            for (int i = dragFrom + 1; i < restTop.length; i++) {
                if (center > restTop[i] - scrolled + restHeight[i] / 2f) {
                    target = i;
                }
            }
        } else {
            for (int i = dragFrom - 1; i >= 0; i--) {
                if (center < restTop[i] - scrolled + restHeight[i] / 2f) {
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

    private void endDrag() {
        scroll.removeCallbacks(dragScroller);
        View row = dragRow;
        int from = dragFrom;
        int to = dragSlot;
        boolean moved = dragMoved && row != null && from >= 0 && to >= 0 && from != to;
        dragRow = null;
        dragFrom = -1;
        dragSlot = -1;
        dragMoved = false;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            child.animate().cancel();
            child.setTranslationY(0f);
            child.setTranslationZ(0f);
            child.setAlpha(1f);
        }
        if (!moved) {
            return;
        }
        list.removeView(row);
        if (to > list.getChildCount()) {
            to = list.getChildCount();
        }
        list.addView(row, to);
        save();
    }

    private void save() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.getChildCount(); i++) {
            Object tag = list.getChildAt(i).getTag();
            if (!(tag instanceof String)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append((String) tag);
        }
        TargetStore.put(this, KEY, sb.toString());
    }

    private java.util.ArrayList<String> order() {
        java.util.ArrayList<String> order = new java.util.ArrayList<String>();
        String raw = TargetStore.get(this, KEY, "");
        if (raw.length() > 0) {
            String[] parts = raw.split(",");
            for (int i = 0; i < parts.length; i++) {
                String id = parts[i].trim();
                if (known(id) && !order.contains(id)) {
                    order.add(id);
                }
            }
        }
        for (int i = 0; i < IDS.length; i++) {
            if (!order.contains(IDS[i])) {
                order.add(IDS[i]);
            }
        }
        if (raw.length() > 0 && raw.indexOf("traffic") < 0) {
            placeAfter(order, "ticker", "traffic");
        }
        if (raw.length() > 0 && raw.indexOf("shade") < 0) {
            placeAfter(order, "traffic", "shade");
        }
        if (raw.length() > 0 && raw.indexOf("alias") < 0) {
            placeAfter(order, "side", "alias");
        }
        if (raw.length() > 0 && raw.indexOf("idle") < 0) {
            placeAfter(order, "alias", "idle");
        }
        if (raw.length() > 0 && raw.indexOf("restart") < 0) {
            placeAfter(order, "idle", "restart");
        }
        if (raw.length() > 0 && raw.indexOf("vpn") < 0) {
            placeAfter(order, "restart", "vpn");
        }
        if (raw.length() > 0 && raw.indexOf("watchdog") < 0) {
            placeAfter(order, "vpn", "watchdog");
        }
        if (raw.length() > 0 && raw.indexOf("play") < 0) {
            placeAfter(order, "watchdog", "play");
        }
        if (raw.length() > 0 && raw.indexOf("avatar") < 0) {
            placeAfter(order, "ticker", "avatar");
        }
        if (raw.length() > 0 && raw.indexOf("rings") < 0) {
            placeAfter(order, "aod", "rings");
        }
        if (raw.length() > 0 && raw.indexOf("status") < 0) {
            placeAfter(order, "traffic", "status");
        }
        if (raw.length() > 0 && raw.indexOf("nav") < 0) {
            placeAfter(order, "status", "nav");
        }
        if (raw.length() > 0 && raw.indexOf("killback") < 0) {
            placeAfter(order, "nav", "killback");
        }
        if (raw.length() > 0 && raw.indexOf("recents") < 0) {
            placeAfter(order, "killback", "recents");
        }
        if (raw.length() > 0 && raw.indexOf("diag") < 0) {
            placeAfter(order, "order", "diag");
        }
        if (raw.length() > 0 && raw.indexOf("lock") < 0) {
            placeAfter(order, "nav", "lock");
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

    private boolean known(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) {
                return true;
            }
        }
        return false;
    }

    private String nameOf(String id) {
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
        if ("prefs".equals(id)) return Tr.t("Настройки") + " · " + Tr.t("отклик кнопок");
        if ("lang".equals(id)) return Tr.t("Язык") + " · " + Tr.t("подписи модуля");
        if ("about".equals(id)) return Tr.t("О приложении") + " · " + Tr.t("версия и автор");
        if ("launcher".equals(id)) return Tr.t("Иконка в лаунчере") + " · " + Tr.t("меню приложений");
        if ("order".equals(id)) return Tr.t("Порядок сегментов") + " · " + Tr.t("этот список");
        if ("reboots".equals(id)) return Tr.t("Перезапуск") + " · " + Tr.t("настройки, лаунчер, интерфейс");
        if ("backup".equals(id)) return Tr.t("Резервное копирование") + " · " + Tr.t("файл настроек");
        return id;
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        return view;
    }

    private int dp(int value) {
        return Screen.dp(this, value);
    }
}
