package com.dielruim.ours;

import android.app.DatePickerDialog;
import android.content.Context;

import java.time.LocalDate;

public final class StartDate {
    private StartDate() {}

    public static void pick(Context c) {
        Context app = c.getApplicationContext();
        long sd = Prefs.getStartDay(app);
        LocalDate cur = sd < 0 ? LocalDate.now() : LocalDate.ofEpochDay(sd);
        DatePickerDialog dlg = new DatePickerDialog(c, (v, y, m, d) -> {
            long day = LocalDate.of(y, m + 1, d).toEpochDay();
            Repo.couple(app).update("startDate", day);
        }, cur.getYear(), cur.getMonthValue() - 1, cur.getDayOfMonth());
        dlg.getDatePicker().setMaxDate(System.currentTimeMillis());
        dlg.show();
    }
}