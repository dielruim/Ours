package com.dielruim.ours;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.dielruim.ours.databinding.FragmentListBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Вишлист: две вкладки — мой список и список партнёра. */
public class WishlistFragment extends Fragment {
    private FragmentListBinding b;
    private ItemAdapter adapter;
    private ListenerRegistration reg, regCouple;
    private final List<Item> all = new ArrayList<>();
    private boolean partnerTab = false;
    private String partnerUid;
    private MaterialButtonToggleGroup toggleGroup;
    private MaterialButton mineBtn, hersBtn;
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

        // переключатель «Мой / Партнёра»
        toggleGroup = new MaterialButtonToggleGroup(c);
        toggleGroup.setSingleSelection(true);
        toggleGroup.setSelectionRequired(true);
        mineBtn = toggle(Profiles.myName());
        hersBtn = toggle(Profiles.partnerName());
        Profiles.addListener(relabel);
        toggleGroup.addView(mineBtn);
        toggleGroup.addView(hersBtn);
        toggleGroup.addOnButtonCheckedListener((grp, id, checked) -> {
            if (!checked) return;
            partnerTab = id == hersBtn.getId();
            applyFilter();
        });
        b.header.addView(toggleGroup);
        toggleGroup.check(mineBtn.getId());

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

    private boolean isMine(Item i) {
        String me = Repo.uid();
        String owner = i.owner.isEmpty() ? i.author : i.owner; // старые записи без owner
        return me != null && me.equals(owner);
    }

    private void applyFilter() {
        if (b == null) return;
        List<Item> list = new ArrayList<>();
        for (Item i : all) {
            if (isMine(i) != partnerTab) list.add(i);
        }
        Collections.sort(list, (x, y) -> {
            if (x.done != y.done) return x.done ? 1 : -1;
            return Long.compare(y.createdAt, x.createdAt);
        });
        adapter.submit(list);
        b.empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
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
        if (reg != null) reg.remove();
        if (regCouple != null) regCouple.remove();
        reg = null;
        regCouple = null;
        Profiles.removeListener(relabel);
        b = null;
    }
}