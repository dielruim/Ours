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

    private void openDetail(Item it) {
        Context c = requireContext();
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

        s.btnVisited.setText(it.done ? "Вернуть в «ещё не были»" : "✓ Мы здесь были");
        s.btnVisited.setOnClickListener(v -> {
            Map<String, Object> m = new HashMap<>();
            m.put("done", !it.done);
            Repo.save(c, "places", it.id, m);
            d.dismiss();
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
        d.show();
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

    // ---------- добавление и изменение ----------

    private void edit(Item it) {
        Context c = requireContext();
        Dialogs.editItem(c, it == null ? "Новое место" : "Изменить", it, "Название заведения",
                "Комментарий (адрес, что заказывать)", true, (title, note, tags) -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("title", title);
                    m.put("note", note);
                    m.put("tags", tags);
                    Repo.save(c, "places", it == null ? null : it.id, m);
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (reg != null) reg.remove();
        reg = null;
        b = null;
    }
}