package com.dielruim.ours;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.text.TextPaint;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Колесо фортуны. Указатель — сверху; победитель задаётся заранее, анимация подводит колесо к нему. */
public class WheelView extends View {
    private static final int[] COLORS = {
            0xFFEF5350, 0xFFAB47BC, 0xFF5C6BC0, 0xFF29B6F6,
            0xFF26A69A, 0xFF9CCC65, 0xFFFFCA28, 0xFFFF7043};

    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Random random = new Random();
    private List<String> labels = new ArrayList<>();

    public WheelView(Context c) { this(c, null); }

    public WheelView(Context c, AttributeSet a) {
        super(c, a);
        text.setColor(Color.WHITE);
        text.setTextSize(Ui.dp(c, 13));
        text.setFakeBoldText(true);
        text.setShadowLayer(3f, 0, 0, 0x99000000);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Ui.dp(c, 4));
        ring.setColor(0xFF212121);
    }

    public void setLabels(List<String> l) {
        labels = new ArrayList<>(l);
        setRotation(0);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = labels.size();
        if (n == 0) return;
        float inset = Ui.dp(getContext(), 30);
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f - inset;
        rect.set(cx - r, cy - r, cx + r, cy + r);
        float sweep = 360f / n;

        for (int i = 0; i < n; i++) {
            arc.setColor(COLORS[i % COLORS.length]);
            canvas.drawArc(rect, -90 + i * sweep, sweep, true, arc);
        }
        if (n <= 14) {
            for (int i = 0; i < n; i++) {
                canvas.save();
                canvas.rotate(-90 + (i + 0.5f) * sweep, cx, cy);
                String s = TextUtils.ellipsize(labels.get(i), text, r * 0.68f, TextUtils.TruncateAt.END).toString();
                canvas.drawText(s, cx + r * 0.25f, cy + text.getTextSize() / 3f, text);
                canvas.restore();
            }
        }
        canvas.drawCircle(cx, cy, r, ring);
    }

    /** Крутит колесо так, чтобы под указателем остался сектор winner. */
    public void spin(int winner, Runnable onEnd) {
        int n = labels.size();
        if (n == 0) return;
        float sweep = 360f / n;
        float jitter = (random.nextFloat() - 0.5f) * sweep * 0.7f;
        float current = getRotation() % 360f;
        setRotation(current);
        // под указателем (сверху) оказывается угол колеса (360 - R) mod 360
        float targetMod = 360f - ((winner + 0.5f) * sweep + jitter);
        float target = 360f * 5 + targetMod;
        while (target <= current + 360f * 4) target += 360f;
        animate().rotation(target)
                .setDuration(4200)
                .setInterpolator(new DecelerateInterpolator(2f))
                .withEndAction(onEnd)
                .start();
    }
}
