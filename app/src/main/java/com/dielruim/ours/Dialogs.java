package com.dielruim.ours;

import android.content.Context;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class Dialogs {
    private Dialogs() {}

    public interface OnSave {
        void save(String title, String note, List<String> tags);
    }

    /** Простая форма: название + (комментарий) + (теги). it == null — создание. */
    public static void editItem(Context c, String dialogTitle, Item it, String titleHint,
                                String noteHint, boolean withTags, OnSave cb) {
        TextInputLayout t = Ui.field(c, titleHint, false);
        TextInputLayout n = noteHint == null ? null : Ui.field(c, noteHint, true);
        TextInputLayout g = withTags ? Ui.field(c, "Теги через запятую (азиатская, остро)", false) : null;
        if (it != null) {
            Ui.set(t, it.title);
            if (n != null) Ui.set(n, it.note);
            if (g != null) Ui.set(g, Ui.join(it.tags, ", "));
        }
        LinearLayout form = Ui.form(c, t, n, g);
        new MaterialAlertDialogBuilder(c)
                .setTitle(dialogTitle)
                .setView(form)
                .setPositiveButton("Сохранить", (d, w) -> {
                    String title = Ui.val(t);
                    if (title.isEmpty()) {
                        Ui.toast(c, "Название не может быть пустым");
                        return;
                    }
                    cb.save(title, n == null ? "" : Ui.val(n), g == null ? new ArrayList<>() : parseTags(Ui.val(g)));
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    public static void confirmDelete(Context c, String what, Runnable onYes) {
        new MaterialAlertDialogBuilder(c)
                .setTitle("Удалить?")
                .setMessage(what)
                .setPositiveButton("Удалить", (d, w) -> onYes.run())
                .setNegativeButton("Отмена", null)
                .show();
    }

    public static List<String> parseTags(String s) {
        Set<String> set = new LinkedHashSet<>();
        for (String p : s.split("[,;#]")) {
            String t = p.trim().toLowerCase(Locale.ROOT);
            if (!t.isEmpty()) set.add(t);
        }
        return new ArrayList<>(set);
    }
}
