package com.dielruim.ours;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.RemoteViews;

/** Виджет «Открытка»: показывает последнюю картинку от партнёра. Тап открывает экран открыток. */
public class PostcardWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) update(context, mgr, id);
        PostcardWorker.refreshNow(context); // подтянуть свежее в фоне
    }

    public static void refreshAll(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(context, PostcardWidget.class));
        for (int id : ids) update(context, mgr, id);
    }

    private static void update(Context ctx, AppWidgetManager mgr, int id) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_postcard);

        Postcards.Card card = Postcards.cached(ctx);
        Bitmap bm = null;
        if (card != null) {
            bm = Bmp.scaleMax(Bmp.fromB64(card.b64, 480), 480);
            if (bm != null) bm = Bmp.rounded(bm, 40f);
        }
        if (bm != null) {
            v.setImageViewBitmap(R.id.pc_image, bm);
            v.setViewVisibility(R.id.pc_image, View.VISIBLE);
            v.setViewVisibility(R.id.pc_empty, View.GONE);
            if (card.fromName.isEmpty()) {
                v.setViewVisibility(R.id.pc_from, View.GONE);
            } else {
                v.setTextViewText(R.id.pc_from, "от " + card.fromName);
                v.setViewVisibility(R.id.pc_from, View.VISIBLE);
            }
        } else {
            v.setViewVisibility(R.id.pc_image, View.GONE);
            v.setViewVisibility(R.id.pc_from, View.GONE);
            v.setViewVisibility(R.id.pc_empty, View.VISIBLE);
        }

        Intent open = new Intent(ctx, PostcardActivity.class);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.pc_root, pi);

        mgr.updateAppWidget(id, v);
    }
}
