package com.dielruim.ours;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Импорт расписания из CSV с выбором столбцов; выбор запоминается по набору заголовков. */
public final class CsvImport {
    private CsvImport() {}

    public static final class Table {
        public String[] headers = new String[0];
        public final List<String[]> rows = new ArrayList<>();
        public boolean hasHeader;
    }

    /** Номера столбцов (0..), -1 = не используется. */
    public static final class Mapping {
        public int date = -1, start = -1, end = -1, title = -1, room = -1, teacher = -1;

        String encode() { return date + "," + start + "," + end + "," + title + "," + room + "," + teacher; }

        static Mapping decode(String s) {
            try {
                String[] p = s.split(",");
                Mapping m = new Mapping();
                m.date = Integer.parseInt(p[0]);
                m.start = Integer.parseInt(p[1]);
                m.end = Integer.parseInt(p[2]);
                m.title = Integer.parseInt(p[3]);
                m.room = Integer.parseInt(p[4]);
                m.teacher = Integer.parseInt(p[5]);
                return m;
            } catch (Exception e) {
                return null;
            }
        }

        public boolean valid(int cols) {
            return date >= 0 && start >= 0 && title >= 0
                    && date < cols && start < cols && title < cols
                    && end < cols && room < cols && teacher < cols;
        }
    }

    // ---------- чтение таблицы ----------

    public static Table read(String text) throws Exception {
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        char sep = detectSeparator(text);
        List<String[]> recs = records(text, sep);
        if (recs.isEmpty()) throw new Exception("файл пустой");

        int width = 0;
        for (int i = 0; i < Math.min(recs.size(), 20); i++) width = Math.max(width, recs.get(i).length);
        Table t = new Table();
        String[] first = pad(recs.get(0), width);
        boolean header = true;
        for (String cell : first) if (parseDate(cell) != null) header = false;   // в первой строке есть дата — заголовков нет
        t.hasHeader = header;
        t.headers = new String[width];
        for (int i = 0; i < width; i++) {
            String h = header ? first[i].trim() : "";
            t.headers[i] = h.isEmpty() ? "Колонка " + (i + 1) : h;
        }
        for (int i = header ? 1 : 0; i < recs.size(); i++) t.rows.add(pad(recs.get(i), width));
        if (t.rows.isEmpty()) throw new Exception("в файле только заголовки");
        return t;
    }

    private static String[] pad(String[] r, int w) {
        String[] o = new String[w];
        for (int i = 0; i < w; i++) o[i] = i < r.length ? r[i] : "";
        return o;
    }

    private static char detectSeparator(String text) {
        int nl = text.indexOf('\n');
        String line = nl < 0 ? text : text.substring(0, nl);
        int semi = 0, comma = 0, tab = 0;
        for (char ch : line.toCharArray()) {
            if (ch == ';') semi++;
            else if (ch == ',') comma++;
            else if (ch == '\t') tab++;
        }
        if (tab > semi && tab > comma) return '\t';
        return comma > semi ? ',' : ';';
    }

    /** Разбор с учётом кавычек и переносов внутри ячеек. */
    private static List<String[]> records(String text, char sep) {
        List<String[]> out = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; }
                    else quoted = false;
                } else cell.append(ch);
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == sep) {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                addRow(out, row);
                row = new ArrayList<>();
            } else cell.append(ch);
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            addRow(out, row);
        }
        return out;
    }

    private static void addRow(List<String[]> out, List<String> row) {
        boolean empty = true;
        for (String s : row) if (!s.trim().isEmpty()) empty = false;
        if (!empty) out.add(row.toArray(new String[0]));
    }

    // ---------- угадывание столбцов ----------

    private static boolean has(String h, String[] contains, String[] equals) {
        for (String s : contains) if (h.contains(s)) return true;
        for (String s : equals) if (h.equals(s)) return true;
        return false;
    }

    public static Mapping guess(String[] headers) {
        Mapping m = new Mapping();
        boolean[] used = new boolean[headers.length];
        m.date = find(headers, used, new String[]{"дата", "date"}, new String[]{"день"});
        m.start = find(headers, used, new String[]{"начал", "start", "from"}, new String[]{"с", "время"});
        m.end = find(headers, used, new String[]{"конец", "конц", "окончан", "end", "finish"}, new String[]{"до"});
        m.title = find(headers, used, new String[]{"предмет", "дисциплин", "назван", "subject", "title", "name", "пара"}, new String[]{});
        m.room = find(headers, used, new String[]{"аудитор", "кабинет", "room", "место", "location"}, new String[]{"ауд"});
        m.teacher = find(headers, used, new String[]{"препод", "teacher", "педагог", "фио"}, new String[]{});
        return m;
    }

    private static int find(String[] headers, boolean[] used, String[] contains, String[] equals) {
        for (int i = 0; i < headers.length; i++) {
            if (used[i]) continue;
            String h = headers[i].toLowerCase(Locale.ROOT).trim();
            if (has(h, contains, equals)) {
                used[i] = true;
                return i;
            }
        }
        return -1;
    }

    // ---------- запоминание выбора ----------

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("ours_csv", Context.MODE_PRIVATE);
    }

    private static String sig(Table t) {
        StringBuilder sb = new StringBuilder(t.hasHeader ? "h:" : "n:");
        for (String h : t.headers) sb.append(h.toLowerCase(Locale.ROOT).trim()).append('|');
        return sb.toString();
    }

    public static Mapping loadSaved(Context c, Table t) {
        String s = sp(c).getString(sig(t), null);
        Mapping m = s == null ? null : Mapping.decode(s);
        return m != null && m.valid(t.headers.length) ? m : null;
    }

    public static void save(Context c, Table t, Mapping m) {
        sp(c).edit().putString(sig(t), m.encode()).apply();
    }

    public static void clearSaved(Context c) {
        sp(c).edit().clear().apply();
    }

    // ---------- разбор в занятия ----------

    private static final Pattern D1 = Pattern.compile("(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})");
    private static final Pattern D2 = Pattern.compile("(\\d{4})[./-](\\d{1,2})[./-](\\d{1,2})");
    private static final Pattern D3 = Pattern.compile("(\\d{1,2})[./-](\\d{1,2})[./-](\\d{2})\\b");
    private static final Pattern T = Pattern.compile("(\\d{1,2})[:.](\\d{2})");

    static LocalDate parseDate(String s) {
        if (s == null) return null;
        try {
            Matcher m = D2.matcher(s);
            if (m.find()) return LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            m = D1.matcher(s);
            if (m.find()) return LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
            m = D3.matcher(s);
            if (m.find()) return LocalDate.of(2000 + Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Минуты от начала суток или -1. */
    static int parseMinutes(String s) {
        if (s == null) return -1;
        Matcher m = T.matcher(s);
        if (!m.find()) return -1;
        int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2));
        return h < 24 && mi < 60 ? h * 60 + mi : -1;
    }

    private static String cell(String[] r, int i) { return i < 0 || i >= r.length ? "" : r[i].trim(); }

    public static List<Lesson> parse(Table t, Mapping m) throws Exception {
        ZoneId z = ZoneId.systemDefault();
        List<Lesson> out = new ArrayList<>();
        int bad = 0;
        for (String[] r : t.rows) {
            LocalDate d = parseDate(cell(r, m.date));
            int s = parseMinutes(cell(r, m.start));
            String title = cell(r, m.title);
            if (d == null || s < 0 || title.isEmpty()) { bad++; continue; }
            int e = parseMinutes(cell(r, m.end));
            if (e <= s) e = s + 90;

            List<String> parts = new ArrayList<>();
            String room = cell(r, m.room), teacher = cell(r, m.teacher);
            if (!room.isEmpty()) parts.add(room);
            if (!teacher.isEmpty()) parts.add(teacher);

            Lesson l = new Lesson();
            l.title = title;
            l.note = String.join(" · ", parts);
            l.start = d.atStartOfDay(z).plusMinutes(s).toInstant().toEpochMilli();
            l.end = d.atStartOfDay(z).plusMinutes(e).toInstant().toEpochMilli();
            out.add(l);
        }
        if (out.isEmpty()) {
            throw new Exception("не удалось разобрать ни одной строки — проверь выбранные столбцы (даты и время)");
        }
        return out;
    }
}
