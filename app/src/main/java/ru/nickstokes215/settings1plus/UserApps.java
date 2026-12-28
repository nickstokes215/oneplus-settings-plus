package ru.nickstokes215.settings1plus;

import java.util.ArrayList;

/** Пункты, которые пользователь добавил сам: имя, пакет и значок. */
public final class UserApps {

    public static final String KEY = "user_apps";

    public static final String[] ICONS = {
            "assets/ic_pick_01.png",
            "assets/ic_pick_02.png",
            "assets/ic_pick_03.png",
            "assets/ic_pick_04.png",
            "assets/ic_pick_05.png",
            "assets/ic_pick_06.png",
            "assets/ic_pick_07.png",
            "assets/ic_pick_08.png",
            "assets/ic_pick_09.png",
            "assets/ic_pick_10.png",
            "assets/ic_pick_11.png",
            "assets/ic_pick_12.png",
            "assets/ic_pick_13.png",
            "assets/ic_pick_14.png",
            "assets/ic_pick_15.png",
            "assets/ic_pick_16.png",
            "assets/ic_pick_17.png",
            "assets/ic_pick_18.png",
            "assets/ic_pick_19.png",
            "assets/ic_pick_20.png",
            "assets/ic_pick_21.png",
            "assets/ic_pick_22.png",
            "assets/ic_pick_23.png",
            "assets/ic_pick_24.png",
            "assets/ic_pick_25.png",
            "assets/ic_pick_26.png",
            "assets/ic_pick_27.png",
            "assets/ic_pick_28.png",
            "assets/ic_pick_29.png"
    };

    public final String id;
    public final String title;
    public final String pkg;
    public final String icon;

    public UserApps(String id, String title, String pkg, String icon) {
        this.id = id;
        this.title = title;
        this.pkg = pkg;
        this.icon = icon;
    }

    public static ArrayList<UserApps> parse(String raw) {
        ArrayList<UserApps> list = new ArrayList<>();
        if (raw == null || raw.length() == 0) {
            return list;
        }
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0) {
                continue;
            }
            String[] parts = line.split("\\|", 4);
            if (parts.length < 4 || !HomeOrder.isUser(parts[0])) {
                continue;
            }
            list.add(new UserApps(parts[0], parts[1], parts[2], parts[3]));
        }
        return list;
    }

    public static String join(ArrayList<UserApps> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            UserApps app = list.get(i);
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(app.id).append('|')
                    .append(safe(app.title)).append('|')
                    .append(safe(app.pkg)).append('|')
                    .append(safe(app.icon));
        }
        return sb.toString();
    }

    public static UserApps find(ArrayList<UserApps> list, String id) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) {
                return list.get(i);
            }
        }
        return null;
    }

    public static boolean isCmd(String pkg) {
        return pkg != null && pkg.startsWith("cmd:");
    }

    public static String commandOf(String pkg) {
        if (!isCmd(pkg) || pkg.length() < 5) {
            return "";
        }
        return pkg.substring(4).trim();
    }

    public static boolean isLink(String pkg) {
        if (pkg == null) {
            return false;
        }
        String value = pkg.trim().toLowerCase(java.util.Locale.ROOT);
        return value.startsWith("http://") || value.startsWith("https://");
    }

    /** Серый пункт: виден, но не нажимается. */
    public static boolean isGray(String pkg) {
        if (pkg == null) {
            return false;
        }
        String value = pkg.trim().toLowerCase(java.util.Locale.ROOT);
        return "gray".equals(value) || value.startsWith("gray:");
    }

    private static String safe(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('|', ' ').replace('\n', ' ').trim();
    }
}
