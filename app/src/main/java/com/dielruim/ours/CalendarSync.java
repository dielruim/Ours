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

                long local = map.getLong(e.id, -1);
                boolean updated = false;
                if (local >= 0) {
                    Uri u = ContentUris.withAppendedId(Events.CONTENT_URI, local);
                    updated = cr.update(u, v, null, null) > 0;
                }
                if (!updated) {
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
