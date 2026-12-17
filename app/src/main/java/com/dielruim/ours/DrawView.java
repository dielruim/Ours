package com.dielruim.ours;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Холст для рисования. Всё, что нарисовано, хранится списком действий (ops),
 * поэтому работают отмена и возврат (undo / redo) для ЛЮБОГО действия: линии, фигуры,
 * наклейки, смены фона и даже «Очистить».
 */
public class DrawView extends View {
    public enum Tool { PEN, MARKER, NEON, DOTS, ERASER, LINE, RECT, OVAL, HEART, STAMP }

    public interface Listener { void onHistory(); }

    private interface Op { void draw(Canvas c); }

    private static class PathOp implements Op {
        final Path path = new Path();
        final Paint[] paints;
        PathOp(Paint... p) { paints = p; }
        @Override public void draw(Canvas c) { for (Paint p : paints) c.drawPath(path, p); }
    }

    private static class ShapeOp implements Op {
        final Tool tool;
        final Paint paint;
        float x1, y1, x2, y2;
        ShapeOp(Tool t, Paint p) { tool = t; paint = p; }
        @Override public void draw(Canvas c) {
            float l = Math.min(x1, x2), r = Math.max(x1, x2), t = Math.min(y1, y2), b = Math.max(y1, y2);
            switch (tool) {
                case LINE: c.drawLine(x1, y1, x2, y2, paint); break;
                case RECT: c.drawRoundRect(new RectF(l, t, r, b), 12f, 12f, paint); break;
                case OVAL: c.drawOval(new RectF(l, t, r, b), paint); break;
                case HEART: c.drawPath(heart(l, t, r, b), paint); break;
                default: break;
            }
        }
    }

    private static Path heart(float l, float t, float r, float b) {
        float w = r - l, h = b - t, cx = (l + r) / 2f;
        Path p = new Path();
        p.moveTo(cx, b);
        p.cubicTo(l - w * 0.15f, t + h * 0.6f, l + w * 0.05f, t - h * 0.05f, cx, t + h * 0.3f);
        p.cubicTo(r - w * 0.05f, t - h * 0.05f, r + w * 0.15f, t + h * 0.6f, cx, b);
        p.close();
        return p;
    }

    private static class StampOp implements Op {
        final String text;
        final float x, y;
        final Paint paint;
        StampOp(String s, float x, float y, Paint p) { text = s; this.x = x; this.y = y; paint = p; }
        @Override public void draw(Canvas c) {
            float base = y - (paint.descent() + paint.ascent()) / 2f;
            c.drawText(text, x, base, paint);
        }
    }

    private static class BgOp implements Op {
        final int color;
        BgOp(int c) { color = c; }
        @Override public void draw(Canvas c) {}
    }

    private static class ClearOp implements Op {
        @Override public void draw(Canvas c) {}
    }

    private final List<Op> ops = new ArrayList<>();
    private final List<Op> redoStack = new ArrayList<>();
    private Op preview;
    private ShapeOp shape;
    private Listener listener;

    private Tool tool = Tool.PEN;
    private int color = 0xFF212121;
    private float width;
    private boolean fill;
    private String stamp;
    private float lx, ly, downX, downY;

    public DrawView(Context c, AttributeSet a) {
        super(c, a);
        width = 6 * getResources().getDisplayMetrics().density;
        setLayerType(LAYER_TYPE_SOFTWARE, null); // нужно для свечения «неона»
    }

    // ---------- настройки ----------

    public void setListener(Listener l) { listener = l; }
    public void setTool(Tool t) { tool = t; }
    public void setColor(int c) { color = c; }
    public void setWidth(float px) { width = px; }
    public void setFill(boolean f) { fill = f; }
    public void setStamp(String s) { stamp = s; }
    public boolean hasStamp() { return stamp != null && !stamp.isEmpty(); }

    public void setBackgroundFill(int c) { commit(new BgOp(c)); }

    // ---------- история ----------

    public boolean canUndo() { return !ops.isEmpty(); }
    public boolean canRedo() { return !redoStack.isEmpty(); }

    public void undo() {
        if (ops.isEmpty()) return;
        redoStack.add(ops.remove(ops.size() - 1));
        changed();
    }

    public void redo() {
        if (redoStack.isEmpty()) return;
        ops.add(redoStack.remove(redoStack.size() - 1));
        changed();
    }

    /** Очистить всё. Это тоже шаг истории: можно вернуть кнопкой «Вперёд/Назад». */
    public void clear() {
        if (hasContent()) commit(new ClearOp());
    }

    public boolean isEmpty() { return !hasContent(); }

    private boolean hasContent() {
        int from = startIndex();
        for (int i = from; i < ops.size(); i++) {
            Op o = ops.get(i);
            if (!(o instanceof BgOp) && !(o instanceof ClearOp)) return true;
        }
        return bgColor() != Color.WHITE;
    }

    private int startIndex() {
        for (int i = ops.size() - 1; i >= 0; i--) if (ops.get(i) instanceof ClearOp) return i + 1;
        return 0;
    }

    private int bgColor() {
        int bg = Color.WHITE;
        for (Op o : ops) {
            if (o instanceof BgOp) bg = ((BgOp) o).color;
            else if (o instanceof ClearOp) bg = Color.WHITE;
        }
        return bg;
    }

    private void commit(Op op) {
        ops.add(op);
        redoStack.clear();
        preview = null;
        shape = null;
        changed();
    }

    private void changed() {
        invalidate();
        if (listener != null) listener.onHistory();
    }

    // ---------- рисование ----------

    @Override
    protected void onMeasure(int w, int h) {
        int s = MeasureSpec.getSize(w);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(bgColor());
        int layer = c.saveLayer(0, 0, getWidth(), getHeight(), null); // в слое ластик стирает только штрихи
        for (int i = startIndex(); i < ops.size(); i++) ops.get(i).draw(c);
        if (preview != null) preview.draw(c);
        c.restoreToCount(layer);
    }

    private Paint stroke(float w, int col) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(col);
        p.setStrokeWidth(w);
        return p;
    }

    private PathOp newPathOp() {
        switch (tool) {
            case MARKER: {
                Paint p = stroke(width * 2.5f, color);
                p.setAlpha(110);
                return new PathOp(p);
            }
            case NEON: {
                Paint glow = stroke(width * 1.6f, color);
                glow.setShadowLayer(width * 2f, 0, 0, color);
                Paint core = stroke(Math.max(1f, width * 0.5f), lighten(color));
                return new PathOp(glow, core);
            }
            case DOTS: {
                Paint p = stroke(width, color);
                p.setPathEffect(new DashPathEffect(new float[]{0.1f, width * 2.2f}, 0));
                return new PathOp(p);
            }
            case ERASER: {
                Paint p = stroke(width * 2.5f, Color.TRANSPARENT);
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                return new PathOp(p);
            }
            default:
                return new PathOp(stroke(width, color));
        }
    }

    private static int lighten(int c) {
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        hsv[1] *= 0.25f;
        hsv[2] = 1f;
        return Color.HSVToColor(hsv);
    }

    private boolean isShapeTool() {
        return tool == Tool.LINE || tool == Tool.RECT || tool == Tool.OVAL || tool == Tool.HEART;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        float slop = 6 * getResources().getDisplayMetrics().density;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                downX = lx = x;
                downY = ly = y;
                if (isShapeTool()) {
                    Paint p = stroke(width, color);
                    if (fill && tool != Tool.LINE) p.setStyle(Paint.Style.FILL);
                    shape = new ShapeOp(tool, p);
                    shape.x1 = shape.x2 = x;
                    shape.y1 = shape.y2 = y;
                    preview = shape;
                } else if (tool != Tool.STAMP) {
                    PathOp po = newPathOp();
                    po.path.moveTo(x, y);
                    po.path.lineTo(x + 0.01f, y); // касание без движения = точка
                    preview = po;
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (shape != null) {
                    shape.x2 = x;
                    shape.y2 = y;
                } else if (preview instanceof PathOp) {
                    ((PathOp) preview).path.quadTo(lx, ly, (x + lx) / 2f, (y + ly) / 2f);
                    lx = x;
                    ly = y;
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (tool == Tool.STAMP) {
                    if (hasStamp()) {
                        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                        p.setTextAlign(Paint.Align.CENTER);
                        p.setColor(color);
                        p.setTextSize(Math.max(24 * getResources().getDisplayMetrics().density, width * 4f));
                        commit(new StampOp(stamp, x, y, p));
                    }
                } else if (shape != null) {
                    shape.x2 = x;
                    shape.y2 = y;
                    boolean moved = Math.abs(x - downX) > slop || Math.abs(y - downY) > slop;
                    if (moved) commit(shape);
                    else {
                        preview = null;
                        shape = null;
                        invalidate();
                    }
                } else if (preview instanceof PathOp) {
                    ((PathOp) preview).path.lineTo(x, y);
                    commit(preview);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                preview = null;
                shape = null;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    /** Рисунок квадратной картинкой size x size. */
    public Bitmap toBitmap(int size) {
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        float s = size / (float) Math.max(1, getWidth());
        c.scale(s, s);
        onDraw(c);
        return bm;
    }
}
