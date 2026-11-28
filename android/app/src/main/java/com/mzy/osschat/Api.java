package com.mzy.osschat;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class Api {
    public static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build();
    // 外部 OpenAI 兼容接口不能无限等：Google/Groq 等如果首包不来，75 秒后必须给用户报错。
    private static final OkHttpClient EXTERNAL_STREAM_CLIENT = CLIENT.newBuilder()
            .readTimeout(75, TimeUnit.SECONDS)
            .build();

    private static final OkHttpClient POLL_CLIENT = CLIENT.newBuilder()
            .readTimeout(20, TimeUnit.SECONDS)
            .build();

    private static final OkHttpClient SEARCH_CLIENT = CLIENT.newBuilder()
            .readTimeout(20, TimeUnit.SECONDS)
            .build();

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Cb {
        void onSuccess(String body);
        void onError(String message);
    }

    public interface StreamCb {
        void onDelta(String content, String reasoning);
        void onDone();
        void onError(String message);
    }

    public static class StreamHandle {
        volatile boolean cancelled = false;
        Call call;
        String jobId;
        String jobServer;
        String jobToken;

        public void cancel() {
            cancelled = true;
            if (call != null) call.cancel();
            if (jobId != null && !jobId.isEmpty() && jobServer != null) {
                cancelJob(jobServer, jobToken, jobId);
            }
        }
    }

    private static String base(String server) {
        return Provider.normalize(server);
    }

    public static String absoluteUrl(String server, String path) {
        String b = base(server);
        if (path.startsWith("/")) return b + path;
        return b + "/" + path;
    }

    private static Request.Builder auth(Request.Builder b, String token) {
        if (token != null && !token.isEmpty()) {
            b.header("Authorization", "Bearer " + token);
        }
        b.header("Accept", "application/json");
        return b;
    }

    public static void login(String server, String email, String password, Cb cb) {
        try {
            JSONObject body = new JSONObject();
            body.put("email", email);
            body.put("password", password);
            Request req = new Request.Builder()
                    .url(absoluteUrl(server, "/api/v1/auths/signin"))
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();
            CLIENT.newCall(req).enqueue(new Callback() {
                @Override public void onFailure(Call call, java.io.IOException e) {
                    postError(cb, "网络错误: " + e.getMessage());
                }
                @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                    String text = response.body() == null ? "" : response.body().string();
                    if (!response.isSuccessful()) {
                        postError(cb, httpError(response.code(), text));
                        return;
                    }
                    postSuccess(cb, text);
                }
            });
        } catch (Exception e) {
            postError(cb, e.getMessage());
        }
    }

    public static void signup(String server, String name, String email, String password, Cb cb) {
        try {
            JSONObject body = new JSONObject();
            body.put("name", name);
            body.put("email", email);
            body.put("password", password);
            body.put("profile_image_url", "/user.png");
            Request req = new Request.Builder()
                    .url(absoluteUrl(server, "/api/v1/auths/signup"))
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();
            CLIENT.newCall(req).enqueue(new Callback() {
                @Override public void onFailure(Call call, java.io.IOException e) {
                    postError(cb, "网络错误: " + e.getMessage());
                }
                @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                    String text = response.body() == null ? "" : response.body().string();
                    if (!response.isSuccessful()) {
                        postError(cb, httpError(response.code(), text));
                    } else {
                        postSuccess(cb, text);
                    }
                }
            });
        } catch (Exception e) {
            postError(cb, e.getMessage());
        }
    }

    public static void getModels(String server, String token, Cb cb) {
        Request req = auth(new Request.Builder().url(absoluteUrl(server, "/api/models")), token).get().build();
        CLIENT.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, java.io.IOException e) {
                postError(cb, "网络错误: " + e.getMessage());
            }
            @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                String text = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    postError(cb, httpError(response.code(), text));
                } else {
                    postSuccess(cb, text);
                }
            }
        });
    }

    /** 外部模型联网搜索：走登录后的网关 /api/web/search，避免App直连搜索服务。 */
    public static void searchWeb(String server, String token, String query, Cb cb) {
        try {
            JSONObject body = new JSONObject();
            body.put("query", query == null ? "" : query);
            Request req = auth(new Request.Builder().url(absoluteUrl(server, "/api/web/search")), token)
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();
            SEARCH_CLIENT.newCall(req).enqueue(new Callback() {
                @Override public void onFailure(Call call, java.io.IOException e) {
                    postError(cb, "网络错误: " + e.getMessage());
                }

                @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                    String text = response.body() == null ? "" : response.body().string();
                    if (!response.isSuccessful()) {
                        postError(cb, httpError(response.code(), text));
                    } else {
                        postSuccess(cb, text);
                    }
                }
            });
        } catch (Exception e) {
            postError(cb, e.getMessage());
        }
    }

    public static void getExternalModels(Provider provider, Cb cb) {
        Request req = auth(new Request.Builder().url(provider.modelsUrl()), provider.apiKey).get().build();
        CLIENT.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, java.io.IOException e) {
                postError(cb, "网络错误: " + e.getMessage());
            }
            @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                String text = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    postError(cb, httpError(response.code(), text));
                } else {
                    postSuccess(cb, text);
                }
            }
        });
    }

    public static JSONArray modelsFromBody(String text) throws Exception {
        String t = text == null ? "" : text.trim();
        if (t.startsWith("[")) return new JSONArray(t);
        JSONObject o = new JSONObject(t);
        if (o.has("data")) return o.getJSONArray("data");
        if (o.has("models")) return o.getJSONArray("models");
        return new JSONArray();
    }

    public static StreamHandle streamChat(Provider provider, boolean internal, String token,
                                          JSONObject payload, StreamCb cb) {
        if (internal) return startJobChat(provider, token, payload, cb);
        StreamHandle handle = new StreamHandle();
        try {
            String url = provider.chatUrl();
            Request.Builder builder = new Request.Builder()
                    .url(url)
                    .header("Accept", "text/event-stream, application/json")
                    .post(RequestBody.create(payload.toString(), JSON));
            if (token != null && !token.isEmpty()) {
                builder.header("Authorization", "Bearer " + token);
            }
            Request req = builder.build();
            handle.call = EXTERNAL_STREAM_CLIENT.newCall(req);
            handle.call.enqueue(new Callback() {
                @Override public void onFailure(Call call, java.io.IOException e) {
                    if (!handle.cancelled) {
                        postStreamError(cb, "网络错误: " + e.getMessage());
                    }
                }

                @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                    if (handle.cancelled) return;
                    if (!response.isSuccessful()) {
                        String text = response.body() == null ? "" : response.body().string();
                        postStreamError(cb, httpError(response.code(), text));
                        return;
                    }
                    if (response.body() == null) {
                        postStreamError(cb, "空响应");
                        return;
                    }
                    String contentType = response.header("Content-Type", "");
                    try {
                        if (contentType != null && contentType.contains("application/json")) {
                            String text = response.body().string();
                            parseWholeJson(text, cb);
                        } else {
                            parseSse(response, handle, cb);
                        }
                    } catch (Exception e) {
                        if (!handle.cancelled) postStreamError(cb, "解析失败: " + e.getMessage());
                    }
                }
            });
            return handle;
        } catch (Exception e) {
            postStreamError(cb, e.getMessage());
            return handle;
        }
    }

    private static final long POLL_INTERVAL_MS = 800;

    /**
     * 有些 HTTPS 前置代理会缓冲 text/event-stream，导致手机端长时间收不到首字节。
     * 内网聊天改成“提交任务 + 轮询增量”：每次 HTTP 请求都很短，代理不会积压。
     */
    private static void cancelJob(String server, String token, String jobId) {
        if (server == null || jobId == null) return;
        try {
            Request req = new Request.Builder()
                    .url(absoluteUrl(server, "/api/chat/jobs/" + jobId))
                    .header("Authorization", "Bearer " + (token == null ? "" : token))
                    .delete()
                    .build();
            CLIENT.newCall(req).enqueue(new Callback() {
                @Override public void onFailure(Call call, java.io.IOException e) {
                }

                @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                    if (response.body() != null) response.body().close();
                }
            });
        } catch (Exception ignored) {
        }
    }

    private static StreamHandle startJobChat(Provider provider, String token,
                                             JSONObject payload, StreamCb cb) {
        StreamHandle handle = new StreamHandle();
        try {
            Request req = new Request.Builder()
                    .url(absoluteUrl(provider.baseUrl, "/api/chat/jobs"))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .post(RequestBody.create(payload.toString(), JSON))
                    .build();
            handle.call = CLIENT.newCall(req);
            handle.call.enqueue(new Callback() {
                @Override public void onFailure(Call call, java.io.IOException e) {
                    if (!handle.cancelled) postStreamError(cb, "网络错误: " + e.getMessage());
                }

                @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                    if (handle.cancelled) return;
                    String text = response.body() == null ? "" : response.body().string();
                    if (!response.isSuccessful()) {
                        postStreamError(cb, httpError(response.code(), text));
                        return;
                    }
                    try {
                        JSONObject obj = new JSONObject(text);
                        String jobId = obj.optString("id", "");
                        if (jobId.isEmpty()) {
                            postStreamError(cb, "服务器没有返回任务 ID");
                            return;
                        }
                        handle.jobId = jobId;
                        handle.jobServer = provider.baseUrl;
                        handle.jobToken = token;
                        pollJob(handle, provider, token, jobId, "", "", 0, cb);
                    } catch (Exception e) {
                        postStreamError(cb, "任务解析失败: " + e.getMessage());
                    }
                }
            });
        } catch (Exception e) {
            postStreamError(cb, e.getMessage());
        }
        return handle;
    }

    private static void pollJob(StreamHandle handle, Provider provider, String token,
                                String jobId, String lastContent, String lastReasoning,
                                int failures, StreamCb cb) {
        if (handle.cancelled) return;
        Request req = new Request.Builder()
                .url(absoluteUrl(provider.baseUrl, "/api/chat/jobs/" + jobId))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .get()
                .build();
        Call call = POLL_CLIENT.newCall(req);
        handle.call = call;
        call.enqueue(new Callback() {
            @Override public void onFailure(Call call, java.io.IOException e) {
                if (handle.cancelled) return;
                if (failures >= 5) {
                    postStreamError(cb, "网络错误: " + e.getMessage());
                    return;
                }
                MAIN.postDelayed(() -> pollJob(handle, provider, token, jobId,
                        lastContent, lastReasoning, failures + 1, cb), POLL_INTERVAL_MS);
            }

            @Override public void onResponse(Call call, Response response) throws java.io.IOException {
                if (handle.cancelled) return;
                String text = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    postStreamError(cb, httpError(response.code(), text));
                    return;
                }
                try {
                    JSONObject obj = new JSONObject(text);
                    String content = obj.optString("content", "");
                    String reasoning = obj.optString("reasoning", "");
                    String contentDelta = content.length() > lastContent.length()
                            ? content.substring(lastContent.length()) : "";
                    String reasoningDelta = reasoning.length() > lastReasoning.length()
                            ? reasoning.substring(lastReasoning.length()) : "";
                    if (!contentDelta.isEmpty() || !reasoningDelta.isEmpty()) {
                        final String c = contentDelta;
                        final String r = reasoningDelta;
                        MAIN.post(() -> cb.onDelta(c, r));
                    }
                    if (obj.optBoolean("done", false)) {
                        String error = obj.optString("error", "");
                        if (error.isEmpty()) postDone(cb);
                        else postStreamError(cb, error);
                        return;
                    }
                    MAIN.postDelayed(() -> pollJob(handle, provider, token, jobId,
                            content, reasoning, 0, cb), POLL_INTERVAL_MS);
                } catch (Exception e) {
                    postStreamError(cb, "任务解析失败: " + e.getMessage());
                }
            }
        });
    }

    private static void parseSse(Response response, StreamHandle handle, StreamCb cb) throws Exception {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.body().byteStream(), StandardCharsets.UTF_8));
        String line;
        boolean done = false;
        while ((line = reader.readLine()) != null) {
            if (handle.cancelled) return;
            if (line.isEmpty()) continue;
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).trim();
            if (data.isEmpty()) continue;
            if ("[DONE]".equals(data)) {
                done = true;
                break;
            }
            try {
                JSONObject obj = new JSONObject(data);
                if (obj.has("error")) {
                    JSONObject err = obj.optJSONObject("error");
                    String msg = err != null ? err.optString("message", "未知错误") : obj.optString("error");
                    postStreamError(cb, msg);
                    return;
                }
                JSONArray choices = obj.optJSONArray("choices");
                if (choices == null || choices.length() == 0) continue;
                JSONObject choice = choices.optJSONObject(0);
                if (choice == null) continue;
                JSONObject delta = choice.optJSONObject("delta");
                if (delta != null) {
                    emitDelta(delta, cb);
                }
                JSONObject message = choice.optJSONObject("message");
                if (message != null) {
                    emitDelta(message, cb);
                }
            } catch (Exception ignored) {
            }
        }
        if (!handle.cancelled) postDone(cb);
    }

    private static void emitDelta(JSONObject delta, StreamCb cb) {
        String content = extractContent(delta.opt("content"));
        String reasoning = extractContent(delta.opt("reasoning_content"));
        if (reasoning.isEmpty()) reasoning = extractContent(delta.opt("reasoning"));
        if (!content.isEmpty() || !reasoning.isEmpty()) {
            final String c = content;
            final String r = reasoning;
            MAIN.post(() -> cb.onDelta(c, r));
        }
    }

    private static String extractContent(Object value) {
        if (value == null) return "";
        if (value instanceof String) return (String) value;
        if (value instanceof JSONArray) {
            JSONArray arr = (JSONArray) value;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                Object item = arr.opt(i);
                if (item instanceof String) sb.append(item);
                else if (item instanceof JSONObject) {
                    JSONObject o = (JSONObject) item;
                    sb.append(o.optString("text", ""));
                    if (o.has("content")) sb.append(extractContent(o.opt("content")));
                }
            }
            return sb.toString();
        }
        if (value instanceof JSONObject) {
            JSONObject o = (JSONObject) value;
            return o.optString("text", "");
        }
        return "";
    }

    private static void parseWholeJson(String text, StreamCb cb) throws Exception {
        JSONObject obj = new JSONObject(text);
        if (obj.has("error")) {
            JSONObject err = obj.optJSONObject("error");
            String msg = err != null ? err.optString("message", "未知错误") : obj.optString("error");
            postStreamError(cb, msg);
            return;
        }
        JSONArray choices = obj.optJSONArray("choices");
        if (choices != null && choices.length() > 0) {
            JSONObject choice = choices.optJSONObject(0);
            if (choice != null) {
                JSONObject message = choice.optJSONObject("message");
                if (message != null) {
                    String content = extractContent(message.opt("content"));
                    String reasoning = extractContent(message.opt("reasoning_content"));
                    if (reasoning.isEmpty()) reasoning = extractContent(message.opt("reasoning"));
                    if (!content.isEmpty() || !reasoning.isEmpty()) {
                        final String c = content;
                        final String r = reasoning;
                        MAIN.post(() -> cb.onDelta(c, r));
                    }
                }
            }
        }
        postDone(cb);
    }

    private static String httpError(int code, String body) {
        String b = body == null ? "" : body.trim();
        if (b.length() > 240) b = b.substring(0, 240);
        if (code == 403 && b.contains("region_not_supported")) {
            return "当前地区不支持 OSS Chat，账号已被停用。\n"
                    + "Unsupported region. This account has been disabled.";
        }
        if (code == 401 || code == 403) return "鉴权失败 (" + code + ")，请重新登录或检查 API Key";
        return "HTTP " + code + (b.isEmpty() ? "" : " · " + b);
    }

    private static void postSuccess(Cb cb, String text) {
        MAIN.post(() -> cb.onSuccess(text));
    }

    private static void postError(Cb cb, String msg) {
        MAIN.post(() -> cb.onError(msg == null ? "未知错误" : msg));
    }

    private static void postStreamError(StreamCb cb, String msg) {
        MAIN.post(() -> cb.onError(msg == null ? "未知错误" : msg));
    }

    private static void postDone(StreamCb cb) {
        MAIN.post(cb::onDone);
    }
}
