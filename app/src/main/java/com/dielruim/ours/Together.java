package com.dielruim.ours;

import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** Расчёты для "сколько мы вместе" и красивых дат. */
public final class Together {
    private Together() {}

    public static class Milestone {
        public String label;
        public long daysLeft;
    }

    public static long days(long startDay) {
        return ChronoUnit.DAYS.between(LocalDate.ofEpochDay(startDay), LocalDate.now());
    }

    public static long hours(long startDay) {
        return days(startDay) * 24;
    }

    public static String ymd(long startDay) {
        Period p = Period.between(LocalDate.ofEpochDay(startDay), LocalDate.now());
        StringBuilder sb = new StringBuilder();
        if (p.getYears() > 0) sb.append(p.getYears()).append(" ")
                .append(Ui.plural(p.getYears(), "год", "года", "лет")).append(" ");
        if (p.getMonths() > 0) sb.append(p.getMonths()).append(" мес. ");
        sb.append(p.getDays()).append(" ").append(Ui.plural(p.getDays(), "день", "дня", "дней"));
        return sb.toString().trim();
    }

    public static String ymdShort(long startDay) {
        Period p = Period.between(LocalDate.ofEpochDay(startDay), LocalDate.now());
        return p.getYears() + "г " + p.getMonths() + "м " + p.getDays() + "д";
    }

    public static String spaced(long n) {
        return String.format(Locale.US, "%,d", n).replace(',', ' ');
    }

    /** Ближайшая красивая дата: круглые дни, "зеркальные" числа, месяцы и годовщины. */
    public static Milestone next(long startDay) {
        LocalDate start = LocalDate.ofEpochDay(startDay);
        LocalDate today = LocalDate.now();
        Milestone best = null;

        for (int n = 1; n <= 100; n++) best = pick(best, start.plusDays(100L * n), (100 * n) + " дней", today);
        long[] special = {111, 222, 333, 444, 555, 666, 777, 888, 999, 1111, 1234, 2222, 3333};
        for (long d : special) best = pick(best, start.plusDays(d), d + " " + Ui.plural(d, "день", "дня", "дней"), today);
        for (int m = 1; m <= 360; m++) {
            String label = (m % 12 == 0)
                    ? (m / 12) + " " + Ui.plural(m / 12, "год", "года", "лет") + " вместе"
                    : m + " мес. вместе";
            best = pick(best, start.plusMonths(m), label, today);
        }
        return best;
    }

    private static Milestone pick(Milestone best, LocalDate date, String label, LocalDate today) {
        long left = ChronoUnit.DAYS.between(today, date);
        if (left < 0) return best;
        if (best == null || left < best.daysLeft) {
            Milestone m = new Milestone();
            m.label = label;
            m.daysLeft = left;
            return m;
        }
        return best;
    }
}
