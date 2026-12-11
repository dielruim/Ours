package com.dielruim.ours;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.dielruim.ours.databinding.ActivityPostcardBinding;

/** Открытки: что прислал партнёр, и отправка своей (фото или рисунок). */
public class PostcardActivity extends AppCompatActivity {
    private ActivityPostcardBinding b;
    private final Runnable render = this::render;

    private final ActivityResultLauncher<String> picker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) sendPhoto(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityPostcardBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationIcon(R.drawable.ic_back);
        b.toolbar.setNavigationOnClickListener(v -> finish());

        b.btnPhoto.setOnClickListener(v -> picker.launch("image/*"));
        b.btnDraw.setOnClickListener(v -> startActivity(new Intent(this, DrawActivity.class)));

        // если открыли из виджета и процесс «холодный», подписки ещё могут не работать
        Postcards.start(this);
        Profiles.start(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        Postcards.addListener(render);
        Profiles.addListener(render);
        render();
    }

    @Override
    protected void onStop() {
        super.onStop();
        Postcards.removeListener(render);
        Profiles.removeListener(render);
    }

    private String when(long at) {
        return at > 0 ? " · " + DateFormat.format("d MMM, HH:mm", at) : "";
    }

    private void render() {
        Postcards.Card p = Postcards.partner();
        if (p == null) {
            b.partnerImg.setVisibility(View.GONE);
            b.partnerEmpty.setVisibility(View.VISIBLE);
            b.partnerLabel.setText("От " + Profiles.partnerName());
        } else {
            Bitmap bm = Bmp.fromB64(p.b64, 900);
            b.partnerImg.setImageBitmap(bm);
            b.partnerImg.setVisibility(bm == null ? View.GONE : View.VISIBLE);
            b.partnerEmpty.setVisibility(bm == null ? View.VISIBLE : View.GONE);
            String name = p.fromName.isEmpty() ? Profiles.partnerName() : p.fromName;
            b.partnerLabel.setText("От " + name + when(p.at));
        }

        Postcards.Card m = Postcards.mine();
        if (m == null) {
            b.mineImg.setVisibility(View.GONE);
            b.mineLabel.setText("Ты ещё ничего не отправлял(а)");
        } else {
            Bitmap bm = Bmp.fromB64(m.b64, 300);
            b.mineImg.setImageBitmap(bm);
            b.mineImg.setVisibility(bm == null ? View.GONE : View.VISIBLE);
            b.mineLabel.setText("Твоя открытка" + when(m.at));
        }
    }

    private void sendPhoto(Uri uri) {
        b.btnPhoto.setEnabled(false);
        App.IO.execute(() -> {
            try {
                String b64 = ImageUtil.uriToBase64(getContentResolver(), uri, 640);
                runOnUiThread(() -> Postcards.sendB64(this, b64, "photo", err -> {
                    b.btnPhoto.setEnabled(true);
                    Ui.toast(this, err == null ? "Отправлено! " + Profiles.partnerName() + " увидит фото на виджете" : err);
                }));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    b.btnPhoto.setEnabled(true);
                    Ui.toast(this, "Не удалось прочитать фото");
                });
            }
        });
    }
}
