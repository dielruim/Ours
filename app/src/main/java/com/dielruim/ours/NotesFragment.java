package com.dielruim.ours;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.dielruim.ours.databinding.FragmentListBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Заметки с папками. */
public class NotesFragment extends Fragment {
    private FragmentListBinding b;
    private ItemAdapter adapter;
    private ListenerRegistration reg;
    private final List<Item> all = new ArrayList<>();
    private String folderId = "";          // "" — корень
    private TextView pathView;
    private OnBackPressedCallback backCb;
    private final Runnable onProfiles = this::refresh;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Profiles.addListener(onProfiles);

        Context c = requireContext();
        Context app = c.getApplicationContext();

        adapter = new ItemAdapter(new ItemAdapter.Listener() {
            @Override public void onClick(Item i) {
                if ("folder".equals(i.type)) {
                    folderId = i.id;
                    refresh();
                } else {
                    startActivity(new Intent(c, NoteEditActivity.class).putExtra(NoteEditActivity.EXTRA_ID, i.id));
                }
            }
            @Override public void onLongClick(Item i) { options(i.id); }
            @Override public void onCheck(Item i, boolean checked) {}
        }, false, false);
        b.list.setLayoutManager(new LinearLayoutManager(c));
        b.list.setAdapter(adapter);

        // строка «хлебных крошек»: Заметки / Папка; нажатие в папке возвращает на уровень выше
        pathView = new TextView(c);
        pathView.setTextSize(16);
        pathView.setPadding(Ui.dp(c, 4), Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 8));
        pathView.setOnClickListener(v -> goUp());
        b.header.addView(pathView);

        backCb = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { goUp(); }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCb);

        b.fab.setOnClickListener(v -> new MaterialAlertDialogBuilder(c)
                .setTitle("Что создать?")
                .setItems(new String[]{"Заметку", "Папку"}, (d, which) -> {
                    if (which == 0) {
                        startActivity(new Intent(c, NoteEditActivity.class)
                                .putExtra(NoteEditActivity.EXTRA_PARENT, folderId));
                    } else {
                        askName("Новая папка", "", name -> {
                            Map<String, Object> m = new HashMap<>();
                            m.put("type", "folder");
                            m.put("title", name);
                            m.put("parentId", folderId);
                            Repo.save(c, "notes", null, m);
                        });
                    }
                })
                .show());

        reg = Repo.col(app, "notes").addSnapshotListener((snap, e) -> {
            if (snap == null || b == null) return;
            all.clear();
            all.addAll(Repo.items(snap));
            refresh();
        });
    }

    private boolean isFolder(Item i) { return "folder".equals(i.type); }

    private Item find(String id) {
        for (Item i : all) if (i.id.equals(id)) return i;
        return null;
    }

    private void goUp() {
        Item f = find(folderId);
        folderId = f == null ? "" : f.parentId;
        refresh();
    }

    private int count(String parent) {
        int n = 0;
        for (Item i : all) if (parent.equals(i.parentId)) n++;
        return n;
    }

    private String pathText() {
        if (folderId.isEmpty()) return "Заметки";
        List<String> names = new ArrayList<>();
        String cur = folderId;
        while (!cur.isEmpty()) {
            Item f = find(cur);
            if (f == null) break;
            names.add(0, f.title);
            cur = f.parentId;
        }
        return "‹  Заметки / " + Ui.join(names, " / ");
    }

    private Item copy(Item s) {
        Item d = new Item();
        d.id = s.id;
        d.type = s.type;
        d.parentId = s.parentId;
        d.author = s.author;
        return d;
    }

    private void refresh() {
        if (b == null) return;
        if (!folderId.isEmpty() && find(folderId) == null) folderId = ""; // папку удалили
        String me = Repo.uid();

        List<Item> folders = new ArrayList<>(), notes = new ArrayList<>();
        for (Item i : all) {
            if (!folderId.equals(i.parentId)) continue;
            if (isFolder(i)) folders.add(i);
            else notes.add(i);
        }
        Collections.sort(folders, (x, y) -> x.title.compareToIgnoreCase(y.title));
        Collections.sort(notes, (x, y) -> Long.compare(
                Math.max(y.updatedAt, y.createdAt), Math.max(x.updatedAt, x.createdAt)));

        List<Item> out = new ArrayList<>();
        for (Item f : folders) {
            Item d = copy(f);
            int n = count(f.id);
            d.title = "📁  " + f.title;
            d.note = n + " " + Ui.plural(n, "элемент", "элемента", "элементов");
            out.add(d);
        }
        for (Item n : notes) {
            Item d = copy(n);
            d.title = n.title.isEmpty() ? "Без названия" : n.title;
            String who = Profiles.nameOf(n.author);
            String text = (n.body.isEmpty() ? n.note : n.body).replace('\n', ' ').trim();
            if (text.length() > 80) text = text.substring(0, 80) + "…";
            d.note = text.isEmpty() ? who : who + " · " + text;
            out.add(d);
        }
        adapter.submit(out);
        pathView.setText(pathText());
        backCb.setEnabled(!folderId.isEmpty());
        b.empty.setVisibility(out.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** Долгое нажатие: у папки переименовать/удалить, у заметки удалить. */
    /** Долгое нажатие на папку или заметку. */
    private void options(String id) {
        Context c = requireContext();
        Item it = find(id);
        if (it == null) return;
        if (isFolder(it)) {
            new MaterialAlertDialogBuilder(c)
                    .setTitle(it.title)
                    .setItems(new String[]{"Переименовать", "Переместить", "Удалить папку со всем содержимым"},
                            (d, which) -> {
                                if (which == 0) {
                                    askName("Переименовать папку", it.title, name -> {
                                        Map<String, Object> m = new HashMap<>();
                                        m.put("title", name);
                                        Repo.save(c, "notes", it.id, m);
                                    });
                                } else if (which == 1) {
                                    moveTo(it);
                                } else {
                                    Dialogs.confirmDelete(c, "Папка «" + it.title + "» и всё внутри",
                                            () -> deleteTree(it.id));
                                }
                            })
                    .show();
        } else {
            new MaterialAlertDialogBuilder(c)
                    .setTitle(it.title.isEmpty() ? "Без названия" : it.title)
                    .setItems(new String[]{"Переместить", "Дублировать", "Удалить"}, (d, which) -> {
                        if (which == 0) moveTo(it);
                        else if (which == 1) duplicate(it);
                        else Dialogs.confirmDelete(c, it.title.isEmpty() ? "Без названия" : it.title,
                                    () -> Repo.delete(c, "notes", it.id));
                    })
                    .show();
        }
    }

    /** Папка и все её вложенные папки/заметки (id). Для заметки вернёт только её саму. */
    private List<String> collectTree(String rootId) {
        List<String> ids = new ArrayList<>();
        ids.add(rootId);
        for (int i = 0; i < ids.size(); i++) {
            for (Item it : all) {
                if (ids.get(i).equals(it.parentId) && !ids.contains(it.id)) ids.add(it.id);
            }
        }
        return ids;
    }

    private void deleteTree(String rootId) {
        Context app = requireContext().getApplicationContext();
        WriteBatch wb = Repo.db().batch();
        for (String id : collectTree(rootId)) wb.delete(Repo.col(app, "notes").document(id));
        wb.commit();
    }

    /** Путь папки текстом: "Учёба / Лекции". */
    private String pathOf(String id) {
        List<String> names = new ArrayList<>();
        String cur = id;
        while (!cur.isEmpty()) {
            Item f = find(cur);
            if (f == null) break;
            names.add(0, f.title);
            cur = f.parentId;
        }
        return Ui.join(names, " / ");
    }

    /** Выбор папки, куда переместить заметку или папку. */
    private void moveTo(Item it) {
        Context c = requireContext();
        // нельзя переместить папку саму в себя или в свою вложенную папку
        List<String> banned = isFolder(it) ? collectTree(it.id) : new ArrayList<>();

        List<Item> folders = new ArrayList<>();
        for (Item f : all) if (isFolder(f) && !banned.contains(f.id)) folders.add(f);
        Collections.sort(folders, (x, y) -> pathOf(x.id).compareToIgnoreCase(pathOf(y.id)));

        String[] names = new String[folders.size() + 1];
        names[0] = "📂  Корень (Заметки)";
        for (int i = 0; i < folders.size(); i++) names[i + 1] = "📁  " + pathOf(folders.get(i).id);

        new MaterialAlertDialogBuilder(c)
                .setTitle("Переместить в…")
                .setItems(names, (d, which) -> {
                    String target = which == 0 ? "" : folders.get(which - 1).id;
                    if (target.equals(it.parentId)) return; // уже там
                    Map<String, Object> m = new HashMap<>();
                    m.put("parentId", target);
                    Repo.save(c, "notes", it.id, m);
                })
                .show();
    }

    /** Копия заметки рядом с оригиналом. */
    private void duplicate(Item it) {
        long now = System.currentTimeMillis();
        Map<String, Object> m = new HashMap<>();
        m.put("type", "note");
        m.put("title", (it.title.isEmpty() ? "Без названия" : it.title) + " (копия)");
        m.put("body", it.body.isEmpty() ? it.note : it.body); // старые заметки лежали в поле note
        m.put("spans", it.body.isEmpty() ? "" : it.spans);    // форматирование относится к body
        m.put("note", "");
        m.put("parentId", it.parentId);
        m.put("author", Repo.uid());   // копию создаёшь ты, значит автор «Я»
        m.put("createdAt", now);
        m.put("updatedAt", now);
        Repo.save(requireContext(), "notes", null, m);
    }

    private void askName(String title, String initial, Consumer<String> ok) {
        Context c = requireContext();
        TextInputLayout f = Ui.field(c, "Название", false);
        Ui.set(f, initial);
        new MaterialAlertDialogBuilder(c)
                .setTitle(title)
                .setView(Ui.form(c, f))
                .setPositiveButton("Сохранить", (d, w) -> {
                    String name = Ui.val(f);
                    if (name.isEmpty()) {
                        Ui.toast(c, "Название не может быть пустым");
                        return;
                    }
                    ok.accept(name);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        Profiles.removeListener(onProfiles);
        super.onDestroyView();
        if (reg != null) reg.remove();
        reg = null;
        b = null;
    }
}