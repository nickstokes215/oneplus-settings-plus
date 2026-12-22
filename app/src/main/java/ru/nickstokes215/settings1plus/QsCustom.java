package ru.nickstokes215.settings1plus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Свои подписи плиток: как в шторке сейчас и как должно стать. */
public final class QsCustom {

    public static final String KEY = "qs_custom_rows";

    private QsCustom() {
    }

    public static final class Row {
        public boolean on = true;
        public String original = "";
        public String line1 = "";
        public String line2 = "";

        public String text() {
            String first = line1 == null ? "" : line1.trim();
            String second = line2 == null ? "" : line2.trim();
            if (second.length() == 0) {
                return first;
            }
            return first + "\n" + second;
        }
    }

    public static ArrayList<Row> parse(String raw) {
        ArrayList<Row> rows = new ArrayList<Row>();
        if (raw == null || raw.length() == 0) {
            return rows;
        }
        String[] parts = raw.split("\n", -1);
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].length() == 0) {
                continue;
            }
            String[] field = parts[i].split("\t", -1);
            Row row = new Row();
            row.on = field.length > 0 && !"0".equals(field[0]);
            row.original = field.length > 1 ? field[1] : "";
            row.line1 = field.length > 2 ? field[2] : "";
            row.line2 = field.length > 3 ? field[3] : "";
            rows.add(row);
        }
        return rows;
    }

    public static String format(List<Row> rows) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (i > 0) {
                out.append('\n');
            }
            out.append(row.on ? '1' : '0');
            out.append('\t');
            out.append(clean(row.original));
            out.append('\t');
            out.append(clean(row.line1));
            out.append('\t');
            out.append(clean(row.line2));
        }
        return out.toString();
    }

    /** null, если строка шторки не из своего списка. */
    public static String match(String blob, String raw) {
        if (blob == null || blob.length() == 0 || raw == null || raw.length() == 0) {
            return null;
        }
        String plain = norm(raw);
        if (plain.length() == 0) {
            return null;
        }
        ArrayList<Row> rows = parse(blob);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (!row.on) {
                continue;
            }
            String text = row.text();
            if (text.length() == 0 || clean(row.original).length() == 0) {
                continue;
            }
            if (plain.equals(norm(row.original)) || plain.equals(norm(text))) {
                return text;
            }
        }
        return null;
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('\n', ' ').replace('\t', ' ').trim();
    }

    private static String norm(String raw) {
        String value = raw.replace('\u00a0', ' ').replace('\n', ' ').trim().toLowerCase(Locale.ROOT);
        value = value.replace('\u2010', '-').replace('\u2011', '-').replace('\u2013', '-').replace('\u2014', '-');
        StringBuilder out = new StringBuilder(value.length());
        boolean space = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ' ' || c == '\t') {
                space = out.length() > 0;
                continue;
            }
            if (space) {
                out.append(' ');
                space = false;
            }
            out.append(c);
        }
        return out.toString();
    }
}
