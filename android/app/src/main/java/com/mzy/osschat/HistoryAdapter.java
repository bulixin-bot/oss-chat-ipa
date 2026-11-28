package com.mzy.osschat;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.VH> {
    public interface Listener {
        void onClick(ChatHistoryStore.Conversation conversation);
        void onLongClick(ChatHistoryStore.Conversation conversation);
    }

    private static class Item {
        final String header;
        final ChatHistoryStore.Conversation conversation;

        Item(String header, ChatHistoryStore.Conversation conversation) {
            this.header = header;
            this.conversation = conversation;
        }
    }

    private final List<Item> items = new ArrayList<>();
    private final Context context;
    private final Listener listener;
    private String currentId = "";

    public HistoryAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setCurrentId(String id) {
        currentId = id == null ? "" : id;
        notifyDataSetChanged();
    }

    public void setConversations(List<ChatHistoryStore.Conversation> conversations) {
        items.clear();
        long today = startOfToday();
        Map<String, List<ChatHistoryStore.Conversation>> groups = new LinkedHashMap<>();
        for (ChatHistoryStore.Conversation c : conversations) {
            String label;
            if (c.updatedAt >= today) label = context.getString(R.string.ui_today);
            else if (c.updatedAt >= today - 6L * 24 * 60 * 60 * 1000) label = context.getString(R.string.ui_last_7_days);
            else if (c.updatedAt >= today - 29L * 24 * 60 * 60 * 1000) label = context.getString(R.string.ui_last_30_days);
            else label = context.getString(R.string.ui_earlier);
            List<ChatHistoryStore.Conversation> group = groups.get(label);
            if (group == null) {
                group = new ArrayList<>();
                groups.put(label, group);
            }
            group.add(c);
        }
        for (Map.Entry<String, List<ChatHistoryStore.Conversation>> entry : groups.entrySet()) {
            items.add(new Item(entry.getKey(), null));
            for (ChatHistoryStore.Conversation c : entry.getValue()) {
                items.add(new Item(null, c));
            }
        }
        notifyDataSetChanged();
    }

    private long startOfToday() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Override public int getItemCount() {
        return items.size();
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        TextView tv = new TextView(parent.getContext());
        tv.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return new VH(tv);
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position) {
        Item item = items.get(position);
        int padH = dp(h.itemView, 20);
        if (item.header != null) {
            h.text.setText(item.header);
            h.text.setTextSize(12);
            h.text.setTextColor(Color.parseColor("#737780"));
            h.text.setPadding(padH, dp(h.itemView, 18), padH, dp(h.itemView, 8));
            h.text.setBackground(null);
            h.text.setClickable(false);
            h.text.setOnClickListener(null);
            h.text.setOnLongClickListener(null);
        } else {
            ChatHistoryStore.Conversation c = item.conversation;
            h.text.setText(c.title);
            h.text.setTextSize(16);
            h.text.setTextColor(c.id.equals(currentId)
                    ? Color.parseColor("#7B93FF") : Color.parseColor("#E8E8EA"));
            h.text.setSingleLine(true);
            h.text.setEllipsize(TextUtils.TruncateAt.END);
            h.text.setPadding(padH, dp(h.itemView, 15), padH, dp(h.itemView, 15));
            h.text.setBackgroundResource(R.drawable.bg_history_row);
            h.text.setOnClickListener(v -> listener.onClick(c));
            h.text.setOnLongClickListener(v -> {
                listener.onLongClick(c);
                return true;
            });
        }
    }

    private int dp(android.view.View v, int value) {
        return (int) (value * v.getResources().getDisplayMetrics().density);
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView text;

        VH(TextView tv) {
            super(tv);
            text = tv;
        }
    }
}
