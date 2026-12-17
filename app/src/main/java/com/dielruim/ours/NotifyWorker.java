package com.dielruim.ours;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Раз в ~15 минут смотрит, не добавил ли партнёр что-то новое, и показывает уведомление
 * «Настя добавила желание». Работает бесплатно, без серверов (опрос Firestore).
 */
public class NotifyWorker extends Worker {
    private static final String CHANNEL = "partner_updates";

    // по порядку совпадает с NotifyPrefs.COLL
    private static final String[] VERB = {"добавил", "добавил", "добавил", "добавил", "отправил"};
    private static final String[] ACC = {"желание", "заметку", "место", "событие", "открытку"};
    private static final String[] NOM = {"новое желание", "новая заметка", "новое место",
            "новое событие", "новая открытка"};

    public NotifyWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        String me = Repo.uid();
        if (Prefs.getCoupleId(c) == null || me == null) return Result.success();
        if (!NotifyPrefs.on(c, NotifyPrefs.MASTER)) return Result.success();
        if (!canNotify(c)) return Result.success();

        try {
            Map<String, String> names = new HashMap<>();
            for (int i = 0; i < NotifyPrefs.COLL.length; i++) {
                String coll = NotifyPrefs.COLL[i];
                if (!NotifyPrefs.on(c, coll)) continue;

                long last = NotifyPrefs.last(c, coll);
                if (last < 0) {                       // первый запуск: старое не показываем
                    NotifyPrefs.resetLast(c, coll);
                    continue;
                }
                boolean card = coll.equals("postcards");
                String field = card ? "updatedAt" : "createdAt";
                QuerySnapshot snap = Tasks.await(
                        Repo.col(c, coll).whereGreaterThan(field, last).get(Source.SERVER), 25, TimeUnit.SECONDS);

                long max = last;
                List<DocumentSnapshot> fresh = new ArrayList<>();
                for (DocumentSnapshot d : snap.getDocuments()) {
                    Long t = d.getLong(field);
                    if (t != null && t > max) max = t;
                    String author = card ? d.getId() : d.getString("author");
                    if (author == null || author.equals(me)) continue;
                    if ("folder".equals(d.getString("type"))) continue;   // папки заметок не считаем
                    fresh.add(d);
                }
                if (!fresh.isEmpty()) {
                    DocumentSnapshot first = fresh.get(0);
                    String author = card ? first.getId() : first.getString("author");
                    String name = names.get(author);
                    if (name == null) {
                        name = nameOf(c, author);
                        names.put(author, name);
                    }
                    show(c, i, name, fresh);
                }
                NotifyPrefs.setLast(c, coll, max);
            }
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }

    private static String nameOf(Context c, String uid) {
        try {
            DocumentSnapshot d = Tasks.await(Repo.col(c, "profiles").document(uid).get(), 15, TimeUnit.SECONDS);
            String n = d.getString("name");
            if (n != null && !n.trim().isEmpty()) return n.trim();
        } catch (Exception ignored) {
        }
        return "Партнёр";
    }

    private static boolean canNotify(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            return ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return NotificationManagerCompat.from(c).areNotificationsEnabled();
    }

    private static void show(Context c, int cat, String name, List<DocumentSnapshot> fresh) {
        int g = NotifyPrefs.gender(c);
        int n = fresh.size();
        String verb = VERB[cat] + (g == 1 ? "а" : "");
        String title, text = null;

        if (n == 1) {
            title = g == 0 ? name + ": " + NOM[cat] : name + " " + verb + " " + ACC[cat];
            String t = fresh.get(0).getString("title");
            if (t != null && !t.isEmpty() && cat != 4) text = "«" + t + "»";
        } else {
            title = g == 0
                    ? name + ": новых записей — " + n
                    : name + " " + verb + " новые записи: " + n;
            text = "Раздел «" + NotifyPrefs.LABEL[cat] + "»";
        }

        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Новое от партнёра",
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
        PendingIntent pi = PendingIntent.getActivity(c, cat,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_heart)
                .setContentTitle(title)
                .setContentIntent(pi)
                .setAutoCancel(true);
        if (text != null) b.setContentText(text);
        try {
            NotificationManagerCompat.from(c).notify(100 + cat, b.build());  // новое того же раздела заменяет старое
        } catch (SecurityException ignored) {
        }
    }

    // ---------- запуск ----------

    public static void schedule(Context c) {
        PeriodicWorkRequest r = new PeriodicWorkRequest.Builder(NotifyWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(c.getApplicationContext())
                .enqueueUniquePeriodicWork("notify", ExistingPeriodicWorkPolicy.KEEP, r);
    }

    public static void cancel(Context c) {
        WorkManager.getInstance(c.getApplicationContext()).cancelUniqueWork("notify");
    }

    public static void runNow(Context c) {
        WorkManager.getInstance(c.getApplicationContext()).enqueueUniqueWork("notify_now",
                ExistingWorkPolicy.REPLACE, new OneTimeWorkRequest.Builder(NotifyWorker.class).build());
    }
}
