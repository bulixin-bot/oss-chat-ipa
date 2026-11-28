package com.mzy.osschat;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ChatHistoryStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "oss_chat_history.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE = "conversations";

    public static class Conversation {
        public String id;
        public String title;
        public long createdAt;
        public long updatedAt;

        public Conversation(String id, String title, long createdAt, long updatedAt) {
            this.id = id;
            this.title = title;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
        }
    }

    public ChatHistoryStore(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE + " ("
                + "id TEXT PRIMARY KEY,"
                + "title TEXT NOT NULL,"
                + "created_at INTEGER NOT NULL,"
                + "updated_at INTEGER NOT NULL,"
                + "messages_json TEXT NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    public String createConversation(String title) {
        String id = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("id", id);
        v.put("title", title == null || title.trim().isEmpty() ? "新对话" : title.trim());
        v.put("created_at", now);
        v.put("updated_at", now);
        v.put("messages_json", "[]");
        getWritableDatabase().insert(TABLE, null, v);
        return id;
    }

    public void saveConversation(String id, String title, String messagesJson) {
        if (id == null || id.isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("title", title == null || title.trim().isEmpty() ? "新对话" : title.trim());
        v.put("updated_at", System.currentTimeMillis());
        v.put("messages_json", messagesJson == null ? "[]" : messagesJson);
        getWritableDatabase().update(TABLE, v, "id = ?", new String[]{id});
    }

    /** 导入一条 DeepSeek 会话；标题和消息完全相同则跳过，返回是否写入。 */
    public boolean importConversation(String title, String messagesJson, long createdAt, long updatedAt) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) t = "DeepSeek 对话";
        if (t.length() > 80) t = t.substring(0, 79);
        String m = messagesJson == null ? "[]" : messagesJson;
        Cursor c = getReadableDatabase().query(TABLE,
                new String[]{"id"}, "title = ? AND messages_json = ?",
                new String[]{t, m}, null, null, null, "1");
        try {
            if (c.moveToFirst()) return false;
        } finally {
            c.close();
        }
        if (createdAt <= 0) createdAt = System.currentTimeMillis();
        if (updatedAt <= 0 || updatedAt < createdAt) updatedAt = createdAt;
        ContentValues v = new ContentValues();
        v.put("id", UUID.randomUUID().toString());
        v.put("title", t);
        v.put("created_at", createdAt);
        v.put("updated_at", updatedAt);
        v.put("messages_json", m);
        return getWritableDatabase().insert(TABLE, null, v) != -1;
    }

    public List<Conversation> list(String query) {
        List<Conversation> rows = new ArrayList<>();
        String q = query == null ? "" : query.trim();
        String where = null;
        String[] args = null;
        if (!q.isEmpty()) {
            where = "title LIKE ? OR messages_json LIKE ?";
            String like = "%" + q + "%";
            args = new String[]{like, like};
        }
        Cursor c = getReadableDatabase().query(TABLE,
                new String[]{"id", "title", "created_at", "updated_at"},
                where, args, null, null, "updated_at DESC");
        try {
            while (c.moveToNext()) {
                rows.add(new Conversation(c.getString(0), c.getString(1), c.getLong(2), c.getLong(3)));
            }
        } finally {
            c.close();
        }
        return rows;
    }

    public String messages(String id) {
        Cursor c = getReadableDatabase().query(TABLE,
                new String[]{"messages_json"}, "id = ?", new String[]{id},
                null, null, null, "1");
        try {
            if (c.moveToFirst()) return c.getString(0);
        } finally {
            c.close();
        }
        return "[]";
    }

    public void delete(String id) {
        if (id == null) return;
        getWritableDatabase().delete(TABLE, "id = ?", new String[]{id});
    }

    public void clearAll() {
        getWritableDatabase().delete(TABLE, null, null);
    }
}
