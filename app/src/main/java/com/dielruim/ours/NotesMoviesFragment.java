package com.dielruim.ours;

import android.content.Context;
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
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Общие заметки и список фильмов (переключатель сверху). */
public class NotesMoviesFragment extends Fragment {
    private FragmentListBinding b;
    private ItemAdapter adapter;
    private ListenerRegistration reg;
    private String coll = "notes";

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
                Dialogs.confirmDelete(c, i.title, () -> Repo.delete(c, coll, i.id));
            }
            @Override public void onCheck(Item i, boolean checked) {
                Map<String, Object> m = new HashMap<>();
                m.put("done", checked);
                Repo.save(c, coll, i.id, m);
            }
        }, false, false);
        b.list.setLayoutManager(new LinearLayoutManager(c));
        b.list.setAdapter(adapter);

        MaterialButtonToggleGroup g = new MaterialButtonToggleGroup(c);
        g.setSingleSelection(true);
        g.setSelectionRequired(true);
        MaterialButton notes = toggle("Заметки");
        MaterialButton movies = toggle("Фильмы");
        g.addView(notes);
        g.addView(movies);
        g.addOnButtonCheckedListener((grp, id, checked) -> {
            if (!checked) return;
            coll = id == notes.getId() ? "notes" : "movies";
            adapter.setCheckable(coll.equals("movies"));
            listen();
        });
        b.header.addView(g);
        g.check(notes.getId());

        b.fab.setOnClickListener(v -> edit(null));
    }

    private MaterialButton toggle(String text) {
        MaterialButton btn = new MaterialButton(requireContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText(text);
        btn.setId(View.generateViewId());
        return btn;
    }

    private void listen() {
        if (reg != null) reg.remove();
        Context app = requireContext().getApplicationContext();
        reg = Repo.col(app, coll).addSnapshotListener((snap, e) -> {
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

    private void edit(Item it) {
        Context c = requireContext();
        boolean notes = coll.equals("notes");
        Dialogs.editItem(c,
                it == null ? (notes ? "Новая заметка" : "Новый фильм") : "Изменить",
                it,
                notes ? "Заголовок" : "Название фильма",
                notes ? "Текст" : "Комментарий (где смотреть, кто посоветовал)",
                false,
                (title, note, tags) -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("title", title);
                    m.put("note", note);
                    Repo.save(c, coll, it == null ? null : it.id, m);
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
