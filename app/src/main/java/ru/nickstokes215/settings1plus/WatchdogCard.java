package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Карточка «Сетевой сторож» в общем стиле экрана модуля. */
public final class WatchdogCard {

    private WatchdogCard() {
    }

    public static LinearLayout build(final Context ctx) {
        Look.apply(ctx);
        final LinearLayout card = column(ctx);
        int pad = dp(ctx, 16);
        card.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.card);
        bg.setCornerRadius(dp(ctx, 18));
        card.setBackground(bg);

        card.addView(label(ctx, "Сеть"));
        card.addView(title(ctx, "Сетевой сторож"));
        card.addView(gap(ctx, body(ctx, "Что это и зачем нужно", true)));
        card.addView(body(ctx,
                "Приложения вроде Grok при смене Wi-Fi/LTE, переподключении VPN или после сна часто теряют связь, хотя интернет работает — внутри процесса зависают старые сетевые сокеты. «Сетевой сторож» отслеживает такие обрывы и восстанавливает соединение.",
                false));
        card.addView(gap(ctx, body(ctx,
                "Режимы работы (взаимозаменяемые, работает строго один):\n"
                        + "• LSPosed (по умолчанию) — активное лечение внутри приложения. Перехватывает смену сети прямо в процессе приложения и мягко сбрасывает зависшие сокеты, чтобы клиент сам переподключился без закрытия. Минимальный расход батареи; требует добавить пакет в Scope в LSPosed Manager и перезапустить приложение.\n"
                        + "• Root (резерв) — внешний контроль через ядро Android. Не внедряется в код приложения и не зависит от его обновлений. Снаружи проверяет доступность сервера, считает живые и зависшие сокеты в /proc/net и читает сетевые ошибки в logcat. Показывает статус в шторке и умеет перезапускать зависшее приложение.",
                false)));

        final TextView status = title(ctx, "Не запущен");
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        card.addView(gap(ctx, status));
        final TextView detail = body(ctx, "Режим ещё не выбран.", false);
        card.addView(detail);
        final TextView warn = body(ctx,
                "Хук LSPosed не активен в целевом приложении. Добавьте пакет в Scope в LSPosed Manager и перезапустите приложение — либо переключитесь на резервный режим Root",
                false);
        warn.setTextColor(0xFFE24B4B);
        card.addView(gap(ctx, warn));

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button check = button(ctx, "Проверить сейчас", Look.onAccent, Look.accent);
        Button restart = button(ctx, "Перезапустить приложение", Look.text, Look.chip);
        equalPair(check, Tr.t("Проверить") + "\n" + Tr.t("сейчас"));
        equalPair(restart, Tr.t("Перезапустить") + "\n" + Tr.t("приложение"));
        check.setOnClickListener(v -> {
            WatchdogControl.checkNow(ctx);
            Toast.makeText(ctx, Tr.t("Проверяю"), Toast.LENGTH_SHORT).show();
        });
        restart.setOnClickListener(v -> WatchdogControl.restartApp(ctx));
        buttons.addView(check, pairSlot(ctx, 0));
        buttons.addView(restart, pairSlot(ctx, dp(ctx, 8)));
        card.addView(gap(ctx, buttons));

        final TextView modeHint = body(ctx, "", false);
        final LinearLayout rootBox = column(ctx);

        Switch master = toggle(ctx, "Включить сетевой сторож", WatchdogControl.enabled(ctx));
        master.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(ctx, WatchdogControl.KEY_ENABLED, checked ? "1" : "0");
            button.setText(Tr.t("Включить сетевой сторож") + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
            WatchdogControl.apply(ctx);
        });
        card.addView(gap(ctx, master));

        card.addView(gap(ctx, caption(ctx, "Режим")));
        LinearLayout modes = new LinearLayout(ctx);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        final Button lsposed = button(ctx, "LSPosed", Look.onAccent, Look.accent);
        final Button root = button(ctx, "Root", Look.text, Look.chip);
        Runnable paint = () -> {
            boolean rootMode = WatchdogControl.MODE_ROOT.equals(WatchdogControl.mode(ctx));
            paintChip(lsposed, !rootMode);
            paintChip(root, rootMode);
            modeHint.setText(rootMode
                    ? Tr.t("Снаружи: HTTP, /proc/net и logcat. В процесс приложения хук не лезет.")
                    : Tr.t("Внутри процесса: смена сети закрывает старые сокеты. Пакет должен быть в области LSPosed."));
            rootBox.setVisibility(rootMode ? View.VISIBLE : View.GONE);
        };
        lsposed.setOnClickListener(v -> {
            TargetStore.put(ctx, WatchdogControl.KEY_MODE, WatchdogControl.MODE_LSPOSED);
            paint.run();
            WatchdogControl.apply(ctx);
        });
        root.setOnClickListener(v -> {
            TargetStore.put(ctx, WatchdogControl.KEY_MODE, WatchdogControl.MODE_ROOT);
            paint.run();
            WatchdogControl.apply(ctx);
        });
        modes.addView(lsposed, weight(ctx, 0));
        modes.addView(root, weight(ctx, dp(ctx, 8)));
        card.addView(modes);
        card.addView(modeHint);
        paint.run();

        card.addView(gap(ctx, caption(ctx, "Пакет")));
        EditText pkg = field(ctx, WatchdogControl.pkg(ctx), "ai.x.grok");
        remember(ctx, pkg, WatchdogControl.KEY_PKG);
        card.addView(pkg);

        card.addView(gap(ctx, caption(ctx, "Адрес проверки канала")));
        EditText url = field(ctx, WatchdogControl.url(ctx), "https://grok.com");
        remember(ctx, url, WatchdogControl.KEY_URL);
        card.addView(url);

        Switch note = toggle(ctx, "Уведомление в шторке", WatchdogControl.showNote(ctx));
        note.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(ctx, WatchdogControl.KEY_NOTE, checked ? "1" : "0");
            button.setText(Tr.t("Уведомление в шторке") + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
            WatchdogControl.apply(ctx);
        });
        card.addView(gap(ctx, note));

        Switch auto = toggle(ctx, "Авто-перезапуск при зависании", WatchdogControl.autoRestart(ctx));
        auto.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(ctx, WatchdogControl.KEY_AUTO, checked ? "1" : "0");
            button.setText(Tr.t("Авто-перезапуск при зависании") + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
        });
        card.addView(gap(ctx, auto));

        card.addView(gap(ctx, caption(ctx, "Сбоев подряд до перезапуска")));
        EditText threshold = field(ctx, Integer.toString(WatchdogControl.threshold(ctx)), "2");
        remember(ctx, threshold, WatchdogControl.KEY_THRESHOLD);
        card.addView(threshold);
        card.addView(body(ctx, "Между авто-перезапусками пауза не меньше 120 секунд. При статусе «Нет маршрута» перезапуск запрещён.", false));

        rootBox.addView(gap(ctx, caption(ctx, "Интервал проверки, секунды")));
        EditText interval = field(ctx, Integer.toString(WatchdogControl.intervalSec(ctx)), "30");
        remember(ctx, interval, WatchdogControl.KEY_INTERVAL);
        rootBox.addView(interval);
        Switch screen = toggle(ctx, "Проверять только при включённом экране", WatchdogControl.screenOnly(ctx));
        screen.setOnCheckedChangeListener((button, checked) -> {
            TargetStore.put(ctx, WatchdogControl.KEY_SCREEN, checked ? "1" : "0");
            button.setText(Tr.t("Проверять только при включённом экране")
                    + (checked ? Tr.t(": включено") : Tr.t(": отключено")));
            WatchdogControl.apply(ctx);
        });
        rootBox.addView(gap(ctx, screen));
        card.addView(rootBox);

        final Handler handler = new Handler(Looper.getMainLooper());
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                paintStatus(ctx, status, detail, warn);
                if (card.isAttachedToWindow()) {
                    handler.postDelayed(this, 2000L);
                }
            }
        };
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                handler.post(refresh);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                handler.removeCallbacks(refresh);
            }
        });
        paintStatus(ctx, status, detail, warn);
        return card;
    }

    private static void paintStatus(Context ctx, TextView status, TextView detail, TextView warn) {
        String code = TargetStore.get(ctx, WatchdogControl.KEY_STATUS, WatchdogControl.ST_STOPPED);
        String title;
        int color;
        if (WatchdogControl.ST_ONLINE.equals(code)) {
            title = "Онлайн";
            color = 0xFF3DDC84;
        } else if (WatchdogControl.ST_IDLE.equals(code)) {
            title = "Спит в фоне";
            color = 0xFFE6B325;
        } else if (WatchdogControl.ST_NET.equals(code)) {
            title = "Нет маршрута";
            color = 0xFFE24B4B;
        } else if (WatchdogControl.ST_BROKEN.equals(code)) {
            title = "Отвалился";
            color = 0xFFE24B4B;
        } else {
            title = "Не запущен";
            color = 0xFF9AA0A6;
            code = WatchdogControl.ST_STOPPED;
        }
        status.setText(Tr.t(title));
        status.setTextColor(color);
        String mode = WatchdogControl.MODE_ROOT.equals(WatchdogControl.mode(ctx)) ? "Root" : "LSPosed";
        String tcp = TargetStore.get(ctx, WatchdogControl.KEY_TCP, "");
        String quic = TargetStore.get(ctx, WatchdogControl.KEY_QUIC, "");
        String javaN = TargetStore.get(ctx, WatchdogControl.KEY_JAVA, "");
        if (tcp.length() == 0) {
            tcp = "—";
        }
        if (quic.length() == 0) {
            quic = "—";
        }
        long last = 0L;
        try {
            last = Long.parseLong(TargetStore.get(ctx, WatchdogControl.KEY_LAST, "0"));
        } catch (Throwable ignored) {
        }
        String clock = last <= 0L ? "—" : new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(last));
        String sockets = "TCP " + tcp + " / QUIC " + quic;
        if (javaN.length() > 0 && !"0".equals(javaN)) {
            sockets = sockets + " · Java " + javaN;
        }
        String action = TargetStore.get(ctx, WatchdogControl.KEY_ACTION, "");
        detail.setText(mode + " · " + sockets + " · " + clock + (action.length() == 0 ? "" : "\n" + action));
        boolean needHook = WatchdogControl.enabled(ctx)
                && WatchdogControl.MODE_LSPOSED.equals(WatchdogControl.mode(ctx));
        long beat = WatchdogControl.lastBeat(ctx);
        boolean silent = beat <= 0L || System.currentTimeMillis() - beat > 25000L;
        warn.setVisibility(needHook && silent ? View.VISIBLE : View.GONE);
        if (WatchdogControl.ST_STOPPED.equals(code) && !WatchdogControl.enabled(ctx)) {
            status.setText(Tr.t("Выключен"));
        }
    }

    private static void paintChip(Button button, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(on ? Look.accent : Look.chip);
        bg.setCornerRadius(48f);
        bg.setStroke(1, Look.stroke);
        button.setBackground(bg);
        button.setTextColor(on ? Look.onAccent : Look.text);
    }

    private static void remember(Context ctx, EditText edit, String key) {
        edit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                TargetStore.put(ctx, key, s == null ? "" : s.toString().trim());
            }
        });
        edit.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                WatchdogControl.apply(ctx);
            }
        });
    }

    private static Switch toggle(Context ctx, String title, boolean on) {
        Switch view = new Switch(ctx);
        view.setChecked(on);
        view.setText(Tr.t(title) + (on ? Tr.t(": включено") : Tr.t(": отключено")));
        view.setTextColor(Look.text);
        view.setTypeface(Look.face);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        return view;
    }

    private static LinearLayout column(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private static TextView label(Context ctx, String text) {
        TextView view = new TextView(ctx);
        view.setText(Tr.t(text).toUpperCase(Locale.ROOT));
        view.setTextColor(Look.accent);
        view.setTypeface(Look.face);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setLetterSpacing(0.08f);
        return view;
    }

    private static TextView title(Context ctx, String text) {
        TextView view = new TextView(ctx);
        view.setText(Tr.t(text));
        view.setTextColor(Look.text);
        view.setTypeface(android.graphics.Typeface.create(Look.face, android.graphics.Typeface.BOLD));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        return view;
    }

    private static TextView caption(Context ctx, String text) {
        TextView view = body(ctx, text, false);
        view.setTextColor(Look.muted);
        return view;
    }

    private static TextView body(Context ctx, String text, boolean bold) {
        TextView view = new TextView(ctx);
        view.setText(Tr.t(text));
        view.setTextColor(Look.body);
        view.setTypeface(bold
                ? android.graphics.Typeface.create(Look.face, android.graphics.Typeface.BOLD)
                : Look.face);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, bold ? 16 : 15);
        return view;
    }

    private static EditText field(Context ctx, String value, String hint) {
        EditText edit = new EditText(ctx);
        edit.setText(value);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setTextColor(Look.text);
        edit.setHintTextColor(Look.muted);
        edit.setTypeface(Look.face);
        edit.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Look.field);
        bg.setCornerRadius(dp(ctx, 12));
        bg.setStroke(dp(ctx, 1), Look.stroke);
        edit.setBackground(bg);
        edit.setSaveEnabled(false);
        return edit;
    }

    private static Button button(Context ctx, String text, int ink, int fill) {
        Button button = new Button(ctx);
        button.setText(Tr.t(text));
        button.setAllCaps(false);
        button.setTextColor(ink);
        button.setTypeface(Look.face);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(ctx, 48));
        button.setMinimumHeight(dp(ctx, 48));
        button.setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6));
        button.setMaxLines(1);
        button.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, TypedValue.COMPLEX_UNIT_SP);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(ctx, 24));
        bg.setStroke(dp(ctx, 1), Look.stroke);
        button.setBackground(bg);
        return button;
    }

    private static void equalPair(Button button, String text) {
        button.setText(text);
        button.setSingleLine(false);
        button.setMaxLines(2);
        button.setMinLines(2);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        button.setAutoSizeTextTypeWithDefaults(0);
    }

    private static LinearLayout.LayoutParams pairSlot(Context ctx, int left) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(ctx, 64), 1f);
        lp.leftMargin = left;
        return lp;
    }

    private static LinearLayout.LayoutParams weight(Context ctx, int left) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = left;
        return lp;
    }

    private static View gap(Context ctx, View child) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 8);
        child.setLayoutParams(lp);
        return child;
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
