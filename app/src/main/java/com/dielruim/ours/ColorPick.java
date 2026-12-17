package com.dielruim.ours;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Диалог «Свой цвет»: три ползунка (оттенок, насыщенность, яркость) и превью. */
public final class ColorPick {
    private ColorPick() {}

    public interface OnPick { void pick(int color); }

    public static void show(Context c, int initial, OnPick cb) {
        float[] hsv = new float[3];
        Color.colorToHSV(initial, hsv);

        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(c, 24);
        root.setPadding(pad, Ui.dp(c, 12), pad, 0);

        View preview = new View(c);
        root.addView(preview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 56)));

        GradientDrawable[] g = new GradientDrawable[3];
        SeekBar[] bars = new SeekBar[3];
        String[] names = {"Оттенок", "Насыщенность", "Яркость"};
        int[] max = {360, 100, 100};
        float[] start = {hsv[0], hsv[1] * 100, hsv[2] * 100};

        Runnable[] update = new Runnable[1];
        for (int i = 0; i < 3; i++) {
            TextView label = new TextView(c);
            label.setText(names[i]);
            label.setAlpha(0.7f);
            label.setTextSize(13);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 14);
            root.addView(label, lp);

            g[i] = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0, 0});
            g[i].setCornerRadius(Ui.dp(c, 8));
            SeekBar bar = new SeekBar(c);
            bar.setMax(max[i]);
            bar.setProgress(Math.round(start[i]));
            bar.setBackground(new InsetDrawable(g[i], 0, Ui.dp(c, 14), 0, Ui.dp(c, 14)));
            ColorStateList clear = ColorStateList.valueOf(Color.TRANSPARENT);
            bar.setProgressTintList(clear);
            bar.setProgressBackgroundTintList(clear);
            bars[i] = bar;
            root.addView(bar);
        }

        update[0] = () -> {
            int[] hues = new int[7];
            for (int k = 0; k < 7; k++) hues[k] = Color.HSVToColor(new float[]{k * 60f, 1f, 1f});
            g[0].setColors(hues);
            g[1].setColors(new int[]{Color.HSVToColor(new float[]{hsv[0], 0f, hsv[2]}),
                    Color.HSVToColor(new float[]{hsv[0], 1f, hsv[2]})});
            g[2].setColors(new int[]{Color.HSVToColor(new float[]{hsv[0], hsv[1], 0f}),
                    Color.HSVToColor(new float[]{hsv[0], hsv[1], 1f})});
            GradientDrawable p = new GradientDrawable();
            p.setCornerRadius(Ui.dp(c, 14));
            p.setColor(Color.HSVToColor(hsv));
            p.setStroke(Ui.dp(c, 1), 0x33000000);
            preview.setBackground(p);
        };

        SeekBar.OnSeekBarChangeListener l = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                hsv[0] = bars[0].getProgress();
                hsv[1] = bars[1].getProgress() / 100f;
                hsv[2] = bars[2].getProgress() / 100f;
                update[0].run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        };
        for (SeekBar bar : bars) bar.setOnSeekBarChangeListener(l);
        update[0].run();

        new MaterialAlertDialogBuilder(c)
                .setTitle("Свой цвет")
                .setView(root)
                .setPositiveButton("Выбрать", (d, w) -> cb.pick(Color.HSVToColor(hsv)))
                .setNegativeButton("Отмена", null)
                .show();
    }
}
