package com.dielruim.ours;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Виджет 1x1: число дней вместе. Нажатие открывает приложение. */
public class TogetherWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(c, m, id);
    }

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, TogetherWidget.class));
        for (int id : ids) update(c, m, id);
    }

    private static void update(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_together);

        long sd = Prefs.getStartDay(c);
        if (sd < 0) {
            v.setTextViewText(R.id.widget_big, "♥");
            v.setTextViewText(R.id.widget_small, "задай дату");
        } else {
            long d = Together.days(sd);
            v.setTextViewText(R.id.widget_big, "♥");
            v.setTextViewText(R.id.widget_small, d + " " + Ui.plural(d, "день", "дня", "дней"));        }

        Intent open = new Intent(c, MainActivity.class);
        v.setOnClickPendingIntent(R.id.widget_root,
                PendingIntent.getActivity(c, 0, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        int color = Prefs.getWidgetColor(c);
        v.setInt(R.id.widget_bg, "setColorFilter", color);
        // на светлом фоне текст тёмный, на тёмном белый
        int textColor = androidx.core.graphics.ColorUtils.calculateLuminance(color) > 0.6 ? 0xFF212121 : 0xFFFFFFFF;
        v.setTextColor(R.id.widget_big, textColor);
        v.setTextColor(R.id.widget_small, textColor);
        m.updateAppWidget(id, v);
    }
}