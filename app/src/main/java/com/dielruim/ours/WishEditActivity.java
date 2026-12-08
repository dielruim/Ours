package com.dielruim.ours;

import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.dielruim.ours.databinding.ActivityWishEditBinding;

import java.util.HashMap;
import java.util.Map;

/** Экран добавления и изменения желания. */
public class WishEditActivity extends AppCompatActivity {
    public static final String EXTRA_ID = "id";        // если задан — редактируем
    public static final String EXTRA_OWNER = "owner";  // чей список (для нового)
    public static final String EXTRA_LINK = "link";    // подставить ссылку
    public static final String EXTRA_TITLE = "title";  // подставить название

    private ActivityWishEditBinding b;
    private String id, owner;
    private String photoB64 = "";
    private String imageUrl = "";

    private final ActivityResultLauncher<String> pickImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) loadPhoto(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityWishEditBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationIcon(R.drawable.ic_back);
        b.toolbar.setNavigationOnClickListener(v -> finish());

        id = getIntent().getStringExtra(EXTRA_ID);
        owner = getIntent().getStringExtra(EXTRA_OWNER);
        if (owner == null) owner = Repo.uid();

        b.photoBtn.setOnClickListener(v -> pickImage.launch("image/*"));
        b.removePhotoBtn.setOnClickListener(v -> {
            photoB64 = "";
            imageUrl = "";
            refreshPhoto();
        });
        b.saveBtn.setOnClickListener(v -> save());

        if (id != null) {
            b.saveBtn.setEnabled(false); // пока не загрузились данные
            Repo.col(this, "wishlist").document(id).get().addOnSuccessListener(s -> {
                if (!s.exists()) {
                    finish();
                    return;
                }
                Item it = Item.from(s);
                b.linkInput.setText(it.link);
                b.titleInput.setText(it.title);
                b.priceInput.setText(it.price);
                b.noteInput.setText(it.note);
                photoB64 = it.photoB64;
                imageUrl = it.imageUrl;
                refreshPhoto();
                b.saveBtn.setEnabled(true);
            });
        } else {
            String link = getIntent().getStringExtra(EXTRA_LINK);
            String title = getIntent().getStringExtra(EXTRA_TITLE);
            if (link != null) b.linkInput.setText(link);
            if (title != null) b.titleInput.setText(title);
        }
    }

    private void refreshPhoto() {
        if (!photoB64.isEmpty()) {
            Glide.with(this).load(Base64.decode(photoB64, Base64.NO_WRAP)).into(b.photo);
        } else if (!imageUrl.isEmpty()) {
            Glide.with(this).load(imageUrl).into(b.photo);
        } else {
            Glide.with(this).clear(b.photo);
        }
    }

    private void loadPhoto(Uri uri) {
        b.photoBtn.setEnabled(false);
        App.IO.execute(() -> {
            try {
                String res = ImageUtil.uriToBase64(getContentResolver(), uri, 800);
                runOnUiThread(() -> {
                    photoB64 = res;
                    imageUrl = "";
                    refreshPhoto();
                    b.photoBtn.setEnabled(true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Ui.toast(this, "Не удалось загрузить фото");
                    b.photoBtn.setEnabled(true);
                });
            }
        });
    }

    private void save() {
        String link = text(b.linkInput);
        String title = text(b.titleInput);
        if (title.isEmpty()) title = link.isEmpty() ? "Без названия" : link;

        Map<String, Object> m = new HashMap<>();
        m.put("title", title);
        m.put("price", text(b.priceInput));
        m.put("note", text(b.noteInput));
        m.put("link", link);
        m.put("photoB64", photoB64);
        m.put("imageUrl", imageUrl);
        if (id == null) m.put("owner", owner);
        Repo.save(this, "wishlist", id, m);
        finish();
    }

    private String text(com.google.android.material.textfield.TextInputEditText e) {
        return e.getText() == null ? "" : e.getText().toString().trim();
    }
}