package com.mzy.osschat;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** 云端版本检查：读取 update.json，发现高于本机 versionCode 的版本时让用户选择更新或稍后。 */
public class UpdateManager {
    public static final String UPDATE_URL = "https://siliconnel.top/oss-chat/update.json";
    private static final OkHttpClient CLIENT = new OkHttpClient();
    private static long lastCheckAt = 0L;

    public static class VersionInfo {
        public int code;
        public String name = "";
        public String apkUrl = "";
        public String changelog = "";
    }

    public static void check(Activity activity) {
        check(activity, false);
    }

    public static void check(Activity activity, boolean manual) {
        long now = System.currentTimeMillis();
        if (!manual && now - lastCheckAt < 15000) return;
        lastCheckAt = now;
        if (manual) {
            android.widget.Toast.makeText(activity, R.string.ui_checking_update, android.widget.Toast.LENGTH_SHORT).show();
        }
        Request request = new Request.Builder().url(UPDATE_URL).build();
        CLIENT.newCall(request).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) {
                if (manual && !activity.isFinishing()) {
                    activity.runOnUiThread(() -> android.widget.Toast.makeText(activity,
                            R.string.ui_update_failed, android.widget.Toast.LENGTH_SHORT).show());
                }
            }

            @Override public void onResponse(Call call, Response response) throws IOException {
                try {
                    if (!response.isSuccessful() || response.body() == null) return;
                    String text = response.body().string();
                    JSONObject root = new JSONObject(text);
                    VersionInfo info = new VersionInfo();
                    info.code = root.optInt("versionCode", 0);
                    info.name = root.optString("versionName", "");
                    info.apkUrl = root.optString("apkUrl", "");
                    Object log = root.opt("changelog");
                    if (log instanceof JSONArray) {
                        StringBuilder sb = new StringBuilder();
                        JSONArray arr = (JSONArray) log;
                        for (int i = 0; i < arr.length(); i++) {
                            if (sb.length() > 0) sb.append('\n');
                            sb.append("· ").append(arr.optString(i, ""));
                        }
                        info.changelog = sb.toString();
                    } else {
                        info.changelog = root.optString("changelog", "");
                    }
                    if (!activity.isFinishing()) {
                        activity.runOnUiThread(() -> maybeShow(activity, info, manual));
                    }
                } catch (Exception e) {
                    if (manual && !activity.isFinishing()) {
                        activity.runOnUiThread(() -> android.widget.Toast.makeText(activity,
                                R.string.ui_update_format, android.widget.Toast.LENGTH_SHORT).show());
                    }
                }
            }
        });
    }

    private static void maybeShow(Activity activity, VersionInfo info, boolean manual) {
        if (info.code <= 0 || info.code <= BuildConfig.VERSION_CODE) {
            if (manual) android.widget.Toast.makeText(activity, R.string.ui_latest_version, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        int prompted = Prefs.lastUpdatePromptCode(activity);
        if (!manual && prompted == info.code) return;
        String version = info.name.isEmpty() ? ("v" + info.code) : info.name;
        String notes = TextUtils.isEmpty(info.changelog)
                ? activity.getString(R.string.ui_update_default_notes)
                : activity.getString(R.string.ui_update_notes, info.changelog);
        String content = activity.getString(R.string.ui_update_body, version,
                BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, notes);
        if (TextUtils.isEmpty(info.apkUrl)) {
            content += "\n\n" + activity.getString(R.string.ui_update_no_url);
        }
        TextView tv = new TextView(activity);
        tv.setText(content);
        tv.setTextSize(14);
        tv.setTextColor(0xFFE8E8EA);
        tv.setLineSpacing(4, 1);
        int pad = (int) (20 * activity.getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad / 2, pad, 0);

        Dialog d = DsDialog.base(activity, activity.getString(R.string.ui_new_version_title), tv,
                activity.getString(R.string.ui_update_now), dialog -> {
                    Prefs.setLastUpdatePromptCode(activity, info.code);
                    if (!TextUtils.isEmpty(info.apkUrl)) {
                        try {
                            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)));
                        } catch (Exception e) {
                            android.widget.Toast.makeText(activity, R.string.ui_cannot_open_link, android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }
                }, activity.getString(R.string.ui_update_later), false);
        d.setOnCancelListener(dialog -> Prefs.setLastUpdatePromptCode(activity, info.code));
        d.show();
    }
}
