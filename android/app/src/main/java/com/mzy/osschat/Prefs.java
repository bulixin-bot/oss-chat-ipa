package com.mzy.osschat;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Prefs {
    private static final String NAME = "oss_chat";
    public static final String DEFAULT_SERVER = "https://siliconnel.top/oss-api";

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static String server(Context c) {
        String v = sp(c).getString("server", DEFAULT_SERVER);
        if (v == null || v.trim().isEmpty()) return DEFAULT_SERVER;
        // 从旧版 Open WebUI 地址自动迁移到新的直连网关，避免继续走 Open WebUI。
        if (v.contains("103.116.247.118:9178")) {
            sp(c).edit().putString("server", DEFAULT_SERVER).apply();
            return DEFAULT_SERVER;
        }
        return v;
    }

    public static void setServer(Context c, String v) {
        sp(c).edit().putString("server", v).apply();
    }

    public static String token(Context c) {
        return sp(c).getString("token", "");
    }

    public static void setToken(Context c, String v) {
        sp(c).edit().putString("token", v).apply();
    }

    public static String email(Context c) {
        return sp(c).getString("email", "");
    }

    public static void setEmail(Context c, String v) {
        sp(c).edit().putString("email", v).apply();
    }

    public static boolean apiKeyMode(Context c) {
        return sp(c).getBoolean("api_key_mode", false);
    }

    public static void setApiKeyMode(Context c, boolean v) {
        sp(c).edit().putBoolean("api_key_mode", v).apply();
    }


    public static boolean privacyAccepted(Context c) {
        return sp(c).getBoolean("privacy_accepted", false);
    }

    public static void setPrivacyAccepted(Context c, boolean v) {
        sp(c).edit().putBoolean("privacy_accepted", v).apply();
    }

    public static int lastUpdatePromptCode(Context c) {
        return sp(c).getInt("last_update_prompt_code", 0);
    }

    public static void setLastUpdatePromptCode(Context c, int code) {
        sp(c).edit().putInt("last_update_prompt_code", code).apply();
    }

    public static String selectedProvider(Context c) {
        return sp(c).getString("sel_provider", "internal");
    }

    public static String selectedModel(Context c) {
        return sp(c).getString("sel_model", "");
    }

    public static void setSelected(Context c, String provider, String model) {
        sp(c).edit().putString("sel_provider", provider).putString("sel_model", model).apply();
    }

    public static boolean voiceEnabled(Context c) {
        return sp(c).getBoolean("voice_enabled", false);
    }

    public static void setVoiceEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("voice_enabled", v).apply();
    }

    public static boolean deepThink(Context c) {
        return sp(c).getBoolean("deep_think", true);
    }

    public static void setDeepThink(Context c, boolean v) {
        sp(c).edit().putBoolean("deep_think", v).apply();
    }

    public static boolean webSearch(Context c) {
        return sp(c).getBoolean("web_search", false);
    }

    public static void setWebSearch(Context c, boolean v) {
        sp(c).edit().putBoolean("web_search", v).apply();
    }

    public static boolean kbEnabled(Context c) {
        return sp(c).getBoolean("kb_enabled", true);
    }

    public static void setKbEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("kb_enabled", v).apply();
    }

    public static String kbId(Context c) {
        return sp(c).getString("kb_id", "e08d092f-ac67-4ca0-b19f-2de0432caed9");
    }

    public static void setKbId(Context c, String v) {
        sp(c).edit().putString("kb_id", v == null ? "" : v.trim()).apply();
    }

    public static String kbName(Context c) {
        return sp(c).getString("kb_name", "R1中文知识库");
    }

    public static void setKbName(Context c, String v) {
        sp(c).edit().putString("kb_name", v == null ? "" : v.trim()).apply();
    }

    public static String personalNickname(Context c) {
        return sp(c).getString("personal_nickname", "");
    }

    public static void setPersonalNickname(Context c, String v) {
        sp(c).edit().putString("personal_nickname", v == null ? "" : v.trim()).apply();
    }

    public static String personalInstructions(Context c) {
        return sp(c).getString("personal_instructions", "");
    }

    public static void setPersonalInstructions(Context c, String v) {
        sp(c).edit().putString("personal_instructions", v == null ? "" : v.trim()).apply();
    }

    public static int replyStyle(Context c) {
        return sp(c).getInt("reply_style", 0);
    }

    public static void setReplyStyle(Context c, int v) {
        sp(c).edit().putInt("reply_style", v).apply();
    }

    public static boolean hasPersonalization(Context c) {
        return replyStyle(c) != 0
                || !personalNickname(c).isEmpty()
                || !personalInstructions(c).isEmpty();
    }

    public static String providersJson(Context c) {
        return sp(c).getString("providers", "[]");
    }

    public static void setProvidersJson(Context c, String v) {
        sp(c).edit().putString("providers", v).apply();
    }

    public static List<Provider> providers(Context c) {
        List<Provider> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(providersJson(c));
            for (int i = 0; i < arr.length(); i++) {
                Provider p = Provider.fromJson(arr.getJSONObject(i));
                if (p != null) list.add(p);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public static void saveProviders(Context c, List<Provider> list) {
        JSONArray arr = new JSONArray();
        for (Provider p : list) arr.put(p.toJson());
        setProvidersJson(c, arr.toString());
    }

    public static boolean freeCloudSeeded(Context c) {
        return sp(c).getBoolean("free_cloud_seeded", false);
    }

    public static void setFreeCloudSeeded(Context c, boolean v) {
        sp(c).edit().putBoolean("free_cloud_seeded", v).apply();
    }

    public static boolean deepSeekCloudSeeded(Context c) {
        return sp(c).getBoolean("deepseek_cloud_seeded", false);
    }

    public static void setDeepSeekCloudSeeded(Context c, boolean v) {
        sp(c).edit().putBoolean("deepseek_cloud_seeded", v).apply();
    }

    public static boolean deepSeekDefaultMigrated(Context c) {
        return sp(c).getBoolean("deepseek_default_migrated", false);
    }

    public static void setDeepSeekDefaultMigrated(Context c, boolean v) {
        sp(c).edit().putBoolean("deepseek_default_migrated", v).apply();
    }

    public static boolean ovhCloudSeeded(Context c) {
        return sp(c).getBoolean("ovh_cloud_seeded", false);
    }

    public static void setOvhCloudSeeded(Context c, boolean v) {
        sp(c).edit().putBoolean("ovh_cloud_seeded", v).apply();
    }

    public static boolean googleCloudSeeded(Context c) {
        return sp(c).getBoolean("google_cloud_seeded", false);
    }

    public static void setGoogleCloudSeeded(Context c, boolean v) {
        sp(c).edit().putBoolean("google_cloud_seeded", v).apply();
    }

    public static boolean nvidiaCloudSeeded(Context c) {
        return sp(c).getBoolean("nvidia_cloud_seeded", false);
    }

    public static void setNvidiaCloudSeeded(Context c, boolean v) {
        sp(c).edit().putBoolean("nvidia_cloud_seeded", v).apply();
    }

    public static boolean imageCloudSeeded(Context c) {
        return sp(c).getBoolean("image_cloud_seeded", false);
    }

    public static void setImageCloudSeeded(Context c, boolean v) {
        sp(c).edit().putBoolean("image_cloud_seeded", v).apply();
    }

    public static boolean googleImageSeeded(Context c) {
        return sp(c).getBoolean("google_image_seeded", false);
    }

    public static void setGoogleImageSeeded(Context c, boolean v) {
        sp(c).edit().putBoolean("google_image_seeded", v).apply();
    }


    public static String language(Context c) {
        String v = sp(c).getString("language", "");
        return v == null ? "" : v;
    }

    public static void setLanguage(Context c, String v) {
        sp(c).edit().putString("language", v == null ? "" : v).apply();
    }

    public static float fontScale(Context c) {
        return sp(c).getFloat("font_scale", 1.0f);
    }

    public static void setFontScale(Context c, float v) {
        sp(c).edit().putFloat("font_scale", v).apply();
    }

    public static String appearance(Context c) {
        return sp(c).getString("appearance", "system");
    }

    public static void setAppearance(Context c, String v) {
        sp(c).edit().putString("appearance", v == null ? "system" : v).apply();
    }

    public static boolean glassEnabled(Context c) {
        return sp(c).getBoolean("glass_enabled", true);
    }

    public static void setGlassEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("glass_enabled", v).apply();
    }

    public static void logout(Context c) {
        sp(c).edit().remove("token").remove("email").remove("api_key_mode").apply();
    }
}
