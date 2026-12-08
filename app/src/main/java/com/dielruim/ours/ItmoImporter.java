package com.dielruim.ours;

import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import api.myitmo.MyItmo;

/**
 * Импорт личного расписания через неофициальную библиотеку my-itmo-api.
 *
 * Поля её моделей (Schedule и т.д.) в документации не описаны, поэтому ответ сериализуется в JSON
 * и занятия ищутся "по смыслу" (ключи со start/end, subject/name, room, teacher).
 * Если после первого запуска в Logcat (тег ItmoImport) видно, что формат другой — поправь ScheduleJson ниже.
 */
public final class ItmoImporter {
    private ItmoImporter() {}

    private static final String TAG = "ItmoImport";
    private static final ZoneId MSK = ZoneId.of("Europe/Moscow");

    public static List<Lesson> fetch(String login, String password) throws Exception {
        MyItmo itmo = new MyItmo();
        itmo.auth(login, password);

        Gson gson = gson();
        LocalDate from = LocalDate.now().with(DayOfWeek.MONDAY);
        LocalDate end = from.plusWeeks(16);
        List<Lesson> out = new ArrayList<>();
        boolean logged = false;
        while (from.isBefore(end)) {
            LocalDate to = from.plusDays(27);
            Object body = itmo.getApi().getPersonalSchedule(from, to).execute().body();
            if (body != null) {
                JsonElement json = gson.toJsonTree(body);
                if (!logged) {
                    String s = json.toString();
                    Log.d(TAG, "Пример ответа: " + s.substring(0, Math.min(3000, s.length())));
                    logged = true;
                }
                walk(json, null, out);
            }
            from = to.plusDays(1);
        }
        // убрать дубликаты
        Set<String> seen = new HashSet<>();
        List<Lesson> uniq = new ArrayList<>();
        for (Lesson l : out) if (seen.add(l.docId())) uniq.add(l);
        return uniq;
    }

    private static Gson gson() {
        return new GsonBuilder()
                .registerTypeAdapter(LocalDate.class, (JsonSerializer<LocalDate>) (s, t, c) -> new JsonPrimitive(s.toString()))
                .registerTypeAdapter(LocalTime.class, (JsonSerializer<LocalTime>) (s, t, c) -> new JsonPrimitive(s.toString()))
                .registerTypeAdapter(LocalDateTime.class, (JsonSerializer<LocalDateTime>) (s, t, c) -> new JsonPrimitive(s.toString()))
                .registerTypeAdapter(OffsetDateTime.class, (JsonSerializer<OffsetDateTime>) (s, t, c) -> new JsonPrimitive(s.toString()))
                .registerTypeAdapter(ZonedDateTime.class, (JsonSerializer<ZonedDateTime>) (s, t, c) -> new JsonPrimitive(s.toString()))
                .registerTypeAdapter(Instant.class, (JsonSerializer<Instant>) (s, t, c) -> new JsonPrimitive(s.toString()))
                .create();
    }

    // ---------- эвристический разбор JSON ----------

    private static void walk(JsonElement el, LocalDate ctxDate, List<Lesson> out) {
        if (el == null) return;
        if (el.isJsonArray()) {
            JsonArray a = el.getAsJsonArray();
            for (JsonElement e : a) walk(e, ctxDate, out);
            return;
        }
        if (!el.isJsonObject()) return;
        JsonObject o = el.getAsJsonObject();
        LocalDate d = ctxDate;
        LocalDate own = findDate(o);
        if (own != null) d = own;

        Lesson l = tryLesson(o, d);
        if (l != null) {
            out.add(l);
            return;
        }
        for (Map.Entry<String, JsonElement> e : o.entrySet()) walk(e.getValue(), d, out);
    }

    private static LocalDate findDate(JsonObject o) {
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            String k = e.getKey().toLowerCase();
            if ((k.equals("date") || k.equals("day") || k.equals("lesson_date") || k.equals("lessondate"))
                    && e.getValue().isJsonPrimitive()) {
                String s = e.getValue().getAsString();
                if (s.length() >= 10) {
                    try {
                        return LocalDate.parse(s.substring(0, 10));
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static Lesson tryLesson(JsonObject o, LocalDate d) {
        long[] t = timesIn(o, d);
        if (t == null) {
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                if (e.getValue().isJsonObject()) {
                    t = timesIn(e.getValue().getAsJsonObject(), d);
                    if (t != null) break;
                }
            }
        }
        if (t == null) return null;

        String title = null;
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            String k = e.getKey().toLowerCase();
            if (k.contains("subject") || k.contains("discipline")) {
                title = str(e.getValue());
                if (title != null && !title.isEmpty()) break;
            }
        }
        if (title == null || title.isEmpty()) {
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                String k = e.getKey().toLowerCase();
                if (k.equals("title") || k.equals("name")) {
                    title = str(e.getValue());
                    if (title != null && !title.isEmpty()) break;
                }
            }
        }
        if (title == null || title.isEmpty()) return null;

        List<String> parts = new ArrayList<>();
        addPart(parts, o, "type", "kind");
        addPart(parts, o, "room", "auditor", "place", "location");
        addPart(parts, o, "teacher", "lecturer", "tutor");

        Lesson l = new Lesson();
        l.title = title;
        l.note = Ui.join(parts, " · ");
        l.start = t[0];
        l.end = t[1];
        return l;
    }

    private static void addPart(List<String> parts, JsonObject o, String... keys) {
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            String k = e.getKey().toLowerCase();
            if (k.endsWith("id") || k.contains("_id") || k.contains("code") || k.contains("number")) continue;
            for (String key : keys) {
                if (k.contains(key)) {
                    String s = str(e.getValue());
                    if (s != null && !s.isEmpty() && !s.matches("[\\d\\s.,-]+")) {
                        parts.add(s);
                        return;
                    }
                }
            }
        }
    }

    private static String str(JsonElement e) {
        if (e == null || e.isJsonNull()) return null;
        if (e.isJsonPrimitive()) return e.getAsString().trim();
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : new String[]{"name", "title", "short_name", "shortName", "fio", "full_name", "fullName"}) {
                JsonElement v = o.get(k);
                if (v != null && v.isJsonPrimitive()) return v.getAsString().trim();
            }
        }
        return null;
    }

    private static long[] timesIn(JsonObject o, LocalDate d) {
        Long s = null, e = null;
        for (Map.Entry<String, JsonElement> en : o.entrySet()) {
            if (!en.getValue().isJsonPrimitive()) continue;
            String k = en.getKey().toLowerCase();
            boolean isStart = k.contains("start") || k.contains("begin") || k.equals("from");
            boolean isEnd = k.contains("end") || k.contains("finish") || k.equals("to");
            if (!isStart && !isEnd) continue;
            Long m = moment(en.getValue().getAsJsonPrimitive(), d);
            if (m == null) continue;
            if (isStart && s == null) s = m;
            else if (isEnd && e == null) e = m;
        }
        if (s == null) return null;
        return new long[]{s, e != null && e > s ? e : s + 90 * 60000L};
    }

    private static Long moment(JsonPrimitive p, LocalDate d) {
        try {
            if (p.isNumber()) {
                long v = p.getAsLong();
                if (v > 100000000000L) return v;
                if (v > 1000000000L) return v * 1000;
                return null;
            }
            String s = p.getAsString().trim();
            if (s.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) {
                if (d == null) return null;
                if (s.indexOf(':') == 1) s = "0" + s;
                return d.atTime(LocalTime.parse(s)).atZone(MSK).toInstant().toEpochMilli();
            }
            if (s.length() >= 16 && (s.charAt(10) == 'T' || s.charAt(10) == ' ')) {
                try {
                    return OffsetDateTime.parse(s).toInstant().toEpochMilli();
                } catch (Exception ignored) {
                }
                return LocalDateTime.parse(s.replace(' ', 'T')).atZone(MSK).toInstant().toEpochMilli();
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
