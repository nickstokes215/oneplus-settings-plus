package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.widget.LinearLayout;

import java.lang.reflect.Method;

/**
 * Окно и сгиб OnePlus Open.
 * Ширина берётся из WindowMetrics текущего окна, а не со всего экрана:
 * так же считают классы Compact / Medium / Expanded, и это работает в разделённом экране и в плавающем окне.
 * Линия сгиба читается из androidx.window.extensions (тот же FoldingFeature, что у Jetpack WindowManager).
 * Библиотеку внутрь APK не кладём: эти экраны — обычные Activity, не AppCompat и не Compose.
 */
public final class Fold {

    public final int widthPx;
    public final int heightPx;
    public final int widthDp;
    public final int heightDp;
    /** compact, medium или expanded. */
    public final String size;
    /** flat, book или tabletop. */
    public final String posture;
    public final boolean verticalHinge;
    public final int hingeStart;
    public final int hingeEnd;

    private Fold(int widthPx, int heightPx, int widthDp, int heightDp, String size, String posture,
                 boolean verticalHinge, int hingeStart, int hingeEnd) {
        this.widthPx = widthPx;
        this.heightPx = heightPx;
        this.widthDp = widthDp;
        this.heightDp = heightDp;
        this.size = size;
        this.posture = posture;
        this.verticalHinge = verticalHinge;
        this.hingeStart = hingeStart;
        this.hingeEnd = hingeEnd;
    }

    public boolean sideBySide() {
        if ("tabletop".equals(posture) || "compact".equals(size)) {
            return false;
        }
        if ("book".equals(posture)) {
            return true;
        }
        return widthDp >= 600 && heightDp >= 520;
    }

    public boolean stacked() {
        return "tabletop".equals(posture);
    }

    /** Сетка тумблеров: на узком одна колонка, на среднем две, на широком три. */
    public int gridColumns() {
        if (widthDp < 600) {
            return 1;
        }
        if (widthDp >= 840) {
            return 3;
        }
        return 2;
    }

    public static Fold read(Activity activity) {
        int widthPx = activity.getResources().getDisplayMetrics().widthPixels;
        int heightPx = activity.getResources().getDisplayMetrics().heightPixels;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Rect bounds = activity.getWindowManager().getCurrentWindowMetrics().getBounds();
                if (bounds.width() > 0 && bounds.height() > 0) {
                    widthPx = bounds.width();
                    heightPx = bounds.height();
                }
            } catch (Throwable ignored) {
            }
        }
        float density = activity.getResources().getDisplayMetrics().density;
        if (density < 0.5f) {
            density = 1f;
        }
        int widthDp = Math.round(widthPx / density);
        int heightDp = Math.round(heightPx / density);
        String size = widthDp < 600 ? "compact" : widthDp < 840 ? "medium" : "expanded";
        int[] hinge = hingeOf(activity);
        if (hinge == null && foldable(activity) && widthDp >= 600) {
            int thick = Math.max(1, Math.round(24f * density));
            if (heightDp < 500) {
                int mid = heightPx / 2;
                hinge = new int[] {0, Math.max(0, mid - thick / 2), Math.min(heightPx, mid + thick / 2), 1};
            } else {
                int mid = widthPx / 2;
                hinge = new int[] {1, Math.max(0, mid - thick / 2), Math.min(widthPx, mid + thick / 2), 0};
            }
        }
        boolean vertical = false;
        int start = 0;
        int end = 0;
        boolean half = false;
        if (hinge != null) {
            vertical = hinge[0] == 1;
            start = hinge[1];
            end = hinge[2];
            half = hinge.length > 3 && hinge[3] == 1;
        }
        String posture = "flat";
        if (hinge != null && !vertical && (half || heightDp < 520)) {
            posture = "tabletop";
        } else if (hinge != null && vertical) {
            posture = "book";
        }
        return new Fold(widthPx, heightPx, widthDp, heightDp, size, posture, vertical && hinge != null, start, end);
    }

    /** Две панели по сторонам вертикального сгиба. Горизонтальный сгиб сюда не кладётся: он режется весом по высоте. */
    public static void fillRow(Activity activity, LinearLayout row, View left, View right, boolean matchHeight) {
        Fold fold = read(activity);
        int height = matchHeight ? LinearLayout.LayoutParams.MATCH_PARENT : LinearLayout.LayoutParams.WRAP_CONTENT;
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (fold.verticalHinge && fold.hingeEnd > fold.hingeStart) {
            row.addView(left, new LinearLayout.LayoutParams(0, height, Math.max(1f, fold.hingeStart)));
            View gap = new View(activity);
            int gapPx = Math.max(dp(activity, 8), fold.hingeEnd - fold.hingeStart);
            row.addView(gap, new LinearLayout.LayoutParams(gapPx, height));
            row.addView(right, new LinearLayout.LayoutParams(0, height, Math.max(1f, fold.widthPx - fold.hingeEnd)));
            return;
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, height, 1f);
        row.addView(left, lp);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, height, 1f);
        rightLp.leftMargin = dp(activity, 12);
        row.addView(right, rightLp);
    }

    /** Полураскрытый стол: верхняя панель над сгибом, нижняя под ним. */
    public static void fillStack(Activity activity, LinearLayout column, View top, View bottom) {
        Fold fold = read(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        float above = fold.hingeStart > 0 ? fold.hingeStart : 1f;
        float below = fold.heightPx - fold.hingeEnd;
        if (below < 1f) {
            below = 1f;
        }
        column.addView(top, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, above));
        View gap = new View(activity);
        int gapPx = fold.hingeEnd > fold.hingeStart ? fold.hingeEnd - fold.hingeStart : dp(activity, 12);
        column.addView(gap, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, gapPx));
        column.addView(bottom, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, below));
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static boolean foldable(Activity activity) {
        try {
            return activity.getPackageManager().hasSystemFeature("android.hardware.sensor.hinge_angle");
        } catch (Throwable t) {
            return false;
        }
    }

    /** [вертикальный 1/0, начало, конец, half 1/0] в координатах окна. */
    private static int[] hingeOf(Activity activity) {
        try {
            Class<?> provider = Class.forName("androidx.window.extensions.WindowExtensionsProvider");
            Object extensions = provider.getMethod("getWindowExtensions").invoke(null);
            if (extensions == null) {
                return null;
            }
            Object component = null;
            Method[] methods = extensions.getClass().getMethods();
            for (int i = 0; i < methods.length; i++) {
                if ("getWindowLayoutComponent".equals(methods[i].getName()) && methods[i].getParameterTypes().length == 0) {
                    component = methods[i].invoke(extensions);
                    break;
                }
            }
            if (component == null) {
                return null;
            }
            Object info = null;
            Method[] componentMethods = component.getClass().getMethods();
            for (int i = 0; i < componentMethods.length; i++) {
                if ("getCurrentWindowLayoutInfo".equals(componentMethods[i].getName())
                        && componentMethods[i].getParameterTypes().length == 1) {
                    info = componentMethods[i].invoke(component, activity);
                    break;
                }
            }
            if (info == null) {
                return null;
            }
            Object features = null;
            Method[] infoMethods = info.getClass().getMethods();
            for (int i = 0; i < infoMethods.length; i++) {
                if ("getDisplayFeatures".equals(infoMethods[i].getName()) && infoMethods[i].getParameterTypes().length == 0) {
                    features = infoMethods[i].invoke(info);
                    break;
                }
            }
            if (!(features instanceof java.util.List)) {
                return null;
            }
            java.util.List<?> list = (java.util.List<?>) features;
            for (int i = 0; i < list.size(); i++) {
                Object feature = list.get(i);
                if (feature == null) {
                    continue;
                }
                Object bounds = feature.getClass().getMethod("getBounds").invoke(feature);
                if (!(bounds instanceof Rect)) {
                    continue;
                }
                Rect rect = (Rect) bounds;
                if (rect.width() < 1 && rect.height() < 1) {
                    continue;
                }
                boolean vertical = rect.height() > rect.width();
                boolean half = false;
                try {
                    Object state = feature.getClass().getMethod("getState").invoke(feature);
                    half = String.valueOf(state).toLowerCase(java.util.Locale.ROOT).contains("half");
                } catch (Throwable ignored) {
                }
                if (vertical) {
                    return new int[] {1, rect.left, rect.right, half ? 1 : 0};
                }
                return new int[] {0, rect.top, rect.bottom, half ? 1 : 0};
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
