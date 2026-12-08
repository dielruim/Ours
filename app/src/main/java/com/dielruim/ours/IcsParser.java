package com.dielruim.ours;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Минимальный разбор .ics (VEVENT). Повторяющиеся события (RRULE) не разворачиваются. */
public final class IcsParser {
    private IcsParser() {}

    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyyMMdd");

    public static List<Lesson> parse(String text) {
        List<String> lines = new ArrayList<>();
        for (String r : text.split("\\r?\\n")) {
            if ((r.startsWith(" ") || r.startsWith("\t")) && !lines.isEmpty()) {
                int last = lines.size() - 1;
                lines.set(last, lines.get(last) + r.substring(1));
            } else {
                lines.add(r);
            }
        }
        List<Lesson> out = new ArrayList<>();
        boolean in = false;
        String sum = "", loc = "", desc = "", ds = null, de = null, dsKey = "", deKey = "";
        for (String line : lines) {
            if (line.equals("BEGIN:VEVENT")) {
                in = true;
                sum = "";
                loc = "";
                desc = "";
                ds = null;
                de = null;
                dsKey = "";
                deKey = "";
                continue;
            }
            if (line.equals("END:VEVENT")) {
                in = false;
                long s = parseDt(dsKey, ds);
                long e = parseDt(deKey, de);
                if (s > 0) {
                    Lesson l = new Lesson();
                    l.title = sum.isEmpty() ? "(без названия)" : sum;
                    l.start = s;
                    l.end = e > s ? e : s + 90 * 60000L;
                    StringBuilder note = new StringBuilder(loc);
                    String d1 = desc.split("\n")[0].trim();
                    if (!d1.isEmpty()) {
                        if (note.length() > 0) note.append(" · ");
                        note.append(d1);
                    }
                    l.note = note.toString();
                    out.add(l);
                }
                continue;
            }
            if (!in) continue;
            int c = line.indexOf(':');
            if (c < 0) continue;
            String key = line.substring(0, c);
            String val = line.substring(c + 1);
            int sc = key.indexOf(';');
            String name = (sc >= 0 ? key.substring(0, sc) : key).toUpperCase();
            switch (name) {
                case "SUMMARY": sum = unescape(val); break;
                case "LOCATION": loc = unescape(val); break;
                case "DESCRIPTION": desc = unescape(val); break;
                case "DTSTART": ds = val; dsKey = key; break;
                case "DTEND": de = val; deKey = key; break;
                default: break;
            }
        }
        return out;
    }

    private static long parseDt(String key, String val) {
        if (val == null) return 0;
        val = val.trim();
        try {
            ZoneId zone = ZoneId.systemDefault();
            int t = key.indexOf("TZID=");
            if (t >= 0) {
                String z = key.substring(t + 5);
                int end = z.indexOf(';');
                if (end >= 0) z = z.substring(0, end);
                z = z.replace("\"", "");
                try {
                    zone = ZoneId.of(z);
                } catch (Exception ignored) {
                }
            }
            if (val.endsWith("Z")) {
                return LocalDateTime.parse(val.substring(0, val.length() - 1), DT)
                        .toInstant(ZoneOffset.UTC).toEpochMilli();
            }
            if (val.length() == 8) {
                return LocalDate.parse(val, D).atStartOfDay(zone).toInstant().toEpochMilli();
            }
            return LocalDateTime.parse(val, DT).atZone(zone).toInstant().toEpochMilli();
        } catch (Exception e) {
            return 0;
        }
    }

    private static String unescape(String s) {
        return s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",")
                .replace("\\;", ";").replace("\\\\", "\\");
    }
}
