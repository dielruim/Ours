package com.dielruim.ours;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Сохраняет открытку в галерею, в альбом «Мы вдвоём». Имя файла: Имя_2026-12-22_18-30. */
public final class GallerySaver {
    private GallerySaver() {}

    public static final String ALBUM = "Мы вдвоём";

    /** @param at время открытки (мс), 0 — взять текущее. Вызывать не на главном потоке не обязательно: файл маленький. */
    public static boolean save(Context c, String b64, String partnerName, long at) {
        if (b64 == null || b64.isEmpty()) return false;
        try {
            byte[] bytes = Base64.decode(b64, Base64.NO_WRAP);   // это уже готовый JPEG — пишем как есть
            String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault())
                    .format(new Date(at > 0 ? at : System.currentTimeMillis()));
            String name = safe(partnerName) + "_" + stamp;

            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver cr = c.getContentResolver();
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, name + ".jpg");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + ALBUM);
                v.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (uri == null) return false;
                try (OutputStream out = cr.openOutputStream(uri)) {
                    if (out == null) return false;
                    out.write(bytes);
                }
                v.clear();
                v.put(MediaStore.Images.Media.IS_PENDING, 0);
                cr.update(uri, v, null, null);
                return true;
            } else {
                // Android 8–9: обычный файл + сообщаем галерее (нужно разрешение WRITE_EXTERNAL_STORAGE)
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES), ALBUM);
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File f = new File(dir, name + ".jpg");
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(bytes);
                }
                android.media.MediaScannerConnection.scanFile(c, new String[]{f.getAbsolutePath()},
                        new String[]{"image/jpeg"}, null);
                return true;
            }
        } catch (Exception e) {
            return false;
        }
    }

    private static String safe(String s) {
        if (s == null || s.trim().isEmpty()) return "Партнёр";
        return s.trim().replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
    }
}
