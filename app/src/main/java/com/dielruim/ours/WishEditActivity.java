package com.dielruim.ours;

import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.dielruim.ours.databinding.ActivityWishEditBinding;
import com.google.firebase.firestore.FieldValue;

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
    private int want;
    private boolean modeLink;
    private final TextView[] hearts = new TextView[5];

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

        // валюта
        b.currencyInput.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, WishUtil.CUR));
        b.currencyInput.setText(WishUtil.CUR[0], false);

        buildHearts();

        // фото: файл / ссылка
        b.photoMode.addOnButtonCheckedListener((g, btn, checked) -> {
            if (checked) setMode(btn == R.id.modeLink);
        });
        b.photoMode.check(R.id.modeFile);
        b.photoBtn.setOnClickListener(v -> pickImage.launch("image/*"));
        b.removePhotoBtn.setOnClickListener(v -> {
            photoB64 = "";
            imageUrl = "";
            b.imageUrlInput.setText("");
            refreshPhoto();
        });
        b.imageUrlInput.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_DONE) previewUrl();
            return false;
        });
        b.imageUrlInput.setOnFocusChangeListener((v, has) -> {
            if (!has) previewUrl();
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
                b.noteInput.setText(it.note);
                b.doneCheck.setChecked(it.done);
                setWant(it.want);

                Double num = WishUtil.numOf(it);   // и для старых записей с текстовой ценой
                if (num != null) {
                    b.priceInput.setText(WishUtil.plainNumber(num));
                    String cur = WishUtil.curOf(it);
                    b.currencyInput.setText(cur.isEmpty() ? WishUtil.CUR[0] : cur, false);
                } else {
                    b.priceInput.setText(it.price);
                }

                photoB64 = it.photoB64;
                imageUrl = it.imageUrl;
                if (!imageUrl.isEmpty()) {
                    b.imageUrlInput.setText(imageUrl);
                    b.photoMode.check(R.id.modeLink);
                }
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

    // ---------- желанность ----------

    private void buildHearts() {
        for (int i = 0; i < 5; i++) {
            final int n = i + 1;
            TextView t = new TextView(this);
            t.setTextSize(32);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            t.setOnClickListener(v -> setWant(want == n ? 0 : n)); // повторное нажатие сбрасывает
            hearts[i] = t;
            b.wantRow.addView(t);
        }
        setWant(0);
    }

    private void setWant(int n) {
        want = n;
        int primary = WishUtil.primary(this);
        for (int i = 0; i < 5; i++) {
            boolean on = i < n;
            hearts[i].setText(on ? "♥" : "♡");
            hearts[i].setTextColor(on ? primary : Color.GRAY);
        }
    }

    // ---------- фото ----------

    private void setMode(boolean link) {
        modeLink = link;
        b.imageUrlLayout.setVisibility(link ? View.VISIBLE : View.GONE);
        b.photoBtn.setVisibility(link ? View.GONE : View.VISIBLE);
    }

    private String normUrl(String u) {
        u = u.trim();
        if (u.isEmpty()) return "";
        return u.startsWith("http://") || u.startsWith("https://") ? u : "https://" + u;
    }

    private void previewUrl() {
        String u = normUrl(text(b.imageUrlInput));
        if (u.isEmpty()) return;
        imageUrl = u;
        photoB64 = "";
        refreshPhoto();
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
                    b.imageUrlInput.setText("");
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

    // ---------- сохранение ----------

    private void save() {
        if (modeLink) {
            String u = normUrl(text(b.imageUrlInput));
            if (!u.isEmpty()) {
                imageUrl = u;
                photoB64 = "";
            }
        }

        String link = text(b.linkInput);
        String title = text(b.titleInput);
        if (title.isEmpty()) title = link.isEmpty() ? "Без названия" : link;

        Map<String, Object> m = new HashMap<>();
        m.put("title", title);
        m.put("note", text(b.noteInput));
        m.put("link", link);
        m.put("photoB64", photoB64);
        m.put("imageUrl", imageUrl);
        m.put("want", want);
        m.put("done", b.doneCheck.isChecked());

        // цена: число + валюта; «price» — готовая строка для совместимости
        String raw = text(b.priceInput);
        Double amount = WishUtil.parseAmount(raw);
        if (amount != null) {
            String cur = b.currencyInput.getText() == null ? "" : b.currencyInput.getText().toString().trim();
            m.put("priceValue", amount);
            m.put("currency", cur);
            m.put("price", WishUtil.fmtNumber(amount) + (cur.isEmpty() ? "" : "\u00A0" + cur));
        } else {
            if (id != null) {   // для нового документа delete() нельзя, просто не пишем поля
                m.put("priceValue", FieldValue.delete());
                m.put("currency", FieldValue.delete());
            }
            m.put("price", raw);   // нечисловой текст остаётся как есть
        }

        if (id == null) m.put("owner", owner);
        Repo.save(this, "wishlist", id, m);
        finish();
    }

    private String text(com.google.android.material.textfield.TextInputEditText e) {
        return e.getText() == null ? "" : e.getText().toString().trim();
    }
}
