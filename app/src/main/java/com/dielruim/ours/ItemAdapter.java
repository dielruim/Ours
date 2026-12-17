package com.dielruim.ours;

import android.graphics.Paint;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.dielruim.ours.databinding.ItemRowBinding;

import java.util.ArrayList;
import java.util.List;

public class ItemAdapter extends RecyclerView.Adapter<ItemAdapter.VH> {
    public interface Listener {
        void onClick(Item i);
        void onLongClick(Item i);
        void onCheck(Item i, boolean checked);
    }

    private final List<Item> items = new ArrayList<>();
    private final Listener listener;
    private boolean checkable;
    private final boolean showImages;

    public ItemAdapter(Listener l, boolean checkable, boolean showImages) {
        this.listener = l;
        this.checkable = checkable;
        this.showImages = showImages;
    }

    public void setCheckable(boolean c) { this.checkable = c; }

    public void submit(List<Item> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
        return new VH(ItemRowBinding.inflate(LayoutInflater.from(p.getContext()), p, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Item it = items.get(pos);
        ItemRowBinding b = h.b;
        b.title.setText(it.title);
        if (checkable && it.done) b.title.setPaintFlags(b.title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        else b.title.setPaintFlags(b.title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        b.getRoot().setAlpha(checkable && it.done ? 0.55f : 1f);

        // цена и желанность — отдельной строкой
        String price = WishUtil.format(it);
        b.priceText.setText(price);
        b.priceText.setVisibility(price.isEmpty() ? View.GONE : View.VISIBLE);
        b.hearts.setText(WishUtil.hearts(it.want));
        b.hearts.setVisibility(it.want > 0 ? View.VISIBLE : View.GONE);
        b.metaRow.setVisibility(price.isEmpty() && it.want <= 0 ? View.GONE : View.VISIBLE);

        List<String> parts = new ArrayList<>();
        if (!it.tags.isEmpty()) {
            List<String> hashed = new ArrayList<>();
            for (String t : it.tags) hashed.add("#" + t);
            parts.add(Ui.join(hashed, " "));
        }
        if (!it.note.isEmpty()) parts.add(it.note);
        String sub = Ui.join(parts, " · ");
        b.subtitle.setText(sub);
        b.subtitle.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);

        boolean hasImg = showImages && (!it.photoB64.isEmpty() || !it.imageUrl.isEmpty());
        if (hasImg) {
            b.thumb.setVisibility(View.VISIBLE);
            if (!it.photoB64.isEmpty()) {
                Glide.with(b.thumb).load(Base64.decode(it.photoB64, Base64.NO_WRAP)).centerCrop().into(b.thumb);
            } else {
                Glide.with(b.thumb).load(it.imageUrl).centerCrop().into(b.thumb);
            }
        } else {
            Glide.with(b.thumb).clear(b.thumb);
            b.thumb.setVisibility(View.GONE);
        }

        b.check.setOnCheckedChangeListener(null);
        b.check.setVisibility(checkable ? View.VISIBLE : View.GONE);
        b.check.setChecked(it.done);
        b.check.setOnCheckedChangeListener((v, c) -> listener.onCheck(it, c));

        b.getRoot().setOnClickListener(v -> listener.onClick(it));
        b.getRoot().setOnLongClickListener(v -> {
            listener.onLongClick(it);
            return true;
        });
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final ItemRowBinding b;

        VH(ItemRowBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
