package com.custom.clipkeyboard;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ClipboardAdapter extends RecyclerView.Adapter<ClipboardAdapter.ViewHolder> {

    public interface OnClipActionListener {
        void onPaste(ClipboardItem item);
        void onLongPaste(ClipboardItem item);
        void onPin(ClipboardItem item);
        void onDelete(ClipboardItem item);
    }

    private final List<ClipboardItem> items = new ArrayList<>();
    private final OnClipActionListener listener;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.US);

    public ClipboardAdapter(OnClipActionListener listener) {
        this.listener = listener;
    }

    public void setItems(List<ClipboardItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_clipboard, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ClipboardItem item = items.get(position);
        String numStr = ClipboardDbHelper.toPersianDigits(String.valueOf(item.copyNumber));
        holder.tvNumber.setText("کپی " + numStr);
        holder.tvText.setText(item.content);
        holder.tvTime.setText(ClipboardDbHelper.toPersianDigits(timeFormat.format(new Date(item.createdAt))));

        if (item.pinned) {
            holder.cardRoot.setBackgroundResource(R.drawable.bg_clipboard_card_pinned);
            holder.btnPin.setColorFilter(Color.parseColor("#C95959"));
        } else {
            holder.cardRoot.setBackgroundResource(R.drawable.bg_clipboard_card);
            holder.btnPin.setColorFilter(Color.parseColor("#9C8281"));
        }

        holder.cardRoot.setOnClickListener(v -> listener.onPaste(item));
        holder.cardRoot.setOnLongClickListener(v -> {
            listener.onLongPaste(item);
            return true;
        });
        holder.btnPin.setOnClickListener(v -> listener.onPin(item));
        holder.btnDelete.setOnClickListener(v -> listener.onDelete(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final LinearLayout cardRoot;
        final TextView tvNumber;
        final TextView tvText;
        final TextView tvTime;
        final ImageButton btnPin;
        final ImageButton btnDelete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            cardRoot = itemView.findViewById(R.id.card_root);
            tvNumber = itemView.findViewById(R.id.tv_copy_number);
            tvText = itemView.findViewById(R.id.tv_clip_text);
            tvTime = itemView.findViewById(R.id.tv_clip_time);
            btnPin = itemView.findViewById(R.id.btn_item_pin);
            btnDelete = itemView.findViewById(R.id.btn_item_delete);
        }
    }
}
