package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Окно в самом модуле. Рисует, что опция сделает на телефоне.
 * Это не скриншот системы, а схема, чтобы было видно смысл до включения.
 */
public final class ScenePreview {

    private ScenePreview() {
    }

    public static void show(Activity activity, String kind) {
        Tr.attach(activity);
        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Look.bg);
        int pad = dp(activity, 16);
        box.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(activity);
        title.setText(Tr.t(titleOf(kind)));
        title.setTextColor(Look.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        box.addView(title);
        TextView lead = new TextView(activity);
        lead.setText(Tr.t(leadOf(kind)));
        lead.setTextColor(Look.body);
        lead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        lead.setPadding(0, dp(activity, 8), 0, dp(activity, 10));
        box.addView(lead);
        Stage stage = new Stage(activity, kind);
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 220));
        box.addView(stage, stageLp);
        Button close = new Button(activity);
        close.setText(Tr.t("Закрыть"));
        close.setTextColor(Look.onAccent);
        close.setBackgroundColor(Look.accent);
        close.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dp(activity, 12);
        box.addView(close, closeLp);
        dialog.setContentView(box);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dialog.getWindow().setGravity(Gravity.CENTER);
        }
    }

    private static String titleOf(String kind) {
        if ("idle".equals(kind)) return Tr.t("Простой приложений");
        if ("grid".equals(kind)) return Tr.t("Сетка календаря");
        if ("rings".equals(kind)) return Tr.t("Кольца вокруг выреза");
        if ("seconds".equals(kind)) return Tr.t("Секунды на блокировке");
        if ("desk".equals(kind)) return Tr.t("Двойное нажатие");
        if ("shade".equals(kind)) return Tr.t("Дата в шторке");
        if ("ticker".equals(kind)) return Tr.t("Тикер в шапке");
        if ("traffic".equals(kind)) return Tr.t("Трафик на панели");
        if ("side".equals(kind)) return Tr.t("Кнопка «Все»");
        if ("pct".equals(kind)) return Tr.t("Проценты на ползунке");
        if ("actions".equals(kind)) return Tr.t("Кнопки уведомления");
        if ("hz".equals(kind)) return Tr.t("Цифра герц");
        if ("wifi".equals(kind)) return Tr.t("Уровень сигнала");
        if ("airplane".equals(kind)) return Tr.t("Что гасит авиарежим");
        if ("cast".equals(kind)) return Tr.t("Подтверждение трансляции");
        if ("msaa".equals(kind)) return Tr.t("Сглаживание 4x MSAA");
        if ("dark".equals(kind)) return Tr.t("Принудительная тёмная тема");
        if ("avatar".equals(kind)) return Tr.t("Аватар и меню питания");
        if ("restart".equals(kind)) return Tr.t("Перезапуск приложения");
        if ("system".equals(kind)) return Tr.t("Системные настройки");
        if ("icons".equals(kind)) return Tr.t("Пакет значков");
        if ("backup".equals(kind)) return Tr.t("Резервная копия");
        if ("qs".equals(kind)) return Tr.t("Названия плиток");
        if ("island".equals(kind)) return Tr.t("Капсула");
        if ("sticky".equals(kind)) return Tr.t("Не смахивать");
        if ("theme".equals(kind)) return Tr.t("Тема модуля");
        if ("launcher".equals(kind)) return Tr.t("Значок в меню");
        if ("alias".equals(kind)) return Tr.t("Имена и значки");
        if ("order".equals(kind)) return Tr.t("Порядок сегментов");
        if ("status".equals(kind)) return Tr.t("Статус-бар");
        if ("nav".equals(kind)) return Tr.t("Кнопки навигации");
        if ("lock".equals(kind)) return Tr.t("Экран блокировки");
        if ("pass".equals(kind)) return Tr.t("Пароль Wi-Fi");
        if ("aodnotes".equals(kind)) return Tr.t("Значки на AOD");
        if ("recents".equals(kind)) return Tr.t("Недавние");
        if ("music".equals(kind)) return Tr.t("Музыка в капсуле");
        if ("volume".equals(kind)) return Tr.t("Громкость + и −");
        if ("confirm".equals(kind)) return Tr.t("Спрашивать перед переключением");
        if ("killback".equals(kind)) return Tr.t("Закрытие удержанием «Назад»");
        if ("usb".equals(kind)) return Tr.t("Отладка по USB");
        if ("adb".equals(kind)) return Tr.t("Отладка по Wi-Fi");
        return Tr.t("Как это выглядит");
    }

    private static String leadOf(String kind) {
        if ("idle".equals(kind)) {
            return Tr.t("На странице «О приложении» остаётся «Остановить работу приложения при простое». В разрешениях прячется повтор того же тумблера: «Приостановить работу в неактивный период».");
        }
        if ("grid".equals(kind)) {
            return Tr.t("По очереди: цифра у края, цифра в середине, рамка клетки, зазор столбцов, шапка Пн–Вс. Это схема, не сам AOD.");
        }
        if ("rings".equals(kind)) {
            return Tr.t("Голубое — звонок, зелёное — SMS, пурпурное — Gmail, фиолетовое — ProfiMail. Кольца вложены друг в друга целиком, пополам не делятся.");
        }
        if ("seconds".equals(kind)) {
            return Tr.t("Крупные часы заблокированного экрана получают секунды и тикают каждую секунду. Часы AOD и часы в статус-баре остаются как были.");
        }
        if ("desk".equals(kind)) {
            return Tr.t("Два быстрых касания пустого места страницы открывают недавние. Значок, папка, виджет и док не считаются. Одно касание и листание страниц не перехватываются.");
        }
        if ("shade".equals(kind)) {
            return Tr.t("Короткая дата в шапке шторки становится полной. Шаблон можно сменить. К тикеру и к часам это не относится.");
        }
        if ("ticker".equals(kind)) {
            return Tr.t("В шапке шторки, слева, имя того, что сейчас звучит или пришло. Уведомление важнее музыки. На внутреннем экране строки остаются слева.");
        }
        if ("traffic".equals(kind)) {
            return Tr.t("Правая строка раскрытой панели. Можно оставить системную, показать день, месяц, оба числа или спрятать.");
        }
        if ("side".equals(kind)) {
            return Tr.t("Внизу умной боковой панели есть кнопка «Все». По умолчанию модуль её убирает. Подписи кнопок можно сделать мельче или крупнее.");
        }
        if ("recents".equals(kind)) {
            return Tr.t("После загрузки карточки уезжают, как от кнопки «Закрыть все». Открытое приложение обычно остаётся. Это схема, не сам список.");
        }
        if ("pct".equals(kind)) {
            return Tr.t("На ползунке яркости и громкости появляется цифра. На тонкой полоске её нет: не помещается. Можно показывать только пока палец двигает.");
        }
        if ("actions".equals(kind)) {
            return Tr.t("Кнопки под уведомлением становятся шире и не упираются в скругление. Входящий звонок модуль не трогает.");
        }
        if ("hz".equals(kind)) {
            return Tr.t("В углу появляется текущая частота. Сами герцы это не меняет: 60 останется 60, 120 останется 120.");
        }
        if ("wifi".equals(kind)) {
            return Tr.t("У строки сети появляется уровень сигнала. Сам Wi-Fi не включается и не выключается.");
        }
        if ("airplane".equals(kind)) {
            return Tr.t("Авиарежим гасит только отмеченное: сотовую, Wi-Fi, Bluetooth, NFC. Неотмеченное остаётся. Диалог в Настройках спрашивает то же самое.");
        }
        if ("cast".equals(kind)) {
            return Tr.t("Системный запрос «показать экран» закрывается сам: выбирается весь экран и нажимается «Начать». Так спрашивают Связь с Windows, AnyDesk и видеозвонок.");
        }
        if ("msaa".equals(kind)) {
            return Tr.t("Края на старом OpenGL становятся мягче. Это не повышает герцы и не трогает Vulkan.");
        }
        if ("dark".equals(kind)) {
            return Tr.t("Приложение без своей тёмной темы рисуется тёмным. Системный тумблер яркости при этом не переключается.");
        }
        if ("avatar".equals(kind)) {
            return Tr.t("Удержание кружка пользователя в шапке раскрытой шторки открывает меню питания. Короткий тап остаётся как был.");
        }
        if ("restart".equals(kind)) {
            return Tr.t("Кнопка во всю ширину под рядом «Открыть». Нажатие гасит приложение и спутников, ждёт 2 секунды и открывает его заново.");
        }
        if ("system".equals(kind)) return Tr.t("В список Настроек добавляется свой пункт. Он стоит среди остальных, это один список, не отдельное окно.");
        if ("backup".equals(kind)) return Tr.t("Экспорт пишет все настройки модуля в один файл. Импорт раскладывает их обратно.");
        if ("qs".equals(kind)) return Tr.t("Подпись плитки в шторке меняется на свою. Ищется по тексту, который уже нарисован.");
        if ("launcher".equals(kind)) return Tr.t("Значок «Настройки 1+» в меню приложений можно спрятать.");
        if ("sticky".equals(kind)) return Tr.t("Обычное уведомление уходит по смахиванию. Защищённое сдвигается и возвращается на место.");
        if ("alias".equals(kind)) return Tr.t("Имя и значок приложения меняются на свои. Пример: Камера становится Фото.");
        if ("order".equals(kind)) return Tr.t("Сегменты этого экрана меняются местами. Тянешь за ⋮⋮, список на главной модуля перестраивается сразу.");
        if ("pass".equals(kind)) return Tr.t("На экране сохранённой сети есть строка «Пароль». Отключённая строка не рисуется и пароль не читает.");
        if ("aodnotes".equals(kind)) return Tr.t("На погашенном экране модуль рисует свой ряд значков поверх системного. Это дополнительный слой, не замена штатной полосы.");
        if ("status".equals(kind)) return Tr.t("Значки полосы крупнее или мельче, в одну или две строки. Сбоку можно поставить оператора, сеть и градусы.");
        if ("nav".equals(kind)) return Tr.t("Удержание «Недавние» и двойной тап «Домой». Пока выбрано «Ничего», кнопки системные.");
        if ("lock".equals(kind)) return Tr.t("Календарь месяца на выбранном месте. Сам по экрану не ездит.");
        if ("music".equals(kind)) return Tr.t("Короткий тап открывает плавающее окно паузы и перемотки. Удержание открывает само приложение. Пока тумблер выключен, всё наоборот, как в системе.");
        if ("volume".equals(kind)) return Tr.t("Шесть положений: портрет, альбом кнопками сверху и альбом кнопками снизу, отдельно для крышки и для раскрытого экрана. У каждого своя пара «громче» и «тише».");
        if ("confirm".equals(kind)) return Tr.t("Перед сменой Wi-Fi, авиарежима, Bluetooth, геолокации или NFC появляется вопрос. Выключенный пункт переключается сразу.");
        if ("killback".equals(kind)) return Tr.t("Палец держит «Назад» дольше порога. Приложение в фокусе гаснет, короткое нажатие остаётся обычным «Назад».");
        if ("usb".equals(kind)) return Tr.t("Тумблер пишет development_settings_enabled и adb_enabled. Выключение гасит только adb_enabled. Окно разрешения компьютера на первом кабеле остаётся системным.");
        if ("adb".equals(kind)) return Tr.t("Без отдельного порта вызывается служба adb. Порт 5555 поднимает adbd и оставляет USB-отладку включённой. Это схема, не сам порт.");
        return Tr.t("Схема того, что делает этот пункт. Это не скриншот системы.");
    }

    private static int dp(Activity activity, int value) {
        Tr.attach(activity);
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static final class Stage extends View {
        private final String kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Stage(Activity activity, String kind) {
            super(activity);
            this.kind = kind;
            setBackgroundColor(0xFF101010);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            long t = SystemClock.uptimeMillis();
            float phase = (t % 4000L) / 4000f;
            int w = getWidth();
            int h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF101010);
            canvas.drawRect(0, 0, w, h, paint);
            if ("rings".equals(kind)) drawRings(canvas, w, h, phase);
            else if ("idle".equals(kind)) drawIdle(canvas, w, h);
            else if ("grid".equals(kind)) drawGrid(canvas, w, h, phase);
            else if ("seconds".equals(kind)) drawSeconds(canvas, w, h);
            else if ("desk".equals(kind)) drawDesk(canvas, w, h, phase);
            else if ("shade".equals(kind)) drawShade(canvas, w, h, phase);
            else if ("ticker".equals(kind)) drawTicker(canvas, w, h, phase);
            else if ("traffic".equals(kind)) drawTraffic(canvas, w, h, phase);
            else if ("side".equals(kind)) drawSide(canvas, w, h, phase);
            else if ("pct".equals(kind)) drawPct(canvas, w, h, phase);
            else if ("actions".equals(kind)) drawActions(canvas, w, h, phase);
            else if ("hz".equals(kind)) drawHz(canvas, w, h, phase);
            else if ("wifi".equals(kind)) drawWifi(canvas, w, h);
            else if ("airplane".equals(kind)) drawAirplane(canvas, w, h, phase);
            else if ("cast".equals(kind)) drawCast(canvas, w, h, phase);
            else if ("msaa".equals(kind)) drawMsaa(canvas, w, h, phase);
            else if ("dark".equals(kind)) drawDark(canvas, w, h, phase);
            else if ("avatar".equals(kind)) drawAvatar(canvas, w, h, phase);
            else if ("restart".equals(kind)) drawRestart(canvas, w, h, phase);
            else if ("status".equals(kind)) drawStatus(canvas, w, h, phase);
            else if ("nav".equals(kind)) drawNav(canvas, w, h, phase);
            else if ("lock".equals(kind)) drawLock(canvas, w, h, phase);
            else if ("system".equals(kind)) drawSystem(canvas, w, h, phase);
            else if ("order".equals(kind)) drawOrder(canvas, w, h, phase);
            else if ("pass".equals(kind)) drawPass(canvas, w, h, phase);
            else if ("sticky".equals(kind)) drawSticky(canvas, w, h, phase);
            else if ("alias".equals(kind)) drawAlias(canvas, w, h, phase);
            else if ("aodnotes".equals(kind)) drawAodNotes(canvas, w, h, phase);
            else if ("recents".equals(kind)) drawRecents(canvas, w, h, phase);
            else if ("music".equals(kind)) drawMusic(canvas, w, h, phase);
            else if ("volume".equals(kind)) drawVolume(canvas, w, h, phase);
            else if ("confirm".equals(kind)) drawConfirm(canvas, w, h, phase);
            else if ("killback".equals(kind)) drawKillBack(canvas, w, h, phase);
            else drawPlain(canvas, w, h);
            postInvalidateDelayed(40L);
        }

        private void drawRecents(Canvas canvas, int w, int h, float phase) {
            String[] names = {Tr.t("Хром"), Tr.t("Почта"), Tr.t("Карты")};
            float leave = phase < 0.45f ? 0f : Math.min(1f, (phase - 0.45f) / 0.4f);
            for (int i = 0; i < names.length; i++) {
                float slide = leave * w * (0.35f + i * 0.12f);
                float left = w * (0.08f + i * 0.3f) + slide;
                float alpha = 1f - leave;
                paint.setColor(Color.argb((int) (255 * alpha), 42, 46, 54));
                canvas.drawRoundRect(left, h * 0.28f, left + w * 0.26f, h * 0.72f, 24, 24, paint);
                paint.setColor(Color.argb((int) (255 * alpha), 255, 255, 255));
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(h * 0.08f);
                canvas.drawText(names[i], left + w * 0.13f, h * 0.54f, paint);
            }
        }

        private void drawIdle(Canvas canvas, int w, int h) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRoundRect(w * 0.08f, h * 0.18f, w * 0.92f, h * 0.78f, 28, 28, paint);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(h * 0.07f);
            canvas.drawText(Tr.t("О приложении"), w * 0.14f, h * 0.32f, paint);
            paint.setTextSize(h * 0.055f);
            canvas.drawText(Tr.t("Остановить при простое"), w * 0.14f, h * 0.48f, paint);
            paint.setColor(0xFF9A9A9A);
            paint.setTextSize(h * 0.045f);
            canvas.drawText(Tr.t("Разрешения"), w * 0.14f, h * 0.62f, paint);
            paint.setStrikeThruText(true);
            canvas.drawText(Tr.t("Неактивный период"), w * 0.14f, h * 0.70f, paint);
            paint.setStrikeThruText(false);
        }

        private void drawGrid(Canvas canvas, int w, int h, float phase) {
            int step = (int) (phase * 5f);
            if (step > 4) {
                step = 4;
            }
            String[] captions = {
                    Tr.t("цифра у верхнего края"),
                    Tr.t("цифра в середине клетки"),
                    Tr.t("рамка вокруг клетки"),
                    Tr.t("зазор между столбцами"),
                    "шапка Пн–Вс выше и крупнее"
            };
            float cell = Math.min(w, h) * 0.16f;
            float gap = step == 3 ? cell * 0.28f : 0f;
            float left = w / 2f - (cell * 3f + gap * 2f) / 2f;
            float headSize = step == 4 ? cell * 0.32f : cell * 0.18f;
            float headLift = step == 4 ? cell * 0.16f : 0f;
            float headY = h * 0.28f - headLift;
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextSize(headSize);
            paint.setColor(0xFFB0B0B0);
            String[] heads = {Tr.t("Пн"), Tr.t("Вт"), Tr.t("Ср")};
            for (int i = 0; i < 3; i++) {
                canvas.drawText(heads[i], left + i * (cell + gap) + cell / 2f, headY, paint);
            }
            float boxTop = h * 0.34f;
            String[] nums = {"11", "12", "13"};
            paint.setTextSize(cell * 0.36f);
            for (int i = 0; i < 3; i++) {
                float cx = left + i * (cell + gap) + cell / 2f;
                if (step >= 2 && step != 3) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2f);
                    paint.setColor(0x55FFFFFF);
                    canvas.drawRect(cx - cell / 2f, boxTop, cx + cell / 2f, boxTop + cell, paint);
                }
                if (i == 1) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3f);
                    paint.setColor(0xFF3DA5FF);
                    canvas.drawCircle(cx, boxTop + cell / 2f, cell * 0.26f, paint);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.WHITE);
                float mid = boxTop + cell / 2f;
                float base = boxTop + cell * 0.32f;
                if (step > 0) {
                    android.graphics.Rect box = new android.graphics.Rect();
                    paint.getTextBounds("8", 0, 1, box);
                    base = mid - (box.top + box.bottom) / 2f + (box.bottom - box.top) * 0.08f;
                }
                canvas.drawText(nums[i], cx, base, paint);
            }
            label(canvas, captions[step], w, h);
        }

        private void drawRings(Canvas canvas, int w, int h, float phase) {
            float cx = w / 2f;
            float cy = h * 0.42f;
            float hole = Math.min(w, h) * 0.07f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF2A2A2A);
            canvas.drawCircle(cx, cy, hole, paint);
            int n = 1 + (int) (phase * 3.99f);
            if (n > 4) {
                n = 4;
            }
            int[] colors = {0xFF3DA5FF, 0xFF3DDB7A, 0xFFC026D3, 0xFFA855F7};
            String[] names = {Tr.t("звонок"), Tr.t("звонок и SMS"), Tr.t("ещё Gmail"), Tr.t("ещё ProfiMail")};
            paint.setStyle(Paint.Style.STROKE);
            float prev = hole;
            for (int i = 0; i < n; i++) {
                float th = dp(5);
                float radius = prev + th / 2f + dp(5);
                paint.setStrokeWidth(th);
                paint.setColor(colors[i]);
                canvas.drawCircle(cx, cy, radius, paint);
                prev = radius + th / 2f;
            }
            label(canvas, names[n - 1], w, h);
        }

        private void drawStatus(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1A1A1A);
            canvas.drawRect(0, h * 0.18f, w, h * 0.62f, paint);
            boolean two = phase > 0.5f;
            paint.setColor(Color.WHITE);
            float r = two ? dp(5) : dp(7);
            float y1 = two ? h * 0.30f : h * 0.40f;
            float y2 = h * 0.48f;
            for (int i = 0; i < 5; i++) {
                float x = w * 0.18f + i * dp(22);
                canvas.drawCircle(x, i < 3 || !two ? y1 : y2, r, paint);
            }
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(12));
            paint.setColor(0xFF7EB6FF);
            canvas.drawText(phase < 0.5f ? "MTS" : "MTS • Yota | Wi-Fi  −3°", dp(12), h * 0.58f, paint);
            label(canvas, two ? Tr.t("две строки и подписи") : Tr.t("одна строка"), w, h);
        }

        private void drawNav(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRect(0, h * 0.62f, w, h * 0.86f, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(w * 0.25f, h * 0.74f, dp(8), paint);
            canvas.drawCircle(w * 0.5f, h * 0.74f, dp(10), paint);
            canvas.drawRoundRect(w * 0.70f, h * 0.70f, w * 0.82f, h * 0.78f, dp(3), dp(3), paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(13));
            String cap = phase < 0.5f ? Tr.t("удержание: уведомления") : Tr.t("двойной тап: ничего, пока не выбрано");
            label(canvas, cap, w, h);
        }

        private void drawLock(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF141414);
            canvas.drawRect(0, 0, w, h, paint);
            boolean wander = phase >= 0.5f;
            float cell = Math.min(w, h) * 0.075f;
            float gridW = cell * 7f;
            float gridH = cell * 7.6f;
            float left = wander ? w * 0.08f : (w - gridW) / 2f;
            float top = wander ? h * 0.12f : h * 0.18f;
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(cell * 0.55f);
            paint.setColor(0xFFB0B0B0);
            canvas.drawText(Tr.t("дек"), left + gridW / 2f, top + cell * 0.55f, paint);
            String[] heads = {Tr.t("пн"), Tr.t("вт"), Tr.t("ср"), Tr.t("чт"), Tr.t("пт"), Tr.t("сб"), Tr.t("вс")};
            paint.setTextSize(cell * 0.38f);
            for (int i = 0; i < 7; i++) {
                paint.setColor(i >= 5 ? 0xFF9BB8DD : 0xFF8A8A8A);
                canvas.drawText(heads[i], left + i * cell + cell / 2f, top + cell * 1.35f, paint);
            }
            paint.setTextSize(cell * 0.46f);
            int lead = 0;
            for (int day = 1; day <= 31; day++) {
                int index = lead + day - 1;
                int col = index % 7;
                int row = index / 7;
                float cx = left + col * cell + cell / 2f;
                float cy = top + cell * 1.7f + row * cell + cell / 2f;
                if (day == 29) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF3DA5FF);
                    canvas.drawCircle(cx, cy, cell * 0.36f, paint);
                    paint.setColor(Color.BLACK);
                } else {
                    paint.setColor(col >= 5 ? 0xFF9BB8DD : Color.WHITE);
                }
                canvas.drawText(Integer.toString(day), cx, cy + cell * 0.14f, paint);
            }
            label(canvas, wander ? Tr.t("сдвиг места") : Tr.t("календарь на месте"), w, h);
        }

        private void drawSystem(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRoundRect(w * 0.1f, h * 0.1f, w * 0.9f, h * 0.82f, dp(16), dp(16), paint);
            String[] rows = {Tr.t("Сеть"), Tr.t("Экран"), Tr.t("Звук"), Tr.t("Батарея")};
            boolean added = phase > 0.4f;
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(14));
            int count = rows.length + (added ? 1 : 0);
            for (int i = 0; i < count; i++) {
                float y = h * 0.22f + i * dp(26);
                if (added && i == 2) {
                    paint.setColor(0xFF1E3D2F);
                    canvas.drawRoundRect(w * 0.16f, y - dp(16), w * 0.84f, y + dp(8), dp(8), dp(8), paint);
                    paint.setColor(0xFFD1FAE5);
                    canvas.drawText(Tr.t("Новый пункт"), w * 0.22f, y, paint);
                } else {
                    int at = added && i > 2 ? i - 1 : i;
                    paint.setColor(Color.WHITE);
                    canvas.drawText(rows[at], w * 0.22f, y, paint);
                }
            }
            label(canvas, added ? Tr.t("пункт внутри общего списка") : Tr.t("список настроек"), w, h);
        }

        private void drawOrder(Canvas canvas, int w, int h, float phase) {
            String[] names = {Tr.t("Календарь"), Tr.t("Кольца"), Tr.t("Статус-бар")};
            float travel = (float) Math.sin(phase * Math.PI * 2) * dp(34);
            float[] shift = {travel, -travel, 0f};
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(15));
            for (int i = 0; i < names.length; i++) {
                float y = h * 0.28f + i * dp(36) + shift[i];
                paint.setColor(0xFF242424);
                canvas.drawRoundRect(w * 0.14f, y - dp(16), w * 0.86f, y + dp(12), dp(10), dp(10), paint);
                paint.setColor(0xFF8A8A8A);
                canvas.drawText("⋮⋮", w * 0.18f, y, paint);
                paint.setColor(Color.WHITE);
                canvas.drawText(names[i], w * 0.32f, y, paint);
            }
            label(canvas, Tr.t("пункты меняются местами"), w, h);
        }

        private void drawPass(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRoundRect(w * 0.1f, h * 0.16f, w * 0.9f, h * 0.78f, dp(16), dp(16), paint);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(Color.WHITE);
            paint.setTextSize(sp(16));
            canvas.drawText(Tr.t("Домашняя"), w * 0.18f, h * 0.34f, paint);
            paint.setColor(0xFF9A9A9A);
            paint.setTextSize(sp(13));
            canvas.drawText(Tr.t("Сигнал"), w * 0.18f, h * 0.48f, paint);
            boolean shown = phase > 0.45f;
            if (shown) {
                paint.setColor(Color.WHITE);
                canvas.drawText(Tr.t("Пароль"), w * 0.18f, h * 0.64f, paint);
                paint.setColor(0xFF7EB6FF);
                canvas.drawText("••••••••", w * 0.55f, h * 0.64f, paint);
            }
            label(canvas, shown ? Tr.t("строка пароля на месте") : Tr.t("строка скрыта"), w, h);
        }

        private void drawSticky(Canvas canvas, int w, int h, float phase) {
            boolean guard = phase >= 0.5f;
            float slide = guard ? dp(18) * (float) Math.sin((phase - 0.5f) * Math.PI * 2) : w * 0.55f * (phase / 0.5f);
            float alpha = guard ? 1f : 1f - phase / 0.5f;
            paint.setColor(0xFF242424);
            int argb = ((int) (255 * Math.max(0.15f, alpha)) << 24) | 0x242424;
            paint.setColor(argb);
            float left = w * 0.16f + slide;
            canvas.drawRoundRect(left, h * 0.28f, left + w * 0.62f, h * 0.58f, dp(14), dp(14), paint);
            paint.setColor(Color.WHITE);
            paint.setAlpha((int) (255 * Math.max(0.2f, alpha)));
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(15));
            canvas.drawText(guard ? Tr.t("Не смахивается") : Tr.t("Обычное"), left + dp(12), h * 0.46f, paint);
            paint.setAlpha(255);
            label(canvas, guard ? Tr.t("сдвинул и вернулось") : Tr.t("смахнул — ушло"), w, h);
        }

        private void drawAlias(Canvas canvas, int w, int h, float phase) {
            boolean renamed = phase >= 0.5f;
            float cx = w * 0.32f;
            float cy = h * 0.42f;
            if (!renamed) {
                paint.setColor(0xFF2563EB);
                canvas.drawCircle(cx, cy, dp(22), paint);
                paint.setColor(Color.WHITE);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(sp(12));
                canvas.drawText(Tr.t("К"), cx, cy + dp(4), paint);
            } else {
                paint.setColor(0xFFEA580C);
                canvas.drawRoundRect(cx - dp(22), cy - dp(22), cx + dp(22), cy + dp(22), dp(8), dp(8), paint);
                paint.setColor(Color.WHITE);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(sp(16));
                canvas.drawText("★", cx, cy + dp(6), paint);
            }
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(18));
            paint.setColor(Color.WHITE);
            canvas.drawText(renamed ? Tr.t("Фото") : Tr.t("Камера"), w * 0.52f, h * 0.46f, paint);
            label(canvas, renamed ? Tr.t("своё имя и значок") : Tr.t("как в системе"), w, h);
        }

        private void drawAodNotes(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF050505);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setColor(0xFF2A2A2A);
            canvas.drawCircle(w / 2f, h * 0.16f, dp(10), paint);
            int n = phase > 0.5f ? 5 : 3;
            float size = dp(22);
            float gap = dp(10);
            float total = n * size + (n - 1) * gap;
            float x = (w - total) / 2f;
            float y = h * 0.62f;
            int[] colors = {0xFF3DA5FF, 0xFF3DDB7A, 0xFFC026D3, 0xFFF59E0B, 0xFF94A3B8};
            for (int i = 0; i < n; i++) {
                paint.setColor(colors[i]);
                canvas.drawRoundRect(x, y, x + size, y + size, dp(6), dp(6), paint);
                x += size + gap;
            }
            label(canvas, phase > 0.5f ? Tr.t("свой слой значков") : Tr.t("значки на погашенном экране"), w, h);
        }

        private void drawPlain(Canvas canvas, int w, int h) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRoundRect(w * 0.1f, h * 0.16f, w * 0.9f, h * 0.72f, dp(18), dp(18), paint);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(16));
            canvas.drawText(titleOf(kind), w / 2f, h * 0.4f, paint);
            paint.setColor(0xFF3DA5FF);
            canvas.drawCircle(w * 0.28f, h * 0.56f, dp(8), paint);
            canvas.drawCircle(w * 0.5f, h * 0.56f, dp(8), paint);
            canvas.drawCircle(w * 0.72f, h * 0.56f, dp(8), paint);
        }

        private void drawSeconds(Canvas canvas, int w, int h) {
            String time = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
                    .format(new java.util.Date());
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(36));
            paint.setFakeBoldText(true);
            canvas.drawText(time, w / 2f, h * 0.48f, paint);
            paint.setFakeBoldText(false);
            paint.setTextSize(sp(13));
            paint.setColor(0xFF9A9A9A);
            canvas.drawText(Tr.t("экран блокировки"), w / 2f, h * 0.68f, paint);
        }

        private void drawDesk(Canvas canvas, int w, int h, float phase) {
            RectF phone = new RectF(w * 0.28f, h * 0.12f, w * 0.72f, h * 0.78f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(0xFF4A4A4A);
            canvas.drawRoundRect(phone, dp(16), dp(16), paint);
            if (phase < 0.45f) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF3DA5FF);
                float x = phone.centerX() + (phase < 0.22f ? -dp(10) : dp(10));
                canvas.drawCircle(x, phone.centerY(), dp(7), paint);
                label(canvas, Tr.t("два касания пустого места"), w, h);
            } else {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF2A2A2A);
                canvas.drawRoundRect(phone.left + dp(10), phone.top + dp(16),
                        phone.right - dp(10), phone.centerY() - dp(4), dp(8), dp(8), paint);
                canvas.drawRoundRect(phone.left + dp(10), phone.centerY() + dp(4),
                        phone.right - dp(10), phone.bottom - dp(16), dp(8), dp(8), paint);
                label(canvas, Tr.t("открылись недавние"), w, h);
            }
        }

        private void drawShade(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRect(0, h * 0.22f, w, h * 0.72f, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(18));
            paint.setColor(Color.WHITE);
            String text = phase < 0.5f ? Tr.t("27 дек.") : Tr.t("суббота, 27 декабря");
            canvas.drawText(text, w / 2f, h * 0.48f, paint);
            label(canvas, phase < 0.5f ? Tr.t("как в системе") : Tr.t("полная дата"), w, h);
        }

        private void drawTicker(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRect(0, h * 0.28f, w, h * 0.62f, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(Color.WHITE);
            paint.setTextSize(sp(16));
            canvas.drawText("Telegram", dp(16), h * 0.42f, paint);
            paint.setColor(0xFFB5B5B5);
            paint.setTextSize(sp(13));
            String line = phase < 0.5f ? Tr.t("Новое сообщение") : Tr.t("Музыка ждёт второй строкой");
            canvas.drawText(line, dp(16), h * 0.54f, paint);
            label(canvas, Tr.t("шапка шторки"), w, h);
        }

        private void drawTraffic(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRect(0, h * 0.24f, w, h * 0.7f, paint);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setColor(Color.WHITE);
            paint.setTextSize(sp(15));
            String text = phase < 0.33f ? Tr.t("Трафик. Сегодня: 120 МБ")
                    : (phase < 0.66f ? Tr.t("В этом месяце: 4,2 ГБ") : Tr.t("Сегодня 120 МБ\nмесяц 4,2 ГБ"));
            String[] lines = text.split("\n");
            float y = h * 0.42f;
            for (int i = 0; i < lines.length; i++) {
                canvas.drawText(lines[i], w - dp(16), y, paint);
                y += sp(18);
            }
            label(canvas, Tr.t("правая строка панели"), w, h);
        }

        private void drawSide(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF242424);
            canvas.drawRoundRect(w * 0.62f, h * 0.12f, w * 0.9f, h * 0.78f, dp(18), dp(18), paint);
            paint.setColor(0xFF3A3A3A);
            for (int i = 0; i < 3; i++) {
                canvas.drawCircle(w * 0.76f, h * 0.26f + i * dp(36), dp(12), paint);
            }
            boolean shown = phase > 0.5f;
            if (shown) {
                paint.setColor(0xFFEB0028);
                canvas.drawRoundRect(w * 0.66f, h * 0.64f, w * 0.86f, h * 0.74f, dp(10), dp(10), paint);
                paint.setColor(Color.WHITE);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(sp(12));
                canvas.drawText(Tr.t("Все"), w * 0.76f, h * 0.71f, paint);
            }
            label(canvas, shown ? Tr.t("кнопка на месте") : Tr.t("кнопка убрана"), w, h);
        }

        private void drawPct(Canvas canvas, int w, int h, float phase) {
            float left = w * 0.12f;
            float right = w * 0.88f;
            float y = h * 0.48f;
            paint.setColor(0xFF2A2A2A);
            canvas.drawRoundRect(left, y - dp(6), right, y + dp(6), dp(6), dp(6), paint);
            float at = left + (right - left) * (0.25f + 0.5f * phase);
            paint.setColor(0xFFEB0028);
            canvas.drawRoundRect(left, y - dp(6), at, y + dp(6), dp(6), dp(6), paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(at, y, dp(10), paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(13));
            canvas.drawText(Math.round(25 + 50 * phase) + "%", at, y - dp(16), paint);
            label(canvas, Tr.t("цифра на ползунке"), w, h);
        }

        private void drawActions(Canvas canvas, int w, int h, float phase) {
            float grow = 0.55f + 0.35f * phase;
            float width = w * 0.34f * grow;
            float y = h * 0.46f;
            paint.setColor(0xFF2A2A2A);
            canvas.drawRoundRect(w * 0.16f, y, w * 0.16f + width, y + dp(36), dp(10), dp(10), paint);
            canvas.drawRoundRect(w * 0.52f, y, w * 0.52f + width, y + dp(36), dp(10), dp(10), paint);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(13));
            canvas.drawText(Tr.t("Ответить"), w * 0.16f + width / 2f, y + dp(23), paint);
            canvas.drawText(Tr.t("Архив"), w * 0.52f + width / 2f, y + dp(23), paint);
            label(canvas, Tr.t("кнопки шире, рамка целая"), w, h);
        }

        private void drawHz(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setColor(0xFF7EB6FF);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(16));
            String hz = phase < 0.5f ? "60" : "120";
            canvas.drawText(hz, dp(12), dp(28), paint);
            label(canvas, Tr.t("только цифра, частота та же"), w, h);
        }

        private void drawWifi(Canvas canvas, int w, int h) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRect(0, h * 0.22f, w, h * 0.7f, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(Color.WHITE);
            paint.setTextSize(sp(16));
            canvas.drawText(Tr.t("Домашняя"), dp(16), h * 0.4f, paint);
            paint.setColor(0xFF7EB6FF);
            paint.setTextSize(sp(13));
            canvas.drawText(Tr.t("−48 дБм   5 ГГц"), dp(16), h * 0.54f, paint);
            label(canvas, Tr.t("уровень у строки сети"), w, h);
        }

        private void drawAirplane(Canvas canvas, int w, int h, float phase) {
            String[] names = {Tr.t("Сотовая"), "Wi-Fi", "Bluetooth", "NFC"};
            boolean[] off = {true, phase > 0.5f, false, true};
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(15));
            for (int i = 0; i < names.length; i++) {
                float y = h * 0.22f + i * dp(36);
                paint.setColor(off[i] ? 0xFF8A3A3A : 0xFF3DDB7A);
                canvas.drawCircle(dp(22), y, dp(7), paint);
                paint.setColor(Color.WHITE);
                canvas.drawText(names[i] + (off[i] ? Tr.t("  гаснет") : Tr.t("  остаётся")), dp(40), y + dp(5), paint);
            }
        }

        private void drawCast(Canvas canvas, int w, int h, float phase) {
            RectF card = new RectF(w * 0.14f, h * 0.18f, w * 0.86f, h * 0.78f);
            paint.setColor(0xFF242424);
            canvas.drawRoundRect(card, dp(16), dp(16), paint);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(15));
            canvas.drawText(Tr.t("Показать экран?"), card.centerX(), card.top + dp(36), paint);
            paint.setColor(phase > 0.45f ? 0xFF3DDB7A : 0xFF3A3A3A);
            canvas.drawRoundRect(card.left + dp(16), card.bottom - dp(52),
                    card.right - dp(16), card.bottom - dp(16), dp(10), dp(10), paint);
            paint.setColor(Color.WHITE);
            paint.setTextSize(sp(14));
            canvas.drawText(phase > 0.45f ? Tr.t("Начать — само") : Tr.t("ждёт"), card.centerX(), card.bottom - dp(28), paint);
        }

        private void drawMsaa(Canvas canvas, int w, int h, float phase) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(phase < 0.5f ? 0xFF3A3A3A : 0xFF9A9A9A);
            canvas.drawCircle(w * 0.32f, h * 0.42f, dp(28), paint);
            canvas.drawCircle(w * 0.68f, h * 0.42f, dp(28), paint);
            label(canvas, phase < 0.5f ? Tr.t("лесенка") : Tr.t("края мягче"), w, h);
        }

        private void drawDark(Canvas canvas, int w, int h, float phase) {
            boolean dark = phase > 0.5f;
            paint.setColor(dark ? 0xFF1A1A1A : 0xFFF2F2F2);
            canvas.drawRoundRect(w * 0.22f, h * 0.18f, w * 0.78f, h * 0.7f, dp(16), dp(16), paint);
            paint.setColor(dark ? Color.WHITE : 0xFF222222);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(16));
            canvas.drawText(dark ? Tr.t("тёмное") : Tr.t("как было"), w / 2f, h * 0.48f, paint);
            label(canvas, Tr.t("чужое приложение без своей темы"), w, h);
        }

        private void drawAvatar(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRect(0, h * 0.16f, w, h * 0.72f, paint);
            paint.setColor(0xFF3DA5FF);
            canvas.drawCircle(w * 0.22f, h * 0.36f, dp(18), paint);
            if (phase > 0.45f) {
                paint.setColor(0xFF242424);
                canvas.drawRoundRect(w * 0.38f, h * 0.28f, w * 0.88f, h * 0.62f, dp(12), dp(12), paint);
                paint.setColor(Color.WHITE);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(sp(14));
                canvas.drawText(Tr.t("Питание"), w * 0.63f, h * 0.48f, paint);
                label(canvas, Tr.t("удержал аватар"), w, h);
            } else {
                label(canvas, Tr.t("аватар в шапке шторки"), w, h);
            }
        }

        private void drawRestart(Canvas canvas, int w, int h, float phase) {
            float top = dp(16);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF2A2A2A);
            float gap = dp(8);
            float bw = (w - dp(32) - gap * 2) / 3f;
            float bh = dp(52);
            String[] names = {Tr.t("Открыть"), "Остановить", "Отключить"};
            for (int i = 0; i < 3; i++) {
                float left = dp(16) + i * (bw + gap);
                canvas.drawRoundRect(left, top, left + bw, top + bh, dp(12), dp(12), paint);
                paint.setColor(0xFFE6E6E6);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                float icx = left + bw / 2f;
                float icy = top + dp(16);
                canvas.drawCircle(icx, icy, dp(7), paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(sp(10));
                canvas.drawText(names[i], icx, top + dp(40), paint);
                paint.setColor(0xFF2A2A2A);
            }
            float barTop = top + bh + dp(10);
            int shown = phase < 0.34f ? 0 : phase < 0.62f ? 1 : 2;
            paint.setColor(shown == 0 ? 0xFF3A3A3A : 0xFF2A2A2A);
            canvas.drawRoundRect(dp(16), barTop, w - dp(16), barTop + bh, dp(12), dp(12), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(0xFFE6E6E6);
            float ax = w / 2f;
            float ay = barTop + dp(16);
            canvas.drawArc(ax - dp(8), ay - dp(8), ax + dp(8), ay + dp(8), 50, 250, false, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(10));
            canvas.drawText(Tr.t("Перезапуск"), ax, barTop + dp(40), paint);
            String caption = shown == 0 ? Tr.t("гашу приложение и спутников") : shown == 1 ? Tr.t("пауза 2 секунды") : Tr.t("открыто заново");
            label(canvas, caption, w, h);
        }

        private void drawMusic(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRoundRect(w * 0.18f, h * 0.16f, w * 0.82f, h * 0.34f, 40, 40, paint);
            paint.setColor(0xFFE8FFF1);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(14));
            canvas.drawText(Tr.t("Капсула · песня"), w / 2f, h * 0.27f, paint);
            boolean hold = phase > 0.45f;
            paint.setColor(hold ? 0xFF243044 : 0xFF1E3D2F);
            canvas.drawRoundRect(w * 0.12f, h * 0.42f, w * 0.88f, h * 0.78f, 28, 28, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(sp(13));
            if (!hold) {
                canvas.drawText(Tr.t("короткий тап"), w / 2f, h * 0.52f, paint);
                canvas.drawText(Tr.t("окно: пауза, назад, вперёд"), w / 2f, h * 0.64f, paint);
            } else {
                canvas.drawText(Tr.t("удержание"), w / 2f, h * 0.52f, paint);
                canvas.drawText(Tr.t("открывается само приложение"), w / 2f, h * 0.64f, paint);
            }
            label(canvas, hold ? Tr.t("долгий клик") : Tr.t("короткий клик"), w, h);
        }

        private void drawVolume(Canvas canvas, int w, int h, float phase) {
            String[] titles = {
                    "крышка", "крышка", "крышка",
                    "внутри", "внутри", "внутри"
            };
            String[] subs = {
                    "портрет", "270° сверху", "90° снизу",
                    "портрет", "270° сверху", "90° снизу"
            };
            int step = (int) (phase * 6f);
            if (step > 5) {
                step = 5;
            }
            float cellW = w / 3f;
            float cellH = (h - dp(28)) / 2f;
            for (int i = 0; i < 6; i++) {
                int col = i % 3;
                int row = i / 3;
                float cx = cellW * col + cellW / 2f;
                float cy = cellH * row + cellH * 0.46f;
                boolean on = i == step;
                boolean land = i % 3 != 0;
                boolean keysTop = i % 3 == 1;
                paint.setColor(on ? 0xFF1E3D2F : 0xFF1A1A1A);
                float phoneW = land ? cellW * 0.62f : cellW * 0.38f;
                float phoneH = land ? cellH * 0.34f : cellH * 0.48f;
                canvas.drawRoundRect(cx - phoneW / 2f, cy - phoneH / 2f, cx + phoneW / 2f, cy + phoneH / 2f, 14, 14, paint);
                paint.setColor(on ? 0xFFD1FAE5 : 0xFF9AD7B0);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(sp(10));
                if (!land) {
                    canvas.drawText("+", cx - phoneW / 2f - dp(7), cy - dp(4), paint);
                    canvas.drawText("−", cx - phoneW / 2f - dp(7), cy + dp(10), paint);
                } else if (keysTop) {
                    canvas.drawText("+   −", cx, cy - phoneH / 2f - dp(1), paint);
                } else {
                    canvas.drawText("+   −", cx, cy + phoneH / 2f + dp(11), paint);
                }
                paint.setColor(0xFFE8E8E8);
                paint.setTextSize(sp(8));
                canvas.drawText(titles[i], cx, cy - dp(1), paint);
                canvas.drawText(subs[i], cx, cy + dp(11), paint);
            }
            label(canvas, Tr.t("все шесть исходов, сейчас ") + (step + 1), w, h);
        }

        private void drawConfirm(Canvas canvas, int w, int h, float phase) {
            paint.setColor(0xFF1C1C1C);
            canvas.drawRoundRect(w * 0.12f, h * 0.16f, w * 0.88f, h * 0.30f, 18, 18, paint);
            paint.setColor(0xFFE8E8E8);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(14));
            canvas.drawText("Wi-Fi", w * 0.18f, h * 0.25f, paint);
            boolean ask = phase < 0.72f;
            if (ask) {
                paint.setColor(0xF21E3D2F);
                canvas.drawRoundRect(w * 0.14f, h * 0.38f, w * 0.86f, h * 0.78f, 22, 22, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(sp(14));
                canvas.drawText(Tr.t("Выключить Wi-Fi?"), w / 2f, h * 0.50f, paint);
                paint.setColor(phase < 0.36f ? 0xFF14532D : 0xFF166534);
                canvas.drawRoundRect(w * 0.22f, h * 0.60f, w * 0.78f, h * 0.70f, 16, 16, paint);
                paint.setColor(0xFFFFFFFF);
                canvas.drawText(phase < 0.36f ? Tr.t("Отмена") : Tr.t("Выключить"), w / 2f, h * 0.67f, paint);
                label(canvas, Tr.t("сначала вопрос"), w, h);
            } else {
                paint.setColor(0xFF166534);
                canvas.drawRoundRect(w * 0.62f, h * 0.20f, w * 0.80f, h * 0.27f, 20, 20, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(sp(11));
                canvas.drawText(Tr.t("выкл"), w * 0.71f, h * 0.25f, paint);
                label(canvas, Tr.t("после ответа тумблер меняется"), w, h);
            }
        }

        private void drawKillBack(Canvas canvas, int w, int h, float phase) {
            float shrink = phase < 0.55f ? 1f : Math.max(0.2f, 1f - (phase - 0.55f) * 2.2f);
            float cx = w / 2f;
            float cy = h * 0.34f;
            float hw = w * 0.28f * shrink;
            float hh = h * 0.16f * shrink;
            paint.setColor(shrink < 0.95f ? 0xFF3F1D1D : 0xFF1C1C1C);
            canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh, 16, 16, paint);
            paint.setColor(0xFFE8E8E8);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(sp(13));
            if (shrink > 0.45f) {
                canvas.drawText(Tr.t("приложение"), cx, cy + dp(4), paint);
            }
            paint.setColor(phase > 0.18f && phase < 0.7f ? 0xFF1E3D2F : 0xFF2A2A2A);
            canvas.drawRoundRect(w * 0.38f, h * 0.58f, w * 0.62f, h * 0.70f, 14, 14, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(sp(12));
            canvas.drawText(Tr.t("назад"), w / 2f, h * 0.66f, paint);
            if (phase >= 0.7f) {
                paint.setColor(0xF21C1C1C);
                canvas.drawRoundRect(w * 0.12f, h * 0.74f, w * 0.88f, h * 0.86f, 18, 18, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(sp(12));
                canvas.drawText(Tr.t("приложение закрыто"), w / 2f, h * 0.82f, paint);
            }
            label(canvas, phase < 0.55f ? Tr.t("удержание «Назад»") : Tr.t("приложение гаснет"), w, h);
        }

        private void label(Canvas canvas, String text, int w, int h) {
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(0xFF8A8A8A);
            paint.setTextSize(sp(12));
            canvas.drawText(Tr.t(text), w / 2f, h - dp(12), paint);
        }

        private float sp(int value) {
            return TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
        }

        private int dp(int value) {
            return Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
        }
    }
}
