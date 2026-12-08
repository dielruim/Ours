package com.dielruim.ours;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.view.MotionEvent;

import androidx.appcompat.app.AppCompatActivity;

import com.dielruim.ours.databinding.ActivityNoteEditBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Редактор заметки: заголовок, текст, панель инструментов. Сохраняется автоматически. */
public class NoteEditActivity extends AppCompatActivity {
    public static final String EXTRA_ID = "id";
    public static final String EXTRA_PARENT = "parent";

    private static final String BULLET = "• ";
    private static final String CHECK_OFF = "☐ ";
    private static final String CHECK_ON = "☑ ";
    private static final Pattern NUM = Pattern.compile("^(\\d+)\\. ");
    private static final String[] SIZE_NAMES = {"Мелкий", "Обычный", "Крупный", "Огромный"};
    private static final float[] SIZES = {0.8f, 1f, 1.35f, 1.8f};
    private static final int FLAG = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;

    private ActivityNoteEditBinding b;
    private String id, parentId = "", authorUid = "";
    private boolean loaded, existsInDb, busy;
    private String lastSaved = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityNoteEditBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        b.toolbar.setNavigationIcon(R.drawable.ic_back);
        b.toolbar.setNavigationOnClickListener(v -> finish());

        setupEditor();
        setupTools();

        id = getIntent().getStringExtra(EXTRA_ID);
        String p = getIntent().getStringExtra(EXTRA_PARENT);
        if (p != null) parentId = p;

        if (id == null) {
            // новая заметка: id создаём сразу, а в базу запишем, когда что-то введут
            id = Repo.col(this, "notes").document().getId();
            authorUid = Repo.uid() == null ? "" : Repo.uid();
            loaded = true;
            updateAuthorLine(0);
            lastSaved = snapshot();
        } else {
            b.titleInput.setEnabled(false);
            b.editor.setEnabled(false);
            Repo.col(this, "notes").document(id).get().addOnSuccessListener(s -> {
                if (!s.exists()) {
                    finish();
                    return;
                }
                Item it = Item.from(s);
                authorUid = it.author;
                parentId = it.parentId;
                busy = true;
                b.titleInput.setText(it.title);
                b.editor.setText(it.body.isEmpty() ? it.note : it.body); // note — старое поле
                NoteSpans.apply(b.editor.getText(), it.spans);
                busy = false;
                existsInDb = true;
                loaded = true;
                b.titleInput.setEnabled(true);
                b.editor.setEnabled(true);
                updateAuthorLine(it.updatedAt > 0 ? it.updatedAt : it.createdAt);
                lastSaved = snapshot();
            });
        }
    }

    // ---------- сохранение ----------

    private String snapshot() {
        Editable e = b.editor.getText();
        return b.titleInput.getText().toString().trim() + "\u0000" + e.toString() + "\u0000" + NoteSpans.write(e);
    }

    private void save() {
        if (!loaded) return;
        String snap = snapshot();
        if (snap.equals(lastSaved)) return;
        String title = b.titleInput.getText().toString().trim();
        Editable text = b.editor.getText();
        if (!existsInDb && title.isEmpty() && text.toString().trim().isEmpty()) return;

        long now = System.currentTimeMillis();
        Map<String, Object> m = new HashMap<>();
        m.put("title", title);
        m.put("body", text.toString());
        m.put("spans", NoteSpans.write(text));
        m.put("note", "");
        m.put("type", "note");
        m.put("updatedAt", now);
        if (!existsInDb) {
            m.put("author", Repo.uid());
            m.put("createdAt", now);
            m.put("parentId", parentId);
            existsInDb = true;
        }
        Repo.col(this, "notes").document(id).set(m, SetOptions.merge());
        lastSaved = snap;
    }

    @Override
    protected void onPause() {
        super.onPause();
        save();
    }

    private void updateAuthorLine(long time) {
        String who = authorUid.isEmpty() ? "" : (authorUid.equals(Repo.uid()) ? "Я" : "Партнёр");
        String t = time > 0 ? " · изменено " + DateFormat.format("d MMM, HH:mm", time) : "";
        b.authorText.setText(who.isEmpty() ? "" : "Автор: " + who + t);
    }

    // ---------- редактор: автопродолжение списков и галочки ----------

    private void setupEditor() {
        b.editor.addTextChangedListener(new TextWatcher() {
            int newline = -1;

            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                newline = (!busy && before == 0 && count == 1 && s.charAt(start) == '\n') ? start : -1;
            }

            @Override
            public void afterTextChanged(Editable e) {
                if (busy || newline < 0) return;
                int p = newline;
                newline = -1;
                onEnter(e, p);
            }
        });

        // нажатие на ☐ / ☑ переключает галочку
        b.editor.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_UP) {
                Editable e = b.editor.getText();
                int off = Math.min(b.editor.getOffsetForPosition(ev.getX(), ev.getY()), e.length());
                int ls = lineStart(e, off);
                if (e.length() > ls + 1 && off <= ls + 1) {
                    char c = e.charAt(ls);
                    if ((c == '☐' || c == '☑') && e.charAt(ls + 1) == ' ') {
                        toggleCheck(e, ls);
                        return true;
                    }
                }
            }
            return false;
        });
    }

    private void onEnter(Editable e, int nl) {
        int ls = lineStart(e, nl);
        String line = e.subSequence(ls, nl).toString();
        String p = prefixOf(line);
        if (p.isEmpty()) return;
        busy = true;
        if (line.equals(p)) {
            // пустой пункт + Enter = выйти из списка
            e.delete(ls, nl + 1);
            b.editor.setSelection(ls);
        } else {
            String next = p;
            if (p.equals(CHECK_ON)) next = CHECK_OFF;
            else if (NUM.matcher(p).matches()) next = (Integer.parseInt(p.substring(0, p.indexOf('.'))) + 1) + ". ";
            e.insert(nl + 1, next);
            b.editor.setSelection(nl + 1 + next.length());
        }
        busy = false;
    }

    private void toggleCheck(Editable e, int ls) {
        busy = true;
        boolean on = e.charAt(ls) == '☑';
        e.replace(ls, ls + 1, on ? "☐" : "☑");
        int le = lineEnd(e, ls);
        if (!on) {
            if (le > ls + 2) e.setSpan(new StrikethroughSpan(), ls + 2, le, FLAG); // выполненное зачёркиваем
        } else {
            removeSpans(e, StrikethroughSpan.class, x -> true, ls + 2, le);
        }
        busy = false;
    }

    // ---------- панель инструментов ----------

    private void setupTools() {
        b.btnUnderline.setPaintFlags(b.btnUnderline.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        b.btnStrike.setPaintFlags(b.btnStrike.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);

        b.btnBullet.setOnClickListener(v -> toggleList(0));
        b.btnNumber.setOnClickListener(v -> toggleList(1));
        b.btnCheck.setOnClickListener(v -> toggleList(2));

        b.btnBold.setOnClickListener(v -> toggleSpan(StyleSpan.class,
                sp -> sp.getStyle() == Typeface.BOLD, () -> new StyleSpan(Typeface.BOLD)));
        b.btnItalic.setOnClickListener(v -> toggleSpan(StyleSpan.class,
                sp -> sp.getStyle() == Typeface.ITALIC, () -> new StyleSpan(Typeface.ITALIC)));
        b.btnUnderline.setOnClickListener(v -> toggleSpan(UnderlineSpan.class, sp -> true, UnderlineSpan::new));
        b.btnStrike.setOnClickListener(v -> toggleSpan(StrikethroughSpan.class, sp -> true, StrikethroughSpan::new));

        b.btnSize.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle("Размер текста")
                .setItems(SIZE_NAMES, (d, which) -> setSize(SIZES[which]))
                .show());
    }

    /** Диапазон для форматирования: выделенный текст, а если выделения нет, то текущая строка. */
    private int[] range() {
        Editable e = b.editor.getText();
        int s = Math.min(b.editor.getSelectionStart(), b.editor.getSelectionEnd());
        int t = Math.max(b.editor.getSelectionStart(), b.editor.getSelectionEnd());
        if (s < 0) return new int[]{0, 0};
        if (s == t) return new int[]{lineStart(e, s), lineEnd(e, s)};
        return new int[]{s, t};
    }

    private <T> void toggleSpan(Class<T> cls, Predicate<T> match, Supplier<Object> make) {
        int[] r = range();
        if (r[0] >= r[1]) {
            Ui.toast(this, "Выдели текст или поставь курсор в строку с текстом");
            return;
        }
        Editable e = b.editor.getText();
        if (!removeSpans(e, cls, match, r[0], r[1])) e.setSpan(make.get(), r[0], r[1], FLAG);
    }

    private void setSize(float scale) {
        int[] r = range();
        if (r[0] >= r[1]) return;
        Editable e = b.editor.getText();
        removeSpans(e, RelativeSizeSpan.class, x -> true, r[0], r[1]);
        if (scale != 1f) e.setSpan(new RelativeSizeSpan(scale), r[0], r[1], FLAG);
    }

    /** Снимает форматирование с диапазона, сохраняя его на краях. Возвращает true, если что-то сняли. */
    private <T> boolean removeSpans(Editable e, Class<T> cls, Predicate<T> match, int s, int t) {
        boolean any = false;
        for (T sp : e.getSpans(s, t, cls)) {
            if (!match.test(sp)) continue;
            any = true;
            int a = e.getSpanStart(sp), z = e.getSpanEnd(sp);
            e.removeSpan(sp);
            if (a < s) e.setSpan(sp, a, s, FLAG);
            if (z > t) e.setSpan(copyOf(sp), t, z, FLAG);
        }
        return any;
    }

    private Object copyOf(Object sp) {
        if (sp instanceof StyleSpan) return new StyleSpan(((StyleSpan) sp).getStyle());
        if (sp instanceof UnderlineSpan) return new UnderlineSpan();
        if (sp instanceof StrikethroughSpan) return new StrikethroughSpan();
        if (sp instanceof RelativeSizeSpan) return new RelativeSizeSpan(((RelativeSizeSpan) sp).getSizeChange());
        return sp;
    }

    // ---------- списки ----------

    /** kind: 0 — маркированный, 1 — нумерованный, 2 — с галочками. */
    private void toggleList(int kind) {
        Editable e = b.editor.getText();
        int sel1 = Math.max(0, Math.min(b.editor.getSelectionStart(), b.editor.getSelectionEnd()));
        int sel2 = Math.max(0, Math.max(b.editor.getSelectionStart(), b.editor.getSelectionEnd()));
        int s = lineStart(e, sel1), t = lineEnd(e, sel2);

        List<Integer> starts = new ArrayList<>();
        starts.add(s);
        for (int i = s; i < t; i++) if (e.charAt(i) == '\n') starts.add(i + 1);

        boolean remove = true;
        for (int ls : starts) {
            if (kindOf(prefixOf(e.subSequence(ls, lineEnd(e, ls)))) != kind) remove = false;
        }

        busy = true;
        for (int k = starts.size() - 1; k >= 0; k--) { // с конца, чтобы не сбивались позиции
            int ls = starts.get(k);
            String old = prefixOf(e.subSequence(ls, lineEnd(e, ls)));
            if (!old.isEmpty()) e.delete(ls, ls + old.length());
            if (!remove) {
                String p = kind == 0 ? BULLET : kind == 1 ? (k + 1) + ". " : CHECK_OFF;
                e.insert(ls, p);
            }
        }
        busy = false;
    }

    private String prefixOf(CharSequence line) {
        String s = line.toString();
        if (s.startsWith(BULLET)) return BULLET;
        if (s.startsWith(CHECK_OFF)) return CHECK_OFF;
        if (s.startsWith(CHECK_ON)) return CHECK_ON;
        Matcher m = NUM.matcher(s);
        return m.find() ? m.group() : "";
    }

    private int kindOf(String prefix) {
        if (prefix.equals(BULLET)) return 0;
        if (prefix.equals(CHECK_OFF) || prefix.equals(CHECK_ON)) return 2;
        if (!prefix.isEmpty()) return 1;
        return -1;
    }

    private static int lineStart(Editable e, int pos) {
        int i = pos;
        while (i > 0 && e.charAt(i - 1) != '\n') i--;
        return i;
    }

    private static int lineEnd(Editable e, int pos) {
        int i = pos;
        while (i < e.length() && e.charAt(i) != '\n') i++;
        return i;
    }
}