package com.dielruim.ours;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.dielruim.ours.databinding.DialogWishFilterBinding;
import com.dielruim.ours.databinding.FragmentListBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Вишлист: две вкладки (мой / партнёра), фильтры, сортировка, экспорт. */
public class WishlistFragment extends Fragment {
    private static final int SORT_NEW = 0, SORT_WANT_DESC = 1, SORT_WANT_ASC = 2,
            SORT_PRICE_ASC = 3, SORT_PRICE_DESC = 4;
    private static final int ST_ALL = 0, ST_NEED = 1, ST_HAVE = 2;

    private FragmentListBinding b;
    private ItemAdapter adapter;
    private ListenerRegistration reg, regCouple;
    private final List<Item> all = new ArrayList<>();
    private final List<Item> shown = new ArrayList<>();
    private boolean partnerTab = false;
    private String partnerUid;
    private MaterialButtonToggleGroup toggleGroup;
    private MaterialButton mineBtn, hersBtn;
    private Chip filterChip;

    // состояние фильтров
    private int status = ST_ALL;
    private int sort = SORT_NEW;
    private Double minPrice, maxPrice;
    private String curFilter = WishUtil.CUR[0];

    private final Runnable relabel = () -> {
        if (b == null || mineBtn == null) return;
        mineBtn.setText(Profiles.myName());
        hersBtn.setText(Profiles.partnerName());
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Context c = requireContext();
        Context app = c.getApplicationContext();

        adapter = new ItemAdapter(new ItemAdapter.Listener() {
            @Override public void onClick(Item i) {
                startActivity(new Intent(c, WishDetailActivity.class)
                        .putExtra(WishDetailActivity.EXTRA_ID, i.id));
            }
            @Override public void onLongClick(Item i) { options(i); }
            @Override public void onCheck(Item i, boolean checked) {
                Map<String, Object> m = new HashMap<>();
                m.put("done", checked);
                Repo.save(c, "wishlist", i.id, m);
            }
        }, true, true);
        b.list.setLayoutManager(new LinearLayoutManager(c));
        b.list.setAdapter(adapter);

        // шапка: переключатель «Мой / Партнёра» + ряд фильтров
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.VERTICAL);

        toggleGroup = new MaterialButtonToggleGroup(c);
        toggleGroup.setSingleSelection(true);
        toggleGroup.setSelectionRequired(true);
        mineBtn = toggle(Profiles.myName());
        hersBtn = toggle(Profiles.partnerName());
        toggleGroup.addView(mineBtn);
        toggleGroup.addView(hersBtn);
        toggleGroup.addOnButtonCheckedListener((grp, id, checked) -> {
            if (!checked) return;
            partnerTab = id == hersBtn.getId();
            applyFilter();
        });
        bar.addView(toggleGroup);
        bar.addView(buildFilterRow(c));
        b.header.addView(bar, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        toggleGroup.check(mineBtn.getId());
        Profiles.addListener(relabel);

        b.fab.setOnClickListener(v -> {
            String owner = partnerTab ? partnerUid : Repo.uid();
            if (owner == null) {
                Ui.toast(c, "Партнёр ещё не подключился к паре");
                return;
            }
            startActivity(new Intent(c, WishEditActivity.class).putExtra(WishEditActivity.EXTRA_OWNER, owner));
        });

        reg = Repo.col(app, "wishlist").addSnapshotListener((snap, e) -> {
            if (snap == null || b == null) return;
            all.clear();
            all.addAll(Repo.items(snap));
            applyFilter();
        });

        // узнаём uid партнёра из списка участников пары
        regCouple = Repo.couple(app).addSnapshotListener((s, e) -> {
            if (s == null || !s.exists()) return;
            partnerUid = null;
            String me = Repo.uid();
            Object members = s.get("members");
            if (members instanceof List) {
                for (Object o : (List<?>) members) {
                    if (o != null && !o.toString().equals(me)) partnerUid = o.toString();
                }
            }
        });
    }

    private MaterialButton toggle(String text) {
        MaterialButton btn = new MaterialButton(requireContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText(text);
        btn.setId(View.generateViewId());
        return btn;
    }

    // ---------- ряд: Все / Нужно / Есть | Фильтры | Экспорт ----------

    private View buildFilterRow(Context c) {
        HorizontalScrollView scroll = new HorizontalScrollView(c);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 8), 0);
        scroll.setClipToPadding(false);

        ChipGroup group = new ChipGroup(c);          // ВСЕ чипы в одной группе: одинаковые отступы и высота
        group.setSingleLine(true);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        group.setChipSpacingHorizontal(Ui.dp(c, 8));
        group.setChipSpacingVertical(0);
        scroll.addView(group);

        String[] names = {"Все", "Нужно", "Есть"};
        for (int i = 0; i < names.length; i++) {
            final int st = i;
            Chip chip = new Chip(c);
            chip.setId(View.generateViewId());
            chip.setText(names[i]);
            chip.setCheckable(true);
            chip.setChecked(i == 0);
            chip.setOnClickListener(v -> { status = st; applyFilter(); });
            group.addView(chip);
        }

        filterChip = new Chip(c);
        filterChip.setText("Фильтры");
        filterChip.setCheckable(false);
        filterChip.setOnClickListener(v -> showFilter());
        group.addView(filterChip);

        Chip export = new Chip(c);
        export.setText("Экспорт");
        export.setCheckable(false);
        export.setOnClickListener(v -> showExport());
        group.addView(export);
        return scroll;
    }

    // ---------- фильтры и сортировка ----------

    private void showFilter() {
        Context c = requireContext();
        DialogWishFilterBinding d = DialogWishFilterBinding.inflate(getLayoutInflater());
        d.curSpinner.setAdapter(new ArrayAdapter<>(c, android.R.layout.simple_spinner_dropdown_item, WishUtil.CUR));
        d.curSpinner.setSelection(WishUtil.curIndex(curFilter));
        final int[] ids = {R.id.sortNew, R.id.sortWantDesc, R.id.sortWantAsc,
                R.id.sortPriceAsc, R.id.sortPriceDesc};
        d.sortGroup.check(ids[sort]);
        if (minPrice != null) d.minInput.setText(WishUtil.plainNumber(minPrice));
        if (maxPrice != null) d.maxInput.setText(WishUtil.plainNumber(maxPrice));

        new MaterialAlertDialogBuilder(c)
                .setTitle("Фильтры")
                .setView(d.getRoot())
                .setPositiveButton("Применить", (dlg, w) -> {
                    int checked = d.sortGroup.getCheckedRadioButtonId();
                    for (int i = 0; i < ids.length; i++) if (ids[i] == checked) sort = i;
                    minPrice = WishUtil.parseAmount(d.minInput.getText() == null ? "" : d.minInput.getText().toString());
                    maxPrice = WishUtil.parseAmount(d.maxInput.getText() == null ? "" : d.maxInput.getText().toString());
                    curFilter = WishUtil.CUR[d.curSpinner.getSelectedItemPosition()];
                    applyFilter();
                })
                .setNeutralButton("Сбросить", (dlg, w) -> {
                    sort = SORT_NEW;
                    minPrice = null;
                    maxPrice = null;
                    applyFilter();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private boolean priceFilterOn() { return minPrice != null || maxPrice != null; }

    private int priceCmp(Item x, Item y, boolean asc) {
        Double a = WishUtil.numOf(x), c = WishUtil.numOf(y);
        if (a == null && c == null) return 0;
        if (a == null) return 1;          // без цены — в конец
        if (c == null) return -1;
        int ca = WishUtil.curIndex(WishUtil.curOf(x)), cb = WishUtil.curIndex(WishUtil.curOf(y));
        if (ca != cb) return Integer.compare(ca, cb);   // разные валюты не смешиваем
        return asc ? Double.compare(a, c) : Double.compare(c, a);
    }

    private void applyFilter() {
        if (b == null) return;
        List<Item> list = new ArrayList<>();
        for (Item i : all) {
            if (isMine(i) == partnerTab) continue;
            if (status == ST_NEED && i.done) continue;
            if (status == ST_HAVE && !i.done) continue;
            if (priceFilterOn()) {
                Double n = WishUtil.numOf(i);
                if (n == null || !curFilter.equals(WishUtil.curOf(i))) continue;
                if (minPrice != null && n < minPrice) continue;
                if (maxPrice != null && n > maxPrice) continue;
            }
            list.add(i);
        }

        final boolean doneLast = status == ST_ALL;
        Comparator<Item> byDate = (x, y) -> Long.compare(y.createdAt, x.createdAt);
        Comparator<Item> cmp;
        switch (sort) {
            case SORT_WANT_DESC:
                cmp = (x, y) -> { int r = Integer.compare(y.want, x.want); return r != 0 ? r : byDate.compare(x, y); };
                break;
            case SORT_WANT_ASC:
                cmp = (x, y) -> { int r = Integer.compare(x.want, y.want); return r != 0 ? r : byDate.compare(x, y); };
                break;
            case SORT_PRICE_ASC:
                cmp = (x, y) -> { int r = priceCmp(x, y, true); return r != 0 ? r : byDate.compare(x, y); };
                break;
            case SORT_PRICE_DESC:
                cmp = (x, y) -> { int r = priceCmp(x, y, false); return r != 0 ? r : byDate.compare(x, y); };
                break;
            default:
                cmp = byDate;
        }
        Collections.sort(list, (x, y) -> {
            if (doneLast && x.done != y.done) return x.done ? 1 : -1;
            return cmp.compare(x, y);
        });

        shown.clear();
        shown.addAll(list);
        adapter.submit(list);
        b.empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        if (filterChip != null) {
            filterChip.setText(sort != SORT_NEW || priceFilterOn() ? "Фильтры •" : "Фильтры");
        }
    }

    private boolean isMine(Item i) {
        String me = Repo.uid();
        String owner = i.owner.isEmpty() ? i.author : i.owner; // старые записи без owner
        return me != null && me.equals(owner);
    }

    // ---------- экспорт текущего (отфильтрованного) списка ----------

    private void showExport() {
        Context c = requireContext();
        if (shown.isEmpty()) {
            Ui.toast(c, "Список пуст");
            return;
        }
        final String title = partnerTab ? "Список желаний — " + Profiles.partnerName() : "Мой список желаний";
        new MaterialAlertDialogBuilder(c)
                .setTitle("Экспорт (" + shown.size() + " шт.)")
                .setItems(new String[]{"PDF — красивый список", "CSV — для Excel / Таблиц",
                        "Текстом — для мессенджера"}, (d, which) -> {
                    final List<Item> snapshot = new ArrayList<>(shown);
                    if (which == 2) {
                        WishExport.shareText(c, WishExport.text(title, snapshot));
                        return;
                    }
                    App.IO.execute(() -> {
                        try {
                            java.io.File f = which == 0
                                    ? WishExport.pdf(c, title, snapshot)
                                    : WishExport.csv(c, snapshot);
                            String mime = which == 0 ? "application/pdf" : "text/csv";
                            if (isAdded()) requireActivity().runOnUiThread(() -> WishExport.share(c, f, mime));
                        } catch (Exception e) {
                            if (isAdded()) requireActivity().runOnUiThread(() ->
                                    Ui.toast(c, "Не удалось создать файл"));
                        }
                    });
                })
                .show();
    }

    /** Долгое нажатие: перенести в другой список или удалить. */
    private void options(Item it) {
        Context c = requireContext();
        boolean mine = isMine(it);
        String moveLabel = mine ? "Перенести в список " + Profiles.partnerName() : "Перенести в мой список";
        new MaterialAlertDialogBuilder(c)
                .setTitle(it.title)
                .setItems(new String[]{moveLabel, "Удалить"}, (d, which) -> {
                    if (which == 0) {
                        String target = mine ? partnerUid : Repo.uid();
                        if (target == null) {
                            Ui.toast(c, "Партнёр ещё не подключился к паре");
                            return;
                        }
                        Map<String, Object> m = new HashMap<>();
                        m.put("owner", target);
                        Repo.save(c, "wishlist", it.id, m);
                    } else {
                        Dialogs.confirmDelete(c, it.title, () -> Repo.delete(c, "wishlist", it.id));
                    }
                })
                .show();
    }

    @Override
    public void onResume() {
        super.onResume();
        consumeShare();
    }

    /** Ссылка из «Поделиться» в магазине: открываем форму добавления в МОЙ список со ссылкой. */
    public void consumeShare() {
        String text = ShareHolder.take();
        if (text == null || b == null) return;
        toggleGroup.check(mineBtn.getId());

        String url = LinkParser.extractUrl(text);
        String rest = url == null ? text : text.replace(url, "").trim();

        Intent i = new Intent(requireContext(), WishEditActivity.class);
        i.putExtra(WishEditActivity.EXTRA_OWNER, Repo.uid());
        i.putExtra(WishEditActivity.EXTRA_LINK, url == null ? "" : url);
        if (!rest.isEmpty() && rest.length() <= 120) i.putExtra(WishEditActivity.EXTRA_TITLE, rest);
        startActivity(i);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        Profiles.removeListener(relabel);
        if (reg != null) reg.remove();
        if (regCouple != null) regCouple.remove();
        reg = null;
        regCouple = null;
        b = null;
    }
}
