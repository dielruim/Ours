package com.dielruim.ours;

import android.content.Context;
import android.content.SharedPreferences;

/** Настройки уведомлений. Хранятся на этом телефоне: у каждого из пары — свои. */
public final class NotifyPrefs {
    private NotifyPrefs() {}

    public static final String MASTER = "master";
    public static final String GENDER = "gender";   // как писать про партнёра: 0 нейтрально, 1 «добавила», 2 «добавил»

    /** Разделы: коллекция в Firestore, название в настройках. */
    public static final String[] COLL = {"wishlist", "notes", "places", "events", "postcards"};
    public static final String[] LABEL = {"Вишлист", "Заметки", "Места", "Календарь", "Открытки"};

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("ours_notify", Context.MODE_PRIVATE);
    }

    public static boolean on(Context c, String key) { return sp(c).getBoolean(key, true); }

    public static void set(Context c, String key, boolean v) { sp(c).edit().putBoolean(key, v).apply(); }

    public static int gender(Context c) { return sp(c).getInt(GENDER, 0); }

    public static void setGender(Context c, int g) { sp(c).edit().putInt(GENDER, g).apply(); }

    private static String lastKey(Context c, String coll) {
        return "last_" + Prefs.getCoupleId(c) + "_" + coll;
    }

    /** Время последней проверки раздела (-1 — ещё не проверяли). */
    public static long last(Context c, String coll) { return sp(c).getLong(lastKey(c, coll), -1); }

    public static void setLast(Context c, String coll, long t) {
        sp(c).edit().putLong(lastKey(c, coll), t).apply();
    }

    /** При включении раздела старое не показываем: считаем «с этого момента». */
    public static void resetLast(Context c, String coll) { setLast(c, coll, System.currentTimeMillis()); }
}
