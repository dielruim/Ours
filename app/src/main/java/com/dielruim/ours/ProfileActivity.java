package com.dielruim.ours;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.dielruim.ours.databinding.ActivityProfileBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;

/** Профиль: имя и аватарка (видны партнёру), а также привязка Google-аккаунта. */
public class ProfileActivity extends AppCompatActivity {
    private ActivityProfileBinding b;
    private String newPhotoB64;          // выбранная, но ещё не сохранённая аватарка
    private boolean nameFilled;
    private final Runnable onProfiles = this::refreshFromStore;

    private final ActivityResultLauncher<String> picker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) loadPhoto(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationIcon(R.drawable.ic_back);
        b.toolbar.setNavigationOnClickListener(v -> finish());

        b.avatar.setOnClickListener(v -> picker.launch("image/*"));
        b.btnPhoto.setOnClickListener(v -> picker.launch("image/*"));
        b.btnSave.setOnClickListener(v -> save());
        b.btnGoogleInfo.setOnClickListener(v -> {
            String[] g = Profiles.googleInfo(FirebaseAuth.getInstance().getCurrentUser());
            if (g == null) return;
            Profiles.importGoogle(this, g[0], g[1], true);
            newPhotoB64 = null;
            nameFilled = false;
            Ui.toast(this, "Берём имя и фото из Google…");
        });
        b.btnAccount.setOnClickListener(v -> onAccountButton());
    }

    @Override
    protected void onStart() {
        super.onStart();
        Profiles.addListener(onProfiles);
        refreshFromStore();
        refreshAccount();
    }

    @Override
    protected void onStop() {
        super.onStop();
        Profiles.removeListener(onProfiles);
    }

    private void refreshFromStore() {
        String me = Repo.uid();
        if (!nameFilled) {
            Ui.set(b.nameLayout, Profiles.myRealName());
            nameFilled = true;
        }
        if (newPhotoB64 == null) Profiles.setAvatar(b.avatar, me, Ui.dp(this, 112));
    }

    private void loadPhoto(Uri uri) {
        App.IO.execute(() -> {
            try {
                String raw = ImageUtil.uriToBase64(getContentResolver(), uri, 512);
                Bitmap bm = Bmp.fromB64(raw, 512);
                if (bm == null) throw new Exception("пусто");
                Bitmap sq = Bmp.cropSquare(bm, 256);
                String b64 = Bmp.toB64(sq, 85);
                runOnUiThread(() -> {
                    newPhotoB64 = b64;
                    b.avatar.setImageBitmap(Bmp.circle(sq));
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Не удалось прочитать фото"));
            }
        });
    }

    private void save() {
        String name = Ui.val(b.nameLayout);
        if (name.isEmpty()) {
            Ui.toast(this, "Введи имя");
            return;
        }
        Profiles.saveMine(this, name, newPhotoB64);
        newPhotoB64 = null;
        Ui.toast(this, "Сохранено");
        finish();
    }

    // ---------- аккаунт ----------

    private void refreshAccount() {
        boolean google = AuthHelper.isGoogleUser();
        if (google) {
            String[] g = Profiles.googleInfo(FirebaseAuth.getInstance().getCurrentUser());
            String mail = g == null || g[2].isEmpty() ? "Google" : g[2];
            b.accountText.setText("Аккаунт: " + mail + "\nПара найдётся сама, даже на новом телефоне.");
            b.btnAccount.setText("Выйти из аккаунта");
            b.btnGoogleInfo.setVisibility(View.VISIBLE);
        } else {
            b.accountText.setText("Аккаунт не привязан. При переустановке приложения доступ к паре пропадёт.");
            b.btnAccount.setText("Войти через Google");
            b.btnGoogleInfo.setVisibility(View.GONE);
        }
    }

    private void onAccountButton() {
        if (AuthHelper.isGoogleUser()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Выйти из аккаунта?")
                    .setMessage("Данные пары останутся в облаке. Войди тем же Google-аккаунтом, и пара найдётся.")
                    .setPositiveButton("Выйти", (d, w) -> {
                        AuthHelper.signOut(this);
                        getSharedPreferences("ours_login", MODE_PRIVATE).edit().putBoolean("skipped", false).apply();
                        Intent i = new Intent(this, LoginActivity.class);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(i);
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        } else {
            b.btnAccount.setEnabled(false);
            AuthHelper.signInWithGoogle(this, new AuthHelper.Result() {
                @Override public void ok() {
                    b.btnAccount.setEnabled(true);
                    refreshAccount();
                    Profiles.ensureMine(ProfileActivity.this);
                    Ui.toast(ProfileActivity.this, "Google-аккаунт привязан");
                }
                @Override public void fail(String message) {
                    b.btnAccount.setEnabled(true);
                    Ui.toast(ProfileActivity.this, message);
                }
            });
        }
    }
}
