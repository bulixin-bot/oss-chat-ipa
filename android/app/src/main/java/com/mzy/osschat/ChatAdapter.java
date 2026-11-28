package com.mzy.osschat;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
    private final List<Msg> data = new ArrayList<>();
    private Runnable onImageLoaded;
    private OnMessageActionListener actionListener;

    public interface OnMessageActionListener {
        void onRegenerate(int position);
        void onSpeak(String text);
    }

    public void setOnMessageActionListener(OnMessageActionListener listener) {
        this.actionListener = listener;
    }

    public void setOnImageLoaded(Runnable listener) {
        this.onImageLoaded = listener;
    }

    public List<Msg> data() {
        return data;
    }

    public void notifyLastChanged() {
        if (data.size() > 0) notifyItemChanged(data.size() - 1);
    }

    @Override public int getItemViewType(int position) {
        return "user".equals(data.get(position).role) ? 0 : 1;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = viewType == 0 ? R.layout.item_msg_user : R.layout.item_msg_ai;
        View v = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        return new VH(v, viewType);
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position) {
        Msg m = data.get(position);
        boolean glass = Prefs.glassEnabled(h.itemView.getContext());
        if (h.type == 0) {
            h.user.setBackgroundResource(glass ? R.drawable.bg_glass_user_bubble : R.drawable.bg_user_bubble);
            h.user.setText(cleanMarkdown(m.content));
            return;
        }
        String reasoning = m.reasoning == null ? "" : m.reasoning.trim();
        if (reasoning.isEmpty()) {
            h.reasonBox.setVisibility(View.GONE);
        } else {
            h.reasonBox.setVisibility(View.VISIBLE);
            h.reasonBox.setBackgroundResource(glass ? R.drawable.bg_glass_reason : R.drawable.bg_reason);
            if (m.reasoningExpanded) {
                h.reasonHeader.setText(R.string.ui_thinking_collapse);
            } else if (m.streaming) {
                h.reasonHeader.setText(R.string.ui_thinking);
            } else {
                h.reasonHeader.setText(h.itemView.getContext().getString(R.string.ui_thinking_chars, reasoning.length()));
            }
            h.reasoning.setText(cleanMarkdown(reasoning));
            h.reasoning.setVisibility(m.reasoningExpanded ? View.VISIBLE : View.GONE);
            h.reasonBox.setOnClickListener(v -> {
                int positionNow = h.getBindingAdapterPosition();
                if (positionNow == RecyclerView.NO_POSITION || positionNow >= data.size()) return;
                Msg item = data.get(positionNow);
                item.reasoningExpanded = !item.reasoningExpanded;
                notifyItemChanged(positionNow);
            });
        }
        boolean typing = m.streaming && (m.content == null || m.content.isEmpty());
        h.typingRow.setVisibility(typing ? View.VISIBLE : View.GONE);
        h.typingDots.setActive(typing);
        if (typing) {
            h.ai.setVisibility(View.GONE);
        } else {
            h.ai.setVisibility(View.VISIBLE);
            h.ai.setText(m.content == null || m.content.isEmpty()
                    ? h.itemView.getContext().getString(R.string.ui_empty)
                    : cleanMarkdown(m.content));
        }
        boolean showActions = !typing && !m.streaming
                && m.content != null && !m.content.trim().isEmpty();
        h.actions.setVisibility(showActions ? View.VISIBLE : View.GONE);
        boolean latest = position == data.size() - 1;
        h.regenerate.setVisibility(latest ? View.VISIBLE : View.GONE);
        if (showActions) {
            h.copy.setOnClickListener(v -> {
                String text = m.content == null ? "" : m.content;
                ClipboardManager cm = (ClipboardManager) v.getContext()
                        .getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("OSS Chat", text));
                    Toast.makeText(v.getContext(), R.string.ui_copied, Toast.LENGTH_SHORT).show();
                }
            });
            h.regenerate.setOnClickListener(v -> {
                int positionNow = h.getBindingAdapterPosition();
                if (positionNow != RecyclerView.NO_POSITION && actionListener != null) {
                    actionListener.onRegenerate(positionNow);
                }
            });
            h.speak.setOnClickListener(v -> {
                String text = m.content == null ? "" : m.content;
                if (!text.trim().isEmpty() && actionListener != null) {
                    actionListener.onSpeak(text);
                }
            });
        }

        String imageUrl = m.imageUrl == null ? "" : m.imageUrl.trim();
        if (imageUrl.isEmpty()) {
            h.image.setTag(null);
            h.image.setOnClickListener(null);
            h.image.setImageDrawable(null);
            h.image.setVisibility(View.GONE);
        } else {
            h.image.setVisibility(View.VISIBLE);
            h.image.setOnClickListener(v -> {
                if (v.getContext() instanceof android.app.Activity) {
                    ImagePreviewDialog.show((android.app.Activity) v.getContext(), m);
                }
            });
            if (m.imageBitmap != null) {
                h.image.setImageBitmap(m.imageBitmap);
            } else {
                ImageLoader.load(imageUrl, h.image, success -> {
                    if (success && onImageLoaded != null) onImageLoaded.run();
                });
            }
        }
    }

    private String cleanMarkdown(String text) {
        if (text == null) return "";
        return text.replace("**", "").replace("__", "");
    }

    @Override public int getItemCount() {
        return data.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        int type;
        TextView user;
        TextView ai;
        ImageView image;
        LinearLayout reasonBox;
        LinearLayout typingRow;
        TextView reasonHeader;
        TextView reasoning;
        TypingDotsView typingDots;
        LinearLayout actions;
        ImageButton copy;
        ImageButton regenerate;
        ImageButton speak;

        VH(View v, int type) {
            super(v);
            this.type = type;
            if (type == 0) {
                user = v.findViewById(R.id.tvUser);
            } else {
                ai = v.findViewById(R.id.tvAi);
                image = v.findViewById(R.id.ivAiImage);
                reasonBox = v.findViewById(R.id.reasonBox);
                typingRow = v.findViewById(R.id.typingRow);
                typingDots = v.findViewById(R.id.typingDots);
                reasonHeader = v.findViewById(R.id.tvReasoningHeader);
                reasoning = v.findViewById(R.id.tvReasoning);
                actions = v.findViewById(R.id.aiActions);
                copy = v.findViewById(R.id.btnCopy);
                regenerate = v.findViewById(R.id.btnRegenerate);
                speak = v.findViewById(R.id.btnSpeak);
            }
        }
    }
}
