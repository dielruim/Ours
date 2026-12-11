package com.dielruim.ours;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.dielruim.ours.databinding.ItemAgendaBinding;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AgendaAdapter extends RecyclerView.Adapter<AgendaAdapter.VH> {
    public interface Listener { void onClick(Entry e); }

    private final List<Entry> items = new ArrayList<>();
    private final Listener listener;
    private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.getDefault());

    public AgendaAdapter(Listener l) { this.listener = l; }

    public void submit(List<Entry> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
        return new VH(ItemAgendaBinding.inflate(LayoutInflater.from(p.getContext()), p, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Entry e = items.get(pos);
        ItemAgendaBinding b = h.b;
        b.time.setText(fmt.format(new Date(e.start)) + "–" + fmt.format(new Date(e.end)));
        b.title.setText(e.title);
        String prefix = e.kind == 1 ? Profiles.myName() : e.kind == 2 ? Profiles.partnerName() : "";
        String sub = e.sub == null ? "" : e.sub;
        if (!prefix.isEmpty()) sub = sub.isEmpty() ? prefix : prefix + " · " + sub;
        b.subtitle.setText(sub);
        b.subtitle.setVisibility(sub.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        int color = e.kind == 0 ? 0xFFE91E63 : e.kind == 1 ? 0xFF3F51B5 : 0xFF009688;
        b.bar.setBackgroundColor(color);
        b.getRoot().setOnClickListener(v -> listener.onClick(e));
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final ItemAgendaBinding b;

        VH(ItemAgendaBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
