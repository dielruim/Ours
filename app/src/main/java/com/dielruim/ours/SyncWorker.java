package com.dielruim.ours;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.concurrent.TimeUnit;

/** Раз в час подтягивает общие события и записывает их в календарь, даже если приложение закрыто. */
public class SyncWorker extends Worker {
    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        if (Prefs.getCoupleId(c) == null || Repo.uid() == null) return Result.success();
        try {
            QuerySnapshot snap = Tasks.await(Repo.col(c, "events").get(Source.SERVER), 30, TimeUnit.SECONDS);
            CalendarSync.sync(c, Repo.items(snap), true);
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }
}
