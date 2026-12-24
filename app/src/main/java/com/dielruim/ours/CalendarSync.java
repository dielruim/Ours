package com.dielruim.ours;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;
import android.provider.CalendarContract.Reminders;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Записывает общие события в системный календарь телефона (CalendarContract).
 * Samsung Calendar и Google Calendar читают один и тот же провайдер, поэтому работает в обоих.
 */
public final class CalendarSync {
    private CalendarSync() {}

    public static class CalInfo {
        public long id;
        public String name;
        public String account;
        public String type;

        @Override
        public String toString() { return name + " (" + account + ")"; }
    }

    public static boolean hasPermission(Context c) {
        return ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(c, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    /** Ставит в системном календаре ровно то напоминание, которое выбрано в приложении. */
    private static void applyReminder(Context c, ContentResolver cr, String itemId, long evId, int minutes) {
        if (evId < 0 || minutes == -2) return;                 // не задано — системное не трогаем
        SharedPreferences done = c.getSharedPreferences("ours_remind", Context.MODE_PRIVATE);
        if (done.getInt(itemId, -3) == minutes) return;        // уже поставлено, не дёргаем календарь
        try {
            cr.delete(Reminders.CONTENT_URI, Reminders.EVENT_ID + "=?", new String[]{String.valueOf(evId)});
            ContentValues ev = new ContentValues();
            ev.put(Events.HAS_ALARM, minutes >= 0 ? 1 : 0);
            cr.update(ContentUris.withAppendedId(Events.CONTENT_URI, evId), ev, null, null);
            if (minutes >= 0) {
                ContentValues r = new ContentValues();
                r.put(Reminders.EVENT_ID, evId);
                r.put(Reminders.MINUTES, minutes);
                r.put(Reminders.METHOD, Reminders.METHOD_ALERT);
                cr.insert(Reminders.CONTENT_URI, r);
            }
            done.edit().putInt(itemId, minutes).apply();
        } catch (Exception ignored) {
        }
    }

    public static List<CalInfo> listCalendars(Context c) {
        List<CalInfo> out = new ArrayList<>();
        if (!hasPermission(c)) return out;
        String[] proj = {Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE};
        try (Cursor cur = c.getContentResolver().query(Calendars.CONTENT_URI, proj,
                Calendars.CALENDAR_ACCESS_LEVEL + " >= ?",
                new String[]{String.valueOf(Calendars.CAL_ACCESS_CONTRIBUTOR)}, Calendars._ID)) {
            while (cur != null && cur.moveToNext()) {
                CalInfo i = new CalInfo();
                i.id = cur.getLong(0);
                i.name = cur.getString(1);
                i.account = cur.getString(2);
                i.type = cur.getString(3);
                out.add(i);
            }
        } catch (SecurityException ignored) {
        }
        return out;
    }

    /** Если календарь ещё не выбран — берём календарь Google-аккаунта, иначе первый доступный. */
    public static void ensureDefault(Context c) {
        if (Prefs.getCalendarId(c) >= 0 || !hasPermission(c)) return;
        List<CalInfo> list = listCalendars(c);
        if (list.isEmpty()) return;
        CalInfo pick = list.get(0);
        for (CalInfo i : list) {
            if ("com.google".equals(i.type)) {
                pick = i;
                break;
            }
        }
        Prefs.setCalendarId(c, pick.id);
    }

    /** Смена календаря: события, ранее созданные приложением, удаляются из старого. */
    public static synchronized void setCalendar(Context c, long newId) {
        if (Prefs.getCalendarId(c) == newId) return;
        clearMapped(c);
        Prefs.setCalendarId(c, newId);
    }

    private static void clearMapped(Context c) {
        SharedPreferences map = Prefs.map(c);
        ContentResolver cr = c.getContentResolver();
        if (hasPermission(c)) {
            for (Map.Entry<String, ?> e : map.getAll().entrySet()) {
                try {
                    cr.delete(ContentUris.withAppendedId(Events.CONTENT_URI, ((Number) e.getValue()).longValue()), null, null);
                } catch (Exception ignored) {
                }
            }
        }
        map.edit().clear().apply();
    }

    private static final String MARK = "ours://event/";

    /** id событий календаря телефона, помеченных нашим id (первое — основное, остальные — дубли). */
    private static List<Long> findMarked(ContentResolver cr, long calId, String id) {
        List<Long> out = new ArrayList<>();
        try (Cursor cur = cr.query(Events.CONTENT_URI, new String[]{Events._ID},
                Events.CALENDAR_ID + "=? AND " + Events.CUSTOM_APP_URI + "=? AND " + Events.DELETED + "=0",
                new String[]{String.valueOf(calId), MARK + id}, Events._ID)) {
            while (cur != null && cur.moveToNext()) out.add(cur.getLong(0));
        } catch (Exception ignored) {
        }
        return out;
    }

    private static boolean exists(ContentResolver cr, long localId) {
        try (Cursor cur = cr.query(ContentUris.withAppendedId(Events.CONTENT_URI, localId),
                new String[]{Events._ID}, null, null, null)) {
            return cur != null && cur.moveToFirst();
        } catch (Exception e) {
            return false;
        }
    }

    /** allowDelete=false — не удалять лишнее (например, если пришёл пустой снимок из кэша). */
    public static synchronized void sync(Context c, List<Item> events, boolean allowDelete) {
        long calId = Prefs.getCalendarId(c);
        if (calId < 0 || !hasPermission(c)) return;
        ContentResolver cr = c.getContentResolver();
        SharedPreferences map = Prefs.map(c);
        Set<String> present = new HashSet<>();
        try {
            for (Item e : events) {
                present.add(e.id);
                ContentValues v = new ContentValues();
                v.put(Events.TITLE, e.title);
                v.put(Events.DESCRIPTION, e.note == null ? "" : e.note);
                v.put(Events.DTSTART, e.start);
                v.put(Events.DTEND, e.end > e.start ? e.end : e.start + 3600000L);
                v.put(Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
                v.put(Events.CUSTOM_APP_PACKAGE, c.getPackageName());
                v.put(Events.CUSTOM_APP_URI, MARK + e.id);

                List<Long> found = findMarked(cr, calId, e.id);
                long local = map.getLong(e.id, -1);
                if (found.isEmpty() && local >= 0 && exists(cr, local)) found.add(local); // старые, ещё без метки
                for (int k = 1; k < found.size(); k++) {                                  // лишние копии
                    cr.delete(ContentUris.withAppendedId(Events.CONTENT_URI, found.get(k)), null, null);
                }

                boolean done = false;
                if (!found.isEmpty()) {
                    Uri u = ContentUris.withAppendedId(Events.CONTENT_URI, found.get(0));
                    done = cr.update(u, v, null, null) > 0;
                    if (done) map.edit().putLong(e.id, found.get(0)).apply();
                }
                if (!done) {
                    applyReminder(c, cr, e.id, map.getLong(e.id, -1), e.remind);
                    v.put(Events.CALENDAR_ID, calId);
                    Uri u = cr.insert(Events.CONTENT_URI, v);
                    if (u != null) map.edit().putLong(e.id, ContentUris.parseId(u)).apply();
                }
            }
            if (allowDelete) {
                for (String id : new ArrayList<>(map.getAll().keySet())) {
                    if (present.contains(id)) continue;
                    long local = map.getLong(id, -1);
                    if (local >= 0) {
                        cr.delete(ContentUris.withAppendedId(Events.CONTENT_URI, local), null, null);
                    }
                    map.edit().remove(id).apply();
                }
            }
        } catch (SecurityException ignored) {
        }
    }
}
