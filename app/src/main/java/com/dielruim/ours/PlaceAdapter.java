package com.dielruim.ours;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.dielruim.ours.databinding.ItemPlaceBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Карточки мест. Здесь же эмодзи и цвет аватара. */
public class PlaceAdapter extends RecyclerView.Adapter<PlaceAdapter.VH> {
    public interface Listener {
        void onClick(Item i);
        void onLongClick(Item i);
    }

    private static final int[] COLORS = {
            0xFFFFE0B2, 0xFFF8BBD0, 0xFFC8E6C9, 0xFFBBDEFB,
            0xFFE1BEE7, 0xFFFFF9C4, 0xFFB2EBF2, 0xFFD7CCC8
    };

    // ключевое слово → эмодзи. Порядок важен: сверху более точные слова.
    private static final String[][] EMOJI = {
            {"бургер", "🍔"}, {"пицц", "🍕"}, {"суши", "🍣"}, {"ролл", "🍣"}, {"япон", "🍣"},
            {"кофе", "☕"}, {"кофейн", "☕"}, {"кафе", "☕"},
            {"завтрак", "🥞"}, {"бранч", "🥞"},
            {"десерт", "🍰"}, {"кондитер", "🍰"}, {"торт", "🍰"}, {"морожен", "🍦"},
            {"пив", "🍺"}, {"паб", "🍺"}, {"коктейл", "🍸"}, {"бар", "🍸"},
            {"ресторан", "🍽️"},
            {"парк", "🌳"}, {"сквер", "🌳"}, {"прогул", "🌳"},
            {"кино", "🎬"}, {"музей", "🖼️"}, {"выстав", "🖼️"},
            {"боулинг", "🎳"}, {"квест", "🧩"}, {"игр", "🎮"}
    };

    public static String emoji(Item it) {
        String s = (it.title + " " + String.join(" ", it.tags)).toLowerCase(Locale.getDefault());
        for (String[] e : EMOJI) if (s.contains(e[0])) return e[1];
        return "📍";
    }

    public static int color(Item it) {
        return COLORS[Math.abs(it.title.hashCode()) % COLORS.length];
    }

    /** Круглый цветной аватар с эмодзи. */
    public static void bindAvatar(TextView v, Item it) {
        v.setText(emoji(it));
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color(it));
        v.setBackground(g);
    }

    private final List<Item> items = new ArrayList<>();
    private final Listener listener;

    public PlaceAdapter(Listener l) { this.listener = l; }

    public void submit(List<Item> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
        return new VH(ItemPlaceBinding.inflate(LayoutInflater.from(p.getContext()), p, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Item it = items.get(pos);
        ItemPlaceBinding b = h.b;
        b.title.setText(it.title);
        bindAvatar(b.avatar, it);

        if (it.tags.isEmpty()) {
            b.tags.setVisibility(View.GONE);
        } else {
            List<String> hashed = new ArrayList<>();
            for (String t : it.tags) hashed.add("#" + t);
            b.tags.setText(Ui.join(hashed, " "));
            b.tags.setVisibility(View.VISIBLE);
        }
        b.note.setText(it.note);
        b.note.setVisibility(it.note.isEmpty() ? View.GONE : View.VISIBLE);

        b.badge.setVisibility(it.done ? View.VISIBLE : View.GONE);
        b.badge.setText(it.rating > 0 ? "✓ были  ★ " + it.rating : "✓ были");
        b.content.setAlpha(it.done ? 0.6f : 1f);

        b.getRoot().setOnClickListener(v -> listener.onClick(it));
        b.getRoot().setOnLongClickListener(v -> {
            listener.onLongClick(it);
            return true;
        });
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final ItemPlaceBinding b;

        VH(ItemPlaceBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}