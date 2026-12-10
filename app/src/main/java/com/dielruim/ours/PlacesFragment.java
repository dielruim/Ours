package com.dielruim.ours;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.dielruim.ours.databinding.DialogWheelBinding;
import com.dielruim.ours.databinding.FragmentPlacesBinding;
import com.dielruim.ours.databinding.SheetPlaceBinding;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import android.content.Intent;
import android.net.Uri;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.SetOptions;
import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import java.io.File;

/** Рандомайзер заведений: карточки мест, фильтр по тегам, колесо фортуны. */
public class PlacesFragment extends Fragment {
    private FragmentPlacesBinding b;
    private PlaceAdapter adapter;
    private ListenerRegistration reg;
    private final List<Item> all = new ArrayList<>();
    private final List<Item> filtered = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private boolean onlyNew = false;
    private final Random random = new Random();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        b = FragmentPlacesBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Context c = requireContext();
        adapter = new PlaceAdapter(new PlaceAdapter.Listener() {
            @Override public void onClick(Item i) { openDetail(i); }
            @Override public void onLongClick(Item i) {
                Dialogs.confirmDelete(c, i.title, () -> Repo.delete(c, "places", i.id));
            }
        });
        b.list.setLayoutManager(new LinearLayoutManager(c));
        b.list.setAdapter(adapter);
        b.fab.setOnClickListener(v -> edit(null));
        b.spinCard.setOnClickListener(v -> openWheel());

        Context app = c.getApplicationContext();
        reg = Repo.col(app, "places").addSnapshotListener((snap, e) -> {
            if (snap == null || b == null) return;
            all.clear();
            all.addAll(Repo.items(snap));
            Collections.sort(all, (x, y) -> Long.compare(y.createdAt, x.createdAt));
            rebuildChips();
            applyFilter();
        });
    }

    private void rebuildChips() {
        Context c = requireContext();
        Set<String> tags = new TreeSet<>();
        for (Item i : all) tags.addAll(i.tags);
        selected.retainAll(tags);
        b.chips.removeAllViews();

        Chip fresh = (Chip) LayoutInflater.from(c).inflate(R.layout.chip_filter, b.chips, false);
        fresh.setText("Ещё не были");
        fresh.setCheckable(true);
        fresh.setChecked(onlyNew);
        fresh.setOnCheckedChangeListener((v, checked) -> {
            onlyNew = checked;
            applyFilter();
        });
        b.chips.addView(fresh);

        for (String t : tags) {
            Chip chip = (Chip) LayoutInflater.from(c).inflate(R.layout.chip_filter, b.chips, false);
            chip.setText(t);
            chip.setCheckable(true);
            chip.setChecked(selected.contains(t));
            chip.setOnCheckedChangeListener((v, checked) -> {
                if (checked) selected.add(t);
                else selected.remove(t);
                applyFilter();
            });
            b.chips.addView(chip);
        }
    }

    /** Места, у которых есть ВСЕ выбранные теги. Непосещённые сверху. */
    private void applyFilter() {
        if (b == null) return;
        filtered.clear();
        int fresh = 0;
        for (Item i : all) {
            if (!i.tags.containsAll(selected)) continue;
            if (onlyNew && i.done) continue;
            filtered.add(i);
            if (!i.done) fresh++;
        }
        Collections.sort(filtered, (x, y) -> {
            if (x.done != y.done) return x.done ? 1 : -1;
            return Long.compare(y.createdAt, x.createdAt);
        });
        adapter.submit(filtered);

        int n = filtered.size();
        String text = n + " " + Ui.plural(n, "место", "места", "мест");
        if (n > 0 && fresh > 0 && fresh < n) text += " · ещё не были: " + fresh;
        b.counter.setText(text);
        b.counter.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        b.empty.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
    }

    // ---------- окно места ----------

    private static boolean osmReady;

    private void initOsm(Context c) {
        if (osmReady) return;
        Context app = c.getApplicationContext();
        IConfigurationProvider conf = Configuration.getInstance();
        conf.load(app, app.getSharedPreferences("osmdroid", Context.MODE_PRIVATE));
        conf.setUserAgentValue(app.getPackageName());
        File base = new File(app.getCacheDir(), "osmdroid"); // кэш карты внутри приложения, без разрешений
        conf.setOsmdroidBasePath(base);
        conf.setOsmdroidTileCache(new File(base, "tiles"));
        osmReady = true;
    }

    private void openDetail(Item it) {
        Context c = requireContext();
        initOsm(c); // до создания MapView
        BottomSheetDialog d = new BottomSheetDialog(c);
        SheetPlaceBinding s = SheetPlaceBinding.inflate(getLayoutInflater());

        PlaceAdapter.bindAvatar(s.avatar, it);
        s.title.setText(it.title);
        if (it.tags.isEmpty()) {
            s.tags.setVisibility(View.GONE);
        } else {
            List<String> hashed = new ArrayList<>();
            for (String t : it.tags) hashed.add("#" + t);
            s.tags.setText(Ui.join(hashed, "  "));
        }
        if (it.note.isEmpty()) s.note.setVisibility(View.GONE);
        else s.note.setText(it.note);
        if (it.address.isEmpty()) s.address.setVisibility(View.GONE);
        else s.address.setText("📍 " + it.address);

        // предпросмотр карты
        if (it.hasGeo) {
            s.mapCard.setVisibility(View.VISIBLE);
            MapView mv = s.map;
            mv.setTileSource(TileSourceFactory.MAPNIK);
            mv.setMultiTouchControls(false);
            mv.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
            GeoPoint gp = new GeoPoint(it.lat, it.lng);
            mv.getController().setZoom(16.0);
            mv.getController().setCenter(gp);
            Marker mk = new Marker(mv);
            mk.setPosition(gp);
            mk.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            mv.getOverlays().add(mk);
            s.mapClick.setOnClickListener(v -> openMap(it));
            d.setOnDismissListener(x -> mv.onDetach());
        }
        s.btnMap.setOnClickListener(v -> openMap(it));

        // «были» + рейтинг
        boolean[] done = {it.done};
        s.rating.setRating(it.rating);
        Runnable refreshUi = () -> {
            s.btnVisited.setText(done[0] ? "Вернуть в «ещё не были»" : "✓ Мы здесь были");
            s.ratingBox.setVisibility(done[0] ? View.VISIBLE : View.GONE);
        };
        refreshUi.run();
        s.btnVisited.setOnClickListener(v -> {
            done[0] = !done[0];
            Map<String, Object> m = new HashMap<>();
            m.put("done", done[0]);
            if (!done[0]) {
                m.put("rating", 0);
                s.rating.setRating(0);
            }
            Repo.save(c, "places", it.id, m);
            refreshUi.run();
        });
        s.rating.setOnRatingBarChangeListener((bar, value, fromUser) -> {
            if (!fromUser) return;
            Map<String, Object> m = new HashMap<>();
            m.put("rating", (int) value);
            Repo.save(c, "places", it.id, m);
        });

        s.btnEdit.setOnClickListener(v -> {
            d.dismiss();
            edit(it);
        });
        s.btnDelete.setOnClickListener(v -> {
            d.dismiss();
            Dialogs.confirmDelete(c, it.title, () -> Repo.delete(c, "places", it.id));
        });

        d.setContentView(s.getRoot());
        d.getBehavior().setSkipCollapsed(true);
        d.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        d.show();
    }

    /** Открывает внешнее приложение карт. */
    private void openMap(Item it) {
        Context c = requireContext();
        String place = it.address.isEmpty() ? it.title : it.title + ", " + it.address;
        Uri geo = it.hasGeo
                ? Uri.parse("geo:" + it.lat + "," + it.lng + "?q=" + it.lat + "," + it.lng + "(" + Uri.encode(it.title) + ")")
                : Uri.parse("geo:0,0?q=" + Uri.encode(place));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, geo));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(place))));
            } catch (Exception e2) {
                Ui.toast(c, "Не нашёл приложение карт");
            }
        }
    }

    private void edit(Item it) {
        Context c = requireContext();
        Context app = c.getApplicationContext();
        TextInputLayout t = Ui.field(c, "Название заведения", false);
        TextInputLayout a = Ui.field(c, "Адрес (чтобы показать на карте)", false);
        TextInputLayout n = Ui.field(c, "Комментарий (что заказывать)", true);
        TextInputLayout g = Ui.field(c, "Теги через запятую (азиатская, остро)", false);
        if (it != null) {
            Ui.set(t, it.title);
            Ui.set(a, it.address);
            Ui.set(n, it.note);
            Ui.set(g, Ui.join(it.tags, ", "));
        }
        new MaterialAlertDialogBuilder(c)
                .setTitle(it == null ? "Новое место" : "Изменить")
                .setView(Ui.form(c, t, a, n, g))
                .setPositiveButton("Сохранить", (dd, w) -> {
                    String title = Ui.val(t);
                    if (title.isEmpty()) {
                        Ui.toast(c, "Название не может быть пустым");
                        return;
                    }
                    String address = Ui.val(a);
                    Map<String, Object> m = new HashMap<>();
                    m.put("title", title);
                    m.put("address", address);
                    m.put("note", Ui.val(n));
                    m.put("tags", Dialogs.parseTags(Ui.val(g)));

                    boolean addrChanged = it == null || !address.equals(it.address);
                    if (addrChanged) { // старые координаты не подходят
                        m.put("lat", null);
                        m.put("lng", null);
                    }
                    DocumentReference ref;
                    if (it == null) {
                        ref = Repo.col(app, "places").document();
                        m.put("createdAt", System.currentTimeMillis());
                        m.put("author", Repo.uid());
                        m.put("done", false);
                    } else {
                        ref = Repo.col(app, "places").document(it.id);
                    }
                    ref.set(m, SetOptions.merge());
                    if (addrChanged && !address.isEmpty()) geocode(app, ref, address);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void geocode(Context app, DocumentReference ref, String address) {
        App.IO.execute(() -> {
            double[] p = Geo.find(app, address);
            if (p != null) {
                ref.update("lat", p[0], "lng", p[1]);
            } else if (getActivity() != null) {
                getActivity().runOnUiThread(() ->
                        Ui.toast(app, "Не нашёл адрес на карте. Попробуй точнее: город, улица, дом"));
            }
        });
    }

    // ---------- колесо ----------

    private void openWheel() {
        Context c = requireContext();
        if (filtered.isEmpty()) {
            Ui.toast(c, "Нет мест под выбранные фильтры");
            return;
        }
        List<Item> pool = new ArrayList<>(filtered); // фиксируем список на время вращения
        List<String> names = new ArrayList<>();
        for (Item i : pool) names.add(i.title);

        DialogWheelBinding w = DialogWheelBinding.inflate(getLayoutInflater());
        w.wheel.setLabels(names);

        AlertDialog dlg = new MaterialAlertDialogBuilder(c)
                .setTitle("Куда пойдём?")
                .setView(w.getRoot())
                .setNegativeButton("Закрыть", null)
                .create();

        w.spin.setOnClickListener(v -> {
            int win = random.nextInt(pool.size());
            w.spin.setEnabled(false);
            w.btnOpen.setVisibility(View.GONE);
            w.result.setText("…");
            w.wheel.spin(win, () -> {
                Item picked = pool.get(win);
                w.result.setText(PlaceAdapter.emoji(picked) + "  " + picked.title);
                w.spin.setEnabled(true);
                w.btnOpen.setVisibility(View.VISIBLE);
                w.btnOpen.setOnClickListener(x -> {
                    dlg.dismiss();
                    openDetail(picked);
                });
            });
        });
        dlg.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (reg != null) reg.remove();
        reg = null;
        b = null;
    }
}