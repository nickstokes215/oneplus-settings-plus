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
        Fold fold = Fold.read(activity);
        if (fold.widthDp < 600) {
            return Posture.COVER;
        }
        if (fold.stacked() || fold.heightDp < 520) {
            return Posture.FLEX;
        }
        return Posture.INNER;
    }

    /** Две колонки, только если сгиб вертикальный или окно широкое и высокое. Стол — одна колонка. */
    public static boolean twoColumns(Activity activity) {
        return Fold.read(activity).sideBySide();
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
            }
            if (top <= 0) {
                top = bar(activity, "status_bar_height", 28);
            }
            if (bottom <= 0) {
                bottom = bar(activity, "navigation_bar_height", 24);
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

    /** Полноэкранный диалог: фон до краёв, текст не под статус-баром и навбаром. */
    public static void dialog(android.app.Dialog dialog) {
        if (dialog == null || dialog.getWindow() == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            dialog.getWindow().setDecorFitsSystemWindows(false);
        }
        View decor = dialog.getWindow().getDecorView();
        decor.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = 0;
            int bottom = 0;
            int left = 0;
            int right = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = bars.bottom;
            }
            android.content.Context ctx = view.getContext();
            if (top <= 0) {
                top = bar(ctx, "status_bar_height", 28);
            }
            if (bottom <= 0) {
                bottom = bar(ctx, "navigation_bar_height", 24);
            }
            view.setPadding(left, top, right, bottom);
            return insets;
        });
        decor.requestApplyInsets();
    }

    private static int bar(android.content.Context context, String name, int dpFallback) {
        int id = context.getResources().getIdentifier(name, "dimen", "android");
        if (id > 0) {
            return context.getResources().getDimensionPixelSize(id);
        }
        return Math.round(dpFallback * context.getResources().getDisplayMetrics().density);
    }
}