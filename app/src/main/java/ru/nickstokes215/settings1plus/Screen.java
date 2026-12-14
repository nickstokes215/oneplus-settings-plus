package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** Отступы от выреза и раскладка под OnePlus Open: внешний экран, раскрытый внутренний и flex. */
public final class Screen {

    private Screen() {
    }

    public static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    /**
     * Раскрытый внутренний экран Open: окно шире 600 dp и почти квадратное.
     * Внешний экран уже. Полусложенный flex широкий, но низкий — это не раскрытый вид.
     * Порог не возвращать к «любая ширина»: иначе две колонки сложатся в узкую полосу.
     */
    public static boolean unfolded(Activity activity) {
        android.content.res.Configuration configuration = activity.getResources().getConfiguration();
        return configuration.screenWidthDp >= 600 && configuration.screenHeightDp >= 600;
    }

    public static void apply(Activity activity, View root) {
        if (Build.VERSION.SDK_INT >= 30) {
            activity.getWindow().setDecorFitsSystemWindows(false);
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int left = 0;
            int top = 0;
            int right = 0;
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = bars.bottom;
            } else {
                int id = activity.getResources().getIdentifier("status_bar_height", "dimen", "android");
                if (id > 0) {
                    top = activity.getResources().getDimensionPixelSize(id);
                }
            }
            int extra = dp(activity, 16);
            android.content.res.Configuration configuration = activity.getResources().getConfiguration();
            int width = activity.getResources().getDisplayMetrics().widthPixels;
            int avail = Math.max(0, width - left - right);
            int side = extra;
            // Flex и альбом внешнего экрана: колонка не шире 640 dp, иначе строка тянется поперёк шарнира.
            // Раскрытый внутренний экран не зажимать: там две колонки на всю ширину.
            boolean wideShort = configuration.screenWidthDp >= 600 && configuration.screenHeightDp < 600;
            int max = dp(activity, 640);
            if (wideShort && avail > max) {
                side = (avail - max) / 2;
            }
            view.setPadding(left + side, top + extra, right + side, bottom + extra);
            if (Build.VERSION.SDK_INT >= 30) {
                return WindowInsets.CONSUMED;
            }
            return insets;
        });
        root.requestApplyInsets();
    }
}