package com.dielruim.ours;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.dielruim.ours.databinding.ActivityMainBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding b;
    private ListenerRegistration eventsReg;

    private final ActivityResultLauncher<String[]> permLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), res -> {
                if (CalendarSync.hasPermission(this)) {
                    CalendarSync.ensureDefault(this);
                    attachEvents();
                } else {
                    Ui.toast(this, "Без доступа к календарю события не будут попадать в календарь телефона");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Prefs.getCoupleId(this) == null || Repo.uid() == null) {
            startActivity(new Intent(this, PairActivity.class));
            finish();
            return;
        }
        Profiles.start(this);
        Profiles.ensureMine(this);
        Postcards.start(this);
        PostcardWorker.schedule(this);

        NotifyWorker.schedule(this);
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 77);
        }

        b = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        setSupportActionBar(b.toolbar);

        b.bottomNav.setOnItemSelectedListener(item -> {
            show(item.getItemId());
            return true;
        });
        if (savedInstanceState == null) b.bottomNav.setSelectedItemId(R.id.nav_home);

        if (!CalendarSync.hasPermission(this)) {
            permLauncher.launch(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR});
        } else {
            CalendarSync.ensureDefault(this);
        }

        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(SyncWorker.class, 1, TimeUnit.HOURS)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("events-sync", ExistingPeriodicWorkPolicy.KEEP, req);

        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
        Fragment f = getSupportFragmentManager().findFragmentByTag("wishlist");
        if (f instanceof WishlistFragment && f.isResumed()) ((WishlistFragment) f).consumeShare();
    }

    private void handleIntent(Intent intent) {
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) {
                ShareHolder.put(text);
                b.bottomNav.setSelectedItemId(R.id.nav_wishlist);
            }
        }
    }

    private void show(int id) {
        Fragment f;
        String tag;
        String title;
        if (id == R.id.nav_calendar) {
            f = new CalendarFragment(); tag = "calendar"; title = "Календарь";
        } else if (id == R.id.nav_lists) {
            f = new NotesFragment(); tag = "lists"; title = "Заметки";
        } else if (id == R.id.nav_wishlist) {
            f = new WishlistFragment(); tag = "wishlist"; title = "Вишлист";
        } else if (id == R.id.nav_places) {
            f = new PlacesFragment(); tag = "places"; title = "Куда сходим";
        } else {
            f = new HomeFragment(); tag = "home"; title = "Мы вдвоём";
        }
        b.toolbar.setTitle(title);
        getSupportFragmentManager().beginTransaction().replace(R.id.container, f, tag).commit();
    }

    // ---- синхронизация общих событий с календарём телефона, пока приложение открыто ----

    @Override
    protected void onStart() {
        super.onStart();
        if (b != null) attachEvents();
    }

    @Override
    protected void onStop() {
        super.onStop();
        detachEvents();
    }

    private void attachEvents() {
        detachEvents();
        Context app = getApplicationContext();
        eventsReg = Repo.col(app, "events").addSnapshotListener((snap, e) -> {
            if (snap == null) return;
            List<Item> items = Repo.items(snap);
            boolean allowDelete = !(snap.isEmpty() && snap.getMetadata().isFromCache());
            App.IO.execute(() -> CalendarSync.sync(app, items, allowDelete));
        });
    }

    private void detachEvents() {
        if (eventsReg != null) {
            eventsReg.remove();
            eventsReg = null;
        }
    }

    // ---- меню ----

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_notify) {
            startActivity(new Intent(this, NotifySettingsActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.action_profile) {
            startActivity(new Intent(this, ProfileActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.action_postcard) {
            startActivity(new Intent(this, PostcardActivity.class));
            return true;
        }
        if (item.getItemId() == R.id.action_date) {
            StartDate.pick(this);
            return true;
        }
        if (item.getItemId() == R.id.action_calendar) {
            pickCalendar();
            return true;
        }
        if (item.getItemId() == R.id.action_unpair) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Отвязаться?")
                    .setMessage("Данные пары останутся в облаке. Вернуться можно, введя код пары ещё раз.")
                    .setPositiveButton("Отвязаться", (d, w) -> {
                        detachEvents();
                        Prefs.setCoupleId(this, null);
                        Profiles.stop();
                        Postcards.stop();
                        NotifyWorker.cancel(this);
                        startActivity(new Intent(this, PairActivity.class));
                        finish();
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void pickCalendar() {
        if (!CalendarSync.hasPermission(this)) {
            permLauncher.launch(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR});
            return;
        }
        List<CalendarSync.CalInfo> list = CalendarSync.listCalendars(this);
        if (list.isEmpty()) {
            Ui.toast(this, "На телефоне нет календарей, в которые можно писать. Войди в Google-аккаунт в приложении календаря.");
            return;
        }
        long cur = Prefs.getCalendarId(this);
        String[] names = new String[list.size()];
        int checked = -1;
        for (int i = 0; i < list.size(); i++) {
            names[i] = list.get(i).toString();
            if (list.get(i).id == cur) checked = i;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("В какой календарь писать события")
                .setSingleChoiceItems(names, checked, (d, which) -> {
                    long id = list.get(which).id;
                    App.IO.execute(() -> {
                        CalendarSync.setCalendar(getApplicationContext(), id);
                        runOnUiThread(this::attachEvents);
                    });
                    d.dismiss();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }
}
