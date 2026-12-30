package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.view.View;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Подписи динамического острова. Меняется только короткий текст капсулы, не шторка и не громкость.
 */
public final class IslandLabels {

    private static final int TAG = 0x51a71003;

    private static final Row[] ROWS = {
            new Row(0, "island_call_on", "island_call", "Звонок", "Звонок", "звонок"),
            new Row(1, "island_vib_on", "island_vib", "Вибрировать", "Вибрация", "вибрировать"),
            new Row(2, "island_mute_on", "island_mute", "Без звука", "Тишина", "без звука"),
            new Row(3, "island_bat_on", "island_bat", "Низкий Зарядка", "Батарея", "низкий зарядка", "низкий заряд", "низкий заряд батареи"),
            new Row(4, "island_chg_on", "island_chg", "Идет Зарядка", "Зарядка", "идет зарядка", "идёт зарядка", "идет зарядку", "идёт зарядку"),
            new Row(5, "island_save_on", "island_save", "Рекомендуется включить режим энергосбережения.", "Энергосбережение", "рекомендуется включить режим энергосбережения")
    };

    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static final ThreadLocal<ArrayList<View>> DRAWING = new ThreadLocal<ArrayList<View>>();
    private static final ArrayList<WeakReference<TextView>> SEEN = new ArrayList<WeakReference<TextView>>();
    private static final boolean[] LOGGED = new boolean[ROWS.length];
    private static boolean receiverOn;

    private IslandLabels() {
    }

    private static boolean installed;

    public static void install(ClassLoader loader) {
        if (installed) {
            return;
        }
        boolean textHooked = false;
        try {
            Class<?> clazz = XposedHelpers.findClass("android.widget.TextView", loader);
            XposedBridge.hookAllMethods(clazz, "setText", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        rewrite(param);
                    } catch (Throwable ignored) {
                    }
                }
            });
            textHooked = true;
            XposedBridge.log("SettingsPlus: остров слушается");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: остров не хукается");
            XposedBridge.log(t);
        }
        if (!textHooked) {
            // Zygote иногда не видит класс. Процесс SystemUI попробует ещё раз.
            return;
        }
        installed = true;
        hookDrawStack(loader);
        hookResources(loader);
        hookDraw(loader, "android.graphics.Canvas");
        hookDraw(loader, "android.graphics.BaseCanvas");
        hookDraw(loader, "android.graphics.BaseRecordingCanvas");
        hookDraw(loader, "android.graphics.RecordingCanvas");
        hookDraw(loader, "android.view.RecordingCanvas");
        hookDraw(loader, "android.view.GLES20RecordingCanvas");
        hookTextLine(loader);
        hookLayout(loader);
        hookRound(loader);
    }

    /** Строку из ресурсов меняем, кроме заголовка списка уведомлений. */
    private static void hookResources(ClassLoader loader) {
        try {
            Class<?> resources = XposedHelpers.findClass("android.content.res.Resources", loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (Boolean.TRUE.equals(BUSY.get()) || !islandProcess() || !drawingIsland()) {
                            return;
                        }
                        if (!(param.getResult() instanceof CharSequence)) {
                            return;
                        }
                        CharSequence cs = (CharSequence) param.getResult();
                        if (cs.length() == 0 || cs.length() > 80) {
                            return;
                        }
                        if (cs instanceof String && !worth((String) cs)) {
                            return;
                        }
                        String raw = cs.toString();
                        String next = swap(raw);
                        if (next == null) {
                            return;
                        }
                        param.setResult(next);
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(resources, "getText", hook);
            XposedBridge.hookAllMethods(resources, "getString", hook);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: ресурсы острова не хукаются");
        }
    }

    /** Какой вид сейчас рисуется. Заголовок списка уведомлений сюда не входит. */
    private static void hookDrawStack(ClassLoader loader) {
        try {
            Class<?> viewClass = XposedHelpers.findClass("android.view.View", loader);
            XposedBridge.hookAllMethods(viewClass, "draw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View && hasCanvas(param)
                            && trackDraw((View) param.thisObject)) {
                        drawing().add((View) param.thisObject);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View) || !hasCanvas(param)
                            || !trackDraw((View) param.thisObject)) {
                        return;
                    }
                    ArrayList<View> stack = drawing();
                    if (!stack.isEmpty()) {
                        stack.remove(stack.size() - 1);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: стек отрисовки острова не хукается");
        }
    }

    private static final java.util.HashMap<Class<?>, Boolean> TRACK = new java.util.HashMap<Class<?>, Boolean>();

    /** В стек попадает только капсула. Список уведомлений сюда не кладём: из-за этого шторка и вставала. */
    private static boolean trackDraw(View view) {
        Class<?> type = view.getClass();
        Boolean known = TRACK.get(type);
        if (known != null) {
            return known.booleanValue();
        }
        String name = type.getName().toLowerCase(Locale.ROOT);
        boolean shade = name.contains("notification") || name.contains("shade")
                || name.contains("stackscroll") || name.contains("sectionheader")
                || name.contains("qstile") || name.contains(".qs.");
        boolean bar = name.contains("seedling") || name.contains("capsule") || name.contains("fluid")
                || name.contains("island") || name.contains("livealert")
                || name.contains("statusbar") || name.contains("status_bar")
                || name.contains("collapsedstatus");
        boolean yes = bar && !shade;
        if (TRACK.size() < 500) {
            TRACK.put(type, Boolean.valueOf(yes));
        }
        return yes;
    }

    /** Чужой текст шторки не разбираем: это и есть тормоз при опускании. */
    private static boolean worth(String raw) {
        if (raw == null) {
            return false;
        }
        int n = raw.length();
        if (n == 0 || n > 80) {
            return false;
        }
        return raw.indexOf("заряд") >= 0 || raw.indexOf("Заряд") >= 0
                || raw.indexOf("звук") >= 0 || raw.indexOf("Звук") >= 0
                || raw.indexOf("вибр") >= 0 || raw.indexOf("Вибр") >= 0
                || raw.indexOf("звон") >= 0 || raw.indexOf("Звон") >= 0
                || raw.indexOf("нерго") >= 0 || raw.indexOf("изк") >= 0
                || raw.indexOf("ишин") >= 0 || raw.indexOf("атар") >= 0
                || raw.indexOf("Без") >= 0 || raw.indexOf("без") >= 0
                || raw.indexOf("Идет") >= 0 || raw.indexOf("идет") >= 0
                || raw.indexOf("Идёт") >= 0 || raw.indexOf("идёт") >= 0;
    }

    private static boolean hasCanvas(XC_MethodHook.MethodHookParam param) {
        return param.args != null && param.args.length > 0 && param.args[0] instanceof android.graphics.Canvas;
    }

    private static ArrayList<View> drawing() {
        ArrayList<View> stack = DRAWING.get();
        if (stack == null) {
            stack = new ArrayList<View>();
            DRAWING.set(stack);
        }
        return stack;
    }

    /** Капсула живёт не только в SystemUI. Хуки ставятся на всех, текст меняем только здесь. */
    private static String processName;

    private static boolean islandProcess() {
        String name = processName;
        if (name == null) {
            name = "";
            try {
                java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.FileReader("/proc/self/cmdline"));
                String line = reader.readLine();
                reader.close();
                if (line != null) {
                    int cut = line.indexOf('\0');
                    name = (cut >= 0 ? line.substring(0, cut) : line).trim();
                }
            } catch (Throwable ignored) {
            }
            processName = name;
        }
        return hits(name, "com.android.systemui")
                || hits(name, "com.oplus.systemui")
                || hits(name, "com.oplus.seedling")
                || hits(name, "com.oplus.battery")
                || hits(name, "com.oplus.powermanager")
                || hits(name, "com.coloros.oppoguardelf")
                || hits(name, "com.oplus.pantanal.ums")
                || hits(name, "com.oplus.exsystemservice")
                || hits(name, "com.oplus.metis")
                || hits(name, "com.oplus.deepthinker")
                || hits(name, "com.oplus.notificationmanager");
    }

    /** Подпроцесс «пакет:служба» тоже капсула. Точное равенство его пропускало. */
    private static boolean hits(String name, String pkg) {
        return name.equals(pkg) || name.startsWith(pkg + ":");
    }

    /** Строка капсулы собирается здесь, до Canvas. */
    private static void hookTextLine(ClassLoader loader) {
        try {
            Class<?> line = XposedHelpers.findClass("android.text.TextLine", loader);
            XposedBridge.hookAllMethods(line, "draw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!islandProcess()) {
                            return;
                        }
                        rewriteTextLine(param.thisObject);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void rewriteTextLine(Object line) {
        Class<?> type = line.getClass();
        while (type != null) {
            try {
                java.lang.reflect.Field chars = type.getDeclaredField("mChars");
                chars.setAccessible(true);
                Object value = chars.get(line);
                if (value instanceof char[]) {
                    char[] text = (char[]) value;
                    String raw = new String(text).trim();
                    if (raw.length() > 24 || raw.indexOf('%') >= 0 || raw.indexOf('.') >= 0
                            || raw.indexOf('!') >= 0 || raw.indexOf('?') >= 0) {
                        return;
                    }
                    if (going(raw) && (capsulePiece(null) || callerLooksCapsule())) {
                        markGoes();
                        writeChars(text, paint(ROWS[4], raw));
                        return;
                    }
                    if ((justGoes(raw) || (shortSecond(raw) && callerLooksCapsule()))
                            && capsulePiece(null) && !callerIsDialog()) {
                        for (int i = 0; i < text.length; i++) {
                            text[i] = ' ';
                        }
                        return;
                    }
                    String next = swap(raw);
                    if (next != null && chargeFamily(raw)) {
                        writeChars(text, next);
                    }
                }
                return;
            } catch (Throwable ignored) {
                type = type.getSuperclass();
            }
        }
    }

    /** Капсула часто рисует слово напрямую, мимо TextView. */
    private static void hookDraw(ClassLoader loader, String className) {
        try {
            Class<?> canvas = XposedHelpers.findClass(className, loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        rewriteDraw(param);
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(canvas, "drawText", hook);
            XposedBridge.hookAllMethods(canvas, "drawTextRun", hook);
        } catch (Throwable ignored) {
        }
    }

    private static void rewriteDraw(XC_MethodHook.MethodHookParam param) {
        if (!islandProcess()) {
            return;
        }
        if (!drawingIsland() && !chargeCaller(param)) {
            return;
        }
        Object[] args = param.args;
        if (args == null || args.length == 0 || args[0] == null) {
            return;
        }
        if (args[0] instanceof String && !worth((String) args[0])) {
            return;
        }
        if (args[0] != null && isMeasured(args[0])) {
            rewriteMeasured(param);
            return;
        }
        String piece = drawnPiece(args);
        if (piece != null && (justLow(piece) || justGoes(piece)
                || (shortSecond(piece) && callerLooksCapsule() && !callerIsDialog()))) {
            blankDraw(param);
            return;
        }
        if (piece != null && going(piece)) {
            markGoes();
            String word = paint(ROWS[4], piece);
            if (args[0] instanceof String) {
                args[0] = word;
            }
            widenDrawn(word);
            noteWideDraw(args);
            shiftWideDraw(param, word);
            return;
        }
        if (piece != null && norm(piece).equals("низкий") && args[0] instanceof String) {
            markLow(piece);
            String word = paint(ROWS[3], piece);
            args[0] = word;
            widenDrawn(word);
            shiftWideDraw(param, word);
        }
        if (chargeFamily(drawnPiece(args))) {
            applyDrawn(param);
            widenDrawn(drawnPiece(args));
            shiftWideDraw(param, drawnPiece(args));
            return;
        }
        if (drawingShade() || drawingMuteShade()) {
            forceMuteOriginal(param);
            return;
        }
        applyDrawn(param);
        shiftWideDraw(param, drawnPiece(args));
    }

    /** Уже собранную строку не переписываем по буквам: от этого «Низкий заряд» рисуется дважды. */
    private static void rewriteMeasured(XC_MethodHook.MethodHookParam param) {
        Object[] args = param.args;
        if (args.length < 9 || !(args[1] instanceof Integer) || !(args[2] instanceof Integer)) {
            return;
        }
        if (!(args[5] instanceof Float) || !(args[6] instanceof Float) || !(args[8] instanceof android.graphics.Paint)) {
            return;
        }
        if (!(param.thisObject instanceof android.graphics.Canvas) || Boolean.TRUE.equals(BUSY.get())) {
            return;
        }
        int start = ((Integer) args[1]).intValue();
        int end = ((Integer) args[2]).intValue();
        char[] chars = measuredChars(args[0]);
        if (chars == null || start < 0 || end > chars.length || end <= start || end - start > 96) {
            return;
        }
        String raw = new String(chars, start, end - start);
        if (!worth(raw)) {
            return;
        }
        if (justLow(raw) || justGoes(raw)) {
            hideMeasured(param);
            return;
        }
        if (going(raw)) {
            markGoes();
            String word = paint(ROWS[4], raw);
            hideMeasured(param);
            BUSY.set(Boolean.TRUE);
            try {
                ((android.graphics.Canvas) param.thisObject).drawText(
                        word,
                        ((Float) args[5]).floatValue(),
                        ((Float) args[6]).floatValue(),
                        (android.graphics.Paint) args[8]);
            } finally {
                BUSY.set(Boolean.FALSE);
            }
            return;
        }
        String next = norm(raw).equals("низкий") ? paint(ROWS[3], raw) : swap(raw);
        if (norm(raw).equals("низкий")) {
            markLow(raw);
        }
        if (next == null || (!chargeFamily(raw) && !norm(raw).equals("низкий"))) {
            return;
        }
        markLow(raw);
        android.graphics.Paint paint = (android.graphics.Paint) args[8];
        hideMeasured(param);
        BUSY.set(Boolean.TRUE);
        try {
            ((android.graphics.Canvas) param.thisObject).drawText(
                    next,
                    ((Float) args[5]).floatValue(),
                    ((Float) args[6]).floatValue(),
                    paint);
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    private static void writeChars(char[] text, String next) {
        char[] put = next == null ? new char[0] : next.toCharArray();
        for (int i = 0; i < text.length; i++) {
            text[i] = i < put.length ? put[i] : ' ';
        }
    }

    /** Кусок «Идет» только в капсуле сверху, не в окне на 2%. */
    private static boolean capsulePiece(View view) {
        if (view != null) {
            if (islandNamed(view)) {
                return true;
            }
            return nearTop(view);
        }
        ArrayList<View> stack = DRAWING.get();
        if (stack == null) {
            return false;
        }
        for (int i = stack.size() - 1; i >= 0; i--) {
            View item = stack.get(i);
            if (item != null && (islandNamed(item) || nearTop(item))) {
                return true;
            }
        }
        return false;
    }

    private static boolean nearTop(View view) {
        try {
            int height = view.getHeight();
            if (height <= 0) {
                return false;
            }
            int[] loc = new int[2];
            view.getLocationOnScreen(loc);
            float density = view.getResources().getDisplayMetrics().density;
            if (density <= 0f) {
                density = 3f;
            }
            return loc[1] >= 0 && loc[1] < Math.round(200f * density)
                    && height < Math.round(180f * density);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static long lowAt;
    private static long goesAt;

    /** «Идет» и «Зарядка» приходят двумя кусками. Второй в капсуле не рисуем. */
    private static boolean going(String raw) {
        String plain = norm(raw);
        return plain.equals("идет") || plain.equals("идёт");
    }

    private static void markGoes() {
        goesAt = android.os.SystemClock.uptimeMillis();
    }

    private static boolean justGoes(String raw) {
        if (!drawingTop() && !capsulePiece(null)) {
            return false;
        }
        String plain = norm(raw);
        if (plain.contains("идет") || plain.contains("идёт")) {
            return false;
        }
        if (!(plain.equals("зарядка") || plain.equals("заряд") || plain.startsWith("зарядк"))) {
            return false;
        }
        return android.os.SystemClock.uptimeMillis() - goesAt < 150;
    }

    /** Второй кусок «Зарядка» сразу после «Идет». Окно на 2% сюда не входит. */
    private static boolean shortSecond(String raw) {
        if (android.os.SystemClock.uptimeMillis() - goesAt >= 150L) {
            return false;
        }
        String plain = norm(raw);
        if (plain.contains("идет") || plain.contains("идёт")) {
            return false;
        }
        return plain.equals("зарядка") || plain.equals("заряд") || plain.startsWith("зарядк");
    }

    /** Короткое слово зарядки, нарисованное кодом капсулы, а не шторкой. */
    private static boolean chargeCaller(XC_MethodHook.MethodHookParam param) {
        Object[] args = param.args;
        if (args == null || args.length == 0 || args[0] == null) {
            return false;
        }
        String piece = null;
        if (args[0] instanceof String) {
            piece = (String) args[0];
        } else if (args[0] instanceof CharSequence && !(args[0] instanceof char[])) {
            String whole = args[0].toString();
            if (whole.length() <= 24) {
                piece = whole;
            }
        }
        if (piece == null || piece.length() == 0 || piece.length() > 24 || !worth(piece)) {
            return false;
        }
        String plain = norm(piece);
        boolean charge = plain.equals("идет") || plain.equals("идёт")
                || plain.equals("зарядка") || plain.equals("заряд")
                || (plain.contains("заряд") && (plain.contains("идет") || plain.contains("идёт")));
        if (!charge || callerIsDialog()) {
            return false;
        }
        return callerLooksCapsule();
    }

    private static boolean callerLooksCapsule() {
        StackTraceElement[] trace = Thread.currentThread().getStackTrace();
        int limit = Math.min(trace.length, 28);
        boolean hit = false;
        for (int i = 0; i < limit; i++) {
            String name = trace[i].getClassName().toLowerCase(Locale.ROOT);
            if (name.contains("dialog") || name.contains("alert") || name.contains("popup")) {
                return false;
            }
            if (name.contains("notification") || name.contains("shade")) {
                continue;
            }
            if (name.contains("seedling") || name.contains("capsule") || name.contains("fluid")
                    || name.contains("island") || name.contains("livealert")
                    || name.contains("statusbar") || name.contains("status_bar")) {
                hit = true;
            }
        }
        return hit;
    }

    private static boolean callerIsDialog() {
        StackTraceElement[] trace = Thread.currentThread().getStackTrace();
        int limit = Math.min(trace.length, 28);
        for (int i = 0; i < limit; i++) {
            String name = trace[i].getClassName().toLowerCase(Locale.ROOT);
            if (name.contains("dialog") || name.contains("alert") || name.contains("popup")
                    || name.contains("lowpower") || name.contains("chargeactivity")) {
                return true;
            }
        }
        return false;
    }

    /** Окно «Зарядка» на 2% — обычное приложение, не статус-бар. */
    private static boolean dialogWindow(View view) {
        if (view == null) {
            return false;
        }
        try {
            View root = view.getRootView();
            android.view.ViewGroup.LayoutParams lp = root == null ? null : root.getLayoutParams();
            if (lp instanceof android.view.WindowManager.LayoutParams) {
                int type = ((android.view.WindowManager.LayoutParams) lp).type;
                if (type == android.view.WindowManager.LayoutParams.TYPE_APPLICATION
                        || type == android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
                        || type == android.view.WindowManager.LayoutParams.TYPE_APPLICATION_PANEL) {
                    return true;
                }
            }
            android.content.Context context = view.getContext();
            while (context instanceof android.content.ContextWrapper) {
                String name = context.getClass().getName().toLowerCase(Locale.ROOT);
                if (name.contains("dialog")) {
                    return true;
                }
                context = ((android.content.ContextWrapper) context).getBaseContext();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** «Низкий Зарядка» приходит двумя кусками. Второй не рисуем, иначе они садятся друг на друга. */
    private static void markLow(String raw) {
        String plain = norm(raw);
        if (plain.contains("низк")) {
            lowAt = android.os.SystemClock.uptimeMillis();
        }
    }

    /** Второй кусок только внутри капсулы. Окно «Зарядка» при 2% этим не глушится. */
    private static boolean justLow(String raw) {
        if (!drawingTop()) {
            return false;
        }
        String plain = norm(raw);
        if (plain.contains("низк")) {
            return false;
        }
        if (!(plain.equals("зарядка") || plain.equals("заряд") || plain.startsWith("зарядк"))) {
            return false;
        }
        return android.os.SystemClock.uptimeMillis() - lowAt < 150;
    }

    private static void blankDraw(XC_MethodHook.MethodHookParam param) {
        Object[] args = param.args;
        if (args[0] instanceof String || args[0] instanceof CharSequence) {
            args[0] = "";
        }
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof android.graphics.Paint) {
                android.graphics.Paint quiet = new android.graphics.Paint((android.graphics.Paint) args[i]);
                quiet.setColor(android.graphics.Color.TRANSPARENT);
                args[i] = quiet;
            }
        }
    }

    private static void hideMeasured(XC_MethodHook.MethodHookParam param) {
        Object[] args = param.args;
        if (args.length > 8 && args[8] instanceof android.graphics.Paint) {
            android.graphics.Paint quiet = new android.graphics.Paint((android.graphics.Paint) args[8]);
            quiet.setColor(android.graphics.Color.TRANSPARENT);
            args[8] = quiet;
        }
        param.setResult(null);
    }

    private static char[] measuredChars(Object measured) {
        Class<?> type = measured.getClass();
        while (type != null) {
            try {
                java.lang.reflect.Field field = type.getDeclaredField("mChars");
                field.setAccessible(true);
                Object value = field.get(measured);
                if (value instanceof char[]) {
                    return (char[]) value;
                }
            } catch (Throwable ignored) {
            }
            type = type.getSuperclass();
        }
        return null;
    }

    /** Кусок, который сейчас рисуют. Нужен, чтобы «Идет Зарядка» не терялась. */
    private static Class<?> measuredType;
    private static boolean measuredYes;

    private static boolean isMeasured(Object value) {
        Class<?> type = value.getClass();
        if (type == measuredType) {
            return measuredYes;
        }
        measuredType = type;
        measuredYes = type.getName().contains("MeasuredText");
        return measuredYes;
    }

    private static String drawnPiece(Object[] args) {
        if (args[0] instanceof String || (args[0] instanceof CharSequence && !(args[0] instanceof char[]))) {
            if (args[0] instanceof CharSequence && args.length >= 3
                    && args[1] instanceof Integer && args[2] instanceof Integer) {
                CharSequence cs = (CharSequence) args[0];
                int start = ((Integer) args[1]).intValue();
                int end = ((Integer) args[2]).intValue();
                if (start >= 0 && end > start && end <= cs.length()) {
                    return cs.subSequence(start, end).toString();
                }
            }
            return args[0].toString();
        }
        if (args[0] instanceof char[] && args.length >= 3
                && args[1] instanceof Integer && args[2] instanceof Integer) {
            int start = ((Integer) args[1]).intValue();
            int count = ((Integer) args[2]).intValue();
            char[] text = (char[]) args[0];
            if (count > 0 && start >= 0 && start + count <= text.length && count <= 96) {
                return new String(text, start, count);
            }
        }
        return null;
    }

    private static boolean chargeFamily(String raw) {
        if (raw == null) {
            return false;
        }
        int index = indexOf(raw, -1);
        return index == 3 || index == 4 || index == 5;
    }

    private static boolean drawingTop() {
        ArrayList<View> stack = DRAWING.get();
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        for (int i = stack.size() - 1; i >= 0; i--) {
            View view = stack.get(i);
            if (view != null && (topCapsule(view) || islandNamed(view))) {
                return true;
            }
        }
        return false;
    }

    private static void applyDrawn(XC_MethodHook.MethodHookParam param) {
        Object[] args = param.args;
        if (args == null || args.length == 0 || args[0] == null) {
            return;
        }
        if (args[0] instanceof String) {
            String next = swap((String) args[0]);
            if (next != null) {
                args[0] = next;
            }
            return;
        }
        if (args[0] instanceof char[]) {
            if (args.length < 3 || !(args[1] instanceof Integer) || !(args[2] instanceof Integer)) {
                return;
            }
            int start = ((Integer) args[1]).intValue();
            int count = ((Integer) args[2]).intValue();
            char[] text = (char[]) args[0];
            if (count <= 0 || count > 96 || start < 0 || start + count > text.length) {
                return;
            }
            String next = swap(new String(text, start, count));
            if (next == null) {
                return;
            }
            args[0] = next.toCharArray();
            args[1] = Integer.valueOf(0);
            args[2] = Integer.valueOf(next.length());
            if (args.length > 4 && args[3] instanceof Integer && args[4] instanceof Integer) {
                args[3] = Integer.valueOf(0);
                args[4] = Integer.valueOf(next.length());
            }
            return;
        }
        if (args[0] instanceof CharSequence) {
            CharSequence cs = (CharSequence) args[0];
            if (args.length >= 3 && args[1] instanceof Integer && args[2] instanceof Integer) {
                int start = ((Integer) args[1]).intValue();
                int end = ((Integer) args[2]).intValue();
                if (start < 0 || end > cs.length() || end <= start || end - start > 96) {
                    return;
                }
                String next = swap(cs.toString());
                if (next == null) {
                    return;
                }
                args[0] = next;
                args[2] = Integer.valueOf(next.length());
                if (args.length > 4 && args[4] instanceof Integer) {
                    args[3] = Integer.valueOf(0);
                    args[4] = Integer.valueOf(next.length());
                }
                return;
            }
            String next = swap(cs.toString());
            if (next != null) {
                args[0] = next;
            }
        }
    }

    private static String swap(String raw) {
        if (raw == null) {
            return null;
        }
        int n = raw.length();
        if (n == 0 || n > 96) {
            return null;
        }
        int index = indexOf(raw, -1);
        if (index < 0) {
            return null;
        }
        String next = paint(ROWS[index], raw);
        if (next.equals(raw)) {
            return null;
        }
        if (!LOGGED[index]) {
            LOGGED[index] = true;
            XposedBridge.log("SettingsPlus: остров «" + raw + "» → «" + next + "»");
        }
        return next;
    }

    /** Что реально написано на виде, то и меняем. Не важно, каким методом текст положили. */
    private static void paintShown(TextView view) {
        if (Boolean.TRUE.equals(BUSY.get()) || view == null || !islandProcess()) {
            return;
        }
        CharSequence early = view.getText();
        String rawEarly = early == null ? "" : early.toString();
        if (view.getTag(TAG) == null && !worth(rawEarly)) {
            return;
        }
        boolean charge = chargeFamily(rawEarly);
        if (!charge && tile(view)) {
            return;
        }
        if (muteFamily(view)) {
            if (topCapsule(view)) {
                // Капсула сверху. Ниже этот же текст — заголовок списка, его не трогаем.
            } else if (shadeHeader(view)) {
                revertShade(view);
                return;
            }
        } else if (shadeHeader(view)) {
            revertShade(view);
            return;
        }
        CharSequence now = view.getText();
        if (now == null) {
            return;
        }
        String raw = now.toString();
        if (raw.length() == 0 || raw.length() > 96) {
            return;
        }
        int index = indexOf(raw, -1);
        if (index < 0) {
            return;
        }
        String next = paint(ROWS[index], raw);
        view.setTag(TAG, Integer.valueOf(index));
        remember(view);
        ensureReceiver(view.getContext());
        if (next.equals(raw)) {
            return;
        }
        BUSY.set(Boolean.TRUE);
        try {
            view.setText(next);
            view.setEllipsize(android.text.TextUtils.TruncateAt.END);
            view.setSelected(false);
            view.setHorizontallyScrolling(false);
            widen(view, next);
            if (!LOGGED[index]) {
                LOGGED[index] = true;
                XposedBridge.log("SettingsPlus: остров «" + raw + "» → «" + next + "»");
            }
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }


    private static final int WIDE = 0x51a71004;

    /** Прошивка сама мерит плашку. minWidth она не слушает, поэтому дописываем ширину после onMeasure. */
    private static void hookMeasure(ClassLoader loader) {
        try {
            Class<?> viewClass = XposedHelpers.findClass("android.view.View", loader);
            XposedBridge.hookAllMethods(viewClass, "onMeasure", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!islandProcess() || !(param.thisObject instanceof View)) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        if (view.getTag(WIDE) != Boolean.TRUE) {
                            return;
                        }
                        int width = view.getMeasuredWidth();
                        int height = view.getMeasuredHeight();
                        if (width <= 0 || height <= 0 || height > dp(view, 180)) {
                            return;
                        }
                        int grown = Math.round(width * 1.10f);
                        int least = width + dp(view, 10);
                        if (grown < least) {
                            grown = least;
                        }
                        java.lang.reflect.Method measure = android.view.View.class.getDeclaredMethod(
                                "setMeasuredDimension", int.class, int.class);
                        measure.setAccessible(true);
                        measure.invoke(view, Integer.valueOf(grown), Integer.valueOf(height));
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static int dp(View view, int value) {
        float density = view.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            density = 3f;
        }
        return Math.round(value * density);
    }

    /** Помечает плашку, чтобы onMeasure выдал ей больше места. Клип родителей снимается. */
    private static void markWide(View view) {
        if (view == null) {
            return;
        }
        view.setTag(WIDE, Boolean.TRUE);
        view.setClipToOutline(false);
        android.view.ViewParent parent = view.getParent();
        int guard = 0;
        while (parent instanceof View && guard < 6) {
            View box = (View) parent;
            String name = box.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("notification") || name.contains("shade") || name.contains("stackscroll")) {
                break;
            }
            int height = box.getHeight();
            if (height > dp(box, 200) && height > 0) {
                break;
            }
            box.setClipToOutline(false);
            if (box instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) box).setClipChildren(false);
                ((android.view.ViewGroup) box).setClipToPadding(false);
            }
            parent = box.getParent();
            guard++;
        }
        view.requestLayout();
    }

    private static final int WIDE_BASE = 0x51a71005;
    private static volatile long WIDE_AT;
    private static volatile float WIDE_X = -1f;
    private static Context appCtx;
    private static long islandTold;

    private static void tellIsland() {
        Context ctx = appCtx;
        if (ctx == null) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - islandTold < 400L) {
            return;
        }
        islandTold = now;
        try {
            android.content.Intent intent = new android.content.Intent("ru.nickstokes215.settings1plus.ISLAND");
            intent.setPackage("com.android.systemui");
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    /** Плашка получает кадр шире того, что выдала прошивка. Повторный layout от уже расширенной базы не растёт. */
    private static void hookLayout(ClassLoader loader) {
        try {
            Class<?> viewClass = XposedHelpers.findClass("android.view.View", loader);
            XposedBridge.hookAllMethods(viewClass, "layout", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!islandProcess() || !(param.thisObject instanceof View)) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        if (view.getTag(WIDE) != Boolean.TRUE || !islandNamed(view)) {
                            return;
                        }
                        int left = (Integer) param.args[0];
                        int top = (Integer) param.args[1];
                        int right = (Integer) param.args[2];
                        int bottom = (Integer) param.args[3];
                        int width = right - left;
                        int height = bottom - top;
                        if (width < dp(view, 28) || height < dp(view, 12) || height > dp(view, 72)
                                || width > dp(view, 260)) {
                            return;
                        }
                        int[] base = (int[]) view.getTag(WIDE_BASE);
                        if (base == null || width < base[0]) {
                            base = new int[] { width };
                            view.setTag(WIDE_BASE, base);
                        }
                        // Только вправо. «Зарядка» и «Батарея» чуть длиннее, хватает на две с половиной буквы.
                        int target = base[0] + dp(view, 22);
                        if (width >= target) {
                            return;
                        }
                        param.args[2] = Integer.valueOf(right + (target - width));
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void noteWideDraw(Object[] args) {
        WIDE_AT = android.os.SystemClock.uptimeMillis();
        tellIsland();
        if (args == null) {
            return;
        }
        for (int i = 1; i < args.length; i++) {
            if (args[i] instanceof Float) {
                float x = (Float) args[i];
                if (x > 0f && x < 4000f) {
                    WIDE_X = x;
                    return;
                }
            }
        }
    }

    /** Скругление капсулы рисуется отдельно от текста. Расширяем сам прямоугольник, иначе буквы режутся. */
    private static void hookRound(ClassLoader loader) {
        String[] names = new String[] {
                "android.graphics.Canvas",
                "android.graphics.BaseCanvas",
                "android.graphics.BaseRecordingCanvas",
                "android.graphics.RecordingCanvas",
                "android.view.RecordingCanvas",
                "android.view.GLES20RecordingCanvas"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> canvas = XposedHelpers.findClass(names[i], loader);
                XposedBridge.hookAllMethods(canvas, "drawRoundRect", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        stretchRound(param);
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static final ThreadLocal<Long> SHIFT_AT = new ThreadLocal<Long>();
    private static volatile float LAST_DX = 32f;

    /** «Зарядка» и «Батарея» рисуются от старого края и вылезают из плашки. Сдвиг вправо на букву. */
    private static void shiftWideDraw(XC_MethodHook.MethodHookParam param, String word) {
        if (!wideLabel(word) || drawingShade() || callerIsDialog()) {
            return;
        }
        if (!drawingTop() && !callerLooksCapsule()) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        Long prev = SHIFT_AT.get();
        if (prev != null && now - prev.longValue() < 12L) {
            return;
        }
        Object[] args = param.args;
        if (args == null || !(param.method instanceof java.lang.reflect.Method)) {
            return;
        }
        Class<?>[] types = ((java.lang.reflect.Method) param.method).getParameterTypes();
        int xIndex = -1;
        for (int i = 0; i < types.length - 1 && i + 1 < args.length; i++) {
            if (types[i] == float.class && types[i + 1] == float.class
                    && args[i] instanceof Float && args[i + 1] instanceof Float) {
                xIndex = i;
                break;
            }
        }
        if (xIndex < 0) {
            return;
        }
        android.graphics.Paint paint = null;
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof android.graphics.Paint) {
                paint = (android.graphics.Paint) args[i];
                break;
            }
        }
        float dx = 32f;
        if (paint != null) {
            if (paint.getTextAlign() == android.graphics.Paint.Align.RIGHT) {
                return;
            }
            float letter = paint.measureText("З") * 1.45f;
            if (letter >= 8f && letter <= 80f) {
                dx = letter;
            }
        }
        float x = ((Float) args[xIndex]).floatValue();
        args[xIndex] = Float.valueOf(x + dx);
        LAST_DX = dx;
        SHIFT_AT.set(Long.valueOf(now));
    }

    /** Свои короткие слова, для которых плашка шире. Остальной текст не двигаем. */
    private static boolean wideLabel(String word) {
        if (word == null) {
            return false;
        }
        String plain = norm(word);
        if (plain.length() == 0 || plain.length() > 24 || plain.indexOf('%') >= 0 || plain.contains("энерго")) {
            return false;
        }
        String low = norm(paint(ROWS[3], ROWS[3].original));
        String charge = norm(paint(ROWS[4], ROWS[4].original));
        return plain.equals(low) || plain.equals(charge)
                || plain.equals("зарядка") || plain.equals("батарея");
    }

    private static void stretchRound(XC_MethodHook.MethodHookParam param) {
        Object[] args = param.args;
        // Только пока рисуется капсула. Иначе тот же хук раздувает индикатор батареи на AOD.
        if (args == null || !islandProcess() || !drawingTop()) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (WIDE_AT == 0L || now - WIDE_AT > 500L) {
            return;
        }
        if (args.length >= 6 && args[0] instanceof Float && args[1] instanceof Float
                && args[2] instanceof Float && args[3] instanceof Float) {
            float left = (Float) args[0];
            float top = (Float) args[1];
            float right = (Float) args[2];
            float bottom = (Float) args[3];
            float[] next = growPill(param.thisObject, left, top, right, bottom);
            if (next == null) {
                return;
            }
            args[0] = Float.valueOf(next[0]);
            args[2] = Float.valueOf(next[1]);
            return;
        }
        if (args.length >= 1 && args[0] instanceof android.graphics.RectF) {
            android.graphics.RectF rect = (android.graphics.RectF) args[0];
            float[] next = growPill(param.thisObject, rect.left, rect.top, rect.right, rect.bottom);
            if (next == null) {
                return;
            }
            android.graphics.RectF copy = new android.graphics.RectF(next[0], rect.top, next[1], rect.bottom);
            args[0] = copy;
        }
    }

    /** null — это не плашка капсулы. Левый край не трогаем, запас только справа. */
    private static float[] growPill(Object canvas, float left, float top, float right, float bottom) {
        float width = right - left;
        float height = bottom - top;
        if (width < 100f || width > 640f || height < 28f || height > 160f) {
            return null;
        }
        if (width < height * 2.2f) {
            return null;
        }
        if (!statusBarY(canvas, top, bottom)) {
            return null;
        }
        float center = (left + right) / 2f;
        if (WIDE_X > 0f && Math.abs(center - WIDE_X) > 260f) {
            return null;
        }
        float extra = LAST_DX > 8f ? LAST_DX + 16f : 48f;
        return new float[] { left, right + extra };
    }

    /** Координаты холста переводим в экран. Индикатор AOD в середине сюда не попадает. */
    private static boolean statusBarY(Object canvas, float top, float bottom) {
        if (!(canvas instanceof android.graphics.Canvas)) {
            return top >= 0f && top < 180f;
        }
        float[] point = new float[] { 0f, (top + bottom) / 2f };
        ((android.graphics.Canvas) canvas).getMatrix().mapPoints(point);
        return point[1] >= 0f && point[1] < 420f;
    }

    /** «Зарядка» и «Батарея» длиннее заводских слов. Плашку расширяем, иначе скругление съедает первую букву. */
    private static boolean wideWord(String word) {
        if (word == null) {
            return false;
        }
        String plain = norm(word);
        return plain.contains("заряд") || plain.contains("батар") || plain.contains("энерго");
    }

    private static void widen(TextView view, String word) {
        if (view == null || word == null || word.length() == 0) {
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            density = 3f;
        }
        // Две буквы справа для «Зарядка» и «Батарея». Влево не растим.
        float extra = wideWord(word) ? 1.35f : 1.12f;
        int side = Math.round((wideWord(word) ? 14 : 8) * density);
        view.setPadding(Math.max(view.getPaddingLeft(), side), view.getPaddingTop(),
                Math.max(view.getPaddingRight(), side), view.getPaddingBottom());
        view.setEllipsize(null);
        view.setHorizontallyScrolling(false);
        int text = Math.round(view.getPaint().measureText(word));
        int need = Math.round(text * extra) + side * 2;
        if (view.getMinimumWidth() < need) {
            view.setMinimumWidth(need);
        }
        android.view.ViewParent parent = view.getParent();
        int guard = 0;
        while (parent instanceof View && guard < 8) {
            View box = (View) parent;
            String name = box.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("notification") || name.contains("shade") || name.contains("stackscroll")) {
                break;
            }
            int want = need + box.getPaddingLeft() + box.getPaddingRight() + Math.round(8 * density);
            if (box.getMinimumWidth() < want) {
                box.setMinimumWidth(want);
            }
            android.view.ViewGroup.LayoutParams lp = box.getLayoutParams();
            if (lp != null) {
                boolean tight = lp.width > 0 && lp.width < want;
                boolean wrap = lp.width == android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
                if (tight || (wideWord(word) && wrap)) {
                    lp.width = want;
                    box.setLayoutParams(lp);
                }
            }
            parent = box.getParent();
            guard++;
        }
        markWide(view);
        view.requestLayout();
    }

    /** Тот же запас, если слово нарисовали мимо TextView. */
    private static void widenDrawn(String word) {
        ArrayList<View> stack = DRAWING.get();
        if (stack == null || stack.isEmpty() || word == null) {
            return;
        }
        for (int i = stack.size() - 1; i >= 0; i--) {
            View view = stack.get(i);
            if (view instanceof TextView) {
                widen((TextView) view, word);
                return;
            }
        }
        View box = stack.get(stack.size() - 1);
        if (box == null) {
            return;
        }
        float density = box.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            density = 3f;
        }
        int want = Math.round(box.getWidth() * (wideWord(word) ? 1.35f : 1.12f));
        if (want < Math.round(96 * density)) {
            want = Math.round(96 * density);
        }
        if (box.getMinimumWidth() < want) {
            box.setMinimumWidth(want);
        }
        markWide(box);
    }

    private static void rewrite(XC_MethodHook.MethodHookParam param) {
        if (Boolean.TRUE.equals(BUSY.get()) || !islandProcess()) {
            return;
        }
        if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof CharSequence)) {
            return;
        }
        if (!(param.thisObject instanceof TextView)) {
            return;
        }
        TextView view = (TextView) param.thisObject;
        String raw = param.args[0].toString();
        if (raw.length() == 0 || raw.length() > 96) {
            return;
        }
        if (going(raw) && !shadeList(view) && !dialogWindow(view)) {
            markGoes();
            String word = paint(ROWS[4], raw);
            param.args[0] = word;
            widen(view, word);
            return;
        }
        if ((justGoes(raw) || shortSecond(raw)) && !shadeList(view) && !dialogWindow(view)
                && (capsulePiece(view) || nearTop(view) || islandNamed(view) || callerLooksCapsule())) {
            param.args[0] = "";
            return;
        }
        int tagged = -1;
        Object mark = view.getTag(TAG);
        if (mark instanceof Integer) {
            tagged = ((Integer) mark).intValue();
        }
        int index = indexOf(raw, tagged);
        if (index < 0) {
            return;
        }
        if (tile(view) && index != 3 && index != 4 && index != 5) {
            return;
        }
        if (!topCapsule(view) && shadeHeader(view)) {
            param.args[0] = ROWS[2].original;
            return;
        }
        apply(param, view, index, raw);
        final int found = index;
        view.post(() -> hold(view, found, 0));
    }

    private static void apply(XC_MethodHook.MethodHookParam param, TextView view, int index, String raw) {
        String next = paint(ROWS[index], raw);
        view.setTag(TAG, Integer.valueOf(index));
        remember(view);
        ensureReceiver(view.getContext());
        if (next.equals(raw)) {
            return;
        }
        param.args[0] = next;
    }

    private static void hold(TextView view, int index, int attempt) {
        try {
            if (view == null || tile(view) || (shadeHeader(view) && !topCapsule(view))) {
                if (view != null && shadeHeader(view) && !topCapsule(view)) {
                    revertShade(view);
                }
                return;
            }
            CharSequence now = view.getText();
            if (now == null) {
                return;
            }
            int again = indexOf(now.toString(), index);
            if (again < 0) {
                return;
            }
            String next = paint(ROWS[again], now.toString());
            view.setTag(TAG, Integer.valueOf(again));
            if (!next.equals(now.toString())) {
                BUSY.set(Boolean.TRUE);
                try {
                    view.setText(next);
                } finally {
                    BUSY.set(Boolean.FALSE);
                }
            }
            if (attempt < 2) {
                view.post(() -> hold(view, again, attempt + 1));
            }
        } catch (Throwable ignored) {
        }
    }

    /** Заголовок списка рисуется ниже. Капсула у верхнего края сюда не входит. */
    private static boolean drawingMuteShade() {
        ArrayList<View> stack = DRAWING.get();
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        for (int i = stack.size() - 1; i >= 0; i--) {
            View view = stack.get(i);
            if (topCapsule(view)) {
                return false;
            }
            if (shadeList(view) || shadeMuteView(view)) {
                return true;
            }
        }
        return false;
    }

    private static void forceMuteOriginal(XC_MethodHook.MethodHookParam param) {
        Object[] args = param.args;
        if (args == null || args.length == 0 || args[0] == null) {
            return;
        }
        String original = ROWS[2].original;
        if (args[0] instanceof String || args[0] instanceof CharSequence) {
            String raw = args[0].toString();
            if (!muteFamilyText(raw)) {
                return;
            }
            if (args.length >= 3 && args[1] instanceof Integer && args[2] instanceof Integer
                    && !(args[0] instanceof String)) {
                return;
            }
            args[0] = original;
            return;
        }
        if (args[0] instanceof char[] && args.length >= 3
                && args[1] instanceof Integer && args[2] instanceof Integer) {
            int start = ((Integer) args[1]).intValue();
            int count = ((Integer) args[2]).intValue();
            char[] text = (char[]) args[0];
            if (count <= 0 || start < 0 || start + count > text.length || count > 24) {
                return;
            }
            if (!muteFamilyText(new String(text, start, count))) {
                return;
            }
            args[0] = original.toCharArray();
            args[1] = Integer.valueOf(0);
            args[2] = Integer.valueOf(original.length());
        }
    }

    private static boolean shadeHeader(TextView view) {
        if (view == null || topCapsule(view) || !muteFamily(view)) {
            return false;
        }
        return shadeList(view);
    }

    /** Узкая подпись капсулы. Координаты на экране не смотрим: на шторке это и был тормоз. */
    private static boolean topCapsule(View view) {
        return view != null && islandNamed(view) && !shadeList(view);
    }

    private static boolean drawingIsland() {
        ArrayList<View> stack = DRAWING.get();
        return stack != null && !stack.isEmpty();
    }

    private static boolean shadeMuteView(View view) {
        if (view == null || topCapsule(view)) {
            return false;
        }
        int height = view.getHeight();
        if (height <= 0) {
            return false;
        }
        int[] loc = new int[2];
        try {
            view.getLocationOnScreen(loc);
        } catch (Throwable ignored) {
            return false;
        }
        float density = view.getResources().getDisplayMetrics().density;
        if (density <= 0f) {
            density = 3f;
        }
        return loc[1] > Math.round(170f * density);
    }

    private static boolean muteFamily(TextView view) {
        CharSequence now = view.getText();
        return now != null && muteFamilyText(now.toString());
    }

    private static boolean muteFamilyText(String raw) {
        if (raw == null) {
            return false;
        }
        String plain = norm(raw);
        if ("без звука".equals(plain) || "тишина".equals(plain)) {
            return true;
        }
        String custom = norm(paint(ROWS[2], ROWS[2].original));
        return custom.length() > 0 && plain.equals(custom);
    }

    private static boolean islandNamed(View view) {
        View walk = view;
        for (int i = 0; i < 10 && walk != null; i++) {
            String name = walk.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("seedling") || name.contains("capsule") || name.contains("fluid")
                    || name.contains("island") || name.contains("livealert")) {
                return true;
            }
            if (!(walk.getParent() instanceof View)) {
                break;
            }
            walk = (View) walk.getParent();
        }
        return false;
    }

    /** Заголовок «Без звука» в списке уведомлений. Капсулу сверху не считаем этим списком. */
    private static boolean drawingShade() {
        ArrayList<View> stack = DRAWING.get();
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        for (int i = stack.size() - 1; i >= 0; i--) {
            if (shadeList(stack.get(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean callerIsShade() {
        StackTraceElement[] trace = Thread.currentThread().getStackTrace();
        int limit = Math.min(trace.length, 36);
        for (int i = 0; i < limit; i++) {
            String name = trace[i].getClassName().toLowerCase(Locale.ROOT);
            if (name.contains("sectionheader") || name.contains("notificationsection")
                    || name.contains("notificationstack") || name.contains("stackscroll")
                    || name.contains("notificationlist") || name.contains("sectioner")
                    || name.contains("peoplehub") || name.contains("notificationshelf")) {
                return true;
            }
        }
        return false;
    }

    private static void revertShade(TextView view) {
        CharSequence now = view.getText();
        if (now == null) {
            return;
        }
        String raw = now.toString();
        for (int i = 0; i < ROWS.length; i++) {
            Row row = ROWS[i];
            if (raw.equals(row.original)) {
                return;
            }
            String replaced = paint(row, row.original);
            if (raw.equals(replaced)) {
                BUSY.set(Boolean.TRUE);
                try {
                    view.setText(row.original);
                } finally {
                    BUSY.set(Boolean.FALSE);
                }
                return;
            }
        }
    }

    private static boolean capsule(View view) {
        return view != null && !shadeList(view) && !tile(view);
    }

    private static boolean shadeList(View view) {
        View walk = view;
        for (int i = 0; i < 14 && walk != null; i++) {
            String name = walk.getClass().getName().toLowerCase(Locale.ROOT);
            if (name.contains("sectionheader") || name.contains("notificationsection")
                    || name.contains("notificationstack") || name.contains("stackscroll")
                    || name.contains("notificationlist") || name.contains("sectioner")
                    || name.contains("peoplehub") || name.contains("notificationshelf")) {
                return true;
            }
            String id = entryId(walk);
            if (id.contains("section") || id.contains("silent") || id.contains("notification_stack")) {
                return true;
            }
            android.view.ViewParent parent = walk.getParent();
            if (!(parent instanceof View)) {
                break;
            }
            walk = (View) parent;
        }
        return false;
    }

    private static boolean tile(View view) {
        android.view.ViewParent parent = view.getParent();
        for (int i = 0; i < 8 && parent != null; i++) {
            String name = parent.getClass().getName().toLowerCase(Locale.ROOT);
            if (name.contains("qstile") || name.contains("qs.tile") || name.contains("oplusqs")
                    || name.contains("quicksettings") || name.contains(".qs.")) {
                return true;
            }
            parent = parent.getParent();
        }
        return false;
    }

    private static String entryId(View view) {
        try {
            int id = view.getId();
            if (id == View.NO_ID || id == 0) {
                return "";
            }
            return view.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Плитка шторки. Её подписи этим хуком не трогаем. */
    private static boolean qsTile(TextView view) {
        try {
            android.view.ViewParent parent = view.getParent();
            for (int i = 0; i < 8 && parent != null; i++) {
                String name = parent.getClass().getName().toLowerCase(Locale.ROOT);
                if (name.contains("qstile") || name.contains("qs.tile") || name.contains("oplusqs")
                        || name.contains("quicksettings") || name.contains(".qs.")) {
                    return true;
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static int indexOf(String raw, int tagged) {
        if (tagged >= 0 && tagged < ROWS.length && ROWS[tagged].hit(raw)) {
            return tagged;
        }
        String plain = norm(raw);
        for (int i = 0; i < ROWS.length; i++) {
            if (ROWS[i].hit(plain) || ROWS[i].hit(raw)) {
                return i;
            }
        }
        return -1;
    }

    private static String paint(Row row, String raw) {
        boolean on = !"0".equals(flag(row.onKey, "1"));
        String word = flag(row.textKey, "");
        if (word.length() == 0 || "Режим энергосбережения".equals(word)) {
            word = row.fallback;
        }
        word = word.replace('\n', ' ').trim();
        if (!on) {
            return raw;
        }
        return word;
    }

    private static String norm(String raw) {
        String plain = raw.replace('\u00a0', ' ').replace('\u202f', ' ').replace('\n', ' ')
                .replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
        return plain;
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            Object prefs = clazz.getConstructor(String.class, String.class)
                    .newInstance("ru.nickstokes215.settings1plus", "targets");
            try {
                clazz.getMethod("reload").invoke(prefs);
            } catch (Throwable ignored) {
            }
            Object value = clazz.getMethod("getString", String.class, String.class).invoke(prefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static void remember(TextView view) {
        for (int i = SEEN.size() - 1; i >= 0; i--) {
            TextView has = SEEN.get(i).get();
            if (has == null) {
                SEEN.remove(i);
                continue;
            }
            if (has == view) {
                return;
            }
        }
        if (SEEN.size() > 32) {
            SEEN.remove(0);
        }
        SEEN.add(new WeakReference<TextView>(view));
    }

    private static void repaint() {
        BUSY.set(Boolean.TRUE);
        try {
            for (int i = SEEN.size() - 1; i >= 0; i--) {
                TextView view = SEEN.get(i).get();
                if (view == null) {
                    SEEN.remove(i);
                    continue;
                }
                Object mark = view.getTag(TAG);
                if (!(mark instanceof Integer)) {
                    continue;
                }
                int index = ((Integer) mark).intValue();
                if (index < 0 || index >= ROWS.length) {
                    continue;
                }
                CharSequence now = view.getText();
                if (now == null) {
                    continue;
                }
                String next = paint(ROWS[index], now.toString());
                if (!next.equals(now.toString())) {
                    view.setText(next);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    private static void ensureReceiver(Context context) {
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        appCtx = app;
        PrefsBus.pull(app);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                try {
                    PrefsBus.take(intent);
                    repaint();
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(QsLabels.REFRESH);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            receiverOn = true;
        } catch (Throwable ignored) {
        }
    }

    private static final class Row {
        final int index;
        final String onKey;
        final String textKey;
        final String original;
        final String fallback;
        final String key;
        final String[] extra;

        Row(int index, String onKey, String textKey, String original, String fallback, String key, String... extra) {
            this.index = index;
            this.onKey = onKey;
            this.textKey = textKey;
            this.original = original;
            this.fallback = fallback;
            this.key = key;
            this.extra = extra;
        }

        boolean hit(String raw) {
            String plain = norm(raw);
            boolean hit = plain.equals(key) || plain.equals(norm(original)) || plain.equals(norm(fallback));
            if (!hit && extra != null) {
                for (int i = 0; i < extra.length; i++) {
                    if (plain.equals(norm(extra[i]))) {
                        hit = true;
                        break;
                    }
                }
            }
            if (!hit && index == 3 && plain.contains("низк") && (plain.contains("заря") || plain.contains("зарядк"))) {
                int words = 1;
                for (int w = 0; w < plain.length(); w++) {
                    if (plain.charAt(w) == ' ') {
                        words++;
                    }
                }
                hit = words <= 2 && plain.length() <= 22 && plain.indexOf('%') < 0 && plain.indexOf('.') < 0;
            }
            if (!hit && index == 4 && (plain.contains("заряд") || plain.contains("заря"))
                    && (plain.contains("идет") || plain.contains("идёт") || plain.equals("зарядка"))) {
                hit = plain.length() <= 22 && plain.indexOf('%') < 0 && plain.indexOf('.') < 0;
            }
            if (!hit && index == 5 && plain.contains("рекоменд") && plain.contains("энергосбереж")) {
                hit = true;
            }
            if (hit) {
                return true;
            }
            String custom = flag(textKey, "");
            if (custom.length() > 0 && plain.equals(norm(custom))) {
                return true;
            }
            return index == 3 && plain.equals("низкий заряд");
        }
    }
}
