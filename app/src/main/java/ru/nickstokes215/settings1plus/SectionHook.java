package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Слой одного раздела системных Настроек.
 * Главную не трогает: если на экране есть якорь «Система и обновления», это главная.
 * Живые списки (сети, устройства) не переносятся: двигаются только пункты из карты.
 */
public final class SectionHook {

    private static final ArrayList<Object> CORNER_GROUPS = new ArrayList<>();
    private static final int USER_MARK = 0x51a70001;
    private static final int HIDE_MARK = 0x51a70003;
    private static final ThreadLocal<Boolean> ROW_BIND = new ThreadLocal<Boolean>();
    private static final java.util.HashSet<String> BOUND = new java.util.HashSet<String>();
    private static final java.util.HashSet<String> WATCH = new java.util.HashSet<String>();

    static {
        String[] watched = {"notify", "ntf_more"};
        for (int s = 0; s < watched.length; s++) {
            SectionMap.Item[] items = SectionMap.items(watched[s]);
            for (int i = 0; i < items.length; i++) {
                WATCH.add(HomeOrder.norm(items[i].title));
                String forced = SectionMap.forcedTitle(items[i].id);
                if (forced.length() > 0) {
                    WATCH.add(HomeOrder.norm(forced));
                }
            }
        }
        WATCH.add("swiggy");
        WATCH.add("zomato");
        WATCH.add("уведомления приложений");
        WATCH.add("экран блокировки");
        WATCH.add("уведомление");
        WATCH.add("значки приложений");
    }

    private SectionHook() {
    }

    public static boolean owns(Object root, Context context) {
        Tr.attach(context);
        String section = sectionOf(context, root);
        if (!SectionMap.has(section)) {
            return false;
        }
        return !treeHasHomeAnchor(root);
    }

    public static void apply(Object root, Context context) {
        Tr.attach(context);
        String section = sectionOf(context, root);
        if (!SectionMap.has(section) || context == null || root == null) {
            return;
        }
        if (treeHasHomeAnchor(root)) {
            return;
        }
        try {
            MainHook.markApplying(true);
            CORNER_GROUPS.clear();
            HashMap<String, Object> found = new HashMap<>();
            collect(root, section, context, found, 0);
            ArrayList<String> layout = SectionMap.parseLayout(section, pref(context, SectionMap.layoutKey(section)));
            boolean custom = "1".equals(pref(context, SectionMap.customKey(section)));
            boolean hid = paint(found, section, context);
            paintCaps(root, section, context, layout);
            if ("notify".equals(section) && "1".equals(pref(context, SectionMap.hideKey(section, "ntf_place")))) {
                hid = setExact(root, "По местоположению", false) || hid;
                hid = setExact(root, "Экран блокировки", false) || hid;
                hid = setExact(root, "Уведомление", false) || hid;
                hid = setExact(root, "Значки приложений", false) || hid;
                NotifyPatch.hideViews(activityOf(context),
                        "По местоположению", "Экран блокировки", "Уведомление", "Значки приложений");
            }
            if (custom && !"developer".equals(section)) {
                place(root, context, section, layout, found);
            }
            if ((custom || hid) && !"developer".equals(section)) {
                reflow(root);
            }
            XposedBridge.log("SettingsPlus: слой «" + section + "» обновлён");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: слой раздела не применился");
            XposedBridge.log(t);
        } finally {
            MainHook.markApplying(false);
        }
    }

    private static boolean paint(HashMap<String, Object> found, String section, Context context) {
        Tr.attach(context);
        boolean hid = false;
        SectionMap.Item[] items = SectionMap.items(section);
        for (int i = 0; i < items.length; i++) {
            Object pref = found.get(items[i].id);
            if (pref == null) {
                continue;
            }
            String title = "";
            if (!SectionMap.lockedName(items[i].id)) {
                title = pref(context, SectionMap.titleKey(section, items[i].id));
            }
            if (title.length() == 0) {
                title = SectionMap.forcedTitle(items[i].id);
            }
            if (title.length() > 0 && !"header".equals(items[i].kind)) {
                call(pref, "setTitle", title);
            }
            if (!SectionMap.noSubtitle(items[i].id) && !"header".equals(items[i].kind)) {
                String summary = pref(context, SectionMap.summaryKey(section, items[i].id));
                if (summary.length() > 0) {
                    // Двухстрочный макет оставляем: иначе подзаголовок есть в модели, а на строке со стрелкой его не видно.
                    call(pref, "setSummary", summary);
                }
            }
            if ("1".equals(pref(context, SectionMap.hideKey(section, items[i].id)))) {
                call(pref, "setVisible", Boolean.FALSE);
                rememberCorner(call(pref, "getParent"));
                hid = true;
            }
        }
        return hid;
    }

    private static boolean setExact(Object node, String title, boolean visible) {
        return setExact(node, HomeOrder.norm(title), visible, 0);
    }

    /** Точное имя, не кусок фразы. Пустой заголовок не подходит. */
    private static boolean setExact(Object node, String want, boolean visible, int depth) {
        if (node == null || depth > 8 || want.length() == 0) {
            return false;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return false;
        }
        boolean hit = false;
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            if (want.equals(HomeOrder.norm(stringOf(call(child, "getTitle")).trim()))) {
                call(child, "setVisible", Boolean.valueOf(visible));
                rememberCorner(call(child, "getParent"));
                hit = true;
            }
            if (setExact(child, want, visible, depth + 1)) {
                hit = true;
            }
        }
        return hit;
    }

    /** Имя и размер уже стоящей подписи. Новую карточку не создаём, живой список под ней не трогаем. */
    private static void paintCaps(Object root, String section, Context context, ArrayList<String> layout) {
        Tr.attach(context);
        for (int i = 0; i < layout.size(); i++) {
            String token = layout.get(i);
            if (!SectionMap.isCap(token)) {
                continue;
            }
            String id = SectionMap.capId(token);
            String custom = pref(context, SectionMap.titleKey(section, id));
            String fallback = SectionMap.capDefaultTitle(id);
            Object group = null;
            if (custom.length() > 0) {
                group = findGroupByTitle(root, custom);
            }
            if (group == null && fallback.length() > 0) {
                group = findGroupByTitle(root, fallback);
            }
            if (group == null) {
                continue;
            }
            int sp = 0;
            String rawSize = pref(context, SectionMap.sizeKey(section, id));
            if (rawSize.length() > 0) {
                sp = HomeOrder.clampSize(rawSize);
            }
            MainHook.styleSectionTitle(group, custom.length() > 0 ? custom : null, sp);
            SectionMap.Item item = SectionMap.item(section, id);
            if (item != null && "header".equals(item.kind)) {
                boolean hidden = "1".equals(pref(context, SectionMap.hideKey(section, id)));
                call(group, "setVisible", Boolean.valueOf(!hidden));
            }
        }
    }

    private static void place(Object root, Context context, String section, ArrayList<String> layout, HashMap<String, Object> found) {
        Tr.attach(context);
        boolean structural = false;
        for (int i = 0; i < layout.size(); i++) {
            if (SectionMap.isBrk(layout.get(i)) || SectionMap.isCap(layout.get(i))) {
                structural = true;
                break;
            }
        }
        ArrayList<ArrayList<String>> segments = new ArrayList<>();
        ArrayList<String> openers = new ArrayList<>();
        ArrayList<String> current = new ArrayList<>();
        String opener = "";
        for (int i = 0; i < layout.size(); i++) {
            String token = layout.get(i);
            if (SectionMap.isBrk(token) || SectionMap.isCap(token) || HomeOrder.isGap(token)) {
                segments.add(current);
                openers.add(opener);
                current = new ArrayList<>();
                opener = token;
                continue;
            }
            current.add(token);
        }
        segments.add(current);
        openers.add(opener);

        int made = 0;
        int catOrder = 0;
        for (int s = 0; s < segments.size(); s++) {
            ArrayList<String> seg = segments.get(s);
            String open = openers.get(s);
            boolean userGap = HomeOrder.isGap(open);
            Object forced = null;
            if (userGap) {
                forced = cardFor(root, context, section, made, HomeOrder.gapTitle(open));
                made++;
                if (forced != null && forced != root) {
                    call(forced, "setOrder", Integer.valueOf(catOrder));
                    String gapTitle = HomeOrder.gapTitle(open);
                    MainHook.styleSectionTitle(forced, gapTitle.length() == 0 ? null : gapTitle, HomeOrder.gapSize(open));
                }
            }
            Object natural = firstLeafParent(seg, found);
            boolean mixed = structural && !userGap && mixedParents(seg, found);
            boolean dirty = userGap || mixed || orderDirty(seg, found);
            int inner = 0;
            for (int i = 0; i < seg.size(); i++) {
                String token = seg.get(i);
                if (SectionMap.isDyn(token) || SectionMap.isCap(token)) {
                    continue;
                }
                if (SectionMap.isSep(token)) {
                    Object host = forced != null ? forced : (natural != null ? natural : root);
                    Object sep = ensureSep(host, context, section, made, SectionMap.sepTitle(token));
                    made++;
                    if (sep != null) {
                        call(sep, "setOrder", Integer.valueOf(inner));
                    }
                    inner += 10;
                    continue;
                }
                if (HomeOrder.isUser(token)) {
                    Object host = forced != null ? forced : (natural != null ? natural : root);
                    UserApps app = UserApps.find(UserApps.parse(pref(context, SectionMap.appsKey(section))), token);
                    if (app != null) {
                        Object pref = ensureApp(host, context, section, app);
                        if (pref != null && host != null && host != root && call(pref, "getParent") != host) {
                            reparent(pref, host);
                        }
                        if (pref != null) {
                            call(pref, "setOrder", Integer.valueOf(inner));
                        }
                    }
                    inner += 10;
                    continue;
                }
                Object pref = found.get(token);
                if (pref == null) {
                    continue;
                }
                if (isGroup(pref)) {
                    continue;
                }
                Object dest = forced;
                if (dest == null && mixed && natural != null && natural != root) {
                    dest = natural;
                }
                if (dest != null && dest != root && call(pref, "getParent") != dest) {
                    Object oldParent = call(pref, "getParent");
                    reparent(pref, dest);
                    rememberCorner(oldParent);
                    rememberCorner(dest);
                }
                if (dirty) {
                    call(pref, "setOrder", Integer.valueOf(inner));
                    rememberCorner(call(pref, "getParent"));
                }
                inner += 10;
            }
            catOrder += 100;
        }
    }

    private static void reparent(Object pref, Object dest) {
        Object old = call(pref, "getParent");
        if (old != null && old != dest) {
            call(old, "removePreference", pref);
        }
        if (call(pref, "getParent") != dest) {
            call(dest, "addPreference", pref);
        }
    }

    private static Object firstLeafParent(ArrayList<String> seg, HashMap<String, Object> found) {
        for (int i = 0; i < seg.size(); i++) {
            Object pref = found.get(seg.get(i));
            if (pref == null || isGroup(pref)) {
                continue;
            }
            return call(pref, "getParent");
        }
        return null;
    }

    private static boolean mixedParents(ArrayList<String> seg, HashMap<String, Object> found) {
        Object first = null;
        for (int i = 0; i < seg.size(); i++) {
            Object pref = found.get(seg.get(i));
            if (pref == null || isGroup(pref)) {
                continue;
            }
            Object parent = call(pref, "getParent");
            if (parent == null) {
                continue;
            }
            if (first == null) {
                first = parent;
            } else if (first != parent) {
                return true;
            }
        }
        return false;
    }

    /** Порядок листьев уже как в слое — setOrder не нужен и ломает серую карточку. */
    private static boolean orderDirty(ArrayList<String> seg, HashMap<String, Object> found) {
        int prev = Integer.MIN_VALUE;
        boolean seen = false;
        for (int i = 0; i < seg.size(); i++) {
            String token = seg.get(i);
            if (SectionMap.isDyn(token) || SectionMap.isCap(token)) {
                continue;
            }
            if (SectionMap.isSep(token) || HomeOrder.isUser(token)) {
                return true;
            }
            Object pref = found.get(token);
            if (pref == null || isGroup(pref)) {
                continue;
            }
            Object raw = call(pref, "getOrder");
            int order = raw instanceof Integer ? (Integer) raw : 0;
            if (seen && order < prev) {
                return true;
            }
            prev = order;
            seen = true;
        }
        return false;
    }

    private static void reflow(Object root) {
        assignTree(root, 0);
        call(root, "notifyHierarchyChanged");
    }

    /** У всей карточки заново: голова, середина, хвост. Иначе бывший первый пункт уносит свои углы. */
    private static void assignTree(Object node, int depth) {
        if (node == null || depth > 8 || !isGroup(node)) {
            return;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return;
        }
        ArrayList<Object> shown = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null || Boolean.FALSE.equals(call(child, "isVisible"))) {
                continue;
            }
            if (isGroup(child)) {
                assignTree(child, depth + 1);
            }
            shown.add(child);
        }
        if (!groupHasOurs(shown) && !CORNER_GROUPS.contains(node)) {
            return;
        }
        sortByOrder(shown);
        for (int i = 0; i < shown.size(); i++) {
            int pos = shown.size() <= 1 ? 4 : (i == 0 ? 1 : (i == shown.size() - 1 ? 3 : 2));
            try {
                XposedHelpers.callMethod(shown.get(i), "setPositionInGroup", Integer.valueOf(pos));
            } catch (Throwable ignored) {
            }
        }
    }

    private static void rememberCorner(Object group) {
        if (group != null && isGroup(group) && !CORNER_GROUPS.contains(group)) {
            CORNER_GROUPS.add(group);
        }
    }

    private static void sortByOrder(ArrayList<Object> shown) {
        shown.sort(new java.util.Comparator<Object>() {
            @Override
            public int compare(Object left, Object right) {
                return Integer.compare(orderOf(left), orderOf(right));
            }
        });
    }

    private static int orderOf(Object pref) {
        Object raw = call(pref, "getOrder");
        return raw instanceof Integer ? (Integer) raw : 0;
    }

    private static boolean groupHasOurs(ArrayList<Object> shown) {
        for (int i = 0; i < shown.size(); i++) {
            if (stringOf(call(shown.get(i), "getKey")).startsWith("settings_plus_sec_")) {
                return true;
            }
        }
        return false;
    }

    /** Свой пункт рисуется как сосед по карточке, без отдельного значка и без своего прямоугольника. */
    private static void dress(Object pref) {
        call(pref, "setIconSpaceReserved", Boolean.FALSE);
        try {
            XposedHelpers.callMethod(pref, "setIsSupportCardUse", Boolean.TRUE);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Подзаголовок раздувает строку. Фон карточки должен вырасти вместе с ней,
     * иначе скругление остаётся на старой высоте и строка выпадает из общей карточки.
     */
    public static void fitRow(Object pref, Object holder) {
        if (pref == null || holder == null) {
            return;
        }
        try {
            Object itemObject = XposedHelpers.getObjectField(holder, "itemView");
            if (!(itemObject instanceof android.view.View)) {
                return;
            }
            android.view.View item = (android.view.View) itemObject;
            onRowBound(pref, item);
            String key = stringOf(call(pref, "getKey"));
            boolean ours = key.startsWith("settings_plus_");
            boolean mine = userMadeKey(key);
            markUserRow(item, mine);
            boolean touched = ours || parentHasOurs(pref);
            CharSequence summary = null;
            Object rawSummary = call(pref, "getSummary");
            if (rawSummary instanceof CharSequence) {
                summary = (CharSequence) rawSummary;
            }
            boolean hasSummary = summary != null && summary.toString().trim().length() > 0;
            boolean corner = cornerParent(pref);
            if (!touched && !hasSummary && !corner) {
                return;
            }
            float density = item.getResources().getDisplayMetrics().density;
            if (ours) {
                call(pref, "setIconSpaceReserved", Boolean.FALSE);
                if (!key.contains("_sep_") && !key.contains("_card_")) {
                    hideToggles(item);
                }
            }
            if (key.contains("_sep_") && !hasSummary) {
                int thin = Math.round(16f * density);
                item.setMinimumHeight(thin);
                android.view.ViewGroup.LayoutParams thinLp = item.getLayoutParams();
                if (thinLp != null) {
                    thinLp.height = thin;
                    item.setLayoutParams(thinLp);
                }
            } else if (hasSummary) {
                int min = Math.round(72f * density);
                grow(item, min);
                android.view.View summaryView = item.findViewById(16908304);
                if (summaryView == null) {
                    summaryView = findNamed(item, "summary", 0);
                }
                if (summaryView instanceof android.widget.TextView) {
                    summaryView.setVisibility(android.view.View.VISIBLE);
                    CharSequence shown = ((android.widget.TextView) summaryView).getText();
                    if (shown == null || shown.toString().trim().length() == 0) {
                        ((android.widget.TextView) summaryView).setText(summary);
                    }
                } else if (summaryView != null) {
                    summaryView.setVisibility(android.view.View.VISIBLE);
                }
            }
            paintCard(item, pref);
        } catch (Throwable ignored) {
        }
    }

    private static void grow(android.view.View item, int min) {
        if (item.getMinimumHeight() < min) {
            item.setMinimumHeight(min);
        }
        android.view.ViewGroup.LayoutParams lp = item.getLayoutParams();
        if (lp != null && lp.height >= min / 2 && lp.height < min) {
            lp.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
            item.setLayoutParams(lp);
        }
        if (!(item instanceof android.view.ViewGroup)) {
            return;
        }
        android.view.ViewGroup group = (android.view.ViewGroup) item;
        for (int i = 0; i < group.getChildCount(); i++) {
            android.view.View child = group.getChildAt(i);
            android.view.ViewGroup.LayoutParams clp = child.getLayoutParams();
            if (clp != null && clp.height >= min / 2 && clp.height < min) {
                clp.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
                child.setLayoutParams(clp);
                if (child.getMinimumHeight() < min) {
                    child.setMinimumHeight(min);
                }
            }
        }
    }

    /** 1 голова, 2 середина, 3 хвост, 4 одиночка. Так COUI скругляет общую карточку. */
    private static void paintCard(android.view.View item, Object pref) {
        int pos = groupPos(pref);
        if (pos <= 0) {
            return;
        }
        try {
            XposedHelpers.callMethod(pref, "setPositionInGroup", Integer.valueOf(pos));
        } catch (Throwable ignored) {
        }
        applyPos(item, pos, 0);
        try {
            Class<?> helper = XposedHelpers.findClass(
                    "com.coui.appcompat.cardlist.COUICardListHelper", pref.getClass().getClassLoader());
            XposedHelpers.callStaticMethod(helper, "setItemCardBackground", item, Integer.valueOf(pos));
        } catch (Throwable ignored) {
        }
    }

    /** Фон углов часто на внутреннем layout, не на корне строки. Первый удачный вызов его не закрывает. */
    private static void applyPos(android.view.View view, int pos, int depth) {
        if (view == null || depth > 3) {
            return;
        }
        try {
            XposedHelpers.callMethod(view, "setPositionInGroup", Integer.valueOf(pos));
        } catch (Throwable ignored) {
        }
        if (!(view instanceof android.view.ViewGroup)) {
            return;
        }
        android.view.ViewGroup group = (android.view.ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            applyPos(group.getChildAt(i), pos, depth + 1);
        }
    }

    private static boolean cornerParent(Object pref) {
        Object parent = call(pref, "getParent");
        return parent != null && CORNER_GROUPS.contains(parent);
    }

    /** Свой отступ, разделитель, своё приложение или свой раздел. На экране Настроек отдельной метки у них нет. */
    private static boolean userMadeKey(String key) {
        if (key == null) {
            return false;
        }
        return key.startsWith("settings_plus_card_")
                || key.startsWith("settings_plus_sec_card_")
                || key.startsWith("settings_plus_sec_sep_")
                || key.startsWith("settings_plus_app_")
                || key.startsWith("settings_plus_folder_")
                || key.startsWith("settings_plus_sec_app_");
    }

    /** Полосу слева больше не рисуем: ни у своих приложений, ни у своих разделов. */
    private static void markUserRow(android.view.View item, boolean mine) {
        clearOverlay(item, USER_MARK);
    }

    private static void clearOverlay(android.view.View item, int tag) {
        Object old = item.getTag(tag);
        if (old instanceof android.graphics.drawable.Drawable) {
            item.getOverlay().remove((android.graphics.drawable.Drawable) old);
            item.setTag(tag, null);
        }
    }

    /** Счётчик «N приложений» у режима затемнения для сторонних. Стрелка перехода остаётся. */
    private static boolean dimmingTitle(String norm) {
        return norm.contains("затемнен") && norm.contains("сторонн");
    }

    private static void dropDimmingCount(Object pref, android.view.View item) {
        Object summary = call(pref, "getSummary");
        if (summary != null && summary.toString().trim().length() > 0) {
            call(pref, "setSummary", "");
        }
        if (item == null) {
            return;
        }
        android.view.View summaryView = item.findViewById(16908304);
        if (summaryView != null) {
            summaryView.setVisibility(android.view.View.GONE);
        }
    }

    /**
     * Скрытие и своё имя наносятся в момент привязки строки.
     * Экран уведомлений часто дорисовывает заголовок позже разового прохода по дереву.
     */
    public static void installBind(ClassLoader loader) {
        String[] names = {
                "androidx.preference.Preference",
                "android.support.v7.preference.Preference",
                "com.coui.appcompat.preference.COUIPreference",
                "com.coui.appcompat.preference.COUIJumpPreference",
                "com.coui.appcompat.preference.COUISwitchPreference",
                "com.coui.appcompat.preference.COUIMarkPreference",
                "com.coui.appcompat.preference.COUIPreferenceCategory"
        };
        for (int i = 0; i < names.length; i++) {
            if (!BOUND.add(names[i])) {
                continue;
            }
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], loader);
                XposedBridge.hookAllMethods(clazz, "onBindViewHolder", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        android.view.View item = null;
                        if (param.args != null && param.args.length > 0 && param.args[0] != null) {
                            try {
                                Object raw = XposedHelpers.getObjectField(param.args[0], "itemView");
                                if (raw instanceof android.view.View) {
                                    item = (android.view.View) raw;
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                        onRowBound(param.thisObject, item);
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static void onRowBound(Object pref, android.view.View item) {
        if (pref == null || Boolean.TRUE.equals(ROW_BIND.get())) {
            return;
        }
        String key = stringOf(call(pref, "getKey"));
        if (key.startsWith("settings_plus_")) {
            return;
        }
        String raw = stringOf(call(pref, "getTitle")).trim();
        String norm = HomeOrder.norm(raw);
        if (dimmingTitle(norm)) {
            dropDimmingCount(pref, item);
        }
        if (!WATCH.contains(norm)) {
            releaseRow(item);
            return;
        }
        Context context = null;
        Object rawContext = call(pref, "getContext");
        if (rawContext instanceof Context) {
            context = (Context) rawContext;
        }
        if (context == null) {
            return;
        }
        try {
            ROW_BIND.set(Boolean.TRUE);
            if (("swiggy".equals(norm) || "zomato".equals(norm) || "уведомления приложений".equals(norm))
                    && "1".equals(pref(context, SectionMap.hideKey("notify", "ntf_food")))) {
                concealRow(pref, item);
                return;
            }
            if (placeCard(norm)) {
                if ("1".equals(pref(context, SectionMap.hideKey("notify", "ntf_place"))) && notesScreen(context)) {
                    concealRow(pref, item);
                } else {
                    releaseRow(item);
                }
                return;
            }
            if (!paintWatched(context, pref, item, raw, norm)) {
                releaseRow(item);
            }
        } finally {
            ROW_BIND.set(Boolean.FALSE);
        }
    }

    /** Короткое «Уведомление» нельзя прятать на любом экране. Только там, где это блок уведомлений. */
    private static boolean placeCard(String norm) {
        return "экран блокировки".equals(norm)
                || "уведомление".equals(norm)
                || "значки приложений".equals(norm);
    }

    private static boolean paintWatched(Context context, Object pref, android.view.View item, String raw, String norm) {
        Tr.attach(context);
        String[] sections = {"notify", "ntf_more"};
        for (int s = 0; s < sections.length; s++) {
            SectionMap.Item[] items = SectionMap.items(sections[s]);
            for (int i = 0; i < items.length; i++) {
                String original = HomeOrder.norm(items[i].title);
                String forced = SectionMap.forcedTitle(items[i].id);
                String custom = "";
                if (!SectionMap.lockedName(items[i].id)) {
                    custom = pref(context, SectionMap.titleKey(sections[s], items[i].id));
                }
                boolean forcedSame = forced.length() > 0 && norm.equals(HomeOrder.norm(forced));
                if (!norm.equals(original) && !norm.equals(HomeOrder.norm(custom)) && !forcedSame) {
                    continue;
                }
                if ("ntf_place".equals(items[i].id) && !notesScreen(context)) {
                    return false;
                }
                if ("1".equals(pref(context, SectionMap.hideKey(sections[s], items[i].id)))) {
                    concealRow(pref, item);
                    return true;
                }
                releaseRow(item);
                if (custom.length() > 0 && !custom.equals(raw)) {
                    call(pref, "setTitle", custom);
                } else if (forced.length() > 0 && !forced.equals(raw)) {
                    call(pref, "setTitle", forced);
                }
                return true;
            }
        }
        return false;
    }

    static boolean notesScreen(Context context) {
        Tr.attach(context);
        Activity activity = activityOf(context);
        if (activity == null) {
            return false;
        }
        if ("com.oplus.notificationmanager".equals(activity.getPackageName())) {
            return true;
        }
        return NotifyPatch.notesish(activity);
    }

    private static void concealRow(Object pref, android.view.View item) {
        if (item != null) {
            item.setTag(HIDE_MARK, Boolean.TRUE);
            if (item.getVisibility() != android.view.View.GONE) {
                item.setVisibility(android.view.View.GONE);
            }
        }
        if (!Boolean.FALSE.equals(call(pref, "isVisible"))) {
            call(pref, "setVisible", Boolean.FALSE);
        }
    }

    private static void releaseRow(android.view.View item) {
        if (item != null && Boolean.TRUE.equals(item.getTag(HIDE_MARK))) {
            item.setTag(HIDE_MARK, null);
            item.setVisibility(android.view.View.VISIBLE);
        }
    }

    private static int groupPos(Object pref) {
        Object parent = call(pref, "getParent");
        if (parent == null || !isGroup(parent)) {
            return 4;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(parent, "getPreferenceCount");
        } catch (Throwable t) {
            return 4;
        }
        ArrayList<Object> shown = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Object child = call(parent, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            if (Boolean.FALSE.equals(call(child, "isVisible"))) {
                continue;
            }
            shown.add(child);
        }
        sortByOrder(shown);
        int index = shown.indexOf(pref);
        if (index < 0) {
            return 0;
        }
        if (shown.size() <= 1) {
            return 4;
        }
        if (index == 0) {
            return 1;
        }
        if (index == shown.size() - 1) {
            return 3;
        }
        return 2;
    }

    private static Object cardFor(Object root, Context context, String section, int index, String title) {
        Tr.attach(context);
        String key = "settings_plus_sec_card_" + section + "_" + index;
        Object existing = call(root, "findPreference", key);
        if (existing == null) {
            existing = findGroupByTitle(root, title);
        }
        if (existing == null) {
            existing = newCategory(root, context);
            if (existing != null) {
                call(existing, "setKey", key);
                call(root, "addPreference", existing);
            }
        }
        if (existing != null && title != null && title.length() > 0) {
            call(existing, "setTitle", title);
        }
        return existing == null ? root : existing;
    }

    private static Object ensureSep(Object host, Context context, String section, int index, String title) {
        Tr.attach(context);
        String key = "settings_plus_sec_sep_" + section + "_" + index;
        Object pref = call(host, "findPreference", key);
        if (pref == null) {
            pref = newPreference(host, context);
            if (pref == null) {
                return null;
            }
            call(pref, "setKey", key);
            call(pref, "setSelectable", Boolean.FALSE);
            call(pref, "setPersistent", Boolean.FALSE);
            dress(pref);
            call(host, "addPreference", pref);
        }
        call(pref, "setTitle", title.length() == 0 ? " " : title);
        return pref;
    }

    private static Object ensureApp(Object host, Context context, String section, UserApps app) {
        Tr.attach(context);
        String key = "settings_plus_sec_" + app.id;
        Object pref = call(host, "findPreference", key);
        if (pref == null) {
            Object root = climb(host);
            if (root != null) {
                pref = call(root, "findPreference", key);
            }
        }
        if (pref != null && isToggle(pref)) {
            Object parent = call(pref, "getParent");
            if (parent != null) {
                call(parent, "removePreference", pref);
            }
            pref = null;
        }
        if (pref == null) {
            pref = newPreference(host, context);
            if (pref == null) {
                return null;
            }
            call(pref, "setKey", key);
            call(pref, "setPersistent", Boolean.FALSE);
            call(pref, "setSelectable", Boolean.TRUE);
            dress(pref);
            call(host, "addPreference", pref);
        }
        String shown = pref(context, SectionMap.titleKey(section, app.id));
        if (shown.length() == 0) {
            shown = app.title;
        }
        call(pref, "setTitle", shown);
        String summary = pref(context, SectionMap.summaryKey(section, app.id));
        call(pref, "setSummary", summary);
        boolean gray = UserApps.isGray(app.pkg);
        boolean link = UserApps.isLink(app.pkg);
        try {
            call(pref, "setEnabled", Boolean.valueOf(!gray));
            call(pref, "setSelectable", Boolean.valueOf(!gray));
        } catch (Throwable ignored) {
        }
        try {
            ClassLoader loader = pref.getClass().getClassLoader();
            if (gray) {
                call(pref, "setOnPreferenceClickListener", (Object) null);
                call(pref, "setIntent", (Object) null);
            } else {
                call(pref, "setOnPreferenceClickListener", click(loader, app.pkg, app.title));
            }
        } catch (Throwable ignored) {
        }
        return pref;
    }

    private static void collect(Object node, String section, Context context, HashMap<String, Object> found, int depth) {
        Tr.attach(context);
        if (node == null || depth > 8) {
            return;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            String key = stringOf(call(child, "getKey"));
            if (key.startsWith("settings_plus_")) {
                continue;
            }
            String title = stringOf(call(child, "getTitle")).trim();
            String id = match(section, context, title, isGroup(child));
            if (id != null && !found.containsKey(id)) {
                found.put(id, child);
            }
            collect(child, section, context, found, depth + 1);
        }
    }

    private static String match(String section, Context context, String title, boolean group) {
        Tr.attach(context);
        String key = HomeOrder.norm(title);
        if (key.length() == 0) {
            return null;
        }
        SectionMap.Item[] items = SectionMap.items(section);
        String fallback = null;
        for (int i = 0; i < items.length; i++) {
            String custom = pref(context, SectionMap.titleKey(section, items[i].id));
            String forced = SectionMap.forcedTitle(items[i].id);
            boolean customSame = custom.length() > 0 && HomeOrder.norm(custom).equals(key);
            boolean forcedSame = forced.length() > 0 && HomeOrder.norm(forced).equals(key);
            boolean originalSame = HomeOrder.norm(items[i].title).equals(key);
            if (!customSame && !originalSame && !forcedSame) {
                continue;
            }
            boolean header = "header".equals(items[i].kind);
            if (group == header) {
                return items[i].id;
            }
            if (fallback == null) {
                fallback = items[i].id;
            }
        }
        return fallback;
    }

    private static Object findGroupByTitle(Object node, String title) {
        if (title == null || title.length() == 0) {
            return null;
        }
        String want = HomeOrder.norm(title);
        return findGroup(node, want, 0);
    }

    private static Object findGroup(Object node, String want, int depth) {
        if (node == null || depth > 6) {
            return null;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            boolean group = isGroup(child);
            if (group && HomeOrder.norm(stringOf(call(child, "getTitle"))).equals(want)) {
                return child;
            }
            if (group) {
                Object nested = findGroup(child, want, depth + 1);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static boolean treeHasHomeAnchor(Object node) {
        return hasTitle(node, "система и обнов", 0);
    }

    private static boolean hasTitle(Object node, String piece, int depth) {
        if (node == null || depth > 6) {
            return false;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            if (HomeOrder.norm(stringOf(call(child, "getTitle"))).contains(piece)) {
                return true;
            }
            if (isGroup(child) && hasTitle(child, piece, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static String sectionOf(Context context, Object root) {
        Tr.attach(context);
        Activity activity = activityOf(context);
        String className = activity == null ? "" : activity.getClass().getName();
        if (activity != null) {
            className = className + " " + fragmentNames(activity);
        }
        String title = activity == null || activity.getTitle() == null ? "" : activity.getTitle().toString();
        String found = SectionMap.sectionOfScreen(title, className);
        if (found != null) {
            return found;
        }
        String screen = stringOf(call(root, "getTitle"));
        found = SectionMap.sectionOfScreen(screen, "");
        if (found != null) {
            return found;
        }
        if (activity != null) {
            try {
                Object bar = activity.getActionBar();
                if (bar != null) {
                    Object barTitle = call(bar, "getTitle");
                    found = SectionMap.sectionOfScreen(barTitle == null ? "" : barTitle.toString(), "");
                    if (found != null) {
                        return found;
                    }
                }
            } catch (Throwable ignored) {
            }
            found = SectionMap.sectionOfScreen(chromeTitle(activity), "");
            if (found != null) {
                return found;
            }
        }
        found = sectionByContent(root);
        if (found != null) {
            return found;
        }
        noteUnknown(activity, className, title);
        return null;
    }

    /** Класс фрагмента, если активность общая и в её имени раздела нет. */
    private static String fragmentNames(Activity activity) {
        Tr.attach(activity);
        StringBuilder sb = new StringBuilder();
        appendFragments(activity, sb, 0);
        return sb.toString();
    }

    private static void appendFragments(Object host, StringBuilder sb, int depth) {
        if (host == null || depth > 4) {
            return;
        }
        String[] methods = {"getSupportFragmentManager", "getFragmentManager", "getChildFragmentManager"};
        for (int i = 0; i < methods.length; i++) {
            try {
                Object manager = XposedHelpers.callMethod(host, methods[i]);
                Object raw = XposedHelpers.callMethod(manager, "getFragments");
                if (!(raw instanceof java.util.List)) {
                    continue;
                }
                java.util.List<?> list = (java.util.List<?>) raw;
                for (int n = 0; n < list.size(); n++) {
                    Object fragment = list.get(n);
                    if (fragment == null) {
                        continue;
                    }
                    sb.append(' ').append(fragment.getClass().getName());
                    appendFragments(fragment, sb, depth + 1);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** Если заголовок пустой, узнаём экран по нескольким знакомым строкам. */
    private static String sectionByContent(Object root) {
        int best = 0;
        int second = 0;
        String bestId = null;
        for (int i = 0; i < SectionMap.SECTIONS.length; i++) {
            int hits = countSection(root, SectionMap.SECTIONS[i], 0);
            if (hits > best) {
                second = best;
                best = hits;
                bestId = SectionMap.SECTIONS[i];
            } else if (hits > second) {
                second = hits;
            }
        }
        if (best >= 3 && best > second && bestId != null
                && !"developer".equals(bestId)
                && !"wallpaper".equals(bestId)
                && !"wall_aod".equals(bestId)) {
            return bestId;
        }
        return null;
    }

    private static int countSection(Object node, String section, int depth) {
        if (node == null || depth > 6) {
            return 0;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return 0;
        }
        int hits = 0;
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            if (SectionMap.ownsTitle(section, stringOf(call(child, "getTitle")))) {
                hits++;
            }
            hits += countSection(child, section, depth + 1);
        }
        return hits;
    }

    private static final java.util.HashSet<String> UNKNOWN = new java.util.HashSet<String>();

    private static void noteUnknown(Activity activity, String className, String title) {
        Tr.attach(activity);
        if (activity == null) {
            return;
        }
        String pkg = activity.getPackageName();
        String blob = (className + " " + title).toLowerCase(java.util.Locale.ROOT);
        boolean wallpaper = pkg.contains("wallpaper") || pkg.contains(".aod") || pkg.contains("uxdesign")
                || blob.contains("wallpaper") || blob.contains("aod") || blob.contains("обои")
                || blob.contains("шрифт") || blob.contains("значк") || blob.contains("кромк")
                || blob.contains("theme") || blob.contains("font");
        if (!wallpaper && !"com.oplus.wirelesssettings".equals(pkg)) {
            return;
        }
        String key = className + "|" + title;
        if (!UNKNOWN.add(key)) {
            return;
        }
        XposedBridge.log("SettingsPlus: экран не узнан " + pkg + " " + className + " «" + title + "»");
    }

    /** Заголовок тулбара ColorOS. Activity.getTitle() его часто не видит. */
    static String chromeTitle(Activity activity) {
        Tr.attach(activity);
        if (activity == null) {
            return "";
        }
        try {
            android.view.View decor = activity.getWindow().getDecorView();
            return toolbarTitle(decor, 0);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String toolbarTitle(android.view.View view, int depth) {
        if (view == null || depth > 14) {
            return "";
        }
        String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (name.contains("toolbar")) {
            Object title = call(view, "getTitle");
            if (title != null && title.toString().trim().length() > 0) {
                return title.toString();
            }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            int count = Math.min(group.getChildCount(), 8);
            for (int i = 0; i < count; i++) {
                String found = toolbarTitle(group.getChildAt(i), depth + 1);
                if (found.length() > 0) {
                    return found;
                }
            }
        }
        return "";
    }

    private static android.view.View findNamed(android.view.View view, String piece, int depth) {
        if (view == null || depth > 6) {
            return null;
        }
        int id = view.getId();
        if (id != android.view.View.NO_ID) {
            try {
                String entry = view.getResources().getResourceEntryName(id);
                if (entry != null) {
                    String low = entry.toLowerCase(java.util.Locale.ROOT);
                    if (low.contains(piece) && !low.contains("title")) {
                        return view;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.view.View found = findNamed(group.getChildAt(i), piece, depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** «Светлый режим» и «Режим затемнения» на экране яркости — в короткие имена. */
    public static void installThemeLabels(ClassLoader loader) {
        try {
            Class<?> clazz = XposedHelpers.findClass("android.widget.TextView", loader);
            XposedBridge.hookAllMethods(clazz, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(THEME_LABEL.get())) {
                        return;
                    }
                    if (!(param.thisObject instanceof android.widget.TextView)) {
                        return;
                    }
                    android.widget.TextView view = (android.widget.TextView) param.thisObject;
                    CharSequence current = view.getText();
                    if (current == null) {
                        return;
                    }
                    String next = themeLabel(view.getContext(), current.toString());
                    if (next == null || next.contentEquals(current)) {
                        return;
                    }
                    THEME_LABEL.set(Boolean.TRUE);
                    try {
                        view.setText(next);
                    } finally {
                        THEME_LABEL.set(Boolean.FALSE);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static final ThreadLocal<Boolean> THEME_LABEL = new ThreadLocal<Boolean>();

    private static String themeLabel(Context context, String raw) {
        Tr.attach(context);
        String key = HomeOrder.norm(raw);
        if ("светлый режим".equals(key)) {
            return chosen(context, "disp_light", Tr.t("Светлая тема"));
        }
        if ("режим затемнения".equals(key)) {
            return chosen(context, "disp_dark_card", Tr.t("Тёмная тема"));
        }
        return null;
    }

    private static String chosen(Context context, String id, String fallback) {
        Tr.attach(context);
        String custom = pref(context, SectionMap.titleKey("display", id));
        String show = custom.length() > 0 ? custom : fallback;
        return show;
    }

    private static Activity activityOf(Context context) {
        Tr.attach(context);
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private static Object newCategory(Object root, Context context) {
        Tr.attach(context);
        Object sample = firstGroup(root, 0);
        if (sample != null) {
            try {
                return XposedHelpers.newInstance(sample.getClass(), context);
            } catch (Throwable ignored) {
            }
        }
        String[] names = {
                "androidx.preference.PreferenceCategory",
                "android.support.v7.preference.PreferenceCategory"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], context.getClassLoader());
                return XposedHelpers.newInstance(clazz, context);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object newPreference(Object host, Context context) {
        Tr.attach(context);
        Object sample = firstLeaf(host, 0);
        if (sample != null) {
            try {
                return XposedHelpers.newInstance(sample.getClass(), context);
            } catch (Throwable first) {
                try {
                    return XposedHelpers.newInstance(sample.getClass(), context, null);
                } catch (Throwable ignored) {
                }
            }
        }
        String[] names = {
                "com.coui.appcompat.preference.COUIJumpPreference",
                "com.coui.appcompat.preference.COUIPreference",
                "androidx.preference.Preference"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], context.getClassLoader());
                try {
                    return XposedHelpers.newInstance(clazz, context);
                } catch (Throwable ignored) {
                    return XposedHelpers.newInstance(clazz, context, null);
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static boolean isToggle(Object pref) {
        String name = pref.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        return name.contains("switch")
                || name.contains("checkbox")
                || name.contains("twostate")
                || name.contains("radiobutton")
                || name.contains("markpreference");
    }

    private static void hideToggles(android.view.View view) {
        if (view == null) {
            return;
        }
        String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (name.contains("switch") || name.contains("checkbox") || name.contains("compoundbutton")) {
            view.setVisibility(android.view.View.GONE);
            return;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                hideToggles(group.getChildAt(i));
            }
        }
    }

    private static boolean parentHasOurs(Object pref) {
        Object parent = call(pref, "getParent");
        if (parent == null || !isGroup(parent)) {
            return false;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(parent, "getPreferenceCount");
        } catch (Throwable t) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(parent, "getPreference", Integer.valueOf(i));
            if (stringOf(call(child, "getKey")).startsWith("settings_plus_sec_")) {
                return true;
            }
        }
        return false;
    }

    private static Object firstGroup(Object node, int depth) {
        if (node == null || depth > 5) {
            return null;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child != null && isGroup(child) && child != node) {
                return child;
            }
        }
        for (int i = 0; i < count; i++) {
            Object nested = firstGroup(call(node, "getPreference", Integer.valueOf(i)), depth + 1);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    private static Object firstLeaf(Object node, int depth) {
        if (node == null || depth > 6) {
            return null;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            if (!isGroup(child)) {
                if (!isToggle(child)) {
                    return child;
                }
                continue;
            }
            Object nested = firstLeaf(child, depth + 1);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    private static boolean isGroup(Object object) {
        try {
            XposedHelpers.callMethod(object, "getPreferenceCount");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object climb(Object object) {
        Object current = object;
        for (int i = 0; i < 8; i++) {
            Object parent = call(current, "getParent");
            if (parent == null) {
                return current;
            }
            current = parent;
        }
        return current;
    }

    private static Object click(ClassLoader loader, String pkg, String title) {
        Class<?> clazz;
        try {
            clazz = XposedHelpers.findClass("androidx.preference.Preference$OnPreferenceClickListener", loader);
        } catch (Throwable t) {
            clazz = XposedHelpers.findClass("android.support.v7.preference.Preference$OnPreferenceClickListener", loader);
        }
        return Proxy.newProxyInstance(loader, new Class[] {clazz}, (proxy, method, args) -> {
            if ("onPreferenceClick".equals(method.getName()) && args != null && args.length > 0) {
                Context context = (Context) call(args[0], "getContext");
                open(context, pkg, title);
                return Boolean.TRUE;
            }
            return Boolean.FALSE;
        });
    }

    private static void open(Context context, String pkg, String title) {
        Tr.attach(context);
        if (context == null || pkg == null || pkg.length() == 0 || UserApps.isGray(pkg)) {
            return;
        }
        if (UserApps.isCmd(pkg)) {
            String command = UserApps.commandOf(pkg);
            try {
                Bundle result = context.getContentResolver().call(
                        Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "run_cmd", command, null);
                String text = result == null ? Tr.t("Модуль не ответил.") : result.getString("message");
                boolean ok = result != null && "1".equals(result.getString("ok"));
                Toast.makeText(context, ok ? title + ": " + text : (text == null ? Tr.t("Команда не выполнилась") : text),
                        Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(context, Tr.t("Команда не ушла в модуль"), Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (UserApps.isLink(pkg)) {
            try {
                Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(pkg.trim()));
                view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(view);
            } catch (Throwable t) {
                Toast.makeText(context, title + Tr.t(" не открылась"), Toast.LENGTH_LONG).show();
            }
            return;
        }
        try {
            PackageManager pm = context.getPackageManager();
            Intent intent = pm.getLaunchIntentForPackage(pkg);
            if (intent == null) {
                Intent probe = new Intent(Intent.ACTION_MAIN);
                probe.addCategory(Intent.CATEGORY_LAUNCHER);
                probe.setPackage(pkg);
                java.util.List<ResolveInfo> list = pm.queryIntentActivities(probe, 0);
                if (list != null && !list.isEmpty()) {
                    ResolveInfo info = list.get(0);
                    intent = new Intent(Intent.ACTION_MAIN);
                    intent.addCategory(Intent.CATEGORY_LAUNCHER);
                    intent.setClassName(info.activityInfo.packageName, info.activityInfo.name);
                }
            }
            if (intent == null) {
                Toast.makeText(context, title + Tr.t(" не найден (") + pkg + ")", Toast.LENGTH_LONG).show();
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(context, title + Tr.t(" не открылся"), Toast.LENGTH_LONG).show();
        }
    }

    private static String pref(Context context, String key) {
        Tr.attach(context);
        String value = readProvider(context, key);
        if (value == null) {
            value = readXposed(key);
        }
        return value == null ? "" : value.trim();
    }

    private static String readProvider(Context context, String key) {
        Tr.attach(context);
        try {
            Bundle bundle = context.getContentResolver().call(
                    Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "get", key, null);
            if (bundle == null) {
                return null;
            }
            return bundle.getString(key);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String readXposed(String key) {
        try {
            Class<?> clazz = XposedHelpers.findClass("de.robv.android.xposed.XSharedPreferences", null);
            Object prefs = XposedHelpers.newInstance(clazz, "ru.nickstokes215.settings1plus", "targets");
            try {
                XposedHelpers.callMethod(prefs, "reload");
            } catch (Throwable ignored) {
            }
            Object value = XposedHelpers.callMethod(prefs, "getString", key, "");
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object call(Object object, String name, Object... args) {
        if (object == null) {
            return null;
        }
        try {
            return XposedHelpers.callMethod(object, name, args);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String stringOf(Object object) {
        return object == null ? "" : object.toString();
    }
}
