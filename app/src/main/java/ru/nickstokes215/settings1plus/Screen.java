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

    /** Внешний экран, полусложенный flex и раскрытый внутренний. */
    public enum Posture {
        COVER, FLEX, INNER
    }

    public static Posture posture(Activity activity) {
        android.content.res.Configuration configuration = activity.getResources().getConfiguration();
        int width = configuration.screenWidthDp;
        int height = configuration.screenHeightDp;
        if (width < 600) {
            return Posture.COVER;
        }
        // Широкий, но низкий: flex или альбом внешнего. Через шарнир колонку не тянем.
        if (height < 520) {
            return Posture.FLEX;
        }
        return Posture.INNER;
    }

    /** Две колонки на раскрытом внутреннем экране и на планшете. На flex — одна. */
    public static boolean twoColumns(Activity activity) {
        return posture(activity) == Posture.INNER;
    }

    public static int iconColumns(Activity activity) {
        Posture posture = posture(activity);
        if (posture == Posture.COVER) {
            return 4;
        }
        if (posture == Posture.FLEX) {
            return 6;
        }
        int width = activity.getResources().getConfiguration().screenWidthDp;
        return width >= 1000 ? 8 : 6;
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
            Posture posture = posture(activity);
            int width = activity.getResources().getDisplayMetrics().widthPixels;
            int avail = Math.max(0, width - left - right);
            int side = extra;
            if (posture == Posture.FLEX) {
                // Полусложенный: одна колонка по центру, не через весь шарнир.
                int max = dp(activity, 640);
                if (avail > max) {
                    side = (avail - max) / 2;
                }
            } else if (posture == Posture.INNER) {
                // Раскрытый внутренний и планшет: на всю ширину, поля чуть шире.
                side = dp(activity, 20);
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