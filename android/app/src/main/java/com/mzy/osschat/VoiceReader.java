package com.mzy.osschat;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 语音播报：优先使用系统 TTS，系统引擎不可用时自动回退到应用网关的在线语音。
 * 这样即使手机没有安装 TTS 引擎/语音包，也能朗读回复。
 */
public class VoiceReader {
    private static final int ONLINE_CHUNK = 180;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<String> onlineQueue = new ArrayList<>();

    private TextToSpeech tts;
    private boolean ready;
    private boolean enabled;
    private boolean initializing;
    private boolean onlineMode;
    private boolean forcePreview;
    private boolean pendingPreview;
    private String pending;
    private String lastText = "";

    private final List<String> engineCandidates = new ArrayList<>();
    private int engineIndex;

    private MediaPlayer player;
    private int onlineGeneration;
    private boolean onlineErrorToastShown;

    public VoiceReader(Context context) {
        this.context = context.getApplicationContext();
    }

    public void setEnabled(boolean value) {
        enabled = value;
        if (!value) {
            stop();
        } else if (onlineMode) {
            playNextOnline();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void speak(String text) {
        speakInternal(text, false);
    }

    /** 单条消息点“朗读”：不要求全局自动播报开关已打开。 */
    public void speakPreview(String text) {
        speakInternal(text, true);
    }

    private void speakInternal(String text, boolean preview) {
        String clean = clean(text);
        if (clean.isEmpty()) return;
        main.post(() -> {
            if (!enabled && !preview) return;
            if (preview) forcePreview = true;
            lastText = clean;
            if (onlineMode) {
                speakOnline(clean);
                return;
            }
            if (ready && tts != null) {
                speakSystem(clean);
                forcePreview = false;
                return;
            }
            pending = clean;
            pendingPreview = preview;
            if (!initializing) initSystem();
        });
    }

    public void stop() {
        forcePreview = false;
        pendingPreview = false;
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) {}
        }
        stopOnline();
    }

    public void shutdown() {
        stop();
        if (tts != null) {
            try { tts.shutdown(); } catch (Exception ignored) {}
        }
        tts = null;
        ready = false;
        initializing = false;
        pending = null;
        onlineMode = false;
    }

    // ---------------- 系统 TTS：默认引擎失败后逐个尝试已安装引擎 ----------------

    private void initSystem() {
        if (initializing) return;
        initializing = true;
        engineCandidates.clear();
        engineCandidates.add(null); // 先试系统默认引擎，失败后从当前实例读取已安装引擎
        engineIndex = 0;
        tryNextEngine();
    }

    private void tryNextEngine() {
        if (engineIndex >= engineCandidates.size()) {
            initializing = false;
            switchToOnline();
            return;
        }
        String packageName = engineCandidates.get(engineIndex++);
        try {
            TextToSpeech candidate;
            if (packageName == null) {
                candidate = new TextToSpeech(context, status -> onSystemInit(status));
            } else {
                candidate = new TextToSpeech(context, status -> onSystemInit(status), packageName);
            }
            tts = candidate;
        } catch (Exception ignored) {
            tryNextEngine();
        }
    }

    private void onSystemInit(int status) {
        TextToSpeech current = tts;
        if (current == null) return;
        if (status != TextToSpeech.SUCCESS || !configure(current)) {
            if (engineCandidates.size() == 1) {
                try {
                    for (TextToSpeech.EngineInfo info : current.getEngines()) {
                        if (info != null && info.name != null && !info.name.isEmpty()
                                && !engineCandidates.contains(info.name)) {
                            engineCandidates.add(info.name);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            try { current.shutdown(); } catch (Exception ignored) {}
            if (tts == current) tts = null;
            ready = false;
            tryNextEngine();
            return;
        }
        initializing = false;
        ready = true;
        onlineMode = false;
        if (pending != null && !pending.isEmpty() && (enabled || pendingPreview)) {
            String p = pending;
            boolean preview = pendingPreview;
            pending = null;
            pendingPreview = false;
            speakSystem(p);
            if (preview) forcePreview = false;
        }
    }

    private boolean configure(TextToSpeech engine) {
        int result = TextToSpeech.LANG_NOT_SUPPORTED;
        Locale target = AppLanguage.currentLocale(context);
        if (target == null) target = Locale.getDefault();
        try {
            if (engine.isLanguageAvailable(target) >= TextToSpeech.LANG_AVAILABLE) {
                result = engine.setLanguage(target);
            }
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Locale chinese = Locale.SIMPLIFIED_CHINESE;
                if (engine.isLanguageAvailable(chinese) >= TextToSpeech.LANG_AVAILABLE) {
                    result = engine.setLanguage(chinese);
                } else {
                    result = engine.setLanguage(Locale.getDefault());
                }
            }
        } catch (Exception ignored) {
            return false;
        }
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            return false;
        }
        try {
            engine.setSpeechRate(0.98f);
            engine.setPitch(1.0f);
            if (Build.VERSION.SDK_INT >= 21) {
                engine.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());
            }
            engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String utteranceId) { }
                @Override public void onDone(String utteranceId) { }
                @Override public void onError(String utteranceId) { onSystemTtsError(); }
            });
        } catch (Exception ignored) {
        }
        return true;
    }

    private void switchToOnline() {
        systemShutdown();
        onlineMode = true;
        ready = false;
        initializing = false;
        if (pending != null && !pending.isEmpty() && (enabled || pendingPreview)) {
            String p = pending;
            pending = null;
            pendingPreview = false;
            speakOnline(p);
        }
    }

    private void systemShutdown() {
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) {}
            try { tts.shutdown(); } catch (Exception ignored) {}
        }
        tts = null;
        ready = false;
    }

    private void speakSystem(String text) {
        if (tts == null || !ready) return;
        try {
            List<String> chunks = split(text, 3500);
            for (int i = 0; i < chunks.size(); i++) {
                int result = tts.speak(chunks.get(i),
                        i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD,
                        null, "oss-reply-" + i);
                if (result == TextToSpeech.ERROR) {
                    onSystemTtsError();
                    return;
                }
            }
        } catch (Exception e) {
            onSystemTtsError();
        }
    }

    private void onSystemTtsError() {
        main.post(() -> {
            if ((!enabled && !forcePreview) || onlineMode) return;
            String text = lastText;
            switchToOnline();
            if (!text.isEmpty()) speakOnline(text);
        });
    }

    // ---------------- 在线语音兜底：网关返回 MP3，MediaPlayer 顺序播放 ----------------

    private void speakOnline(String text) {
        List<String> chunks = split(text, ONLINE_CHUNK);
        if (chunks.isEmpty()) return;
        stopOnline();
        onlineQueue.addAll(chunks);
        playNextOnline();
    }

    private void playNextOnline() {
        if (onlineMode && onlineQueue.isEmpty() && player == null) forcePreview = false;
        if ((!enabled && !forcePreview) || !onlineMode || onlineQueue.isEmpty() || player != null) return;
        final String chunk = onlineQueue.remove(0);
        final int generation = onlineGeneration;
        String url = Api.absoluteUrl(Prefs.server(context),
                "/api/tts?text=" + Uri.encode(chunk)
                        + "&lang=" + Uri.encode(ttsLanguage()));
        MediaPlayer mp = new MediaPlayer();
        player = mp;
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            Map<String, String> headers = new HashMap<>();
            String token = Prefs.token(context);
            if (token != null && !token.isEmpty()) headers.put("Authorization", "Bearer " + token);
            mp.setDataSource(context, Uri.parse(url), headers);
            mp.setOnPreparedListener(p -> {
                if (generation != onlineGeneration || (!enabled && !forcePreview)) {
                    releasePlayer(mp);
                    return;
                }
                onlineErrorToastShown = false;
                try { p.start(); } catch (Exception ignored) {}
            });
            mp.setOnCompletionListener(p -> {
                releasePlayer(mp);
                if (player == mp) player = null;
                playNextOnline();
            });
            mp.setOnErrorListener((p, what, extra) -> {
                releasePlayer(mp);
                if (player == mp) player = null;
                onlineError();
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            releasePlayer(mp);
            if (player == mp) player = null;
            onlineError();
        }
    }

    private void onlineError() {
        onlineQueue.clear();
        forcePreview = false;
        if (!onlineErrorToastShown) {
            onlineErrorToastShown = true;
            main.post(() -> Toast.makeText(context,
                    "语音播报暂不可用，请检查网络，或在系统设置安装 TTS 语音引擎",
                    Toast.LENGTH_LONG).show());
        }
    }

    private void stopOnline() {
        onlineGeneration++;
        onlineQueue.clear();
        if (player != null) {
            releasePlayer(player);
            player = null;
        }
    }

    private void releasePlayer(MediaPlayer mp) {
        try { mp.stop(); } catch (Exception ignored) {}
        try { mp.release(); } catch (Exception ignored) {}
    }

    private String ttsLanguage() {
        Locale locale = AppLanguage.currentLocale(context);
        if (locale != null && "en".equalsIgnoreCase(locale.getLanguage())) return "en-US";
        return "zh-CN";
    }

    private List<String> split(String text, int max) {
        List<String> out = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + max, text.length());
            if (end < text.length()) {
                int p = Math.max(text.lastIndexOf('。', end), text.lastIndexOf('\n', end));
                if (p > start + max / 2) end = p + 1;
            }
            String part = text.substring(start, end).trim();
            if (!part.isEmpty()) out.add(part);
            start = end;
        }
        return out;
    }

    private String clean(String text) {
        if (text == null) return "";
        String s = text;
        s = s.replaceAll("(?s)```.*?```", "。");
        s = s.replaceAll("`([^`]*)`", "$1");
        s = s.replaceAll("\\*\\*", "").replaceAll("__", "");
        s = s.replaceAll("(?m)^\\s*#+\\s*", "");
        s = s.replaceAll("\\[([^\\]]+)\\]\\([^\\)]+\\)", "$1");
        s = s.replaceAll("(?m)^\\s*[-*]\\s*", "");
        s = s.replace("思考过程", "").trim();
        return s;
    }
}
