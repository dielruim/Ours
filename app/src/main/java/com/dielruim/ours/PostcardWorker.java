package com.dielruim.ours;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/** Фоновое обновление открытки партнёра для виджета (системный минимум: раз в 15 минут). */
public class PostcardWorker extends Worker {
    public PostcardWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        if (Prefs.getCoupleId(c) == null || Repo.uid() == null) return Result.success();
        try {
            Postcards.fetchBlocking(c);
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }

    public static void schedule(Context c) {
        PeriodicWorkRequest r = new PeriodicWorkRequest.Builder(PostcardWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(c.getApplicationContext())
                .enqueueUniquePeriodicWork("postcard", ExistingPeriodicWorkPolicy.KEEP, r);
    }

    public static void refreshNow(Context c) {
        WorkManager.getInstance(c.getApplicationContext()).enqueueUniqueWork("postcard_now",
                ExistingWorkPolicy.REPLACE, new OneTimeWorkRequest.Builder(PostcardWorker.class).build());
    }
}
