package com.dielruim.ours;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.Base64;

import java.io.ByteArrayOutputStream;

/** Мелкие помощники для картинок: Base64 <-> Bitmap, обрезка, скругление. */
public final class Bmp {
    private Bmp() {}

    /** Base64 (JPEG/PNG) -> Bitmap. Не больше ~maxSide*2 по большей стороне. null, если не вышло. */
    public static Bitmap fromB64(String b64, int maxSide) {
        if (b64 == null || b64.isEmpty()) return null;
        try {
            byte[] raw = Base64.decode(b64, Base64.NO_WRAP);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(raw, 0, raw.length, o2);
        } catch (Exception e) {
            return null;
        }
    }

    public static String toB64(Bitmap bm, int quality) {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.JPEG, quality, bo);
        return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
    }

    /** Уменьшает так, чтобы большая сторона была не больше maxSide. */
    public static Bitmap scaleMax(Bitmap src, int maxSide) {
        if (src == null) return null;
        float s = (float) maxSide / Math.max(src.getWidth(), src.getHeight());
        if (s >= 1f) return src;
        return Bitmap.createScaledBitmap(src, Math.round(src.getWidth() * s), Math.round(src.getHeight() * s), true);
    }

    /** Квадрат по центру размером size x size. */
    public static Bitmap cropSquare(Bitmap src, int size) {
        int s = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - s) / 2, y = (src.getHeight() - s) / 2;
        Bitmap sq = Bitmap.createBitmap(src, x, y, s, s);
        return Bitmap.createScaledBitmap(sq, size, size, true);
    }

    public static Bitmap rounded(Bitmap src, float radius) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        c.drawRoundRect(new RectF(0, 0, src.getWidth(), src.getHeight()), radius, radius, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, 0, 0, p);
        return out;
    }

    public static Bitmap circle(Bitmap src) {
        return rounded(src, Math.min(src.getWidth(), src.getHeight()) / 2f);
    }

    /** Круглая заглушка-аватар: цветной круг с первой буквой имени. */
    public static Bitmap letterAvatar(String name, int size) {
        int[] colors = {0xFFE57373, 0xFFBA68C8, 0xFF64B5F6, 0xFF4DB6AC, 0xFFFFB74D, 0xFF90A4AE, 0xFFF06292};
        String n = name == null ? "" : name.trim();
        int color = colors[Math.abs(n.hashCode()) % colors.length];
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size * 0.45f);
        String letter = n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase();
        float y = size / 2f - (p.descent() + p.ascent()) / 2f;
        c.drawText(letter, size / 2f, y, p);
        return bm;
    }
}
