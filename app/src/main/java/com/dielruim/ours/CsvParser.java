package com.dielruim.ours;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public final class CsvParser {
    private CsvParser() {}

    private static final DateTimeFormatter[] DATES = {
            DateTimeFormatter.ofPattern("d.M.yyyy"),
            DateTimeFormatter.ofPattern("yyyy-M-d"),
            DateTimeFormatter.ofPattern("d/M/yyyy")};

    public static List<Lesson> parse(String text) {
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        String[] lines = text.split("\\r?\\n");
        char delim = detectDelimiter(lines);
        ZoneId zone = ZoneId.systemDefault();
        List<Lesson> out = new ArrayList<>();

        for (String line : lines) {
            if (line.trim().isEmpty()) continue;
            List<String> c = split(line, delim);
            if (c.size() < 4) continue;
            LocalDate date = parseDate(c.get(0));
            if (date == null) continue;            // заголовок или мусор пропускаем
            LocalTime s = parseTime(c.get(1));
            LocalTime e = parseTime(c.get(2));
            String title = c.get(3).trim();
            if (s == null || title.isEmpty()) continue;

            Lesson l = new Lesson();
            l.title = title;
            l.start = date.atTime(s).atZone(zone).toInstant().toEpochMilli();
            l.end = (e != null && e.isAfter(s))
                    ? date.atTime(e).atZone(zone).toInstant().toEpochMilli()
                    : l.start + 90 * 60000L;
            List<String> parts = new ArrayList<>();
            if (c.size() > 4 && !c.get(4).trim().isEmpty()) parts.add(c.get(4).trim());
            if (c.size() > 5 && !c.get(5).trim().isEmpty()) parts.add(c.get(5).trim());
            l.note = Ui.join(parts, " · ");
            out.add(l);
        }
        return out;
    }

    private static char detectDelimiter(String[] lines) {
        for (String line : lines) {
            if (line.trim().isEmpty()) continue;
            int semi = count(line, ';'), comma = count(line, ','), tab = count(line, '\t');
            if (semi >= comma && semi >= tab && semi > 0) return ';';
            if (tab > comma) return '\t';
            return ',';
        }
        return ';';
    }

    private static int count(String s, char ch) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ch) n++;
        return n;
    }

    /** Делит строку по разделителю, учитывая значения в кавычках. */
    private static List<String> split(String line, char delim) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == delim && !quoted) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        out.add(cur.toString());
        return out;
    }

    private static LocalDate parseDate(String s) {
        s = s.trim();
        for (DateTimeFormatter f : DATES) {
            try {
                return LocalDate.parse(s, f);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static LocalTime parseTime(String s) {
        s = s.trim();
        for (String p : new String[]{"H:mm", "H:mm:ss"}) {
            try {
                return LocalTime.parse(s, DateTimeFormatter.ofPattern(p));
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}