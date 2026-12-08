package com.dielruim.ours;

/** Передаёт текст из "Поделиться" (ссылка на товар) во вкладку вишлиста. */
public final class ShareHolder {
    private ShareHolder() {}

    private static String text;

    public static void put(String t) { text = t; }

    public static String take() {
        String t = text;
        text = null;
        return t;
    }
}
