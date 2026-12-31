package ru.nickstokes215.settings1plus;

import android.content.Context;

import java.util.ArrayList;

/** Свои разделы на главной: папка с именем, значком и своими пунктами. */
public final class UserFolders {

    public static final String KEY = "user_folders";

    public final String id;
    public final String title;
    public final String icon;

    public UserFolders(String id, String title, String icon) {
        this.id = id;
        this.title = title;
        this.icon = icon;
    }

    public static ArrayList<UserFolders> parse(String raw) {
        ArrayList<UserFolders> list = new ArrayList<>();
        if (raw == null || raw.length() == 0) {
            return list;
        }
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0) {
                continue;
            }
            String[] parts = line.split("\\|", 3);
            if (parts.length < 3 || !HomeOrder.isFolder(parts[0])) {
                continue;
            }
            list.add(new UserFolders(parts[0], parts[1], parts[2]));
        }
        return list;
    }

    public static String join(ArrayList<UserFolders> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            UserFolders folder = list.get(i);
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(folder.id).append('|')
                    .append(safe(folder.title)).append('|')
                    .append(safe(folder.icon));
        }
        return sb.toString();
    }

    public static UserFolders find(ArrayList<UserFolders> list, String id) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) {
                return list.get(i);
            }
        }
        return null;
    }

    public static String titleOf(Context context, String id) {
        Tr.attach(context);
        String custom = TargetStore.get(context, "title_" + id, "");
        if (custom.length() > 0) {
            return custom;
        }
        UserFolders folder = find(parse(TargetStore.get(context, KEY, "")), id);
        if (folder == null || folder.title.length() == 0) {
            return Tr.t("Раздел");
        }
        return folder.title;
    }

    private static String safe(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('|', ' ').replace('\n', ' ');
    }
}
