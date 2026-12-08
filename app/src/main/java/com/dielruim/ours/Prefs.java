package com.dielruim.ours;

import android.content.Context;
import android.content.SharedPreferences;

/** Локальные настройки телефона (не синхронизируются). */
public final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("ours", Context.MODE_PRIVATE);
    }

    /** Соответствие id события Firestore -> id события в календаре телефона. */
    public static SharedPreferences map(Context c) {
        return c.getApplicationContext().getSharedPreferences("ours_map", Context.MODE_PRIVATE);
    }

    public static String getCoupleId(Context c) { return sp(c).getString("coupleId", null); }
    public static void setCoupleId(Context c, String id) {
        if (id == null) sp(c).edit().remove("coupleId").apply();
        else sp(c).edit().putString("coupleId", id).apply();
    }

    /** Дата начала отношений в виде epochDay, -1 если не задана. */
    public static long getStartDay(Context c) { return sp(c).getLong("startDay", -1); }
    public static void setStartDay(Context c, long day) { sp(c).edit().putLong("startDay", day).apply(); }
    public static long getCalendarId(Context c) { return sp(c).getLong("calendarId", -1); }
    public static void setCalendarId(Context c, long id) { sp(c).edit().putLong("calendarId", id).apply(); }

    public static int getWidgetColor(Context c) { return sp(c).getInt("widgetColor", 0xFFE91E63); }
    public static void setWidgetColor(Context c, int color) { sp(c).edit().putInt("widgetColor", color).apply(); }
}
