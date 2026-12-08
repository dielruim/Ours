package com.dielruim.ours;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.dielruim.ours.databinding.FragmentListBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Вишлист: название, фото, комментарий, цена, ссылка. Данные можно подтянуть по ссылке на товар. */
public class WishlistFragment extends Fragment {
    private static class Draft {
        String imageUrl = "";
        String photoB64 = "";
        ImageView preview;
    }

    private FragmentListBinding b;
    private ItemAdapter adapter;
    private ListenerRegistration reg;
    private Draft draft;

    private final ActivityResultLauncher<String> pickImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null && draft != null) loadPhoto(uri);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Context c = requireContext();
        adapter = new ItemAdapter(new ItemAdapter.Listener() {
            @Override public void onClick(Item i) { options(i); }
            @Override public void onLongClick(Item i) {
                Dialogs.confirmDelete(c, i.title, () -> Repo.delete(c, "wishlist", i.id));
            }
            @Override public void onCheck(Item i, boolean checked) {
                Map<String, Object> m = new HashMap<>();
                m.put("done", checked);
                Repo.save(c, "wishlist", i.id, m);
            }
        }, true, true);
        b.list.setLayoutManager(new LinearLayoutManager(c));
        b.list.setAdapter(adapter);
        b.fab.setOnClickListener(v -> showEditor(null, null, false));

        Context app = c.getApplicationContext();
        reg = Repo.col(app, "wishlist").addSnapshotListener((snap, e) -> {
            if (snap == null || b == null) return;
            List<Item> list = new ArrayList<>(Repo.items(snap));
            Collections.sort(list, (x, y) -> {
                if (x.done != y.done) return x.done ? 1 : -1;
                return Long.compare(y.createdAt, x.createdAt);
            });
            adapter.submit(list);
            b.empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        consumeShare();
    }

    /** Если ссылку прислали через "Поделиться" — открыть форму добавления и сразу подтянуть данные. */
    public void consumeShare() {
        String text = ShareHolder.take();
        if (text == null || b == null) return;
        showEditor(null, text, true);
    }

    private void options(Item it) {
        Context c = requireContext();
        new MaterialAlertDialogBuilder(c)
                .setTitle(it.title)
                .setItems(new String[]{"Открыть ссылку", "Изменить", "Удалить"}, (d, which) -> {
                    if (which == 0) {
                        if (it.link.isEmpty()) {
                            Ui.toast(c, "Ссылка не указана");
                        } else {
                            try {
                                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(it.link)));
                            } catch (Exception e) {
                                Ui.toast(c, "Не удалось открыть ссылку");
                            }
                        }
                    } else if (which == 1) {
                        showEditor(it, null, false);
                    } else {
                        Dialogs.confirmDelete(c, it.title, () -> Repo.delete(c, "wishlist", it.id));
                    }
                })
                .show();
    }

    private void showEditor(Item it, String sharedText, boolean autoFetch) {
        Context c = requireContext();
        draft = new Draft();

        TextInputLayout link = Ui.field(c, "Ссылка (Ozon / WB / AliExpress …)", false);
        MaterialButton fetch = new MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        fetch.setText("Подтянуть данные по ссылке");
        TextInputLayout title = Ui.field(c, "Название", false);
        TextInputLayout price = Ui.field(c, "Цена", false);
        TextInputLayout note = Ui.field(c, "Комментарий (размер, цвет, где дешевле)", true);

        ImageView img = new ImageView(c);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundColor(0x11000000);
        img.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 110), Ui.dp(c, 110)));
        draft.preview = img;
        MaterialButton pick = new MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        pick.setText("Выбрать фото из галереи");
        pick.setOnClickListener(v -> pickImage.launch("image/*"));

        if (it != null) {
            Ui.set(link, it.link);
            Ui.set(title, it.title);
            Ui.set(price, it.price);
            Ui.set(note, it.note);
            draft.imageUrl = it.imageUrl;
            draft.photoB64 = it.photoB64;
        } else if (sharedText != null) {
            String url = LinkParser.extractUrl(sharedText);
            Ui.set(link, url == null ? "" : url);
            String rest = url == null ? sharedText : sharedText.replace(url, "").trim();
            if (rest.length() <= 120) Ui.set(title, rest);
        }
        refreshPreview();

        fetch.setOnClickListener(v -> {
            String url = LinkParser.extractUrl(Ui.val(link));
            if (url == null) {
                Ui.toast(c, "Вставь ссылку, начинающуюся с http");
                return;
            }
            fetch.setEnabled(false);
            fetch.setText("Загружаю…");
            App.IO.execute(() -> {
                LinkParser.Result[] res = new LinkParser.Result[1];
                try {
                    res[0] = LinkParser.parse(url);
                } catch (Exception ignored) {
                }
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    fetch.setEnabled(true);
                    fetch.setText("Подтянуть данные по ссылке");
                    LinkParser.Result r = res[0];
                    if (r == null || (r.title.isEmpty() && r.imageUrl.isEmpty() && r.price.isEmpty())) {
                        Ui.toast(c, "Сайт не отдал данные (бывает у маркетплейсов). Заполни вручную.");
                        return;
                    }
                    if (!r.title.isEmpty()) Ui.set(title, r.title);
                    if (!r.price.isEmpty()) Ui.set(price, r.price);
                    if (!r.imageUrl.isEmpty() && draft != null) {
                        draft.imageUrl = r.imageUrl;
                        draft.photoB64 = "";
                        refreshPreview();
                    }
                });
            });
        });

        LinearLayout form = Ui.form(c, link, fetch, title, price, note, img, pick);
        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.addView(form);

        Draft d = draft;
        new MaterialAlertDialogBuilder(c)
                .setTitle(it == null ? "Новое желание" : "Изменить")
                .setView(sv)
                .setPositiveButton("Сохранить", (dlg, w) -> {
                    String t = Ui.val(title);
                    String l = Ui.val(link);
                    if (t.isEmpty()) t = l.isEmpty() ? "Без названия" : l;
                    Map<String, Object> m = new HashMap<>();
                    m.put("title", t);
                    m.put("price", Ui.val(price));
                    m.put("note", Ui.val(note));
                    m.put("link", l);
                    m.put("imageUrl", d.imageUrl);
                    m.put("photoB64", d.photoB64);
                    Repo.save(c, "wishlist", it == null ? null : it.id, m);
                })
                .setNegativeButton("Отмена", null)
                .show();

        if (autoFetch && !Ui.val(link).isEmpty()) fetch.performClick();
    }

    private void refreshPreview() {
        if (draft == null || draft.preview == null) return;
        ImageView iv = draft.preview;
        if (!draft.photoB64.isEmpty()) {
            Glide.with(iv).load(Base64.decode(draft.photoB64, Base64.NO_WRAP)).centerCrop().into(iv);
        } else if (!draft.imageUrl.isEmpty()) {
            Glide.with(iv).load(draft.imageUrl).centerCrop().into(iv);
        } else {
            Glide.with(iv).clear(iv);
        }
    }

    private void loadPhoto(Uri uri) {
        Context app = requireContext().getApplicationContext();
        Draft d = draft;
        App.IO.execute(() -> {
            try {
                String b64 = ImageUtil.uriToBase64(app.getContentResolver(), uri, 512);
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    d.photoB64 = b64;
                    d.imageUrl = "";
                    if (draft == d) refreshPreview();
                });
            } catch (Exception e) {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> Ui.toast(app, "Не удалось загрузить фото"));
                }
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (reg != null) reg.remove();
        reg = null;
        draft = null;
        b = null;
    }
}
