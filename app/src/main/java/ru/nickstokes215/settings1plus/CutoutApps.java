package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Список «Настроить приложения» под полноэкранным режимом прячет системные пакеты.
 * Пока этот экран открыт, копии сведений об приложениях идут без флага системы.
 * Живые объекты менеджера пакетов не переписываются.
 */
public final class CutoutApps {

    private static volatile boolean open;
    /** Следующая активити после страницы полноэкранного режима — скорее всего список приложений. */
    private static volatile boolean armChild;
    private static volatile String listedClass = "";
    private static final java.util.HashSet<String> SEEN = new java.util.HashSet<String>();

    private CutoutApps() {
    }

    public static void install(ClassLoader loader) {
        try {
            XposedBridge.hookAllMethods(Activity.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    note(param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    note(param.thisObject);
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    note(param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(Activity.class, "onPause", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Activity)) {
                        return;
                    }
                    Activity screen = (Activity) param.thisObject;
                    String cls = screen.getClass().getName();
                    if (matches(screen)) {
                        armChild = true;
                        if (cls.equals(listedClass)) {
                            open = false;
                        }
                        return;
                    }
                    if (cls.equals(listedClass)) {
                        open = false;
                        listedClass = "";
                    }
                }
            });
            XposedBridge.hookAllMethods(Activity.class, "setTitle", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    note(param.thisObject);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: экран камеры не отметился");
        }
        hookList(loader, "getInstalledApplications");
        hookList(loader, "getInstalledApplicationsAsUser");
        hookList(loader, "getInstalledPackages");
        hookList(loader, "getInstalledPackagesAsUser");
        hookList(loader, "queryIntentActivities");
        hookList(loader, "queryIntentActivitiesAsUser");
        try {
            XposedBridge.hookAllMethods(ApplicationInfo.class, "isSystemApp", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (open) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookList(ClassLoader loader, String name) {
        try {
            Class<?> pm = XposedHelpers.findClass("android.app.ApplicationPackageManager", loader);
            XposedBridge.hookAllMethods(pm, name, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!open || !(param.getResult() instanceof List)) {
                        return;
                    }
                    List<?> raw = (List<?>) param.getResult();
                    if (raw.isEmpty()) {
                        return;
                    }
                    Object first = raw.get(0);
                    if (first instanceof ApplicationInfo) {
                        param.setResult(copyApps(raw));
                    } else if (first instanceof PackageInfo) {
                        param.setResult(copyPackages(raw));
                    } else if (first instanceof ResolveInfo) {
                        param.setResult(copyResolves(raw));
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static ArrayList<ApplicationInfo> copyApps(List<?> raw) {
        ArrayList<ApplicationInfo> out = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            Object item = raw.get(i);
            if (!(item instanceof ApplicationInfo)) {
                continue;
            }
            ApplicationInfo app = new ApplicationInfo((ApplicationInfo) item);
            app.flags &= ~ApplicationInfo.FLAG_SYSTEM;
            app.flags &= ~ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
            out.add(app);
        }
        return out;
    }

    private static ArrayList<PackageInfo> copyPackages(List<?> raw) {
        ArrayList<PackageInfo> out = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            Object item = raw.get(i);
            if (!(item instanceof PackageInfo)) {
                continue;
            }
            PackageInfo copy = clonePackage((PackageInfo) item);
            if (copy.applicationInfo != null) {
                ApplicationInfo app = new ApplicationInfo(copy.applicationInfo);
                app.flags &= ~ApplicationInfo.FLAG_SYSTEM;
                app.flags &= ~ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
                copy.applicationInfo = app;
            }
            out.add(copy);
        }
        return out;
    }

    private static PackageInfo clonePackage(PackageInfo src) {
        android.os.Parcel parcel = android.os.Parcel.obtain();
        try {
            src.writeToParcel(parcel, 0);
            parcel.setDataPosition(0);
            return PackageInfo.CREATOR.createFromParcel(parcel);
        } catch (Throwable t) {
            PackageInfo copy = new PackageInfo();
            copy.packageName = src.packageName;
            copy.versionName = src.versionName;
            copy.applicationInfo = src.applicationInfo;
            return copy;
        } finally {
            parcel.recycle();
        }
    }

    private static ArrayList<ResolveInfo> copyResolves(List<?> raw) {
        ArrayList<ResolveInfo> out = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            Object item = raw.get(i);
            if (!(item instanceof ResolveInfo)) {
                continue;
            }
            ResolveInfo copy = new ResolveInfo((ResolveInfo) item);
            if (copy.activityInfo != null) {
                ActivityInfo info = new ActivityInfo(copy.activityInfo);
                if (info.applicationInfo != null) {
                    ApplicationInfo app = new ApplicationInfo(info.applicationInfo);
                    app.flags &= ~ApplicationInfo.FLAG_SYSTEM;
                    app.flags &= ~ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
                    info.applicationInfo = app;
                }
                copy.activityInfo = info;
            }
            out.add(copy);
        }
        return out;
    }

    private static void note(Object activity) {
        if (!(activity instanceof Activity)) {
            return;
        }
        Activity screen = (Activity) activity;
        String cls = screen.getClass().getName();
        if (matches(screen)) {
            armChild = false;
            open = true;
            listedClass = cls;
            if (SEEN.add(cls)) {
                XposedBridge.log("SettingsPlus: список приложений с системными, класс " + cls);
            }
            return;
        }
        if (armChild) {
            armChild = false;
            if (unrelated(screen)) {
                open = false;
                return;
            }
            open = true;
            listedClass = cls;
            if (SEEN.add(cls)) {
                XposedBridge.log("SettingsPlus: дочерний список камеры, класс " + cls);
            }
            return;
        }
        if (cls.equals(listedClass)) {
            if (unrelated(screen)) {
                open = false;
                listedClass = "";
                return;
            }
            open = true;
        }
    }

    private static boolean unrelated(Activity screen) {
        String name = screen.getClass().getName().toLowerCase(Locale.ROOT);
        if (name.contains("homepage") || name.endsWith(".settings")) {
            return true;
        }
        String title = screen.getTitle() == null ? "" : screen.getTitle().toString();
        String blob = HomeOrder.norm(title + " " + SectionHook.chromeTitle(screen));
        return "настройки".equals(blob) || blob.contains("экран и яркость");
    }

    private static boolean matches(Object activity) {
        if (!(activity instanceof Activity)) {
            return false;
        }
        Activity screen = (Activity) activity;
        String name = screen.getClass().getName().toLowerCase(Locale.ROOT);
        if (name.contains("cutout") || name.contains("notch") || name.contains("frontcamera")
                || name.contains("front_camera") || name.contains("displaycompat")
                || name.contains("compatiblemode") || name.contains("fullscreendisplay")
                || name.contains("fullscreenmode") || name.contains("fullscreen")
                || name.contains("full_screen") || name.contains("aspectratio")
                || name.contains("displaycut")) {
            return true;
        }
        String title = screen.getTitle() == null ? "" : screen.getTitle().toString();
        String chrome = SectionHook.chromeTitle(screen);
        String blob = HomeOrder.norm(title + " " + chrome);
        if (blob.contains("настроить приложения")) {
            return true;
        }
        if (blob.contains("фронтальн") && blob.contains("камер")) {
            return true;
        }
        return blob.contains("полноэкран") && (blob.contains("приложен") || name.contains("display"));
    }
}
