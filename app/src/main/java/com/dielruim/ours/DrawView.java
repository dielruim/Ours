package com.dielruim.ours;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Квадратный холст для рисования пальцем: цвета, толщина, отмена. */
public class DrawView extends View {
    private static class Stroke {
        final Path path = new Path();
        final Paint paint;
        Stroke(Paint p) { paint = p; }
    }

    private final List<Stroke> strokes = new ArrayList<>();
    private Stroke cur;
    private int color = 0xFF212121;
    private float width;
    private float lx, ly;

    public DrawView(Context c, AttributeSet a) {
        super(c, a);
        width = 6 * getResources().getDisplayMetrics().density;
    }

    public void setColor(int c) { color = c; }

    public void setWidth(float px) { width = px; }

    public boolean isEmpty() { return strokes.isEmpty(); }

    public void undo() {
        if (!strokes.isEmpty()) {
            strokes.remove(strokes.size() - 1);
            invalidate();
        }
    }

    public void clear() {
        strokes.clear();
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int s = MeasureSpec.getSize(w);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(Color.WHITE);
        for (Stroke s : strokes) c.drawPath(s.path, s.paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(color);
                p.setStrokeWidth(width);
                cur = new Stroke(p);
                cur.path.moveTo(x, y);
                cur.path.lineTo(x + 0.01f, y); // чтобы касание без движения рисовало точку
                strokes.add(cur);
                lx = x;
                ly = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (cur != null) {
                    cur.path.quadTo(lx, ly, (x + lx) / 2f, (y + ly) / 2f);
                    lx = x;
                    ly = y;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (cur != null) cur.path.lineTo(x, y);
                cur = null;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    /** Рисунок в виде квадратной картинки size x size (белый фон). */
    public Bitmap toBitmap(int size) {
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        float s = size / (float) Math.max(1, getWidth());
        c.scale(s, s);
        onDraw(c);
        return bm;
    }
}
