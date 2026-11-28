package com.mzy.osschat;

public class Msg {
    public String role;
    public String content;
    public String reasoning;
    public boolean streaming;
    public boolean reasoningExpanded = false;

    /** 生图消息：图片 URL 会写入历史；Bitmap 只用于当前界面缓存。 */
    public String imageUrl;
    public transient android.graphics.Bitmap imageBitmap;

    // 只用于一次请求内的免费通道轮询，不写入数据库/界面。
    transient java.util.List<ChatActivity.ModelEntry> freeFallbacks;
    transient int freeFallbackIndex;

    public Msg(String role, String content) {
        this.role = role;
        this.content = content == null ? "" : content;
        this.reasoning = "";
    }
}
