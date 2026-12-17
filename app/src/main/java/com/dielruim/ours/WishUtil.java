package com.dielruim.ours;

import android.content.Context;
import android.util.TypedValue;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Валюты, форматирование цены и «сердечки» желанности. */
public final class WishUtil {
    private WishUtil() {}

    public static final String[] CUR = {"₽", "$", "€", "£", "¥", "₸", "Br", "₴"};
    private static final Pattern NUM = Pattern.compile("(\\d[\\d\\s\\u00A0]*(?:[.,]\\d+)?)");

    /** 2500 -> "2 500", 12.5 -> "12,50" (пробел неразрывный). */
    public static String fmtNumber(double v) {
        String s = (v == Math.rint(v))
                ? String.format(Locale.US, "%,d", (long) v)
                : String.format(Locale.US, "%,.2f", v);
        return s.replace(',', '\u0001').replace('.', ',').replace('\u0001', '\u00A0');
    }

    /** Число для редактирования: 2500 или 12.5 (без пробелов). */
    public static String plainNumber(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    /** "2 500 ₽"; для старых записей — как была написана цена. */
    public static String format(Item it) {
        if (it.priceValue >= 0) {
            String s = fmtNumber(it.priceValue);
            return it.currency.isEmpty() ? s : s + "\u00A0" + it.currency;
        }
        return it.price;
    }

    public static Double parseAmount(String s) {
        if (s == null) return null;
        String t = s.replace("\u00A0", "").replace(" ", "").replace(',', '.').trim();
        if (t.isEmpty()) return null;
        try {
            double v = Double.parseDouble(t);
            return v < 0 ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Сумма записи (в том числе из старого текстового поля «цена»), либо null. */
    public static Double numOf(Item it) {
        if (it.priceValue >= 0) return it.priceValue;
        if (it.price == null || it.price.isEmpty()) return null;
        Matcher m = NUM.matcher(it.price);
        return m.find() ? parseAmount(m.group(1)) : null;
    }

    /** Валюта записи; для старых — угадываем по тексту; "" если не ясно. */
    public static String curOf(Item it) {
        if (it.priceValue >= 0) return it.currency;
        String p = it.price == null ? "" : it.price.toLowerCase(Locale.ROOT);
        if (p.contains("₽") || p.contains("руб") || p.contains("р.") || p.endsWith("р")) return "₽";
        for (String c : CUR) if (it.price.contains(c)) return c;
        return "";
    }

    public static int curIndex(String cur) {
        for (int i = 0; i < CUR.length; i++) if (CUR[i].equals(cur)) return i;
        return 0;
    }

    /** 3 -> "♥♥♥♡♡" */
    public static String hearts(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 5; i++) sb.append(i <= n ? '♥' : '♡');
        return sb.toString();
    }

    public static int primary(Context c) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(androidx.appcompat.R.attr.colorPrimary, tv, true);
        return tv.data;
    }
}
