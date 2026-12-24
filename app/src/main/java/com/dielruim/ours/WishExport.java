package com.dielruim.ours;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;
import android.util.Base64;

import androidx.core.content.FileProvider;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.FutureTarget;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.Locale;

/** Экспорт списка желаний: PDF, CSV (для Excel) и обычный текст. */
public final class WishExport {
    private WishExport() {}

    private static File dir(Context c) {
        File d = new File(c.getCacheDir(), "exports");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    private static String today() {
        return new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date());
    }

    // ---------------- CSV ----------------

    private static String q(String s) {
        if (s == null) s = "";
        return "\"" + s.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\"";
    }

    public static File csv(Context c, List<Item> items) throws IOException {
        File f = new File(dir(c), "wishlist.csv");
        try (OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            w.write('\uFEFF'); // BOM — иначе Excel покажет кракозябры
            w.write("Название;Цена;Валюта;Желанность (1-5);Подарок уже есть;Ссылка на товар;Ссылка на картинку;Комментарий\r\n");
            for (Item it : items) {
                Double num = WishUtil.numOf(it);
                String cur = WishUtil.curOf(it);
                w.write(q(it.title) + ";"
                        + (num == null ? q(it.price) : q(WishUtil.plainNumber(num).replace('.', ','))) + ";"
                        + q(cur) + ";"
                        + (it.want > 0 ? it.want : "") + ";"
                        + (it.done ? "да" : "нет") + ";"
                        + q(it.link) + ";"
                        + q(it.imageUrl) + ";"
                        + q(it.note) + "\r\n");
            }
        }
        return f;
    }

    // ---------------- текст ----------------

    public static String text(String title, List<Item> items) {
        StringBuilder sb = new StringBuilder(title).append('\n');
        int n = 1;
        for (Item it : items) {
            sb.append('\n').append(n++).append(". ").append(it.title);
            String price = WishUtil.format(it);
            if (!price.isEmpty()) sb.append(" — ").append(price);
            if (it.want > 0) sb.append("  ").append(WishUtil.hearts(it.want));
            if (it.done) sb.append("  ✓ уже есть");
            if (!it.link.isEmpty()) sb.append("\n   ").append(it.link);
            if (!it.note.isEmpty()) sb.append("\n   ").append(it.note);
        }
        return sb.toString();
    }

    // ---------------- PDF ----------------

    public static File pdf(Context c, String title, List<Item> items) throws IOException {
        final int W = 595, H = 842, M = 40;
        final int pink = 0xFFD95B7B;
        PdfDocument doc = new PdfDocument();

        TextPaint pTitle = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        pTitle.setTextSize(22);
        pTitle.setTypeface(Typeface.DEFAULT_BOLD);
        pTitle.setColor(pink);
        TextPaint pSub = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        pSub.setTextSize(10);
        pSub.setColor(Color.GRAY);
        TextPaint pName = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        pName.setTextSize(13);
        pName.setTypeface(Typeface.DEFAULT_BOLD);
        pName.setColor(Color.BLACK);
        TextPaint pMeta = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        pMeta.setTextSize(12);
        pMeta.setColor(Color.DKGRAY);
        TextPaint pNote = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        pNote.setTextSize(10);
        pNote.setColor(Color.DKGRAY);
        TextPaint pLink = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        pLink.setTextSize(9);
        pLink.setColor(0xFF2F6DB5);
        Paint line = new Paint();
        line.setColor(0xFFE5E0DD);
        Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        int pageNo = 1;
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
        Canvas cv = page.getCanvas();
        float y = M;

        cv.drawText(title, M, y + 20, pTitle);
        y += 30;
        cv.drawText(today() + "  ·  " + items.size() + " шт.", M, y + 10, pSub);
        y += 28;

        final int thumb = 64;
        Map<String, FutureTarget<Bitmap>> remote = startDownloads(c, items);   // фото по ссылке качаются параллельно
        for (Item it : items) {
            Bitmap pic = it.photoB64.isEmpty() ? fromRemote(remote.get(it.id)) : decode(it.photoB64);
            int textW = W - 2 * M - (pic != null ? thumb + 12 : 0);

            StaticLayout name = layout(it.title, pName, textW);

            SpannableStringBuilder meta = new SpannableStringBuilder();
            if (it.want > 0) {
                int s = meta.length();
                meta.append(WishUtil.hearts(it.want));
                meta.setSpan(new ForegroundColorSpan(pink), s, meta.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                meta.append("   ");
            }
            String price = WishUtil.format(it);
            if (!price.isEmpty()) meta.append(price).append("   ");
            if (it.done) meta.append("✓ уже есть");
            StaticLayout metaL = meta.length() == 0 ? null : layout(meta, pMeta, textW);
            StaticLayout note = it.note.isEmpty() ? null : layout(it.note, pNote, textW);
            StaticLayout link = it.link.isEmpty() ? null : layout(it.link, pLink, textW);

            float h = name.getHeight();
            if (metaL != null) h += 4 + metaL.getHeight();
            if (note != null) h += 4 + note.getHeight();
            if (link != null) h += 4 + link.getHeight();
            h = Math.max(h, pic != null ? thumb : 0) + 16;

            if (y + h > H - M) {
                doc.finishPage(page);
                page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, ++pageNo).create());
                cv = page.getCanvas();
                y = M;
            }

            float x = M;
            if (pic != null) {
                int sw = pic.getWidth(), sh = pic.getHeight(), side = Math.min(sw, sh);
                Rect src = new Rect((sw - side) / 2, (sh - side) / 2, (sw + side) / 2, (sh + side) / 2);
                cv.drawBitmap(pic, src, new Rect(M, (int) y, M + thumb, (int) y + thumb), bmp);
                x += thumb + 12;
            }
            float ty = y;
            ty = drawAt(cv, name, x, ty) + 4;
            if (metaL != null) ty = drawAt(cv, metaL, x, ty) + 4;
            if (note != null) ty = drawAt(cv, note, x, ty) + 4;
            if (link != null) drawAt(cv, link, x, ty);

            y += h;
            cv.drawLine(M, y - 8, W - M, y - 8, line);
        }
        doc.finishPage(page);

        File f = new File(dir(c), "wishlist.pdf");
        try (FileOutputStream out = new FileOutputStream(f)) {
            doc.writeTo(out);
        } finally {
            doc.close();
        }
        return f;
    }

    /** Запускает загрузку картинок по ссылкам (вызывать из фонового потока). */
    private static Map<String, FutureTarget<Bitmap>> startDownloads(Context c, List<Item> items) {
        Map<String, FutureTarget<Bitmap>> m = new HashMap<>();
        for (Item it : items) {
            if (!it.photoB64.isEmpty() || it.imageUrl.isEmpty()) continue;
            try {
                m.put(it.id, Glide.with(c.getApplicationContext()).asBitmap()
                        .load(it.imageUrl)
                        .disallowHardwareConfig()      // в PDF нельзя рисовать «аппаратные» битмапы
                        .submit(256, 256));
            } catch (Exception ignored) {
            }
        }
        return m;
    }

    private static Bitmap fromRemote(FutureTarget<Bitmap> f) {
        if (f == null) return null;
        try {
            return f.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            return null;                               // нет сети / ссылка не открывается — просто без фото
        }
    }

    private static StaticLayout layout(CharSequence s, TextPaint p, int w) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, w)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
    }

    private static float drawAt(Canvas cv, StaticLayout l, float x, float y) {
        cv.save();
        cv.translate(x, y);
        l.draw(cv);
        cv.restore();
        return y + l.getHeight();
    }

    private static Bitmap decode(String b64) {
        if (b64 == null || b64.isEmpty()) return null;
        try {
            byte[] raw = Base64.decode(b64, Base64.NO_WRAP);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            return BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------- отправка ----------------

    public static void share(Context c, File f, String mime) {
        Uri u = FileProvider.getUriForFile(c, c.getPackageName() + ".wishexport", f);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_STREAM, u);
        i.setClipData(ClipData.newRawUri("", u));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        c.startActivity(Intent.createChooser(i, "Поделиться списком"));
    }

    public static void shareText(Context c, String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        c.startActivity(Intent.createChooser(i, "Поделиться списком"));
    }
}
