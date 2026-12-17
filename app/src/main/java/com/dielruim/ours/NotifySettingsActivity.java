package com.dielruim.ours;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.CompoundButton;

import androidx.appcompat.app.AppCompatActivity;

import com.dielruim.ours.databinding.ActivityNotifySettingsBinding;
import com.google.android.material.switchmaterial.SwitchMaterial;

/** Какие уведомления о действиях партнёра получать (настройки только на этом телефоне). */
public class NotifySettingsActivity extends AppCompatActivity {
    private ActivityNotifySettingsBinding b;
    private SwitchMaterial[] sw;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityNotifySettingsBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationIcon(R.drawable.ic_back);
        b.toolbar.setNavigationOnClickListener(v -> finish());

        sw = new SwitchMaterial[]{b.swWishlist, b.swNotes, b.swPlaces, b.swEvents, b.swPostcards};

        b.swMaster.setChecked(NotifyPrefs.on(this, NotifyPrefs.MASTER));
        for (int i = 0; i < sw.length; i++) {
            sw[i].setChecked(NotifyPrefs.on(this, NotifyPrefs.COLL[i]));
            final String coll = NotifyPrefs.COLL[i];
            sw[i].setOnCheckedChangeListener((v, on) -> {
                NotifyPrefs.set(this, coll, on);
                if (on) {
                    NotifyPrefs.resetLast(this, coll);   // только то, что появится с этого момента
                    askPermission();
                }
            });
        }
        updateEnabled();
        b.swMaster.setOnCheckedChangeListener((CompoundButton v, boolean on) -> {
            NotifyPrefs.set(this, NotifyPrefs.MASTER, on);
            if (on) {
                for (String coll : NotifyPrefs.COLL) NotifyPrefs.resetLast(this, coll);
                askPermission();
            }
            updateEnabled();
        });

        int g = NotifyPrefs.gender(this);
        b.rgGender.check(g == 1 ? R.id.rbFemale : g == 2 ? R.id.rbMale : R.id.rbNeutral);
        b.rgGender.setOnCheckedChangeListener((grp, id) -> NotifyPrefs.setGender(this,
                id == R.id.rbFemale ? 1 : id == R.id.rbMale ? 2 : 0));

        b.btnCheckNow.setOnClickListener(v -> {
            askPermission();
            NotifyWorker.runNow(this);
            Ui.toast(this, "Проверяю… если есть новое, придёт уведомление");
        });
    }

    private void updateEnabled() {
        boolean on = b.swMaster.isChecked();
        for (SwitchMaterial s : sw) s.setEnabled(on);
        b.rgGender.setEnabled(on);
        for (int i = 0; i < b.rgGender.getChildCount(); i++) b.rgGender.getChildAt(i).setEnabled(on);
    }

    private void askPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 77);
        }
    }
}
