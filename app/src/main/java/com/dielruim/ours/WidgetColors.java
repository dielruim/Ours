package com.dielruim.ours;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class WidgetColors {
    public static void show(Context c) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(Prefs.getWidgetColor(c), hsv);

        android.view.View preview = new android.view.View(c);
        preview.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 64)));

        android.widget.SeekBar hue = seek(c, 360, (int) hsv[0]);
        android.widget.SeekBar sat = seek(c, 100, Math.round(hsv[1] * 100));
        android.widget.SeekBar val = seek(c, 100, Math.round(hsv[2] * 100));

        Runnable upd = () -> {
            hsv[0] = hue.getProgress();
            hsv[1] = sat.getProgress() / 100f;
            hsv[2] = val.getProgress() / 100f;
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(Ui.dp(c, 12));
            d.setColor(android.graphics.Color.HSVToColor(hsv));
            preview.setBackground(d);
        };
        android.widget.SeekBar.OnSeekBarChangeListener l = new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) { upd.run(); }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) {}
        };
        hue.setOnSeekBarChangeListener(l);
        sat.setOnSeekBarChangeListener(l);
        val.setOnSeekBarChangeListener(l);
        upd.run();

        android.widget.LinearLayout root = new android.widget.LinearLayout(c);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = Ui.dp(c, 20);
        root.setPadding(pad, pad, pad, pad);
        root.addView(preview);
        root.addView(label(c, "Оттенок"));
        root.addView(hue);
        root.addView(label(c, "Насыщенность"));
        root.addView(sat);
        root.addView(label(c, "Яркость"));
        root.addView(val);

        new MaterialAlertDialogBuilder(c)
                .setTitle("Цвет виджета")
                .setView(root)
                .setPositiveButton("Выбрать", (d, w) -> {
                    Prefs.setWidgetColor(c, android.graphics.Color.HSVToColor(hsv));
                    TogetherWidget.updateAll(c.getApplicationContext());
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private static android.widget.SeekBar seek(Context c, int max, int progress) {
        android.widget.SeekBar s = new android.widget.SeekBar(c);
        s.setMax(max);
        s.setProgress(progress);
        return s;
    }

    private static android.widget.TextView label(Context c, String text) {
        android.widget.TextView t = new android.widget.TextView(c);
        t.setText(text);
        t.setPadding(0, Ui.dp(c, 12), 0, 0);
        return t;
    }
}