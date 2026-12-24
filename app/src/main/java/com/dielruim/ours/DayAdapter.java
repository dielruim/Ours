package com.dielruim.ours;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.dielruim.ours.databinding.ItemDayBinding;
import com.google.android.material.color.MaterialColors;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DayAdapter extends RecyclerView.Adapter<DayAdapter.VH> {
    public interface Listener { void onDay(LocalDate d); }

    /** Цвета точек: событие, моя пара, пара партнёра (как полоски в списке дня). */
    private static final int[] DOT_COLORS = {0xFFE91E63, 0xFF3F51B5, 0xFF009688};

    private final List<LocalDate> days = new ArrayList<>();
    private Map<LocalDate, boolean[]> marks = new HashMap<>();
    private LocalDate selected = LocalDate.now();
    private final Listener listener;

    public DayAdapter(Listener l) { this.listener = l; }

    /** Режим «месяц». */
    public void setData(YearMonth month, LocalDate selected, Map<LocalDate, boolean[]> marks) {
        days.clear();
        int offset = month.atDay(1).getDayOfWeek().getValue() - 1; // понедельник = 0
        for (int i = 0; i < offset; i++) days.add(null);
        for (int d = 1; d <= month.lengthOfMonth(); d++) days.add(month.atDay(d));
        this.selected = selected;
        this.marks = marks;
        notifyDataSetChanged();
    }

    /** Режим «неделя»: одна строка — неделя (пн–вс), в которую попадает выбранный день. */
    public void setWeekData(LocalDate selected, Map<LocalDate, boolean[]> marks) {
        days.clear();
        LocalDate monday = selected.minusDays(selected.getDayOfWeek().getValue() - 1);
        for (int i = 0; i < 7; i++) days.add(monday.plusDays(i));
        this.selected = selected;
        this.marks = marks;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
        return new VH(ItemDayBinding.inflate(LayoutInflater.from(p.getContext()), p, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        ItemDayBinding b = h.b;
        Context c = b.getRoot().getContext();
        LocalDate d = days.get(pos);
        b.dots.removeAllViews();

        if (d == null) {
            b.day.setText("");
            b.day.setBackground(null);
            b.getRoot().setOnClickListener(null);
            b.getRoot().setClickable(false);
            return;
        }

        b.day.setText(String.valueOf(d.getDayOfMonth()));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        if (d.equals(selected)) {
            bg.setColor(0xFFE91E63);
            b.day.setTextColor(0xFFFFFFFF);
        } else {
            bg.setColor(0x00000000);
            if (d.equals(LocalDate.now())) bg.setStroke(Ui.dp(c, 2), 0xFFE91E63);
            b.day.setTextColor(MaterialColors.getColor(b.day, com.google.android.material.R.attr.colorOnSurface));
        }
        b.day.setBackground(bg);

        boolean[] m = marks.get(d);
        if (m != null) {
            for (int k = 0; k < 3; k++) {
                if (!m[k]) continue;
                View dot = new View(c);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(DOT_COLORS[k]);
                dot.setBackground(g);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 6), Ui.dp(c, 6));
                lp.setMargins(Ui.dp(c, 1), 0, Ui.dp(c, 1), 0);
                b.dots.addView(dot, lp);
            }
        }
        b.getRoot().setOnClickListener(v -> listener.onDay(d));
    }

    @Override
    public int getItemCount() { return days.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final ItemDayBinding b;

        VH(ItemDayBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
