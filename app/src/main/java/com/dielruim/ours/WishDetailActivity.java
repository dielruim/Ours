package com.dielruim.ours;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.dielruim.ours.databinding.ActivityWishDetailBinding;
import com.google.firebase.firestore.ListenerRegistration;

/** Карточка желания: фото, цена, название, кнопка «Купить» и «Изменить». */
public class WishDetailActivity extends AppCompatActivity {
    public static final String EXTRA_ID = "id";

    private ActivityWishDetailBinding b;
    private ListenerRegistration reg;
    private Item item;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityWishDetailBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationIcon(R.drawable.ic_back);
        b.toolbar.setNavigationOnClickListener(v -> finish());

        String id = getIntent().getStringExtra(EXTRA_ID);
        if (id == null || Prefs.getCoupleId(this) == null) {
            finish();
            return;
        }

        b.buyBtn.setOnClickListener(v -> openLink());
        b.editBtn.setOnClickListener(v -> startActivity(
                new Intent(this, WishEditActivity.class).putExtra(WishEditActivity.EXTRA_ID, id)));

        // слушаем документ: после правки в форме карточка обновится сама
        reg = Repo.col(this, "wishlist").document(id).addSnapshotListener((s, e) -> {
            if (s == null) return;
            if (!s.exists()) {
                finish();
                return;
            }
            item = Item.from(s);
            render();
        });
    }

    private void render() {
        b.title.setText(item.title);

        b.price.setText(item.price);
        b.price.setVisibility(item.price.isEmpty() ? View.GONE : View.VISIBLE);

        b.note.setText(item.note);
        b.note.setVisibility(item.note.isEmpty() ? View.GONE : View.VISIBLE);

        String owner = item.owner.isEmpty() ? item.author : item.owner;
        boolean mine = owner != null && owner.equals(Repo.uid());
        b.ownerText.setText(mine ? "В моём списке" : "В списке " + Profiles.partnerName());

        if (!item.photoB64.isEmpty()) {
            Glide.with(this).load(Base64.decode(item.photoB64, Base64.NO_WRAP)).into(b.image);
        } else if (!item.imageUrl.isEmpty()) {
            Glide.with(this).load(item.imageUrl).into(b.image);
        } else {
            Glide.with(this).clear(b.image);
        }

        boolean hasLink = !item.link.isEmpty();
        b.buyBtn.setEnabled(hasLink);
        b.buyBtn.setText(hasLink ? "Купить" : "Нет ссылки на товар");
    }

    private void openLink() {
        if (item == null || item.link.isEmpty()) return;
        String url = item.link.startsWith("http") ? item.link : "https://" + item.link;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Ui.toast(this, "Не удалось открыть ссылку");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (reg != null) reg.remove();
    }
}