package com.dielruim.ours;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.dielruim.ours.databinding.FragmentCalendarBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.ListenerRegistration;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import androidx.recyclerview.widget.GridLayoutManager;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

/** Общий календарь: события пары + расписание (своё и партнёра) на выбранный день. */
public class CalendarFragment extends Fragment {
    private boolean importForPartner = false;
    private YearMonth month = YearMonth.now();
    private boolean weekMode;
    private DayAdapter dayAdapter;
    private FragmentCalendarBinding b;
    private AgendaAdapter adapter;
    private ListenerRegistration regEvents, regLessons;
    private final List<Item> events = new ArrayList<>();
    private final List<Item> lessons = new ArrayList<>();
    private LocalDate selected = LocalDate.now();

    private final ActivityResultLauncher<String> filePicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) importFile(uri);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        b = FragmentCalendarBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Context c = requireContext();
        adapter = new AgendaAdapter(e -> {
            if (e.item == null) return;
            if (e.kind == 0) {
                new MaterialAlertDialogBuilder(c)
                        .setTitle(e.title)
                        .setItems(new String[]{"Изменить", "Удалить"}, (d, which) -> {
                            if (which == 0) showEventEditor(e.item);
                            else Dialogs.confirmDelete(c, e.title, () -> Repo.delete(c, "events", e.item.id));
                        })
                        .show();
            } else {
                Dialogs.confirmDelete(c, e.title + " (удалится у обоих)",
                        () -> Repo.delete(c, "lessons", e.item.id));
            }
        });
        b.list.setLayoutManager(new LinearLayoutManager(c));
        b.list.setAdapter(adapter);

        dayAdapter = new DayAdapter(d -> {
            selected = d;
            month = YearMonth.from(d);
            refresh();
        });
        b.monthGrid.setLayoutManager(new GridLayoutManager(c, 7));
        b.monthGrid.setAdapter(dayAdapter);
        weekMode = c.getSharedPreferences("ours_ui", Context.MODE_PRIVATE).getBoolean("calendar_week", false);
        b.prevMonth.setOnClickListener(v -> step(-1));
        b.nextMonth.setOnClickListener(v -> step(1));
        b.viewToggle.setOnClickListener(v -> {
            weekMode = !weekMode;
            c.getSharedPreferences("ours_ui", Context.MODE_PRIVATE).edit().putBoolean("calendar_week", weekMode).apply();
            if (weekMode && !YearMonth.from(selected).equals(month)) {   // неделя берётся от выбранного дня
                selected = month.equals(YearMonth.now()) ? LocalDate.now() : month.atDay(1);
            }
            android.transition.TransitionManager.beginDelayedTransition((ViewGroup) b.getRoot());
            refresh();
        });
        View.OnClickListener chipClick = v -> refresh();
        b.chipEvents.setOnClickListener(chipClick);
        b.chipMine.setOnClickListener(chipClick);
        b.chipHers.setOnClickListener(chipClick);
        b.fab.setOnClickListener(v -> showEventEditor(null));
        b.importBtn.setOnClickListener(v -> showImportMenu());

        Context app = c.getApplicationContext();
        regEvents = Repo.col(app, "events").addSnapshotListener((snap, e) -> {
            if (snap == null || b == null) return;
            events.clear();
            events.addAll(Repo.items(snap));
            refresh();
        });
        regLessons = Repo.col(app, "lessons").addSnapshotListener((snap, e) -> {
            if (snap == null || b == null) return;
            lessons.clear();
            lessons.addAll(Repo.items(snap));
            refresh();
        });
    }

    private void refresh() {
        if (b == null) return;
        ZoneId z = ZoneId.systemDefault();
        long ds = selected.atStartOfDay(z).toInstant().toEpochMilli();
        long de = selected.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli();
        List<Entry> out = new ArrayList<>();

        if (b.chipEvents.isChecked()) {
            for (Item e : events) {
                if (e.start >= ds && e.start < de) out.add(entry(e, 0));
            }
        }
        String me = Repo.uid();
        for (Item l : lessons) {
            if (l.start < ds || l.start >= de) continue;
            String owner = l.owner.isEmpty() ? l.author : l.owner;
            boolean mine = me != null && me.equals(owner);
            if (mine && b.chipMine.isChecked()) out.add(entry(l, 1));
            else if (!mine && b.chipHers.isChecked()) out.add(entry(l, 2));
        }
        Collections.sort(out, (x, y) -> Long.compare(x.start, y.start));
        adapter.submit(out);
        b.empty.setVisibility(out.isEmpty() ? View.VISIBLE : View.GONE);

        if (weekMode) {
            b.monthTitle.setText(weekTitle());
            dayAdapter.setWeekData(selected, buildMarks());
        } else {
            String title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", new Locale("ru")));
            b.monthTitle.setText(title.substring(0, 1).toUpperCase() + title.substring(1));
            dayAdapter.setData(month, selected, buildMarks());
        }
        b.viewToggle.setText(weekMode ? "Развернуть ▾" : "Свернуть ▴");
    }
    /** Для каждой даты: есть ли событие / моя пара / пара партнёра (с учётом включённых фильтров). */
    private Map<LocalDate, boolean[]> buildMarks() {
        Map<LocalDate, boolean[]> m = new HashMap<>();
        ZoneId z = ZoneId.systemDefault();
        String me = Repo.uid();
        if (b.chipEvents.isChecked()) {
            for (Item e : events) mark(m, e.start, 0, z);
        }
        for (Item l : lessons) {
            String owner = l.owner.isEmpty() ? l.author : l.owner;
            boolean mine = me != null && me.equals(owner);
            if (mine && b.chipMine.isChecked()) mark(m, l.start, 1, z);
            else if (!mine && b.chipHers.isChecked()) mark(m, l.start, 2, z);
        }
        return m;
    }

    private void mark(Map<LocalDate, boolean[]> m, long ms, int kind, ZoneId z) {
        LocalDate d = Instant.ofEpochMilli(ms).atZone(z).toLocalDate();
        boolean[] a = m.get(d);
        if (a == null) {
            a = new boolean[3];
            m.put(d, a);
        }
        a[kind] = true;
    }

    private Entry entry(Item i, int kind) {
        Entry e = new Entry();
        e.start = i.start;
        e.end = i.end > i.start ? i.end : i.start + 3600000L;
        e.title = i.title;
        e.sub = i.note;
        e.kind = kind;
        e.item = i;
        return e;
    }

    /** Стрелки: в режиме месяца листают месяцы, в режиме недели — недели. */
    private void step(int dir) {
        if (weekMode) {
            selected = selected.plusWeeks(dir);
            month = YearMonth.from(selected);
        } else {
            month = month.plusMonths(dir);
        }
        refresh();
    }

    private String weekTitle() {
        LocalDate mon = selected.minusDays(selected.getDayOfWeek().getValue() - 1);
        DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM", new Locale("ru"));
        return mon.format(f) + " – " + mon.plusDays(6).format(f);
    }

    // ---------- событие ----------

    private void showEventEditor(Item it) {
        Context c = requireContext();
        TextInputLayout title = Ui.field(c, "Что планируем", false);
        TextInputLayout note = Ui.field(c, "Описание / место", true);

        Calendar start = Calendar.getInstance();
        Calendar end = Calendar.getInstance();
        if (it != null) {
            Ui.set(title, it.title);
            Ui.set(note, it.note);
            start.setTimeInMillis(it.start);
            end.setTimeInMillis(it.end > it.start ? it.end : it.start + 3600000L);
        } else {
            start.set(selected.getYear(), selected.getMonthValue() - 1, selected.getDayOfMonth(), 18, 0, 0);
            start.set(Calendar.MILLISECOND, 0);
            end.setTimeInMillis(start.getTimeInMillis() + 3600000L);
        }

        SimpleDateFormat df = new SimpleDateFormat("d MMMM yyyy", Locale.getDefault());
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm", Locale.getDefault());
        MaterialButton dateBtn = outlined(c);
        MaterialButton startBtn = outlined(c);
        MaterialButton endBtn = outlined(c);
        Runnable[] upd = new Runnable[1];
        upd[0] = () -> {
            dateBtn.setText("Дата: " + df.format(start.getTime()));
            startBtn.setText("Начало: " + tf.format(start.getTime()));
            endBtn.setText("Конец: " + tf.format(end.getTime()));
        };
        upd[0].run();

        dateBtn.setOnClickListener(v -> new DatePickerDialog(c, (dp, y, m, d) -> {
            start.set(y, m, d);
            end.set(y, m, d);
            upd[0].run();
        }, start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH)).show());
        startBtn.setOnClickListener(v -> new TimePickerDialog(c, (tp, h, mi) -> {
            start.set(Calendar.HOUR_OF_DAY, h);
            start.set(Calendar.MINUTE, mi);
            if (end.getTimeInMillis() <= start.getTimeInMillis()) end.setTimeInMillis(start.getTimeInMillis() + 3600000L);
            upd[0].run();
        }, start.get(Calendar.HOUR_OF_DAY), start.get(Calendar.MINUTE), true).show());
        endBtn.setOnClickListener(v -> new TimePickerDialog(c, (tp, h, mi) -> {
            end.set(Calendar.HOUR_OF_DAY, h);
            end.set(Calendar.MINUTE, mi);
            upd[0].run();
        }, end.get(Calendar.HOUR_OF_DAY), end.get(Calendar.MINUTE), true).show());
        final int[] REM_MIN = {-1, 0, 5, 10, 15, 30, 60, 120, 1440};
        final String[] REM_TXT = {"Без напоминания", "В момент события", "За 5 минут", "За 10 минут",
                "За 15 минут", "За 30 минут", "За 1 час", "За 2 часа", "За 1 день"};
        final int[] remind = {it != null ? it.remind : 30};     // для нового по умолчанию «за 30 минут»
        MaterialButton remBtn = outlined(c);
        Runnable updRem = () -> {
            String label = "по умолчанию календаря";
            for (int i = 0; i < REM_MIN.length; i++) if (REM_MIN[i] == remind[0]) label = REM_TXT[i].toLowerCase(Locale.getDefault());
            remBtn.setText("Напоминание: " + label);
        };
        updRem.run();
        remBtn.setOnClickListener(v -> {
            int cur = 0;
            for (int i = 0; i < REM_MIN.length; i++) if (REM_MIN[i] == remind[0]) cur = i;
            new MaterialAlertDialogBuilder(c)
                    .setTitle("Напоминание")
                    .setSingleChoiceItems(REM_TXT, cur, (dd, which) -> {
                        remind[0] = REM_MIN[which];
                        updRem.run();
                        dd.dismiss();
                    })
                    .show();
        });

        new MaterialAlertDialogBuilder(c)
                .setTitle(it == null ? "Новое событие" : "Изменить событие")
                .setView(Ui.form(c, title, note, dateBtn, startBtn, endBtn, remBtn))
                .setPositiveButton("Сохранить", (d, w) -> {
                    String t = Ui.val(title);
                    if (t.isEmpty()) t = "Событие";
                    long s = start.getTimeInMillis();
                    long e = end.getTimeInMillis();
                    if (e <= s) e = s + 3600000L;
                    Map<String, Object> m = new HashMap<>();
                    m.put("title", t);
                    m.put("note", Ui.val(note));
                    m.put("start", s);
                    m.put("end", e);
                    m.put("remind", remind[0]);
                    Repo.save(c, "events", it == null ? null : it.id, m);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private MaterialButton outlined(Context c) {
        return new MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
    }

    // ---------- импорт расписания ----------

    private void showImportMenu() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Чьё расписание импортируем?")
                .setItems(new String[]{Profiles.myName(), Profiles.partnerName()}, (d, which) -> {
                    importForPartner = which == 1;
                    showSourceMenu();
                })
                .show();
    }

    private void showSourceMenu() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(importForPartner ? "Расписание " + Profiles.partnerName() : Profiles.myName() + " расписание")
                .setItems(new String[]{"Из my.itmo.ru (логин и пароль ITMO ID)", "Из файла (.ics или .csv)",
                                "Сбросить запомненный формат CSV"},
                        (d, which) -> {
                            if (which == 0) itmoDialog();
                            else if (which == 1) filePicker.launch("*/*");
                            else {
                                CsvImport.clearSaved(requireContext());
                                Ui.toast(requireContext(), "Формат CSV сброшен");
                            }
                        })
                .show();
    }

    private void itmoDialog() {
        Context c = requireContext();
        TextInputLayout login = Ui.field(c, "Логин ITMO ID", false);
        TextInputLayout pass = Ui.field(c, "Пароль", false);
        if (pass.getEditText() != null) {
            pass.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
        new MaterialAlertDialogBuilder(c)
                .setTitle("my.itmo.ru")
                .setMessage("Логин и пароль нигде не сохраняются и используются только для входа. "
                        + "В общую базу попадает только расписание.")
                .setView(Ui.form(c, login, pass))
                .setPositiveButton("Импортировать", (d, w) -> {
                    String l = Ui.val(login), p = pass.getEditText() == null ? "" : pass.getEditText().getText().toString();
                    if (l.isEmpty() || p.isEmpty()) {
                        Ui.toast(c, "Введи логин и пароль");
                        return;
                    }
                    runImport(() -> ItmoImporter.fetch(l, p));
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void importFile(Uri uri) {
        Context app = requireContext().getApplicationContext();
        App.IO.execute(() -> {
            String text;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                text = read(in);
            } catch (Exception e) {
                if (getActivity() != null) getActivity().runOnUiThread(() ->
                        Ui.toast(app, "Не удалось прочитать файл"));
                return;
            }
            final String content = text;
            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (b == null) return;
                if (content.contains("BEGIN:VEVENT")) {
                    runImport(() -> IcsParser.parse(content));
                    return;
                }
                try {
                    CsvImport.Table t = CsvImport.read(content);
                    CsvImport.Mapping saved = CsvImport.loadSaved(requireContext(), t);
                    if (saved != null) runImport(() -> CsvImport.parse(t, saved));   // формат уже запомнен
                    else showCsvMapping(t);
                } catch (Exception e) {
                    Ui.toast(app, "Не удалось прочитать CSV: " + e.getMessage());
                }
            });
        });
    }

    /** Окно «какой столбец что значит». */
    private void showCsvMapping(CsvImport.Table t) {
        Context c = requireContext();
        String[] cols = new String[t.headers.length + 1];
        cols[0] = "— нет —";
        System.arraycopy(t.headers, 0, cols, 1, t.headers.length);
        CsvImport.Mapping g = CsvImport.guess(t.headers);
        String[] labels = {"Дата *", "Начало *", "Конец", "Предмет *", "Аудитория", "Преподаватель"};
        int[] init = {g.date, g.start, g.end, g.title, g.room, g.teacher};

        List<View> views = new ArrayList<>();
        TextView sample = new TextView(c);
        sample.setAlpha(0.7f);
        sample.setTextSize(12);
        sample.setText("Пример строки: " + String.join(" | ", t.rows.get(0)));
        views.add(sample);

        Spinner[] sp = new Spinner[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView tv = new TextView(c);
            tv.setText(labels[i]);
            sp[i] = new Spinner(c);
            sp[i].setAdapter(new ArrayAdapter<>(c, android.R.layout.simple_spinner_dropdown_item, cols));
            sp[i].setSelection(init[i] + 1);
            views.add(tv);
            views.add(sp[i]);
        }
        CheckBox remember = new CheckBox(c);
        remember.setText("Запомнить для файлов с такими же столбцами");
        remember.setChecked(true);
        views.add(remember);

        ScrollView sv = new ScrollView(c);
        sv.addView(Ui.form(c, views.toArray(new View[0])));

        new MaterialAlertDialogBuilder(c)
                .setTitle("Формат CSV")
                .setView(sv)
                .setPositiveButton("Импортировать", (d, w) -> {
                    CsvImport.Mapping m = new CsvImport.Mapping();
                    m.date = sp[0].getSelectedItemPosition() - 1;
                    m.start = sp[1].getSelectedItemPosition() - 1;
                    m.end = sp[2].getSelectedItemPosition() - 1;
                    m.title = sp[3].getSelectedItemPosition() - 1;
                    m.room = sp[4].getSelectedItemPosition() - 1;
                    m.teacher = sp[5].getSelectedItemPosition() - 1;
                    if (m.date < 0 || m.start < 0 || m.title < 0) {
                        Ui.toast(c, "Нужно указать дату, начало и предмет");
                        showCsvMapping(t);
                        return;
                    }
                    if (remember.isChecked()) CsvImport.save(c, t, m);
                    runImport(() -> CsvImport.parse(t, m));
                })
                .setNegativeButton("Отмена", null)
                .show();
    }
    private static String read(InputStream in) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line).append('\n');
        return sb.toString();
    }

    /** Получает занятия (в фоне), заменяет ими моё расписание в общей базе. */
    private void runImport(Callable<List<Lesson>> job) {
        Context app = requireContext().getApplicationContext();
        boolean forPartner = importForPartner;
        Ui.toast(app, "Импортирую расписание…");
        App.IO.execute(() -> {
            String msg;
            try {
                String owner = forPartner ? ScheduleStore.partnerUid(app) : Repo.uid();
                if (owner == null) {
                    msg = "Партнёр ещё не подключился к паре";
                } else {
                    List<Lesson> list = job.call();
                    if (list.isEmpty()) {
                        msg = "Занятий не найдено — расписание не изменено";
                    } else {
                        ScheduleStore.replaceFor(app, owner, list);
                        msg = "Импортировано занятий: " + list.size();
                    }
                }
            } catch (Exception e) {
                msg = "Ошибка импорта: " + e.getMessage();
            }
            String m = msg;
            if (getActivity() != null) getActivity().runOnUiThread(() -> Ui.toast(app, m));
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (regEvents != null) regEvents.remove();
        if (regLessons != null) regLessons.remove();
        regEvents = null;
        regLessons = null;
        b = null;
    }
}
