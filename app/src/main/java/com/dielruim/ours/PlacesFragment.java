package com.dielruim.ours;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.dielruim.ours.databinding.DialogWheelBinding;
import com.dielruim.ours.databinding.FragmentListBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.WriteBatch;

import com.google.firebase.firestore.ListenerRegistration;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/** Рандомайзер заведений: список мест с тегами, фильтр и колесо фортуны. */
public class PlacesFragment extends Fragment {
    private FragmentListBinding b;
    private ItemAdapter adapter;
    private ListenerRegistration reg;
    private ChipGroup chips;
    private final List<Item> all = new ArrayList<>();
    private final List<Item> filtered = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private boolean onlyNew = false;
    private final Random random = new Random();

    private final ActivityResultLauncher<String> filePicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) importFromUri(uri);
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
            @Override public void onClick(Item i) { edit(i); }
            @Override public void onLongClick(Item i) {
                Dialogs.confirmDelete(c, i.title, () -> Repo.delete(c, "places", i.id));
            }
            @Override public void onCheck(Item i, boolean checked) {
                Map<String, Object> m = new HashMap<>();
                m.put("done", checked);
                Repo.save(c, "places", i.id, m);
            }
        }, true, false);
        b.list.setLayoutManager(new LinearLayoutManager(c));
        b.list.setAdapter(adapter);
        b.fab.setOnClickListener(v -> edit(null));

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton spin = new MaterialButton(c);
        spin.setText("🎲 Крутить колесо");
        spin.setOnClickListener(v -> openWheel());
        MaterialButton imp = new MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        imp.setText("Импорт");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Ui.dp(c, 8));
        imp.setLayoutParams(lp);
        imp.setOnClickListener(v -> openImport());
        row.addView(spin);
        row.addView(imp);

        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        chips = new ChipGroup(c);
        chips.setSingleLine(true);
        hs.addView(chips);

        b.header.addView(row);
        b.header.addView(hs);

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
        chips.removeAllViews();

        Chip fresh = (Chip) LayoutInflater.from(c).inflate(R.layout.chip_filter, chips, false);
        fresh.setText("Ещё не были");
        fresh.setCheckable(true);
        fresh.setChecked(onlyNew);
        fresh.setOnCheckedChangeListener((v, checked) -> {
            onlyNew = checked;
            applyFilter();
        });
        chips.addView(fresh);

        for (String t : tags) {
            Chip chip = (Chip) LayoutInflater.from(c).inflate(R.layout.chip_filter, chips, false);
            chip.setText(t);
            chip.setCheckable(true);
            chip.setChecked(selected.contains(t));
            chip.setOnCheckedChangeListener((v, checked) -> {
                if (checked) selected.add(t);
                else selected.remove(t);
                applyFilter();
            });
            chips.addView(chip);
        }
    }

    /** Показываем места, у которых есть ВСЕ выбранные теги. */
    private void applyFilter() {
        if (b == null) return;
        filtered.clear();
        for (Item i : all) {
            if (!i.tags.containsAll(selected)) continue;
            if (onlyNew && i.done) continue;
            filtered.add(i);
        }
        adapter.submit(filtered);
        b.empty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openWheel() {
        Context c = requireContext();
        if (filtered.isEmpty()) {
            Ui.toast(c, "Нет мест под выбранные фильтры");
            return;
        }
        List<String> names = new ArrayList<>();
        for (Item i : filtered) names.add(i.title);

        DialogWheelBinding w = DialogWheelBinding.inflate(getLayoutInflater());
        w.wheel.setLabels(names);
        w.spin.setOnClickListener(v -> {
            int win = random.nextInt(names.size());
            w.spin.setEnabled(false);
            w.result.setText("…");
            w.wheel.spin(win, () -> {
                w.result.setText("🎉 " + names.get(win));
                w.spin.setEnabled(true);
            });
        });
        new MaterialAlertDialogBuilder(c)
                .setTitle("Куда пойдём?")
                .setView(w.getRoot())
                .setNegativeButton("Закрыть", null)
                .show();
    }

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

    // ---------- импорт списка ----------

    private void openImport() {
        Context c = requireContext();
        TextInputLayout t = Ui.field(c, "Название; теги через запятую; комментарий", true);
        if (t.getEditText() != null) t.getEditText().setMinLines(6);
        new MaterialAlertDialogBuilder(c)
                .setTitle("Импорт мест")
                .setMessage("По одному месту в строке:\nНазвание; тег1, тег2; комментарий\n(теги и комментарий можно опустить)")
                .setView(Ui.form(c, t))
                .setPositiveButton("Импортировать", (d, w) -> importText(c.getApplicationContext(), Ui.val(t)))
                .setNeutralButton("Из файла (txt/csv)", (d, w) -> filePicker.launch("*/*"))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void importFromUri(Uri uri) {
        Context app = requireContext().getApplicationContext();
        App.IO.execute(() -> {
            try (InputStream in = app.getContentResolver().openInputStream(uri);
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
                importText(app, sb.toString());
            } catch (Exception e) {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> Ui.toast(app, "Не удалось прочитать файл"));
                }
            }
        });
    }

    private void importText(Context app, String text) {
        int count = 0;
        WriteBatch batch = Repo.db().batch();
        int inBatch = 0;
        long now = System.currentTimeMillis();
        for (String line : text.split("\\r?\\n")) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] p = line.split(";");
            String name = p[0].trim();
            if (name.isEmpty()) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("title", name);
            m.put("tags", p.length > 1 ? Dialogs.parseTags(p[1]) : new ArrayList<String>());
            m.put("note", p.length > 2 ? p[2].trim() : "");
            m.put("done", false);
            m.put("createdAt", now + count);
            m.put("author", Repo.uid());
            DocumentReference ref = Repo.col(app, "places").document();
            batch.set(ref, m);
            count++;
            if (++inBatch == 400) {
                batch.commit();
                batch = Repo.db().batch();
                inBatch = 0;
            }
        }
        if (inBatch > 0) batch.commit();
        int total = count;
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> Ui.toast(app, "Добавлено мест: " + total));
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (reg != null) reg.remove();
        reg = null;
        b = null;
    }
}
