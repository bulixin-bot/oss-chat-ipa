package com.mzy.osschat;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 读取 DeepSeek 官方导出的历史对话。
 * 官方导出是 ZIP，里面包含 JSON；也兼容直接选择 JSON、单会话 JSON 和常见的 mapping 结构。
 */
public class DeepSeekImporter {
    public static class ImportedConversation {
        public String title;
        public long createdAt;
        public long updatedAt;
        public String messagesJson;
    }

    public static class Result {
        public final List<ImportedConversation> conversations = new ArrayList<>();
        public String error = "";
    }

    public static Result importUri(Context context, Uri uri) {
        Result result = new Result();
        try {
            InputStream input = context.getContentResolver().openInputStream(uri);
            if (input == null) {
                result.error = "无法读取文件";
                return result;
            }
            byte[] bytes;
            try {
                bytes = readAll(input);
            } finally {
                input.close();
            }
            if (bytes.length == 0) {
                result.error = "文件为空";
                return result;
            }
            if (bytes.length >= 2 && bytes[0] == 'P' && bytes[1] == 'K') {
                parseZip(bytes, result);
            } else {
                parseJson(new String(bytes, StandardCharsets.UTF_8), result, System.currentTimeMillis());
            }
            if (result.conversations.isEmpty() && result.error.isEmpty()) {
                result.error = "没有找到可导入的 DeepSeek 对话";
            }
        } catch (Exception e) {
            result.error = "导入失败：" + (e.getMessage() == null ? "文件格式不兼容" : e.getMessage());
        }
        return result;
    }

    private static byte[] readAll(InputStream input) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        long total = 0;
        while ((n = input.read(buf)) != -1) {
            total += n;
            if (total > 60L * 1024 * 1024) throw new Exception("文件太大（超过 60MB）");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static void parseZip(byte[] bytes, Result result) throws Exception {
        ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes));
        ZipEntry entry;
        int index = 0;
        while ((entry = zip.getNextEntry()) != null) {
            if (entry.isDirectory()) continue;
            String name = entry.getName() == null ? "" : entry.getName().toLowerCase();
            if (!name.endsWith(".json") && !name.endsWith(".jsonl") && !name.endsWith(".txt")) continue;
            byte[] data = readAll(zip);
            if (data.length == 0) continue;
            int before = result.conversations.size();
            parseJson(new String(data, StandardCharsets.UTF_8), result, System.currentTimeMillis() + index++);
            if (result.conversations.size() == before) {
                // Some exports put one JSON object per line.
                parseJsonLines(new String(data, StandardCharsets.UTF_8), result, System.currentTimeMillis() + index++);
            }
        }
        zip.close();
    }

    private static void parseJsonLines(String text, Result result, long fallback) {
        String[] lines = text.split("\\r?\\n");
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty() || !(t.startsWith("{") || t.startsWith("["))) continue;
            try {
                parseJson(t, result, fallback);
            } catch (Exception ignored) {
            }
        }
    }

    private static void parseJson(String text, Result result, long fallback) throws Exception {
        String t = text == null ? "" : text.trim();
        if (t.startsWith("\uFEFF")) t = t.substring(1).trim();
        if (t.isEmpty()) return;
        if (t.startsWith("[")) {
            JSONArray arr = new JSONArray(t);
            // 如果数组本身就是一条消息列表（OpenAI 格式），当成单会话。
            if (arr.length() > 0 && arr.optJSONObject(0) != null
                    && arr.optJSONObject(0).has("role")) {
                JSONObject single = new JSONObject();
                single.put("messages", arr);
                parseConversation(single, result, fallback);
                return;
            }
            for (int i = 0; i < arr.length(); i++) {
                Object item = arr.opt(i);
                if (item instanceof JSONObject) {
                    parseConversation((JSONObject) item, result, fallback + i);
                }
            }
            return;
        }
        JSONObject root = new JSONObject(t);
        JSONArray conversations = root.optJSONArray("conversations");
        if (conversations == null) conversations = root.optJSONArray("data");
        if (conversations != null) {
            for (int i = 0; i < conversations.length(); i++) {
                JSONObject item = conversations.optJSONObject(i);
                if (item != null) parseConversation(item, result, fallback + i);
            }
            return;
        }
        if (root.has("messages") || root.has("mapping") || root.has("chat_messages")) {
            parseConversation(root, result, fallback);
        }
    }

    private static void parseConversation(JSONObject obj, Result result, long fallback) {
        try {
            List<JSONObject> messages = new ArrayList<>();
            JSONArray array = obj.optJSONArray("messages");
            if (array == null) array = obj.optJSONArray("chat_messages");
            if (array != null) {
                // DeepSeek 官方导出用 id / parent_id 表示分支，current_message_id 指定当前分支。
                int currentId = obj.has("current_message_id") && !obj.isNull("current_message_id")
                        ? obj.optInt("current_message_id", -1) : -1;
                parseMessages(linearize(array, currentId), messages);
            }
            JSONObject mapping = obj.optJSONObject("mapping");
            if (mapping != null && messages.isEmpty()) parseMapping(mapping, obj.optString("current_node", ""), messages);
            if (messages.isEmpty()) return;

            String title = firstNonEmpty(obj, "title", "name", "subject", "conversation_title");
            if (title.isEmpty()) title = titleFromMessages(messages);
            if (title.length() > 60) title = title.substring(0, 59) + "…";

            long created = timestamp(obj.opt("created_at"), timestamp(obj.opt("create_time"), fallback));
            created = timestamp(obj.opt("inserted_at"), created);
            long updated = timestamp(obj.opt("updated_at"), timestamp(obj.opt("update_time"), created));
            if (updated < created) updated = created;

            ImportedConversation c = new ImportedConversation();
            c.title = title.isEmpty() ? "DeepSeek 对话" : title;
            c.createdAt = created;
            c.updatedAt = updated;
            JSONArray out = new JSONArray();
            for (JSONObject m : messages) out.put(m);
            c.messagesJson = out.toString();
            result.conversations.add(c);
        } catch (Exception ignored) {
        }
    }

    /** 按 id / parent_id 还原当前分支；没有 current 时选消息最多的一条分支。 */
    private static JSONArray linearize(JSONArray array, int currentId) {
        Map<Integer, JSONObject> nodes = new LinkedHashMap<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null && item.has("id") && !item.isNull("id")) nodes.put(item.optInt("id"), item);
        }
        if (nodes.isEmpty()) return array;
        List<JSONObject> best = new ArrayList<>();
        if (currentId > -1 && nodes.containsKey(currentId)) {
            Integer id = currentId;
            List<JSONObject> path = new ArrayList<>();
            while (id != null && nodes.containsKey(id)) {
                JSONObject node = nodes.get(id);
                path.add(0, node);
                if (!node.has("parent_id") || node.isNull("parent_id")) break;
                id = node.optInt("parent_id");
            }
            best = path;
        }
        if (best.isEmpty()) {
            // 找叶子，沿 parent 回溯，取最长分支。
            for (Integer id : nodes.keySet()) {
                List<JSONObject> path = new ArrayList<>();
                Integer walk = id;
                while (walk != null && nodes.containsKey(walk)) {
                    JSONObject node = nodes.get(walk);
                    path.add(0, node);
                    if (!node.has("parent_id") || node.isNull("parent_id")) break;
                    walk = node.optInt("parent_id");
                }
                if (path.size() > best.size()) best = path;
            }
        }
        JSONArray out = new JSONArray();
        for (JSONObject item : best) out.put(item);
        return out;
    }

    private static void parseMessages(JSONArray array, List<JSONObject> out) {
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            JSONObject nested = item.optJSONObject("message");
            if (nested != null) item = nested;
            String role = normalizeRole(firstNonEmpty(item, "role", "sender", "author_role"));
            String content = contentText(item.opt("content"));
            String reasoning = firstNonEmpty(item, "reasoning_content", "reasoning", "thinking", "reasoningContent");
            if (content.isEmpty() && reasoning.isEmpty()) {
                // DeepSeek 官方导出：fragments 按顺序记录 REQUEST / RESPONSE / THINK。
                JSONArray fragments = item.optJSONArray("fragments");
                if (fragments != null) {
                    StringBuilder body = new StringBuilder();
                    StringBuilder think = new StringBuilder();
                    for (int j = 0; j < fragments.length(); j++) {
                        JSONObject f = fragments.optJSONObject(j);
                        if (f == null) continue;
                        String type = f.optString("type", "").toUpperCase();
                        String text = f.optString("content", "");
                        if (text.isEmpty()) continue;
                        if ("REQUEST".equals(type) || "RESPONSE".equals(type) || "TEMPLATE_RESPONSE".equals(type)) {
                            if (body.length() > 0 && !body.toString().endsWith("\n")) body.append('\n');
                            body.append(text);
                        } else if ("THINK".equals(type)) {
                            if (think.length() > 0) think.append('\n');
                            think.append(text);
                        }
                    }
                    content = body.toString().trim();
                    reasoning = think.toString().trim();
                }
            }
            if (content.isEmpty() && reasoning.isEmpty()) continue;
            if (role.isEmpty()) role = "assistant";
            try {
                JSONObject m = new JSONObject();
                m.put("role", role);
                m.put("content", content);
                m.put("reasoning", reasoning);
                out.add(m);
            } catch (Exception ignored) {
            }
        }
    }

    private static void parseMapping(JSONObject mapping, String currentNode, List<JSONObject> out) {
        Map<String, JSONObject> nodes = new HashMap<>();
        for (java.util.Iterator<String> it = mapping.keys(); it.hasNext(); ) {
            String key = it.next();
            JSONObject node = mapping.optJSONObject(key);
            if (node != null) nodes.put(key, node);
        }
        if (nodes.isEmpty()) return;

        String root = null;
        for (Map.Entry<String, JSONObject> e : nodes.entrySet()) {
            String parent = e.getValue().optString("parent", "");
            if (parent.isEmpty() || !nodes.containsKey(parent)) {
                root = e.getKey();
                break;
            }
        }
        if (root == null) root = nodes.containsKey("root") ? "root" : nodes.keySet().iterator().next();

        List<JSONObject> best = new ArrayList<>();
        List<JSONObject> path = new ArrayList<>();
        walkMapping(root, nodes, path, best);

        if (!currentNode.isEmpty() && nodes.containsKey(currentNode)) {
            List<JSONObject> current = new ArrayList<>();
            String id = currentNode;
            while (id != null && nodes.containsKey(id)) {
                JSONObject node = nodes.get(id);
                JSONObject msg = node.optJSONObject("message");
                if (msg != null) {
                    JSONObject m = messageFromMapping(msg);
                    if (m != null) current.add(0, m);
                }
                String parent = node.optString("parent", "");
                id = parent.isEmpty() ? null : parent;
            }
            if (current.size() > best.size()) best = current;
        }
        out.addAll(best);
    }

    private static void walkMapping(String id, Map<String, JSONObject> nodes,
                                    List<JSONObject> path, List<JSONObject> best) {
        JSONObject node = nodes.get(id);
        if (node == null) return;
        JSONObject msg = node.optJSONObject("message");
        if (msg != null) {
            JSONObject m = messageFromMapping(msg);
            if (m != null) path.add(m);
        }
        JSONArray children = node.optJSONArray("children");
        boolean hasChild = false;
        if (children != null) {
            for (int i = 0; i < children.length(); i++) {
                String child = children.optString(i, "");
                if (!child.isEmpty() && nodes.containsKey(child)) {
                    hasChild = true;
                    walkMapping(child, nodes, path, best);
                }
            }
        }
        if (!hasChild && path.size() > best.size()) {
            best.clear();
            best.addAll(path);
        }
        if (msg != null && !path.isEmpty()) path.remove(path.size() - 1);
    }

    private static JSONObject messageFromMapping(JSONObject msg) {
        String role = normalizeRole(firstNonEmpty(msg, "role", "author_role"));
        JSONObject author = msg.optJSONObject("author");
        if (role.isEmpty() && author != null) role = normalizeRole(author.optString("role", ""));
        String content = contentText(msg.opt("content"));
        if (content.isEmpty()) content = contentText(msg.opt("text"));
        String reasoning = firstNonEmpty(msg, "reasoning_content", "reasoning", "thinking");
        if (content.isEmpty() && reasoning.isEmpty()) return null;
        try {
            JSONObject m = new JSONObject();
            m.put("role", role.isEmpty() ? "assistant" : role);
            m.put("content", content);
            m.put("reasoning", reasoning);
            return m;
        } catch (Exception e) {
            return null;
        }
    }

    private static String contentText(Object value) {
        if (value == null) return "";
        if (value instanceof String) return ((String) value).trim();
        if (value instanceof JSONArray) {
            StringBuilder sb = new StringBuilder();
            JSONArray arr = (JSONArray) value;
            for (int i = 0; i < arr.length(); i++) {
                Object item = arr.opt(i);
                if (item instanceof String) sb.append((String) item);
                else if (item instanceof JSONObject) {
                    JSONObject o = (JSONObject) item;
                    sb.append(firstNonEmpty(o, "text", "content"));
                }
            }
            return sb.toString().trim();
        }
        if (value instanceof JSONObject) {
            JSONObject o = (JSONObject) value;
            String text = firstNonEmpty(o, "text", "content", "value");
            if (text.isEmpty()) {
                text = contentText(o.opt("parts"));
                if (text.isEmpty()) text = contentText(o.opt("fragments"));
            }
            return text;
        }
        return "";
    }

    private static String titleFromMessages(List<JSONObject> messages) {
        for (JSONObject m : messages) {
            if (!"user".equals(m.optString("role"))) continue;
            String t = m.optString("content", "").replace('\n', ' ').trim();
            if (!t.isEmpty()) return t.length() > 50 ? t.substring(0, 49) + "…" : t;
        }
        return "DeepSeek 对话";
    }

    private static String normalizeRole(String role) {
        String r = role == null ? "" : role.trim().toLowerCase();
        if (r.equals("human") || r.equals("user")) return "user";
        if (r.equals("ai") || r.equals("bot") || r.equals("assistant")) return "assistant";
        if (r.equals("system")) return "system";
        return "";
    }

    private static String firstNonEmpty(JSONObject obj, String... keys) {
        for (String key : keys) {
            if (!obj.has(key) || obj.isNull(key)) continue;
            String value = obj.optString(key, "").trim();
            if (!value.isEmpty() && !"null".equals(value)) return value;
        }
        return "";
    }

    private static long timestamp(Object value, long fallback) {
        if (value == null) return fallback;
        if (value instanceof Number) {
            long n = ((Number) value).longValue();
            if (n < 100000000000L) n *= 1000;
            return n;
        }
        String s = String.valueOf(value).trim();
        if (s.isEmpty()) return fallback;
        try {
            return Instant.parse(s).toEpochMilli();
        } catch (Exception ignored) {
        }
        try {
            return Long.parseLong(s) * (s.length() <= 10 ? 1000 : 1);
        } catch (Exception ignored) {
        }
        return fallback;
    }
}
