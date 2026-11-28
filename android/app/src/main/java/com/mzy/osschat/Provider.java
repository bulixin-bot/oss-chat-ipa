package com.mzy.osschat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Provider {
    public String id;
    public String name;
    public String baseUrl;
    public String apiKey;
    public List<String> models = new ArrayList<>();

    public Provider(String id, String name, String baseUrl, String apiKey) {
        this.id = id;
        this.name = name;
        this.baseUrl = normalize(baseUrl);
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public static String normalize(String url) {
        if (url == null) return "";
        String u = url.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    public String modelsUrl() {
        String b = normalize(baseUrl);
        // Pollinations 的免费兼容入口是 /openai，没有 /v1 前缀。
        if (isPollinationsFree(b)) return "https://text.pollinations.ai/models";
        // 兼容 Gemini(/v1beta/openai)、智谱(/api/paas/v4) 这类已经带版本段的 base。
        if (b.endsWith("/v1") || b.endsWith("/v4") || b.endsWith("/openai")) {
            return b + "/models";
        }
        return b + "/v1/models";
    }

    public String chatUrl() {
        String b = normalize(baseUrl);
        if (isPollinationsFree(b)) return b;
        if (b.endsWith("/v1") || b.endsWith("/v4") || b.endsWith("/openai")) {
            return b + "/chat/completions";
        }
        return b + "/v1/chat/completions";
    }

    private static boolean isPollinationsFree(String b) {
        return b.contains("text.pollinations.ai") && b.endsWith("/openai");
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("baseUrl", baseUrl);
            o.put("apiKey", apiKey);
            JSONArray arr = new JSONArray();
            for (String m : models) arr.put(m);
            o.put("models", arr);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static Provider fromJson(JSONObject o) {
        try {
            Provider p = new Provider(
                    o.optString("id", "p" + System.currentTimeMillis()),
                    o.optString("name", "外部接口"),
                    o.optString("baseUrl", ""),
                    o.optString("apiKey", "")
            );
            JSONArray arr = o.optJSONArray("models");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) p.models.add(arr.optString(i));
            }
            return p;
        } catch (Exception e) {
            return null;
        }
    }
}
