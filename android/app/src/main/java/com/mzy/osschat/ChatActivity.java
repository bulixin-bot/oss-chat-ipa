package com.mzy.osschat;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class ChatActivity extends Activity {
    private String appliedLanguage = "";
    private float appliedFontScale = 1.0f;
    private static final int REQ_IMPORT_DEEPSEEK = 101;
    private static final int REQ_PICK_FILES = 102;
    private static final int REQ_AUDIO_PERMISSION = 103;
    private static final int REQ_PICK_IMAGES = 104;
    private static final int REQ_TAKE_PHOTO = 105;
    // DeepSeek 官方云端内置通道。密钥仅用于当前安装包，反编译仍可提取；公开分发前请改成服务端转发。
    private static final String DEEPSEEK_BUILTIN_KEY = new String(Base64.decode(
            "c2stYWQ3NzhjMDgyMjM1NDliNjlmZTE5NjYwNDJmNDJlN2I=", Base64.NO_WRAP));
    // NVIDIA API Catalog 默认云端 Key。与 DeepSeek 一样只做内置兜底，公开分发前建议改走服务器代理。
    private static final String NVIDIA_BUILTIN_KEY = new String(Base64.decode(
            "bnZhcGktXzNGM3MyMkQ5NGJ2dDl2b0ZYWlNKdW5jYlBOaEVwZUU0ajZmUWxIQjc5SXF4WmNScWt2YVY5dWtiRXlNSHAxWg==",
            Base64.NO_WRAP));
    // Google Gemini 走自己的服务器代理：手机端只带代理令牌，Google Key 不进入 APK。
    private static final String GOOGLE_PROXY_TOKEN = "oss-google-proxy-2026-11";
    private RecyclerView rvChat;
    private ChatAdapter adapter;
    private TextView btnModel;
    private MaterialButton btnMore, btnMute, btnSend, btnTopNew;
    private TextView tvConn, tvHint, tvTopTitle;
    private View inputBar;
    private ImageButton btnPlus, btnVoice;
    private LinearLayout attachmentBar, attachmentChips;
    private int rvBaseBottomPadding;
    private View statusSpacer, drawerStatusSpacer;
    private LinearLayout welcome;
    private CheckBox cbDeepThink, cbWebSearch;
    private EditText etInput;

    private DrawerLayout chatDrawer;
    private View historyDrawer, btnNewChat, btnHistoryClose, historyProfile, btnImportHistory;
    private RecyclerView rvHistory;
    private EditText etHistorySearch;
    private TextView tvHistoryEmpty, tvProfileName, tvProfileAvatar, tvHistoryLegal, tvCheckUpdate;
    private ChatHistoryStore historyStore;
    private HistoryAdapter historyAdapter;
    private String currentConversationId = "";
    private VoiceReader voiceReader;
    private String currentTitle = "";

    private final List<ModelEntry> models = new ArrayList<>();
    private final List<Provider> externalProviders = new ArrayList<>();
    private final List<String> internalModels = new ArrayList<>();
    private String selProvider = "internal";
    private String selModel = "";
    private Api.StreamHandle currentHandle;
    private Call imageCall;
    private boolean streaming = false;
    private boolean webSearchPending = false;
    private int requestSeq = 0;
    private final Map<String, String> promptTranslationCache = new HashMap<>();

    private static final OkHttpClient IMAGE_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build();

    static class Attachment {
        String name;
        String content;
        long bytes;
        String imageDataUri;

        Attachment(String name, String content, long bytes) {
            this(name, content, bytes, null);
        }

        Attachment(String name, String content, long bytes, String imageDataUri) {
            this.name = name;
            this.content = content;
            this.bytes = bytes;
            this.imageDataUri = imageDataUri;
        }

        boolean isImage() {
            return imageDataUri != null && !imageDataUri.isEmpty();
        }
    }

    private final List<Attachment> attachments = new ArrayList<>();
    private Uri pendingCameraUri;
    private SpeechRecognizer speechRecognizer;
    private boolean voiceListening = false;
    private String voiceBase = "";

    static class ModelEntry {
        String providerId;
        String providerName;
        String modelId;
        String displayName;

        ModelEntry(String providerId, String providerName, String modelId, String displayName) {
            this.providerId = providerId;
            this.providerName = providerName;
            this.modelId = modelId;
            this.displayName = displayName;
        }
    }

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        appliedLanguage = AppLanguage.currentTag(this);
        appliedFontScale = Prefs.fontScale(this);
        if (Prefs.token(this).isEmpty()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setContentView(R.layout.activity_chat);
        View root = findViewById(R.id.chatRoot);
        rvChat = findViewById(R.id.rvChat);
        rvBaseBottomPadding = rvChat.getPaddingBottom();
        btnModel = findViewById(R.id.btnModel);
        statusSpacer = findViewById(R.id.statusSpacer);
        drawerStatusSpacer = findViewById(R.id.drawerStatusSpacer);
        btnPlus = findViewById(R.id.btnPlus);
        btnVoice = findViewById(R.id.btnVoice);
        attachmentBar = findViewById(R.id.attachmentBar);
        attachmentChips = findViewById(R.id.attachmentChips);
        btnMore = findViewById(R.id.btnMore);
        btnTopNew = findViewById(R.id.btnTopNew);
        tvTopTitle = findViewById(R.id.tvTopTitle);
        btnMute = findViewById(R.id.btnMute);
        btnSend = findViewById(R.id.btnSend);
        tvConn = findViewById(R.id.tvConn);
        tvHint = findViewById(R.id.tvHint);
        welcome = findViewById(R.id.welcome);
        cbDeepThink = findViewById(R.id.cbDeepThink);
        cbWebSearch = findViewById(R.id.cbWebSearch);
        etInput = findViewById(R.id.etInput);
        inputBar = findViewById(R.id.inputBar);

        chatDrawer = (DrawerLayout) root;
        historyDrawer = findViewById(R.id.historyDrawer);
        btnNewChat = findViewById(R.id.btnNewChat);
        btnImportHistory = findViewById(R.id.btnImportHistory);
        btnHistoryClose = findViewById(R.id.btnHistoryClose);
        historyProfile = findViewById(R.id.historyProfile);
        rvHistory = findViewById(R.id.rvHistory);
        etHistorySearch = findViewById(R.id.etHistorySearch);
        tvHistoryEmpty = findViewById(R.id.tvHistoryEmpty);
        tvProfileName = findViewById(R.id.tvProfileName);
        tvProfileAvatar = findViewById(R.id.tvProfileAvatar);
        GlassUi.applyChat(root, findViewById(R.id.chatContent), findViewById(R.id.chatToolbar),
                findViewById(R.id.inputCapsule), historyDrawer, welcome);
        tvHistoryLegal = findViewById(R.id.tvHistoryLegal);
        tvCheckUpdate = findViewById(R.id.tvCheckUpdate);
        tvCheckUpdate.setText(getString(R.string.ui_check_update_current, BuildConfig.VERSION_NAME));
        historyStore = new ChatHistoryStore(this);
        historyAdapter = new HistoryAdapter(this, new HistoryAdapter.Listener() {
            @Override public void onClick(ChatHistoryStore.Conversation conversation) {
                loadConversation(conversation);
            }

            @Override public void onLongClick(ChatHistoryStore.Conversation conversation) {
                confirmDeleteConversation(conversation);
            }
        });
        rvHistory.setLayoutManager(new LinearLayoutManager(this));
        rvHistory.setAdapter(historyAdapter);
        tvProfileName.setText(Prefs.email(this).isEmpty() ? getString(R.string.ui_default_user) : Prefs.email(this));
        tvProfileAvatar.setText(initialOf(Prefs.email(this)));

        int initialTop = statusBarHeight();
        if (initialTop <= 0) initialTop = dp(24);
        setSpacerHeight(statusSpacer, initialTop);
        setSpacerHeight(drawerStatusSpacer, initialTop);
        applyStatusBarPadding(findViewById(R.id.chatContent));
        historyDrawer.post(() -> {
            int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.86f);
            historyDrawer.getLayoutParams().width = w;
            historyDrawer.requestLayout();
        });
        installHeaderOverlay();
        voiceReader = new VoiceReader(this);
        voiceReader.setEnabled(Prefs.voiceEnabled(this));
        updateVoiceButton();

        adapter = new ChatAdapter();
        rvChat.setLayoutManager(new LinearLayoutManager(this));
        rvChat.setAdapter(adapter);
        adapter.setOnImageLoaded(() -> {
            if (rvChat == null || adapter == null) return;
            LinearLayoutManager lm = (LinearLayoutManager) rvChat.getLayoutManager();
            if (lm != null && lm.findLastVisibleItemPosition() >= adapter.getItemCount() - 2) {
                scrollChatToBottom();
            }
        });

        adapter.setOnMessageActionListener(new ChatAdapter.OnMessageActionListener() {
            @Override public void onRegenerate(int position) {
                regenerateFrom(position);
            }

            @Override public void onSpeak(String text) {
                if (voiceReader != null) voiceReader.speakPreview(text);
            }
        });

        cbDeepThink.setChecked(Prefs.deepThink(this));
        cbWebSearch.setChecked(Prefs.webSearch(this));
        cbDeepThink.setOnCheckedChangeListener((v, checked) -> {
            Prefs.setDeepThink(this, checked);
            updateHint();
        });
        cbWebSearch.setOnCheckedChangeListener((v, checked) -> {
            Prefs.setWebSearch(this, checked);
            updateHint();
        });

        selProvider = Prefs.selectedProvider(this);
        selModel = Prefs.selectedModel(this);

        btnModel.setOnClickListener(v -> showModelPicker());
        btnPlus.setOnClickListener(v -> showAttachMenu());
        btnVoice.setOnClickListener(v -> toggleVoiceInput());
        btnMore.setOnClickListener(v -> openHistory());
        btnTopNew.setOnClickListener(v -> newConversation());
        btnMute.setOnClickListener(v -> toggleVoice());
        btnNewChat.setOnClickListener(v -> newConversation());
        btnImportHistory.setOnClickListener(v -> showDeepSeekImportDialog());
        btnHistoryClose.setOnClickListener(v -> chatDrawer.closeDrawer(historyDrawer));
        historyProfile.setOnClickListener(v -> openSettings());
        tvHistoryLegal.setOnClickListener(v -> showLegalDialog());
        tvCheckUpdate.setOnClickListener(v -> UpdateManager.check(this, true));
        etHistorySearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override public void afterTextChanged(Editable s) {
                reloadHistory(s == null ? "" : s.toString());
            }
        });
        btnSend.setOnClickListener(v -> {
            if (streaming) {
                stopStreaming();
            } else {
                sendMessage();
            }
        });
        etInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });
        etInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override public void afterTextChanged(Editable s) {
                updateComposerButtons();
            }
        });

        externalProviders.addAll(Prefs.providers(this));
        seedFreeCloudProvider();
        seedDeepSeekCloudProvider();
        seedOvhCloudProvider();
        seedNvidiaCloudProvider();
        seedGoogleCloudProvider();
        seedPollinationsImageProvider();
        removeGoogleImageProvider();
        welcome.setVisibility(View.VISIBLE);
        refreshAllModels();
        updateHint();
        updateTopTitle();
        updateComposerButtons();
        UpdateManager.check(this);
    }

    /**
     * 首次升级时内置一个免 Key 的第三方免费通道，避免必须依赖自有服务器或本地 Ollama。
     * 只注入一次；用户之后删除或换成智谱/Gemini/Groq 等 provider 都不会被反复加回来。
     */
    private void seedFreeCloudProvider() {
        if (Prefs.freeCloudSeeded(this)) return;
        Prefs.setFreeCloudSeeded(this, true);
        boolean hadProviders = !externalProviders.isEmpty();
        boolean hasFree = false;
        for (Provider existing : externalProviders) {
            if ("free-pollinations".equals(existing.id)) {
                hasFree = true;
                break;
            }
        }
        if (!hasFree) {
            Provider p = new Provider("free-pollinations", "Pollinations 免费云端",
                    "https://text.pollinations.ai/openai", "");
            p.models.add("openai-fast");
            externalProviders.add(p);
            Prefs.saveProviders(this, externalProviders);
            if (!hadProviders) {
                selProvider = p.id;
                selModel = "openai-fast";
                Prefs.setSelected(this, selProvider, selModel);
            }
        }
    }

    /**
     * 内置 DeepSeek 官方云端：无需用户再填 Base URL 和 Key，直接可选 V4 Pro / V4.1。
     * 只注入一次；用户删除后不会被反复加回来。
     */
    private void seedDeepSeekCloudProvider() {
        if (!Prefs.deepSeekCloudSeeded(this)) {
            Prefs.setDeepSeekCloudSeeded(this, true);
            boolean hasDeepSeek = false;
            for (Provider existing : externalProviders) {
                if ("deepseek-official".equals(existing.id)) {
                    hasDeepSeek = true;
                    existing.name = "DeepSeek 官方云端";
                    existing.baseUrl = "https://api.deepseek.com/v1";
                    if (existing.apiKey == null || existing.apiKey.trim().isEmpty()) {
                        existing.apiKey = DEEPSEEK_BUILTIN_KEY;
                    }
                    if (existing.models.isEmpty()) {
                        existing.models.add("deepseek-v4-pro");
                        existing.models.add("deepseek-flash");
                    }
                    break;
                }
            }
            if (!hasDeepSeek) {
                Provider p = new Provider("deepseek-official", "DeepSeek 官方云端",
                        "https://api.deepseek.com/v1", DEEPSEEK_BUILTIN_KEY);
                p.models.add("deepseek-v4-pro");
                p.models.add("deepseek-flash");
                externalProviders.add(p);
            }
            Prefs.saveProviders(this, externalProviders);
        }

        // 老版本默认停在 Pollinations 或 internal；做一次迁移，避免国内网络解析不了
        // text.pollinations.ai 时还默认走免费通道。用户自己选过其它外部接口则不强行改。
        if (!Prefs.deepSeekDefaultMigrated(this)) {
            Prefs.setDeepSeekDefaultMigrated(this, true);
            boolean hasDeepSeek = false;
            for (Provider p : externalProviders) {
                if ("deepseek-official".equals(p.id)) {
                    hasDeepSeek = true;
                    break;
                }
            }
            if (hasDeepSeek && (selProvider.isEmpty() || "internal".equals(selProvider)
                    || "free-pollinations".equals(selProvider))) {
                selProvider = "deepseek-official";
                selModel = "deepseek-v4-pro";
                Prefs.setSelected(this, selProvider, selModel);
            }
        }
    }

    /**
     * Google Gemini：内置 Key，走官方 OpenAI 兼容入口。国内直连可能不可达，需要网络环境。
     */
    private void seedGoogleCloudProvider() {
        boolean first = !Prefs.googleCloudSeeded(this);
        if (first) Prefs.setGoogleCloudSeeded(this, true);
        Provider google = null;
        for (Provider p : externalProviders) {
            if ("google-cloud".equals(p.id)) {
                google = p;
                break;
            }
        }
        if (google == null) {
            if (!first) return;
            google = new Provider("google-cloud", "Google Gemini 云端",
                    "https://siliconnel.top/oss-api/api/google", GOOGLE_PROXY_TOKEN);
            externalProviders.add(google);
        }
        google.name = "Google Gemini 云端";
        google.baseUrl = "https://siliconnel.top/oss-api/api/google";
        google.apiKey = GOOGLE_PROXY_TOKEN;
        String[] models = {
                "gemini-3.6-flash",
                "gemini-3.5-flash",
                "gemini-3.1-flash-lite"
        };
        for (String model : models) {
            if (!google.models.contains(model)) google.models.add(model);
        }
        Prefs.saveProviders(this, externalProviders);
    }

    /** 彻底清掉旧版本里已经落盘的 Google 生图 provider，避免升级后它还留在选择器里。 */
    private void removeGoogleImageProvider() {
        boolean removed = false;
        for (int i = externalProviders.size() - 1; i >= 0; i--) {
            if ("google-image".equals(externalProviders.get(i).id)) {
                externalProviders.remove(i);
                removed = true;
            }
        }
        if (removed) Prefs.saveProviders(this, externalProviders);
    }

    /**
     * NVIDIA API Catalog：内置 Key 的默认云端模型。模型经过筛选，避开 embedding / guard /
     * safety / 视频检测这类非聊天模型，避免模型选择器被灌满。
     */
    private void seedNvidiaCloudProvider() {
        boolean first = !Prefs.nvidiaCloudSeeded(this);
        if (first) Prefs.setNvidiaCloudSeeded(this, true);
        Provider nvidia = null;
        for (Provider p : externalProviders) {
            if ("nvidia-cloud".equals(p.id)) {
                nvidia = p;
                break;
            }
        }
        if (nvidia == null) {
            if (!first) return; // 用户主动删除后不再塞回来
            nvidia = new Provider("nvidia-cloud", "NVIDIA 云端",
                    "https://integrate.api.nvidia.com/v1", NVIDIA_BUILTIN_KEY);
            externalProviders.add(nvidia);
        }
        nvidia.name = "NVIDIA 云端";
        nvidia.baseUrl = "https://integrate.api.nvidia.com/v1";
        if (nvidia.apiKey == null || nvidia.apiKey.trim().isEmpty()) {
            nvidia.apiKey = NVIDIA_BUILTIN_KEY;
        }
        String[] models = {
                "nvidia/nemotron-3-ultra-550b-a55b",
                "nvidia/nemotron-3.5-super-vl-120b-a12b",
                "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning",
                "poolside/laguna-xs-2.1",
                "stepfun-ai/step-5-preview",
                "minimaxai/minimax-m3.1-flash"
        };
        for (String model : models) {
            if (!nvidia.models.contains(model)) nvidia.models.add(model);
        }
        Prefs.saveProviders(this, externalProviders);
    }

    /**
     * OVHcloud 匿名 AI Endpoints：无需 Key，免费模型可作为断网/限流时的备用通道。
     * 每个模型约 2 RPM/IP，适合轻量试用，不适合高频使用。
     */
    private void seedOvhCloudProvider() {
        boolean first = !Prefs.ovhCloudSeeded(this);
        if (first) Prefs.setOvhCloudSeeded(this, true);
        Provider ovh = null;
        for (Provider p : externalProviders) {
            if ("ovh-free".equals(p.id)) {
                ovh = p;
                break;
            }
        }
        if (ovh == null) {
            if (!first) return; // 用户主动删除过就不再塞回来
            ovh = new Provider("ovh-free", "OVHcloud 免费（免 Key）",
                    "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1", "");
            externalProviders.add(ovh);
        }
        String[] models = {
                "Qwen3.5-397B-A17B", "DeepSeek-V4.1-Flash-1017", "gpt-oss-120b", "Qwen3.5-9B",
                "Mistral-Small-3.2-24B-Instruct-2506", "Qwen3.6-27B"
        };
        // OVH 的 /models 会把 embedding、translate、vision 等全部混进来；这里固定成精选列表，
        // 避免模型选择器被二十多个非聊天模型灌满。
        ovh.models.clear();
        for (String model : models) ovh.models.add(model);
        Prefs.saveProviders(this, externalProviders);
    }

    /**
     * Pollinations 免费生图：不需要 Key，按提示词生成图片。
     * 同一后端提供多个免费风格入口，方便在模型选择器里直接切换“生图模型”。
     */
    private void seedPollinationsImageProvider() {
        if (Prefs.imageCloudSeeded(this)) return;
        Prefs.setImageCloudSeeded(this, true);
        Provider image = null;
        for (Provider p : externalProviders) {
            if ("pollinations-image".equals(p.id)) {
                image = p;
                break;
            }
        }
        if (image == null) {
            image = new Provider("pollinations-image", "Pollinations 免费生图",
                    "https://image.pollinations.ai", "");
            externalProviders.add(image);
        }
        image.name = "Pollinations 免费生图";
        image.baseUrl = "https://image.pollinations.ai";
        image.apiKey = "";
        image.models.clear();
        image.models.add("sana");
        image.models.add("sana-anime");
        image.models.add("sana-photo");
        image.models.add("sana-illustration");
        Prefs.saveProviders(this, externalProviders);
    }

    private void showDeepSeekImportDialog() {
        DsDialog.message(this, "从 DeepSeek 导入对话",
                "在 DeepSeek 里依次打开：设置 → 数据管理 → 导出所有历史对话，下载导出的 ZIP。\n\n"
                        + "这里也支持直接选择 JSON。导入只读取本机文件里的对话文本，不会上传到服务器；"
                        + "导入的记录会出现在当前历史抽屉里。",
                "选择文件", dialog -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                            "application/zip", "application/x-zip-compressed",
                            "application/json", "text/json", "text/plain"
                    });
                    try {
                        startActivityForResult(i, REQ_IMPORT_DEEPSEEK);
                    } catch (Exception e) {
                        Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
                    }
                }, false);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                                     int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_AUDIO_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startVoiceInput();
            } else {
                Toast.makeText(this, "需要录音权限才能语音输入", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_FILES) {
            if (resultCode == RESULT_OK && data != null) collectPickedUris(data, false);
            return;
        }
        if (requestCode == REQ_PICK_IMAGES) {
            if (resultCode == RESULT_OK && data != null) collectPickedUris(data, true);
            return;
        }
        if (requestCode == REQ_TAKE_PHOTO) {
            Uri uri = pendingCameraUri;
            pendingCameraUri = null;
            if (resultCode == RESULT_OK && uri != null) collectCameraPhoto(uri);
            return;
        }
        if (requestCode != REQ_IMPORT_DEEPSEEK || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        Toast.makeText(this, "正在解析 DeepSeek 导出文件…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            DeepSeekImporter.Result result = DeepSeekImporter.importUri(this, uri);
            runOnUiThread(() -> showImportResult(result));
        }, "deepseek-import").start();
    }

    private void showAttachMenu() {
        DsDialog.list(this, "发送图片或文件",
                new String[]{"拍照", "从相册选择", "选择文件"}, index -> {
                    if (index == 0) takePhoto();
                    else if (index == 1) pickImages();
                    else pickFiles();
                }, -1);
    }

    private void takePhoto() {
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        try {
            File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (dir == null) dir = getCacheDir();
            if (!dir.exists()) dir.mkdirs();
            File photo = new File(dir, "oss_chat_" + System.currentTimeMillis() + ".jpg");
            pendingCameraUri = FileProvider.getUriForFile(this,
                    getPackageName() + ".fileprovider", photo);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, pendingCameraUri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(intent, REQ_TAKE_PHOTO);
        } catch (Exception e) {
            pendingCameraUri = null;
            Toast.makeText(this, "无法打开相机：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void pickImages() {
        Intent intent;
        if (Build.VERSION.SDK_INT >= 33) {
            // 系统相册选择器，避免落到 MIUI 的“安全访问”文件管理器
            intent = new Intent(MediaStore.ACTION_PICK_IMAGES);
            intent.setType("image/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            intent.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 10);
        } else {
            intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        try {
            startActivityForResult(intent, REQ_PICK_IMAGES);
        } catch (Exception first) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("image/*");
            fallback.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try {
                startActivityForResult(fallback, REQ_PICK_IMAGES);
            } catch (Exception e) {
                Toast.makeText(this, "无法打开相册：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void pickFiles() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(intent, REQ_PICK_FILES);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开文件选择器：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void collectPickedUris(Intent data, boolean images) {
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                Uri uri = data.getClipData().getItemAt(i).getUri();
                if (uri != null) uris.add(uri);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        Toast.makeText(this, images ? "正在读取图片…" : "正在读取文件…", Toast.LENGTH_SHORT).show();
        collectUris(uris, images);
    }

    private void collectCameraPhoto(Uri uri) {
        collectUris(java.util.Collections.singletonList(uri), true);
    }

    private void collectUris(List<Uri> uris, boolean images) {
        new Thread(() -> {
            List<Attachment> added = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            for (Uri uri : uris) {
                if (attachments.size() + added.size() >= 5) {
                    errors.add("最多同时上传 5 个附件");
                    break;
                }
                try {
                    added.add(readAttachment(uri));
                } catch (Exception e) {
                    String message = e.getMessage();
                    errors.add(message == null || message.isEmpty() ? "读取失败" : message);
                }
            }
            runOnUiThread(() -> {
                if (isFinishing()) return;
                attachments.addAll(added);
                refreshAttachmentChips();
                updateComposerButtons();
                if (!errors.isEmpty()) {
                    Toast.makeText(this, errors.get(0), Toast.LENGTH_LONG).show();
                }
                if (!added.isEmpty()) {
                    Toast.makeText(this, "已添加 " + added.size() + " 个" + (images ? "图片" : "文件"),
                            Toast.LENGTH_SHORT).show();
                }
            });
        }, "attachment-read").start();
    }

    private Attachment readAttachment(Uri uri) throws Exception {
        String name = "未命名文件";
        long size = -1;
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIndex >= 0) name = cursor.getString(nameIndex);
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex);
            }
        } catch (Exception ignored) {
        }
        if (name == null || name.trim().isEmpty() || "未命名文件".equals(name)) {
            String last = uri.getLastPathSegment();
            if (last != null && !last.trim().isEmpty()) name = last;
        }
        if (name == null || name.trim().isEmpty()) name = "未命名文件";
        String mime = getContentResolver().getType(uri);
        boolean image = isImageLike(name, mime);
        if (!image && !isTextLike(name, mime)) {
            throw new Exception("暂不支持“" + name + "”，请上传图片或 txt / md / csv / json / 代码等文本文件");
        }
        long max = image ? 8L * 1024 * 1024 : 512 * 1024;
        if (size > max) {
            throw new Exception("“" + name + "”超过 " + (image ? "8MB" : "512KB") + "，请换小一点的文件");
        }
        byte[] bytes;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new Exception("无法读取“" + name + "”");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            long total = 0;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > max) {
                    throw new Exception("“" + name + "”超过 " + (image ? "8MB" : "512KB") + "，请换小一点的文件");
                }
                out.write(buffer, 0, read);
            }
            bytes = out.toByteArray();
        }
        if (image) {
            return readImageAttachment(name, bytes);
        }
        String content = decodeText(bytes);
        if (content.trim().isEmpty()) throw new Exception("“" + name + "”没有可读取的文字");
        if (content.length() > 50000) {
            content = content.substring(0, 50000) + "\n\n[文件较长，以上为前 50000 字]";
        }
        return new Attachment(name, content, bytes.length);
    }

    private boolean isImageLike(String name, String mime) {
        if (mime != null && mime.startsWith("image/")) return true;
        String lower = name == null ? "" : name.toLowerCase();
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".bmp")
                || lower.endsWith(".heic") || lower.endsWith(".heif");
    }

    private Attachment readImageAttachment(String name, byte[] raw) throws Exception {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(raw, 0, raw.length, options);
        int maxSide = Math.max(options.outWidth, options.outHeight);
        int sample = 1;
        while (maxSide / sample > 1600) sample *= 2;
        options.inJustDecodeBounds = false;
        options.inSampleSize = sample;
        Bitmap bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.length, options);
        if (bitmap == null) throw new Exception("无法解析“" + name + "”这张图片");
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int limit = 1280;
        if (Math.max(width, height) > limit) {
            float scale = limit / (float) Math.max(width, height);
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                    Math.max(1, (int) (width * scale)), Math.max(1, (int) (height * scale)), true);
            if (scaled != bitmap) bitmap.recycle();
            bitmap = scaled;
        }
        ByteArrayOutputStream jpg = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, jpg);
        bitmap.recycle();
        byte[] jpeg = jpg.toByteArray();
        String dataUri = "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP);
        return new Attachment(name, "", raw.length, dataUri);
    }

    private boolean isTextLike(String name, String mime) {
        String lower = name.toLowerCase();
        if (lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".markdown")
                || lower.endsWith(".csv") || lower.endsWith(".json") || lower.endsWith(".jsonl")
                || lower.endsWith(".xml") || lower.endsWith(".yaml") || lower.endsWith(".yml")
                || lower.endsWith(".log") || lower.endsWith(".ini") || lower.endsWith(".conf")
                || lower.endsWith(".java") || lower.endsWith(".kt") || lower.endsWith(".py")
                || lower.endsWith(".js") || lower.endsWith(".ts") || lower.endsWith(".html")
                || lower.endsWith(".htm") || lower.endsWith(".css") || lower.endsWith(".sql")
                || lower.endsWith(".sh") || lower.endsWith(".bat") || lower.endsWith(".ps1")
                || lower.endsWith(".c") || lower.endsWith(".h") || lower.endsWith(".cpp")
                || lower.endsWith(".hpp") || lower.endsWith(".go") || lower.endsWith(".rs")
                || lower.endsWith(".vue") || lower.endsWith(".srt") || lower.endsWith(".vtt")) {
            return true;
        }
        if (mime != null && (mime.startsWith("text/")
                || mime.equals("application/json") || mime.equals("application/xml")
                || mime.equals("application/x-yaml"))) {
            return true;
        }
        return false;
    }

    private String decodeText(byte[] bytes) {
        String utf8 = new String(bytes, StandardCharsets.UTF_8);
        int bad = 0;
        for (int i = 0; i < utf8.length(); i++) if (utf8.charAt(i) == '\uFFFD') bad++;
        if (bad > Math.max(3, utf8.length() / 100)) {
            utf8 = new String(bytes, Charset.forName("GB18030"));
        }
        if (utf8.startsWith("\uFEFF")) utf8 = utf8.substring(1);
        return utf8;
    }

    private void refreshAttachmentChips() {
        if (attachmentChips == null || attachmentBar == null) return;
        attachmentChips.removeAllViews();
        attachmentBar.setVisibility(attachments.isEmpty() ? View.GONE : View.VISIBLE);
        for (int i = 0; i < attachments.size(); i++) {
            final int index = i;
            Attachment attachment = attachments.get(i);
            TextView chip = new TextView(this);
            chip.setText((attachment.isImage() ? "🖼 " : "📄 ") + attachment.name + "  ✕");
            chip.setTextSize(12);
            chip.setTextColor(0xFFC7CBD3);
            chip.setSingleLine(true);
            chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chip.setMaxWidth(dp(220));
            chip.setPadding(dp(10), dp(6), dp(10), dp(6));
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setOnClickListener(v -> {
                if (index >= 0 && index < attachments.size()) {
                    attachments.remove(index);
                    refreshAttachmentChips();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            chip.setLayoutParams(lp);
            attachmentChips.addView(chip);
        }
        updateHint();
    }

    private String attachmentContext() {
        if (attachments.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        boolean hasText = false;
        for (Attachment attachment : attachments) {
            if (!attachment.isImage()) { hasText = true; break; }
        }
        if (!hasText) return "";
        sb.append("用户本次上传了以下文件。请结合文件内容回答；如果内容与问题无关，请忽略。\n");
        int budget = 110000;
        for (Attachment attachment : attachments) {
            if (attachment.isImage()) continue;
            String content = attachment.content;
            if (content.length() > budget) {
                content = content.substring(0, Math.max(0, budget)) + "\n[附件内容过长，已截断]";
            }
            sb.append("\n===== 文件：").append(attachment.name).append(" =====\n");
            sb.append(content).append("\n");
            budget -= Math.min(content.length(), budget);
            if (budget <= 0) {
                sb.append("\n[其余附件因总长度限制未放入上下文]\n");
                break;
            }
        }
        return sb.toString();
    }

    private void showImportResult(DeepSeekImporter.Result result) {
        if (isFinishing()) return;
        if (!result.error.isEmpty()) {
            DsDialog.message(this, "没有导入",
                    result.error + "\n\n请确认选择的是 DeepSeek 官方导出的 ZIP 或 JSON。",
                    "知道了", null, false);
            return;
        }
        int n = result.conversations.size();
        DsDialog.message(this, "找到 " + n + " 个对话",
                "要导入到本机历史记录吗？\n\n相同标题和内容的对话会自动跳过，不会重复导入。",
                "导入", dialog -> performDeepSeekImport(result), false);
    }

    private void performDeepSeekImport(DeepSeekImporter.Result result) {
        int added = 0;
        int skipped = 0;
        for (DeepSeekImporter.ImportedConversation c : result.conversations) {
            if (historyStore.importConversation(c.title, c.messagesJson, c.createdAt, c.updatedAt)) added++;
            else skipped++;
        }
        reloadHistory(etHistorySearch.getText() == null ? "" : etHistorySearch.getText().toString());
        String msg = "已导入 " + added + " 个对话";
        if (skipped > 0) msg += "，跳过 " + skipped + " 个重复对话";
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        if (!chatDrawer.isDrawerOpen(historyDrawer)) chatDrawer.openDrawer(historyDrawer);
    }

    private void toggleVoice() {
        boolean enabled = !Prefs.voiceEnabled(this);
        Prefs.setVoiceEnabled(this, enabled);
        if (voiceReader != null) voiceReader.setEnabled(enabled);
        updateVoiceButton();
        if (enabled) {
            Toast.makeText(this, "语音播报已开启，回复完成后自动朗读", Toast.LENGTH_SHORT).show();
            String last = lastAssistantText();
            if (!last.isEmpty()) speakReply(last);
        } else {
            if (voiceReader != null) voiceReader.stop();
            Toast.makeText(this, "语音播报已关闭", Toast.LENGTH_SHORT).show();
        }
    }

    private String lastAssistantText() {
        if (adapter == null) return "";
        for (int i = adapter.data().size() - 1; i >= 0; i--) {
            Msg m = adapter.data().get(i);
            if ("assistant".equals(m.role) && m.content != null && !m.content.trim().isEmpty()) {
                return m.content;
            }
        }
        return "";
    }

    private void toggleVoiceInput() {
        if (voiceListening) {
            stopVoiceInput();
            return;
        }
        if (streaming) {
            Toast.makeText(this, "正在生成回答，请稍后再用语音输入", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "当前设备没有可用的语音识别服务", Toast.LENGTH_SHORT).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO_PERMISSION);
            return;
        }
        startVoiceInput();
    }

    private void startVoiceInput() {
        ensureSpeechRecognizer();
        if (speechRecognizer == null) return;
        if (voiceReader != null) voiceReader.stop();
        String current = etInput.getText() == null ? "" : etInput.getText().toString();
        voiceBase = current.isEmpty() || current.endsWith(" ") || current.endsWith("\n")
                ? current : current + " ";
        voiceListening = true;
        updateComposerButtons();
        tvHint.setText("正在听，请说话…");
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try {
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            resetVoiceInput();
            Toast.makeText(this, "无法启动语音识别：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void stopVoiceInput() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.stopListening();
            } catch (Exception ignored) {
            }
        }
        resetVoiceInput();
        tvHint.setText("已停止语音输入");
    }

    private void resetVoiceInput() {
        voiceListening = false;
        updateComposerButtons();
    }

    private void ensureSpeechRecognizer() {
        if (speechRecognizer != null) return;
        try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {
                    tvHint.setText("正在听，请说话…");
                }

                @Override public void onBeginningOfSpeech() {
                }

                @Override public void onRmsChanged(float rmsdB) {
                }

                @Override public void onBufferReceived(byte[] buffer) {
                }

                @Override public void onEndOfSpeech() {
                    tvHint.setText("正在识别…");
                }

                @Override public void onError(int error) {
                    if (!voiceListening) return;
                    String message;
                    if (error == SpeechRecognizer.ERROR_NO_MATCH) message = "没有听清，请再说一遍";
                    else if (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) message = "没有说话，语音输入已结束";
                    else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) message = "没有录音权限";
                    else message = "语音识别失败（" + error + "）";
                    resetVoiceInput();
                    tvHint.setText("语音输入未完成");
                    Toast.makeText(ChatActivity.this, message, Toast.LENGTH_SHORT).show();
                }

                @Override public void onResults(Bundle results) {
                    applyVoiceResults(results, true);
                    resetVoiceInput();
                    tvHint.setText("语音已转成文字，可继续修改或发送");
                }

                @Override public void onPartialResults(Bundle results) {
                    applyVoiceResults(results, false);
                }

                @Override public void onEvent(int eventType, Bundle params) {
                }
            });
        } catch (Exception e) {
            speechRecognizer = null;
            Toast.makeText(this, "无法初始化语音识别：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void applyVoiceResults(Bundle results, boolean finalResult) {
        if (results == null) return;
        java.util.ArrayList<String> matches =
                results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) return;
        String spoken = matches.get(0);
        if (spoken == null || spoken.trim().isEmpty()) return;
        String merged = voiceBase + spoken.trim();
        etInput.setText(merged);
        etInput.setSelection(merged.length());
        if (!finalResult) updateComposerButtons();
    }

    private void updateVoiceButton() {
        boolean enabled = Prefs.voiceEnabled(this);
        if (btnMute != null) {
            btnMute.setText(enabled ? "🔊" : "🔇");
            btnMute.setContentDescription(enabled ? "关闭语音播报" : "开启语音播报");
        }
    }

    private void speakReply(String text) {
        if (voiceReader == null || !Prefs.voiceEnabled(this)) return;
        if (text == null || text.trim().isEmpty()) return;
        voiceReader.speak(text);
    }

    /**
     * 顶部栏直接使用布局内的 chatToolbar，避免 addContentView 浮层覆盖第一条聊天消息。
     * 状态栏适配由 applyStatusBarPadding(root) 统一处理。
     */
    private void installHeaderOverlay() {
        View toolbar = findViewById(R.id.chatToolbar);
        if (toolbar != null) toolbar.setVisibility(View.VISIBLE);
    }

    private int statusBarHeight() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
                if (insets != null) return insets.getInsets(WindowInsets.Type.statusBars()).top;
            }
            int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (id > 0) return getResources().getDimensionPixelSize(id);
        } catch (Exception ignored) {
        }
        return 0;
    }

    private void setSpacerHeight(View spacer, int height) {
        if (spacer == null) return;
        ViewGroup.LayoutParams lp = spacer.getLayoutParams();
        if (lp == null) return;
        if (lp.height != height) {
            lp.height = Math.max(0, height);
            spacer.setLayoutParams(lp);
        }
    }

    private void applyStatusBarPadding(View root) {
        int pl = root.getPaddingLeft();
        int pt = root.getPaddingTop();
        int pr = root.getPaddingRight();
        int pb = root.getPaddingBottom();
        final int[] barsBottom = {0};
        final int[] imeBottom = {0};
        final boolean[] fallbackApplied = {false};
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            barsBottom[0] = bars.bottom;
            imeBottom[0] = ime.bottom;
            int top = bars.top > 0 ? bars.top : statusBarHeight();
            if (top <= 0) top = dp(24);
            setSpacerHeight(statusSpacer, top);
            setSpacerHeight(drawerStatusSpacer, top);
            // 给聊天内容整体留出键盘高度，输入条不会被 IME 盖住；
            // 系统已经 resize 窗口时这里拿到的 ime 可能为 0，交给下面的 visible frame 兜底。
            int bottom = Math.max(bars.bottom, ime.bottom);
            v.setPadding(pl, pt, pr, pb + bottom);
            fallbackApplied[0] = false;
            int imeShift = Math.max(0, ime.bottom - bars.bottom);
            if (inputBar != null) inputBar.setTranslationY(0);
            if (rvChat != null) {
                rvChat.setPadding(rvChat.getPaddingLeft(), rvChat.getPaddingTop(),
                        rvChat.getPaddingRight(), rvBaseBottomPadding + imeShift);
            }
            if (ime.bottom > 0 && rvChat != null && adapter != null
                    && adapter.data().size() > 0) {
                rvChat.post(() -> rvChat.scrollToPosition(adapter.data().size() - 1));
            }
            return insets;
        });
        // 部分 ROM 在 edge-to-edge + adjustResize 下不派发 IME inset，
        // 用窗口可见区域兜底，确保输入框始终在键盘上方。
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (imeBottom[0] > 0) return;
            Rect frame = new Rect();
            root.getWindowVisibleDisplayFrame(frame);
            int screenHeight = root.getRootView().getHeight();
            int keyboardHeight = screenHeight - frame.bottom;
            if (keyboardHeight > dp(120)) {
                v_setBottomPadding(root, pl, pt, pr, pb + keyboardHeight);
                fallbackApplied[0] = true;
            } else if (fallbackApplied[0]) {
                v_setBottomPadding(root, pl, pt, pr, pb + barsBottom[0]);
                fallbackApplied[0] = false;
            }
        });
        root.requestApplyInsets();
    }

    private void v_setBottomPadding(View view, int left, int top, int right, int bottom) {
        if (view.getPaddingBottom() != bottom) {
            view.setPadding(left, top, right, bottom);
        }
    }

    private void logoutAndClearHistory() {
        currentConversationId = "";
        currentTitle = "";
        try {
            if (historyStore != null) historyStore.clearAll();
        } catch (Exception ignored) {
        }
        Prefs.logout(this);
    }

    private void openHistory() {
        hideKeyboard();
        if (!currentConversationId.isEmpty()) saveCurrentConversation();
        etHistorySearch.setText("");
        reloadHistory("");
        chatDrawer.openDrawer(historyDrawer);
    }

    private void reloadHistory(String query) {
        if (historyStore == null) return;
        List<ChatHistoryStore.Conversation> rows = historyStore.list(query);
        historyAdapter.setCurrentId(currentConversationId);
        historyAdapter.setConversations(rows);
        boolean empty = rows.isEmpty();
        tvHistoryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvHistory.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvHistoryEmpty.setText(query == null || query.trim().isEmpty()
                ? getString(R.string.ui_no_history) : getString(R.string.ui_no_match));
    }

    private void loadConversation(ChatHistoryStore.Conversation c) {
        if (streaming) stopStreaming();
        currentConversationId = c.id;
        currentTitle = c.title;
        updateTopTitle();
        adapter.data().clear();
        try {
            JSONArray arr = new JSONArray(historyStore.messages(c.id));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String role = o.optString("role", "");
                String content = o.optString("content", "");
                String reasoning = o.optString("reasoning", "");
                String imageUrl = o.optString("imageUrl", "");
                if (role.isEmpty()) continue;
                if (content.trim().isEmpty() && reasoning.trim().isEmpty() && imageUrl.trim().isEmpty()) continue;
                Msg m = new Msg(role, content);
                m.reasoning = reasoning;
                m.imageUrl = imageUrl;
                m.streaming = false;
                adapter.data().add(m);
            }
        } catch (Exception ignored) {
        }
        adapter.notifyDataSetChanged();
        welcome.setVisibility(adapter.data().isEmpty() ? View.VISIBLE : View.GONE);
        historyAdapter.setCurrentId(currentConversationId);
        if (!adapter.data().isEmpty()) {
            scrollChatToBottom();
        }
        etInput.setText("");
        chatDrawer.closeDrawer(historyDrawer);
        updateHint();
    }

    private void confirmDeleteConversation(ChatHistoryStore.Conversation c) {
        DsDialog.message(this, getString(R.string.ui_delete_chat_title),
                getString(R.string.ui_delete_chat_body, c.title),
                getString(R.string.ui_delete), dialog -> {
                    if (c.id.equals(currentConversationId) && streaming) stopStreaming();
                    historyStore.delete(c.id);
                    if (c.id.equals(currentConversationId)) {
                        currentConversationId = "";
                        currentTitle = "";
                        updateTopTitle();
                        adapter.data().clear();
                        adapter.notifyDataSetChanged();
                        welcome.setVisibility(View.VISIBLE);
                    }
                    reloadHistory(etHistorySearch.getText().toString());
                }, true);
    }

    private void newConversation() {
        if (streaming) stopStreaming();
        saveCurrentConversation();
        currentConversationId = "";
        currentTitle = "";
        updateTopTitle();
        adapter.data().clear();
        adapter.notifyDataSetChanged();
        welcome.setVisibility(View.VISIBLE);
        etInput.setText("");
        historyAdapter.setCurrentId("");
        chatDrawer.closeDrawer(historyDrawer);
        hideKeyboard();
    }

    private void replySafetyRefusal(String text, String refusal) {
        if (currentConversationId.isEmpty()) {
            currentTitle = titleFrom(text);
            currentConversationId = historyStore.createConversation(currentTitle);
            updateTopTitle();
        }
        Msg user = new Msg("user", text);
        Msg ai = new Msg("assistant", refusal);
        ai.streaming = false;
        adapter.data().add(user);
        adapter.data().add(ai);
        adapter.notifyDataSetChanged();
        welcome.setVisibility(View.GONE);
        etInput.setText("");
        tvHint.setText(R.string.ui_content_blocked);
        saveCurrentConversation();
        scrollChatToBottom();
        hideKeyboard();
    }

    private void saveCurrentConversation() {
        if (currentConversationId == null || currentConversationId.isEmpty()) return;
        if (adapter == null || historyStore == null || historyAdapter == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (Msg m : adapter.data()) {
                String content = m.content == null ? "" : m.content;
                String reasoning = m.reasoning == null ? "" : m.reasoning;
                String imageUrl = m.imageUrl == null ? "" : m.imageUrl;
                if (content.trim().isEmpty() && reasoning.trim().isEmpty() && imageUrl.trim().isEmpty()) continue;
                JSONObject o = new JSONObject();
                o.put("role", m.role == null ? "assistant" : m.role);
                o.put("content", content);
                o.put("reasoning", reasoning);
                o.put("imageUrl", imageUrl);
                arr.put(o);
            }
            historyStore.saveConversation(currentConversationId, currentTitle, arr.toString());
            historyAdapter.setCurrentId(currentConversationId);
        } catch (Exception ignored) {
        }
    }

    private void updateTopTitle() {
        if (tvTopTitle == null) return;
        String t = currentTitle == null ? "" : currentTitle.trim();
        tvTopTitle.setText(t.isEmpty() ? getString(R.string.ui_new_chat) : t);
    }

    private String titleFrom(String text) {
        String t = text == null ? "" : text.trim().replace('\n', ' ').replace('\r', ' ');
        t = t.replaceAll("\\s+", " ");
        if (t.isEmpty()) return getString(R.string.ui_new_chat);
        return t.length() > 32 ? t.substring(0, 31) + "…" : t;
    }

    private String initialOf(String email) {
        if (email == null || email.trim().isEmpty()) return "O";
        String s = email.trim();
        return s.substring(0, 1).toUpperCase();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && etInput != null) {
            imm.hideSoftInputFromWindow(etInput.getWindowToken(), 0);
        }
    }

    private void showLegalDialog() {
        String[] items = {getString(R.string.ui_agreement), getString(R.string.ui_privacy)};
        DsDialog.list(this, getString(R.string.ui_terms_privacy), items,
                which -> openInfo(which == 0 ? "agreement" : "privacy"), -1);
    }

    private String server() {
        return Prefs.server(this);
    }

    private void refreshAllModels() {
        tvConn.setVisibility(View.VISIBLE);
        tvConn.setText(R.string.ui_model_loading);
        String token = Prefs.token(this);
        Api.getModels(server(), token, new Api.Cb() {
            @Override public void onSuccess(String body) {
                internalModels.clear();
                try {
                    JSONArray arr = Api.modelsFromBody(body);
                    for (int i = 0; i < arr.length(); i++) {
                        Object item = arr.opt(i);
                        if (!isChatModel(item)) continue;
                        String id = modelIdOf(item);
                        if (!id.isEmpty() && !internalModels.contains(id)) internalModels.add(id);
                    }
                } catch (Exception e) {
                    tvConn.setText(getString(R.string.ui_model_parse_failed, e.getMessage()));
                    return;
                }
                runOnUiThread(() -> {
                    rebuildModels();
                    loadExternalModels();
                });
            }

            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    tvConn.setVisibility(View.VISIBLE);
                    tvConn.setText(getString(R.string.ui_model_load_failed, message));
                    if (message.contains("鉴权失败") || message.contains("401")) {
                        logoutAndClearHistory();
                        Toast.makeText(ChatActivity.this, R.string.ui_login_expired, Toast.LENGTH_LONG).show();
                        startActivity(new Intent(ChatActivity.this, LoginActivity.class));
                        finish();
                        return;
                    }
                    // 自有服务器暂时不可用时，外部免费通道仍然要能选、能用。
                    rebuildModels();
                    loadExternalModels();
                });
            }
        });
    }

    private void loadExternalModels() {
        if (externalProviders.isEmpty()) {
            rebuildModels();
            return;
        }
        for (Provider p : externalProviders) {
            if ("pollinations-image".equals(p.id) || "nvidia-cloud".equals(p.id)
                    || "google-cloud".equals(p.id) || "ovh-free".equals(p.id)) continue; // 固定列表，避免 /models 灌入非聊天模型
            if (p.models.isEmpty()) {
                fetchProviderModels(p, false);
            } else {
                fetchProviderModels(p, true);
            }
        }
        rebuildModels();
    }

    private void fetchProviderModels(Provider p, boolean silent) {
        Api.getExternalModels(p, new Api.Cb() {
            @Override public void onSuccess(String body) {
                try {
                    JSONArray arr = Api.modelsFromBody(body);
                    List<String> ids = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        Object item = arr.opt(i);
                        if (!isChatModel(item)) continue;
                        String id = modelIdOf(item);
                        if (!id.isEmpty() && !ids.contains(id)) ids.add(id);
                    }
                    if (!ids.isEmpty()) {
                        p.models = ids;
                        Prefs.saveProviders(ChatActivity.this, externalProviders);
                    }
                    runOnUiThread(() -> rebuildModels());
                } catch (Exception e) {
                    if (!silent) runOnUiThread(() -> Toast.makeText(ChatActivity.this,
                            p.name + " 模型解析失败", Toast.LENGTH_SHORT).show());
                }
            }

            @Override public void onError(String message) {
                if (!silent) runOnUiThread(() -> Toast.makeText(ChatActivity.this,
                        p.name + " 读取模型失败：" + message, Toast.LENGTH_LONG).show());
            }
        });
    }

    private boolean isChatModel(Object item) {
        if (!(item instanceof JSONObject)) return true;
        JSONObject o = (JSONObject) item;
        JSONArray caps = o.optJSONArray("capabilities");
        JSONObject ollama = o.optJSONObject("ollama");
        if (ollama != null) {
            JSONArray oc = ollama.optJSONArray("capabilities");
            if (oc != null) caps = oc;
        }
        if (caps != null) {
            boolean embedding = false;
            boolean completion = false;
            for (int i = 0; i < caps.length(); i++) {
                String c = caps.optString(i, "");
                if (c.equals("embedding")) embedding = true;
                if (c.equals("completion") || c.equals("chat")) completion = true;
            }
            if (embedding && !completion) return false;
        }
        String id = o.optString("id", "").toLowerCase();
        if (id.contains("tts") || id.contains("embed") || id.contains("rerank")
                || id.contains("guard") || id.contains("stable-diffusion")
                || id.contains("diffusion") || id.contains("whisper")
                || id.contains("suno") || id.contains("speech") || id.contains("audio")) {
            return false;
        }
        return !(id.contains("bge") && id.contains("embed"));
    }

    private String modelIdOf(Object item) {
        if (item instanceof String) return ((String) item).trim();
        if (item instanceof JSONObject) {
            JSONObject o = (JSONObject) item;
            return o.optString("id", o.optString("name", "")).trim();
        }
        return "";
    }

    private String modelNameOf(Object item) {
        if (item instanceof JSONObject) {
            JSONObject o = (JSONObject) item;
            String name = o.optString("name", "");
            if (!name.isEmpty() && !name.equals(o.optString("id", ""))) return name;
        }
        return "";
    }

    private void rebuildModels() {
        models.clear();
        for (String id : internalModels) {
            models.add(new ModelEntry("internal", "OSS Server", id, id));
        }
        for (Provider p : externalProviders) {
            for (String id : p.models) {
                models.add(new ModelEntry(p.id, p.name, id, id));
            }
        }

        // keep the previous selection if it still exists; otherwise pick the first usable model
        boolean found = false;
        for (ModelEntry e : models) {
            if (e.providerId.equals(selProvider) && e.modelId.equals(selModel)) {
                found = true;
                break;
            }
        }
        if (!found) {
            selProvider = "internal";
            selModel = "";
            if (!models.isEmpty()) {
                int best = 0;
                int bestScore = -1;
                for (int i = 0; i < models.size(); i++) {
                    int score = modelScore(models.get(i));
                    if (score > bestScore) {
                        bestScore = score;
                        best = i;
                    }
                }
                selProvider = models.get(best).providerId;
                selModel = models.get(best).modelId;
            }
        }
        Prefs.setSelected(this, selProvider, selModel);

        String label = selModel.isEmpty() ? getString(R.string.ui_model) : shortModel(modelDisplay(selModel));
        btnModel.setText(label + " ▾");
        int extCount = externalProviders.size();
        tvConn.setText(extCount > 0
                ? getString(R.string.ui_connected_external, models.size(), extCount)
                : getString(R.string.ui_connected, models.size()));
        tvConn.setVisibility(View.GONE);
        updateHint();
    }

    private int modelScore(ModelEntry e) {
        if (isImageModel(e)) return -1;
        if ("deepseek-official".equals(e.providerId)) return 300;
        if ("nvidia-cloud".equals(e.providerId)) return 290;
        if ("google-cloud".equals(e.providerId)) return 295;
        if ("ovh-free".equals(e.providerId)) return 250;
        if ("free-pollinations".equals(e.providerId)) return 200;
        if (!"internal".equals(e.providerId)) return 40;
        String id = e.modelId.toLowerCase();
        if (id.contains("gpt-oss")) return 100;
        if (id.contains("qwen")) return 90;
        if (id.contains("llama")) return 80;
        if (id.contains("granite")) return 70;
        if (id.contains("gemma")) return 60;
        if (id.contains("tiny")) return 10;
        return 50;
    }

    private boolean isImageModel(ModelEntry e) {
        if (e == null) return false;
        return "pollinations-image".equals(e.providerId)
                || e.modelId.startsWith("sana-") || "sana".equals(e.modelId);
    }

    /** 编程/代码能力明显的模型；Mistral Small 和 Qwen3.6 作为免费代码友好模型归到编程区。 */
    private boolean isCodingModel(ModelEntry e) {
        if (e == null || isImageModel(e)) return false;
        String id = e.modelId == null ? "" : e.modelId.toLowerCase();
        return id.contains("code") || id.contains("coder") || id.contains("codestral")
                || id.contains("starcoder") || id.contains("devstral") || id.contains("program")
                || id.contains("sql") || id.startsWith("mistral-small")
                || id.startsWith("qwen3.6") || id.contains("qwen3-coder")
                || id.contains("poolside") || id.contains("laguna");
    }

    private String modelDisplay(String id) {
        if ("deepseek-v4-pro".equals(id)) return "DeepSeek V4 Pro";
        if ("deepseek-flash".equals(id)) return "DeepSeek V4.1";
        if ("Qwen3.5-397B-A17B".equals(id)) return "Qwen3.5 397B";
        if ("DeepSeek-V4.1-Flash-1017".equals(id)) return "DeepSeek V4.1 免费";
        if ("gpt-oss-120b".equals(id)) return "GPT-OSS 120B";
        if ("gpt-oss-20b".equals(id)) return "GPT-OSS 20B";
        if ("Qwen3.5-9B".equals(id)) return "Qwen3.5 9B";
        if ("Mistral-Small-3.2-24B-Instruct-2506".equals(id)) return "Mistral Small 3.2";
        if ("Qwen3.6-27B".equals(id)) return "Qwen3.6 27B";
        if ("nvidia/nemotron-3-ultra-550b-a55b".equals(id)) return "Nemotron 3 Ultra 550B";
        if ("nvidia/nemotron-3.5-super-vl-120b-a12b".equals(id)) return "Nemotron 3.5 Super VL";
        if ("nvidia/nemotron-3-nano-omni-30b-a3b-reasoning".equals(id)) return "Nemotron 3 Nano Omni";
        if ("poolside/laguna-xs-2.1".equals(id)) return "Poolside Laguna XS";
        if ("stepfun-ai/step-5-preview".equals(id)) return "Step 5 Preview";
        if ("minimaxai/minimax-m3.1-flash".equals(id)) return "MiniMax M3.1 Flash";
        if ("gemini-3.6-flash".equals(id)) return "Gemini 3.6 Flash";
        if ("gemini-3.5-flash".equals(id)) return "Gemini 3.5 Flash";
        if ("gemini-3.1-flash-lite".equals(id)) return "Gemini 3.1 Flash Lite";
        if ("sana".equals(id)) return "Sana 免费生图";
        if ("sana-anime".equals(id)) return "Sana 动漫风";
        if ("sana-photo".equals(id)) return "Sana 写实风";
        if ("sana-illustration".equals(id)) return "Sana 插画风";
        return id;
    }

    private String shortModel(String id) {
        if (id == null) return "";
        return id.length() > 18 ? id.substring(0, 17) + "…" : id;
    }

    private ModelEntry selectedEntry() {
        for (ModelEntry e : models) {
            if (e.providerId.equals(selProvider) && e.modelId.equals(selModel)) return e;
        }
        return null;
    }

    private Provider providerFor(String providerId) {
        if ("internal".equals(providerId)) {
            return new Provider("internal", "OSS Server", server(), "");
        }
        for (Provider p : externalProviders) {
            if (p.id.equals(providerId)) return p;
        }
        return null;
    }

    private void updateHint() {
        ModelEntry e = selectedEntry();
        boolean image = isImageModel(e);
        boolean external = e != null && !"internal".equals(e.providerId);
        cbDeepThink.setEnabled(!image);
        cbWebSearch.setEnabled(!image);
        StringBuilder hint = new StringBuilder();
        if (image) {
            hint.append(getString(R.string.ui_image_mode_hint));
            if (!attachments.isEmpty()) {
                hint.append(" · ").append(getString(R.string.ui_image_no_attachment));
            }
            tvHint.setText(hint);
            return;
        }
        if (external) {
            hint.append(getString(R.string.ui_status_external));
            if (cbDeepThink.isChecked()) hint.append(" · ").append(getString(R.string.ui_status_max_reasoning));
            if (cbWebSearch.isChecked()) hint.append(" · ").append(getString(R.string.ui_status_server_search));
        } else {
            if (cbDeepThink.isChecked()) hint.append(getString(R.string.ui_status_deep_kb));
            if (cbWebSearch.isChecked()) hint.append(hint.length() > 0 ? " · " : "").append(getString(R.string.ui_status_web));
        }
        if (!attachments.isEmpty()) {
            hint.append(hint.length() > 0 ? " · " : "").append(getString(R.string.ui_status_attachments, attachments.size()));
        }
        tvHint.setText(hint);
    }

    private void showModelPicker() {
        if (models.isEmpty()) {
            Toast.makeText(this, R.string.ui_no_models_refresh, Toast.LENGTH_SHORT).show();
            refreshAllModels();
            return;
        }
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(10);
        list.setPadding(pad, dp(4), pad, dp(4));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        final android.app.Dialog[] holder = new android.app.Dialog[1];

        addModelCategory(list, getString(R.string.ui_model_category_chat), 0, holder[0]);
        addDivider(list);
        addModelCategory(list, getString(R.string.ui_model_category_coding), 1, holder[0]);
        addDivider(list);
        addModelCategory(list, getString(R.string.ui_model_category_image), 2, holder[0]);

        addDivider(list);
        addActionRow(list, getString(R.string.ui_model_refresh), () -> {
            if (holder[0] != null) holder[0].dismiss();
            refreshAllModels();
        });
        // 先建好弹层再回填按钮的持有者，点击行时才拿得到 dialog。
        holder[0] = DsDialog.base(this, getString(R.string.ui_model_picker_title), scroll, null, null, null, false);
        // 上面的行创建时 holder[0] 还是 null，重新绑定一遍即可。
        rebindModelRows(list, holder[0]);
    }

    private void addModelCategory(LinearLayout list, String title, int category, android.app.Dialog dialog) {
        addSection(list, title);
        boolean added = false;

        List<String> internal = new ArrayList<>();
        for (String id : internalModels) {
            ModelEntry e = new ModelEntry("internal", "OSS Server", id, id);
            if (modelCategory(e) == category) internal.add(id);
        }
        if (!internal.isEmpty()) {
            added = true;
            addSubHeader(list, "OSS Server");
            for (String id : internal) addModelRow(list, "internal", "OSS Server", id, dialog);
        }

        for (Provider p : externalProviders) {
            List<String> matched = new ArrayList<>();
            for (String id : p.models) {
                ModelEntry e = new ModelEntry(p.id, p.name, id, id);
                if (modelCategory(e) == category) matched.add(id);
            }
            if (matched.isEmpty()) continue;
            added = true;
            addSubHeader(list, p.name);
            for (String id : matched) addModelRow(list, p.id, p.name, id, dialog);
        }
        if (!added) {
            if (category == 2) addHint(list, getString(R.string.ui_no_image_models));
            else if (category == 1) addHint(list, getString(R.string.ui_no_coding_models));
            else addHint(list, getString(R.string.ui_no_chat_models));
        }
    }

    private int modelCategory(ModelEntry e) {
        if (isImageModel(e)) return 2;
        if (isCodingModel(e)) return 1;
        return 0;
    }

    private void rebindModelRows(LinearLayout parent, android.app.Dialog dialog) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof TextView) {
                TextView row = (TextView) child;
                if (row.getTag() instanceof String && ((String) row.getTag()).startsWith("model:")) {
                    String[] parts = ((String) row.getTag()).substring(6).split("\u0001");
                    if (parts.length >= 2) {
                        row.setOnClickListener(v -> {
                            selProvider = parts[0];
                            selModel = parts[1];
                            Prefs.setSelected(this, selProvider, selModel);
                            btnModel.setText(shortModel(modelDisplay(selModel)) + " ▾");
                            updateHint();
                            dialog.dismiss();
                        });
                    }
                }
            }
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void addSection(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#8A8F98"));
        tv.setTextSize(13);
        tv.setPadding(dp(4), dp(14), dp(4), dp(6));
        parent.addView(tv);
    }

    private void addSubHeader(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#6E747D"));
        tv.setTextSize(11);
        tv.setPadding(dp(10), dp(8), dp(4), dp(2));
        parent.addView(tv);
    }

    private void addHint(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#6E747D"));
        tv.setTextSize(12);
        tv.setPadding(dp(10), dp(8), dp(10), dp(8));
        parent.addView(tv);
    }

    private void addDivider(LinearLayout parent) {
        View v = new View(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(4);
        v.setLayoutParams(lp);
        v.setBackgroundColor(Color.parseColor("#303034"));
        parent.addView(v);
    }

    private void addModelRow(LinearLayout parent, String providerId, String providerName,
                             String modelId, android.app.Dialog dialog) {
        boolean selected = providerId.equals(selProvider) && modelId.equals(selModel);
        TextView row = new TextView(this);
        row.setText((selected ? "✓ " : "") + modelDisplay(modelId));
        row.setTextColor(selected ? Color.parseColor("#7B93FF") : Color.parseColor("#E8E8EA"));
        row.setTextSize(14);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        row.setBackgroundResource(R.drawable.bg_model_row);
        row.setSingleLine(true);
        row.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.setTag("model:" + providerId + "\u0001" + modelId);
        row.setOnClickListener(v -> {
            selProvider = providerId;
            selModel = modelId;
            Prefs.setSelected(this, selProvider, selModel);
            btnModel.setText(shortModel(modelDisplay(selModel)) + " ▾");
            updateHint();
            if (dialog != null) dialog.dismiss();
        });
        parent.addView(row);
    }

    private void addActionRow(LinearLayout parent, String text, Runnable action) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextColor(Color.parseColor("#7B93FF"));
        row.setTextSize(13);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        row.setBackgroundResource(R.drawable.bg_model_row);
        row.setOnClickListener(v -> action.run());
        parent.addView(row);
    }

    private void showKbDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(dsLabel(getString(R.string.settings_kb_id)));
        EditText id = dsInput(Prefs.kbId(this), getString(R.string.settings_kb_id));
        box.addView(id);
        box.addView(dsLabel(getString(R.string.settings_kb_name)));
        EditText name = dsInput(Prefs.kbName(this), getString(R.string.settings_kb_name));
        box.addView(name);
        TextView tip = new TextView(this);
        tip.setText(getString(R.string.settings_kb_tip));
        tip.setTextSize(12);
        tip.setTextColor(0xFF8A9099);
        tip.setLineSpacing(dp(4), 1f);
        tip.setPadding(0, dp(12), 0, 0);
        box.addView(tip);
        DsDialog.custom(this, getString(R.string.settings_kb_title), box, getString(R.string.settings_confirm), dialog -> {
            Prefs.setKbId(this, id.getText().toString());
            Prefs.setKbName(this, name.getText().toString());
            updateHint();
        }, false);
    }

    private TextView dsLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(0xFF9A9FA8);
        label.setTextSize(12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(6);
        label.setLayoutParams(lp);
        return label;
    }

    private EditText dsInput(String value, String hint) {
        EditText input = new EditText(this);
        input.setText(value);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setTextSize(14);
        input.setTextColor(0xFFF2F3F5);
        input.setHintTextColor(0xFF7E838C);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackgroundResource(R.drawable.bg_ds_input);
        return input;
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void showMoreDialog() {
        String[] items = {getString(R.string.ui_more_clear), getString(R.string.ui_more_kb), getString(R.string.ui_help), getString(R.string.ui_agreement), getString(R.string.ui_privacy), getString(R.string.ui_more_studio), getString(R.string.settings_check_update), getString(R.string.ui_more_feedback), getString(R.string.ui_more_logout), getString(R.string.ui_more_about)};
        DsDialog.list(this, getString(R.string.ui_more), items, which -> {
            if (which == 0) {
                if (streaming) stopStreaming();
                if (!currentConversationId.isEmpty()) {
                    historyStore.delete(currentConversationId);
                }
                currentConversationId = "";
                currentTitle = "";
                updateTopTitle();
                adapter.data().clear();
                adapter.notifyDataSetChanged();
                welcome.setVisibility(View.VISIBLE);
            } else if (which == 1) {
                showKbDialog();
            } else if (which == 2) {
                openInfo("help");
            } else if (which == 3) {
                openInfo("agreement");
            } else if (which == 4) {
                openInfo("privacy");
            } else if (which == 5) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://siliconnel.top/studio/")));
            } else if (which == 6) {
                UpdateManager.check(this, true);
            } else if (which == 7) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://siliconnel.top/oss-chat/feedback.html")));
            } else if (which == 8) {
                logoutAndClearHistory();
                startActivity(new Intent(this, LoginActivity.class));
                finish();
            } else {
                DsDialog.message(this, "OSS Chat",
                        "连接 OSS Server 或任意 OpenAI 兼容接口的轻量客户端。\n\n"
                                + "· 深度思考：内置模型开启时检索 R1 知识库；外部/云端模型请求时带 reasoning_effort=high，并把思考过程折叠展示\n"
                                + "· 联网搜索：内部模型走网关，外部模型先搜服务器再注入上下文\n"
                                + "· 文件：支持 txt / md / csv / json / 代码等文本文件，单个最大 512KB\n"
                                + "· 长上下文：对话不做本地截断\n"
                                + "· 外部模型：可添加任意 OpenAI 兼容接口",
                        "知道了", null, false);
            }
        }, -1);
    }

    private void openInfo(String type) {
        Intent i = new Intent(this, InfoActivity.class);
        i.putExtra(InfoActivity.EXTRA_TYPE, type);
        startActivity(i);
    }

    private boolean isReasoningModel(String id) {
        String s = id == null ? "" : id.toLowerCase();
        return s.contains("r1") || s.contains("reason") || s.contains("think")
                || s.contains("gpt-oss") || s.contains("o1") || s.contains("o3")
                || s.contains("qwq") || s.contains("deepseek");
    }

    private boolean isEnglishUi() {
        String tag = AppLanguage.currentTag(this);
        return tag != null && tag.toLowerCase(java.util.Locale.ROOT).startsWith("en");
    }

    private boolean isTraditionalChineseUi() {
        String tag = AppLanguage.currentTag(this);
        return tag != null && tag.toLowerCase(java.util.Locale.ROOT).startsWith("zh-tw");
    }

    private String buildBehaviorPrompt(boolean internalThinking) {
        StringBuilder p = new StringBuilder();
        if (isEnglishUi()) {
            p.append("Always answer in English unless the user explicitly asks for another language.");
        } else if (isTraditionalChineseUi()) {
            p.append("請始終用繁體中文回答，除非使用者明確要求其他語言。");
        } else {
            String tag = AppLanguage.currentTag(this);
            if (tag != null && tag.toLowerCase(java.util.Locale.ROOT).startsWith("zh")) {
                p.append("请始终用简体中文回答，除非用户明确要求其他语言。");
            } else {
                p.append("Answer in the same language as the user unless they ask otherwise.");
            }
        }
        String nickname = Prefs.personalNickname(this);
        String instructions = Prefs.personalInstructions(this);
        int style = Prefs.replyStyle(this);
        if (!nickname.isEmpty()) {
            p.append(isEnglishUi() ? "\nAddress me as \"" + nickname + "\"." : "\n请称呼我为“" + nickname + "”。");
        }
        if (style == 1) {
            p.append(isEnglishUi() ? "\nKeep answers concise and direct; avoid filler."
                    : "\n回答尽量简洁直接，少说客套话。");
        } else if (style == 2) {
            p.append(isEnglishUi() ? "\nGive detailed answers with reasoning and examples when useful."
                    : "\n回答尽量详细，必要时给出理由和例子。");
        }
        if (!instructions.isEmpty()) {
            p.append(isEnglishUi() ? "\nAdditional user instructions: " : "\n用户自定义指令：").append(instructions);
        }
        if (internalThinking) {
            p.append(isEnglishUi()
                    ? "\nThink internally. Do not include your thinking process, inner monologue, step list or \"Thinking Process\" in the answer; output only the final answer."
                    : "\n请在内部完成思考，不要把思考过程、内心独白、步骤清单或 Thinking Process 写进回答，只输出最终答案。");
        }
        return p.toString();
    }

    private String buildSafetyPrompt() {
        if (isEnglishUi()) {
            return "Follow applicable laws and public order. For requests involving political sensitivity, pornography, violence, crime, self-harm or harm to minors, do not elaborate, explain or help; reply only: Sorry, I cannot reply to this comment right now.";
        }
        if (isTraditionalChineseUi()) {
            return "你應遵守相關法律法規和公序良俗。對政治敏感、色情低俗、暴力恐怖、違法犯罪、自傷自殘、危害未成年人等違規請求，不展開、不解釋、不提供任何幫助，只回覆：對不起，暫時無法回覆您的評論。";
        }
        return "你应遵守中华人民共和国法律法规和公序良俗。对政治敏感、色情低俗、暴力恐怖、违法犯罪、自伤自残、危害未成年人等违规请求，不展开、不解释、不提供任何帮助，只回复：对不起，暂时无法回复您的评论。";
    }

    private void regenerateFrom(int position) {
        if (streaming) {
            Toast.makeText(this, "正在生成，请稍后", Toast.LENGTH_SHORT).show();
            return;
        }
        if (adapter == null) return;
        List<Msg> data = adapter.data();
        if (data.isEmpty()) return;
        int start = Math.min(position, data.size() - 1);
        int userPos = -1;
        for (int i = start; i >= 0; i--) {
            if ("user".equals(data.get(i).role)) {
                userPos = i;
                break;
            }
        }
        if (userPos < 0) return;
        Msg user = data.get(userPos);
        String prompt = user.content == null ? "" : user.content.trim();
        if (prompt.isEmpty()) return;
        if (prompt.contains("📎 已上传：")
                || prompt.equals("请查看我上传的图片并回答。")
                || prompt.equals("请阅读并总结我上传的文件。")) {
            Toast.makeText(this, "含附件的消息暂不支持重新生成", Toast.LENGTH_SHORT).show();
            return;
        }
        if (voiceReader != null) voiceReader.stop();
        while (data.size() > userPos) data.remove(data.size() - 1);
        adapter.notifyDataSetChanged();
        attachments.clear();
        refreshAttachmentChips();
        etInput.setText(prompt);
        etInput.setSelection(prompt.length());
        sendMessage();
    }

    private void sendMessage() {
        String text = etInput.getText() == null ? "" : etInput.getText().toString().trim();
        boolean hasAttachments = !attachments.isEmpty();
        boolean hasUserText = !text.isEmpty();
        if (text.isEmpty() && !hasAttachments) return;
        boolean hasImages = false;
        for (Attachment attachment : attachments) {
            if (attachment.isImage()) { hasImages = true; break; }
        }
        if (text.isEmpty()) text = hasImages ? "请查看我上传的图片并回答。" : "请阅读并总结我上传的文件。";
        if (voiceReader != null) voiceReader.stop();
        final int seq = ++requestSeq;

        String safetyRefusal = SafetyFilter.check(text);
        if (safetyRefusal != null) {
            replySafetyRefusal(text, safetyRefusal);
            return;
        }

        ModelEntry entry = selectedEntry();
        if (entry == null || entry.modelId.isEmpty()) {
            Toast.makeText(this, R.string.ui_select_model_first, Toast.LENGTH_SHORT).show();
            return;
        }
        boolean internal = "internal".equals(entry.providerId);
        if (internal && hasImages) {
            Toast.makeText(this, R.string.ui_no_model_image, Toast.LENGTH_LONG).show();
            return;
        }
        Provider provider = providerFor(entry.providerId);
        if (provider == null) {
            Toast.makeText(this, R.string.ui_config_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        if (isImageModel(entry)) {
            if (hasAttachments) {
                Toast.makeText(this, R.string.ui_image_text_only, Toast.LENGTH_SHORT).show();
                return;
            }
            sendImageMessage(text, entry, provider, seq);
            return;
        }

        String attachmentContext = attachmentContext();
        String displayText = text;
        if (hasAttachments) {
            StringBuilder names = new StringBuilder();
            for (Attachment attachment : attachments) {
                if (names.length() > 0) names.append("、");
                names.append(attachment.name);
            }
            displayText += "\n\n📎 已上传：" + names;
        }

        if (currentConversationId.isEmpty()) {
            currentTitle = titleFrom(text);
            currentConversationId = historyStore.createConversation(currentTitle);
            updateTopTitle();
        }
        Msg user = new Msg("user", displayText);
        Msg ai = new Msg("assistant", "");
        ai.streaming = true;
        adapter.data().add(user);
        adapter.data().add(ai);
        adapter.notifyDataSetChanged();
        saveCurrentConversation();
        welcome.setVisibility(View.GONE);
        etInput.setText("");
        scrollChatToBottom();

        try {
            JSONArray messages = new JSONArray();
            boolean deep = cbDeepThink.isChecked();
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", buildBehaviorPrompt(deep && !isReasoningModel(entry.modelId)));
            messages.put(sys);
            JSONObject safetySys = new JSONObject();
            safetySys.put("role", "system");
            safetySys.put("content", buildSafetyPrompt());
            messages.put(safetySys);
            if (!attachmentContext.isEmpty()) {
                JSONObject attachSys = new JSONObject();
                attachSys.put("role", "system");
                attachSys.put("content", attachmentContext);
                messages.put(attachSys);
            }
            for (Msg m : adapter.data()) {
                if (m == ai) continue;
                if (m.content == null || m.content.trim().isEmpty()) continue;
                JSONObject o = new JSONObject();
                o.put("role", m.role);
                if (m == user && hasImages) {
                    JSONArray parts = new JSONArray();
                    JSONObject textPart = new JSONObject();
                    textPart.put("type", "text");
                    textPart.put("text", m.content);
                    parts.put(textPart);
                    for (Attachment attachment : attachments) {
                        if (!attachment.isImage()) continue;
                        JSONObject imagePart = new JSONObject();
                        imagePart.put("type", "image_url");
                        JSONObject imageUrl = new JSONObject();
                        imageUrl.put("url", attachment.imageDataUri);
                        imagePart.put("image_url", imageUrl);
                        parts.put(imagePart);
                    }
                    o.put("content", parts);
                } else {
                    o.put("content", m.content);
                }
                messages.put(o);
            }

            JSONObject payload = new JSONObject();
            payload.put("model", entry.modelId);
            payload.put("stream", true);
            payload.put("messages", messages);
            if (internal) {
                JSONObject features = new JSONObject();
                features.put("web_search", cbWebSearch.isChecked());
                payload.put("features", features);
                if (deep) {
                    JSONArray files = new JSONArray();
                    JSONObject kb = new JSONObject();
                    kb.put("type", "collection");
                    kb.put("id", Prefs.kbId(this));
                    kb.put("name", Prefs.kbName(this));
                    files.put(kb);
                    payload.put("files", files);
                }
            } else if (deep) {
                // 云端/外部模型：把推理强度开到最高；具体是否生效由供应商决定。
                payload.put("reasoning_effort", "high");
            }

            if (hasAttachments) {
                attachments.clear();
                refreshAttachmentChips();
            }

            if (!internal && cbWebSearch.isChecked() && hasUserText) {
                beginExternalSearch(entry, provider, payload, ai, text, seq);
            } else {
                startChatStream(entry, provider, internal, payload, ai);
            }
        } catch (Exception e) {
            ai.streaming = false;
            ai.content = "构造请求失败：" + e.getMessage();
            setStreaming(false);
            adapter.notifyLastChanged();
        }
    }

    /** Pollinations 免费生图：先翻译中文提示词，再拼 URL、下载校验，成功后显示在助手气泡里。 */
    private void sendImageMessage(String prompt, ModelEntry entry, Provider provider, int seq) {
        if (imageCall != null) {
            imageCall.cancel();
            imageCall = null;
        }

        if (currentConversationId.isEmpty()) {
            currentTitle = titleFrom(prompt);
            currentConversationId = historyStore.createConversation(currentTitle);
            updateTopTitle();
        }
        Msg user = new Msg("user", prompt);
        Msg ai = new Msg("assistant", "正在理解画面描述…");
        ai.streaming = true;
        adapter.data().add(user);
        adapter.data().add(ai);
        adapter.notifyDataSetChanged();
        saveCurrentConversation();
        welcome.setVisibility(View.GONE);
        etInput.setText("");
        scrollChatToBottom();
        setStreaming(true);
        tvHint.setText("正在理解画面…");
        prepareImagePrompt(prompt, entry.modelId, seq, ai);
    }

    /** 先判断是否需要中文翻译，避免直接把中文丢给 Sana 导致完全跑题。 */
    private void prepareImagePrompt(String prompt, String modelId, int seq, Msg ai) {
        String key = prompt == null ? "" : prompt.trim();
        if (key.isEmpty()) {
            finishImageError(seq, ai, "请输入画面描述");
            return;
        }
        String cached = promptTranslationCache.get(key);
        if (cached != null) {
            startImageDownload(cached, modelId, seq, ai);
            return;
        }
        if (!containsHan(key)) {
            promptTranslationCache.put(key, key);
            startImageDownload(key, modelId, seq, ai);
            return;
        }

        try {
            JSONObject body = new JSONObject();
            body.put("model", "openai-fast");
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "system").put("content",
                    "Translate the user image request into a concise English image-generation prompt. "
                            + "Describe only the subject and visual details. Never explain, never say "
                            + "generate an image, never add warnings. Output the English prompt only."));
            messages.put(new JSONObject().put("role", "user").put("content", key));
            body.put("messages", messages);
            Request request = new Request.Builder()
                    .url("https://text.pollinations.ai/openai")
                    .header("Content-Type", "application/json")
                    .post(RequestBody.create(body.toString(), MediaType.parse("application/json; charset=utf-8")))
                    .build();
            imageCall = IMAGE_CLIENT.newCall(request);
            imageCall.enqueue(new Callback() {
                @Override public void onFailure(Call call, IOException e) {
                    runOnUiThread(() -> fallbackImagePrompt(key, modelId, seq, ai));
                }

                @Override public void onResponse(Call call, Response response) {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            runOnUiThread(() -> fallbackImagePrompt(key, modelId, seq, ai));
                            return;
                        }
                        String raw = response.body().string();
                        JSONObject json = new JSONObject(raw);
                        JSONArray choices = json.optJSONArray("choices");
                        JSONObject choice = choices == null ? null : choices.optJSONObject(0);
                        JSONObject message = choice == null ? null : choice.optJSONObject("message");
                        String translated = message == null ? "" : message.optString("content", "");
                        translated = cleanTranslatedPrompt(translated);
                        if (translated.isEmpty()) {
                            runOnUiThread(() -> fallbackImagePrompt(key, modelId, seq, ai));
                            return;
                        }
                        String result = translated;
                        promptTranslationCache.put(key, result);
                        runOnUiThread(() -> {
                            if (seq == requestSeq) {
                                imageCall = null;
                                startImageDownload(result, modelId, seq, ai);
                            }
                        });
                    } catch (Exception e) {
                        runOnUiThread(() -> fallbackImagePrompt(key, modelId, seq, ai));
                    } finally {
                        try { response.close(); } catch (Exception ignored) { }
                    }
                }
            });
        } catch (Exception e) {
            fallbackImagePrompt(key, modelId, seq, ai);
        }
    }

    /** 文本模型不可用时，至少把常见中文主体翻成英文，避免生出一张完全不相关的人像。 */
    private void fallbackImagePrompt(String prompt, String modelId, int seq, Msg ai) {
        if (seq != requestSeq) return;
        imageCall = null;
        String fallback = localImagePrompt(prompt);
        if (!fallback.isEmpty()) {
            promptTranslationCache.put(prompt, fallback);
            startImageDownload(fallback, modelId, seq, ai);
        } else {
            finishImageError(seq, ai, "中文提示词翻译失败，请稍后再试，或用英文描述画面");
        }
    }

    private void startImageDownload(String englishPrompt, String modelId, int seq, Msg ai) {
        if (seq != requestSeq) return;
        String styledPrompt = imageStylePrefix(modelId) + englishPrompt;
        int[] size = imageSizeFor(modelId);
        String url = "https://image.pollinations.ai/prompt/" + Uri.encode(styledPrompt)
                + "?width=" + size[0] + "&height=" + size[1]
                + "&nologo=true&model=sana&seed=" + (System.currentTimeMillis() % 1000000)
                + "&referrer=oss-chat";

        ai.content = "正在生成图片…";
        tvHint.setText("正在生成图片…");
        adapter.notifyLastChanged();
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "OSS-Chat/1.9.12 Android")
                .header("Referer", "https://oss-chat.app/")
                .get()
                .build();
        imageCall = IMAGE_CLIENT.newCall(request);
        imageCall.enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> finishImageError(seq, ai, "网络错误：" + e.getMessage()));
            }

            @Override public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful()) {
                        int code = response.code();
                        if (code == 402 || code == 429) {
                            String retry = response.header("Retry-After");
                            String msg = retry == null || retry.trim().isEmpty()
                                    ? "免费生图每 45 秒限 1 张，请稍后重试"
                                    : "免费生图限流，请约 " + retry + " 秒后再试";
                            runOnUiThread(() -> finishImageError(seq, ai, msg));
                        } else if (code == 503) {
                            runOnUiThread(() -> finishImageError(seq, ai, "生图服务暂时不可用，请稍后重试"));
                        } else {
                            runOnUiThread(() -> finishImageError(seq, ai,
                                    "生图失败（HTTP " + code + "），请稍后再试"));
                        }
                        return;
                    }
                    if (response.body() == null) {
                        runOnUiThread(() -> finishImageError(seq, ai, "生图服务返回空图片"));
                        return;
                    }
                    byte[] data = response.body().bytes();
                    Bitmap bitmap = decodeGeneratedImage(data);
                    if (bitmap == null) {
                        runOnUiThread(() -> finishImageError(seq, ai, "图片解码失败"));
                        return;
                    }
                    runOnUiThread(() -> finishImageSuccess(seq, ai, url, bitmap));
                } catch (Exception e) {
                    runOnUiThread(() -> finishImageError(seq, ai, "图片读取失败：" + e.getMessage()));
                } finally {
                    try { response.close(); } catch (Exception ignored) { }
                }
            }
        });
    }

    private String cleanTranslatedPrompt(String raw) {
        if (raw == null) return "";
        String text = raw.trim();
        if (text.startsWith("```")) {
            text = text.replace("```", "").trim();
        }
        text = text.replace("\"", "").trim();
        text = text.replaceFirst("^(Output|English prompt)\\s*[:：]\\s*", "").trim();
        if (text.length() > 240) text = text.substring(0, 240);
        String lower = text.toLowerCase();
        if (lower.startsWith("i can't") || lower.startsWith("i cannot")
                || lower.startsWith("sorry") || text.isEmpty()) {
            return "";
        }
        return text;
    }

    private boolean containsHan(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u4e00' && c <= '\u9fff') return true;
        }
        return false;
    }

    private String localImagePrompt(String prompt) {
        if (prompt == null) return "";
        if (prompt.contains("狗") || prompt.contains("犬")) return "A cute small puppy";
        if (prompt.contains("猫")) return "A cute cat";
        if (prompt.contains("樱花")) return "Cherry blossoms in soft spring light";
        if (prompt.contains("风景") || prompt.contains("山")) return "A beautiful landscape";
        if (prompt.contains("海")) return "A peaceful ocean scene";
        if (prompt.contains("城市") || prompt.contains("夜景")) return "A city at night";
        if (prompt.contains("女孩") || prompt.contains("女生")) return "A young woman";
        if (prompt.contains("男孩") || prompt.contains("男生")) return "A young man";
        if (prompt.contains("动漫")) return "Anime style illustration";
        if (prompt.contains("写实")) return "A realistic photograph";
        if (prompt.contains("插画")) return "A detailed digital illustration";
        return "";
    }

    private void scrollChatToBottom() {
        if (rvChat == null || adapter == null) return;
        rvChat.postDelayed(() -> {
            if (adapter.getItemCount() > 0) {
                rvChat.scrollToPosition(adapter.getItemCount() - 1);
            }
        }, 50);
        rvChat.postDelayed(() -> {
            if (adapter.getItemCount() > 0) {
                rvChat.scrollToPosition(adapter.getItemCount() - 1);
            }
        }, 350);
    }

    private void finishImageSuccess(int seq, Msg ai, String url, Bitmap bitmap) {
        if (seq != requestSeq) return;
        imageCall = null;
        ai.imageUrl = url;
        ai.imageBitmap = bitmap;
        ai.streaming = false;
        ai.content = "图片生成完成";
        setStreaming(false);
        tvHint.setText("生图完成");
        adapter.notifyLastChanged();
        scrollChatToBottom();
        saveCurrentConversation();
    }

    private void finishImageError(int seq, Msg ai, String message) {
        if (seq != requestSeq) return;
        imageCall = null;
        ai.streaming = false;
        ai.content = "图片生成失败：" + (message == null || message.isEmpty() ? "未知错误" : message);
        setStreaming(false);
        tvHint.setText("生图失败，请重试");
        adapter.notifyLastChanged();
        scrollChatToBottom();
        saveCurrentConversation();
    }

    private String imageStylePrefix(String modelId) {
        if (modelId == null) return "high quality photo, ";
        if (modelId.endsWith("-anime")) return "anime illustration style, vibrant colors, ";
        if (modelId.endsWith("-photo")) return "realistic photography, natural light, ";
        if (modelId.endsWith("-illustration")) return "detailed digital illustration, ";
        return "high quality photo, ";
    }

    private int[] imageSizeFor(String modelId) {
        if (modelId != null && modelId.endsWith("-anime")) return new int[]{768, 1024};
        if (modelId != null && modelId.endsWith("-photo")) return new int[]{1024, 768};
        return new int[]{1024, 1024};
    }

    private Bitmap decodeGeneratedImage(byte[] data) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        int sample = 1;
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / sample > 1024) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, options);
    }

    /** 外部模型没有网关的 features 通道，先调用登录后的搜索接口，再把结果作为 system context 注入。 */
    private void beginExternalSearch(ModelEntry entry, Provider provider, JSONObject payload, Msg ai, String query, int seq) {
        webSearchPending = true;
        currentHandle = null;
        setStreaming(true);
        tvHint.setText("正在联网搜索…");
        String server = Prefs.server(this);
        String token = Prefs.token(this);
        Api.searchWeb(server, token, query, new Api.Cb() {
            @Override public void onSuccess(String body) {
                String context = searchContext(body);
                runOnUiThread(() -> {
                    if (seq != requestSeq || !webSearchPending || !streaming) return;
                    webSearchPending = false;
                    if (!context.isEmpty()) {
                        try {
                            JSONObject searchSys = new JSONObject();
                            searchSys.put("role", "system");
                            searchSys.put("content", context);
                            JSONArray merged = new JSONArray();
                            merged.put(searchSys);
                            JSONArray original = payload.optJSONArray("messages");
                            if (original != null) {
                                for (int i = 0; i < original.length(); i++) merged.put(original.get(i));
                            }
                            payload.put("messages", merged);
                        } catch (Exception ignored) {
                        }
                    } else {
                        Toast.makeText(ChatActivity.this, "没有找到搜索结果，改为直接回答", Toast.LENGTH_SHORT).show();
                    }
                    startChatStream(entry, provider, false, payload, ai);
                });
            }

            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    if (seq != requestSeq || !webSearchPending || !streaming) return;
                    webSearchPending = false;
                    Toast.makeText(ChatActivity.this,
                            "联网搜索失败，改为直接回答：" + (message == null ? "网络错误" : message),
                            Toast.LENGTH_LONG).show();
                    startChatStream(entry, provider, false, payload, ai);
                });
            }
        });
    }

    private String searchContext(String body) {
        try {
            JSONObject root = new JSONObject(body);
            JSONArray results = root.optJSONArray("results");
            if (results == null || results.length() == 0) return "";
            StringBuilder sb = new StringBuilder("以下是联网搜索结果，可作为参考，注意核对时效和来源：\n");
            int count = Math.min(4, results.length());
            for (int i = 0; i < count; i++) {
                JSONObject item = results.optJSONObject(i);
                if (item == null) continue;
                String title = item.optString("title", "").trim();
                String snippet = item.optString("snippet", "").trim();
                String url = item.optString("url", "").trim();
                if (title.isEmpty() && snippet.isEmpty()) continue;
                sb.append("- ").append(title.isEmpty() ? "未命名来源" : title).append("\n");
                if (!snippet.isEmpty()) sb.append("  ").append(snippet).append("\n");
                if (!url.isEmpty()) sb.append("  ").append(url).append("\n");
            }
            return sb.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private Provider findProviderById(String id) {
        for (Provider p : externalProviders) {
            if (id.equals(p.id)) return p;
        }
        return null;
    }

    private boolean isFreeProvider(Provider provider) {
        if (provider == null) return false;
        return "ovh-free".equals(provider.id) || "free-pollinations".equals(provider.id);
    }

    /**
     * 免费通道轮询顺序：当前 OVH 之外的其它 OVH 模型 → Pollinations → DeepSeek 官方。
     * 每个 OVH 模型独立限流（约 2 RPM），换模型可以继续用；换平台则换一个独立的上游服务。
     */
    private List<ModelEntry> buildFreeFallbackChain(Provider failed, ModelEntry current) {
        List<ModelEntry> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        Provider ovh = findProviderById("ovh-free");
        if (ovh != null) {
            for (String model : ovh.models) {
                if (model == null || model.trim().isEmpty()) continue;
                String key = ovh.id + "/" + model;
                if (failed != null && failed.id.equals(ovh.id)
                        && current != null && model.equals(current.modelId)) continue;
                if (seen.add(key)) out.add(new ModelEntry(ovh.id, ovh.name, model, modelDisplay(model)));
            }
        }
        Provider pollinations = findProviderById("free-pollinations");
        if (pollinations != null) {
            List<String> models = pollinations.models.isEmpty()
                    ? java.util.Collections.singletonList("openai-fast") : pollinations.models;
            for (String model : models) {
                if (model == null || model.trim().isEmpty()) continue;
                String key = pollinations.id + "/" + model;
                if (seen.add(key)) {
                    out.add(new ModelEntry(pollinations.id, pollinations.name, model, modelDisplay(model)));
                }
            }
        }
        Provider deepseek = findProviderById("deepseek-official");
        if (deepseek != null && (failed == null || !"deepseek-official".equals(failed.id))) {
            String model = deepseek.models.contains("deepseek-flash") ? "deepseek-flash" : "deepseek-v4-pro";
            if (seen.add(deepseek.id + "/" + model)) {
                out.add(new ModelEntry(deepseek.id, deepseek.name, model, modelDisplay(model)));
            }
        }
        return out;
    }

    private void startChatStream(ModelEntry entry, Provider provider, boolean internal, JSONObject payload, Msg ai) {
        startChatStream(entry, provider, internal, payload, ai, 0);
    }

    private void startChatStream(ModelEntry entry, Provider provider, boolean internal, JSONObject payload, Msg ai, int retry) {
        setStreaming(true);
        tvHint.setText(internal ? R.string.ui_request_server : R.string.ui_request_external);
        String token = internal ? Prefs.token(this) : provider.apiKey;
        currentHandle = Api.streamChat(provider, internal, token, payload, new Api.StreamCb() {
            @Override public void onDelta(String content, String reasoning) {
                if (content != null && !content.isEmpty()) ai.content += content;
                if (reasoning != null && !reasoning.isEmpty()) ai.reasoning += reasoning;
                adapter.notifyLastChanged();
                rvChat.scrollToPosition(adapter.getItemCount() - 1);
            }

            @Override public void onDone() {
                ai.streaming = false;
                cleanEmbeddedThinking(ai);
                if (ai.content == null || ai.content.isEmpty()) {
                    if (ai.reasoning != null && !ai.reasoning.isEmpty()) {
                        ai.content = ai.reasoning;
                        ai.reasoning = "";
                    }
                }
                // 先补全 content，再播报；否则只返回 reasoning 的模型会播报空字符串。
                speakReply(ai.content);
                setStreaming(false);
                adapter.notifyLastChanged();
                saveCurrentConversation();
            }

            @Override public void onError(String message) {
                // 免费通道（OVH / Pollinations）遇到 429 时，按模型和平台轮流切换：
                // OVH 其它模型 → Pollinations → DeepSeek 官方云端。每个平台/模型单独限流，
                // 轮换比原地等 4 秒/8 秒更容易成功。
                if (!internal && isRateLimitError(message)
                        && (ai.content == null || ai.content.trim().isEmpty())
                        && isFreeProvider(provider)) {
                    if (ai.freeFallbacks == null) {
                        ai.freeFallbacks = buildFreeFallbackChain(provider, entry);
                        ai.freeFallbackIndex = 0;
                    }
                    while (ai.freeFallbackIndex < ai.freeFallbacks.size()) {
                        ModelEntry next = ai.freeFallbacks.get(ai.freeFallbackIndex++);
                        Provider nextProvider = findProviderById(next.providerId);
                        if (nextProvider == null) continue;
                        try {
                            payload.put("model", next.modelId);
                        } catch (Exception ignored) {
                        }
                        ai.reasoning = "";
                        Toast.makeText(ChatActivity.this,
                                "免费通道限流，已切换：" + next.displayName, Toast.LENGTH_SHORT).show();
                        startChatStream(next, nextProvider, false, payload, ai, 0);
                        return;
                    }
                }
                boolean freeChainExhausted = ai.freeFallbacks != null
                        && ai.freeFallbackIndex >= ai.freeFallbacks.size();
                if (!internal && !freeChainExhausted && retry < 2 && isRateLimitError(message)
                        && (ai.content == null || ai.content.trim().isEmpty())) {
                    ai.streaming = true;
                    ai.content = "";
                    tvHint.setText(R.string.ui_free_rate_retry);
                    adapter.notifyLastChanged();
                    int delay = retry == 0 ? 4000 : 8000;
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        if (!streaming) return;
                        startChatStream(entry, provider, internal, payload, ai, retry + 1);
                    }, delay);
                    return;
                }
                ai.streaming = false;
                String friendly = friendlyChatError(message);
                if (ai.content == null || ai.content.isEmpty()) ai.content = getString(R.string.ui_request_failed) + "\n" + friendly;
                else ai.content += "\n\n[请求中断] " + friendly;
                setStreaming(false);
                tvHint.setText(R.string.ui_request_failed);
                adapter.notifyLastChanged();
                saveCurrentConversation();
            }
        });
    }

    private boolean isRateLimitError(String message) {
        String lower = message == null ? "" : message.toLowerCase();
        return lower.contains("429") || lower.contains("rate limit") || lower.contains("too many requests");
    }

    private String friendlyChatError(String message) {
        String text = message == null ? "" : message;
        if (isRateLimitError(text)) {
            return getString(R.string.ui_rate_limit);
        }
        if (text.contains("api.deepseek.com")) {
            return getString(R.string.ui_model_load_failed, text);
        }
        if (text.contains("text.pollinations.ai")) {
            return getString(R.string.ui_network_pollinations);
        }
        String lower = text.toLowerCase();
        if (lower.contains("timeout") || lower.contains("timed out") || text.contains("超时")) {
            return getString(R.string.ui_timeout);
        }
        if (text.contains("generativelanguage.googleapis.com")) {
            return getString(R.string.ui_google_unreachable);
        }
        return text;
    }

    /** 兼容小模型把 Thinking Process 写进正文的情况：拆到思考区，正文只留最终答案。 */
    private void cleanEmbeddedThinking(Msg ai) {
        if (ai == null || ai.content == null) return;
        String text = ai.content;
        String lower = text.toLowerCase();
        int header = -1;
        for (String marker : new String[]{"**thinking process:**", "thinking process:", "**thinking process**", "思考过程：", "思考过程:"}) {
            int i = lower.indexOf(marker);
            if (i >= 0 && (header < 0 || i < header)) header = i;
        }
        if (header < 0) return;
        String after = text.substring(header);
        String lowerAfter = after.toLowerCase();
        int answer = -1;
        for (String marker : new String[]{"**final answer:**", "final answer:", "**answer:**", "answer:", "最终答案：", "最终答案:"}) {
            int i = lowerAfter.indexOf(marker);
            if (i >= 0 && (answer < 0 || i < answer)) answer = i;
        }
        if (answer >= 0) {
            String think = after.substring(0, answer).trim();
            String body = after.substring(answer).replaceFirst("(?i)\\*\\*(final answer|answer):\\*\\*", "").replaceFirst("(?i)(final answer|answer):", "").trim();
            String before = text.substring(0, header).trim();
            ai.reasoning = (ai.reasoning == null || ai.reasoning.trim().isEmpty() ? think : ai.reasoning + "\n" + think);
            ai.content = (before.isEmpty() ? "" : before + "\n\n") + body;
        } else {
            ai.reasoning = text.trim();
            ai.content = getString(R.string.ui_reasoning_only);
        }
    }

    private void setStreaming(boolean value) {
        streaming = value;
        btnSend.setText(value ? "■" : "↑");
        updateComposerButtons();
    }

    private void updateComposerButtons() {
        if (btnSend == null || btnVoice == null) return;
        if (streaming) {
            btnSend.setVisibility(View.VISIBLE);
            btnVoice.setVisibility(View.GONE);
            return;
        }
        if (voiceListening) {
            btnSend.setVisibility(View.GONE);
            btnVoice.setVisibility(View.VISIBLE);
            btnVoice.setColorFilter(0xFFFF7676);
            return;
        }
        btnVoice.setColorFilter(0xFFE8E8EA);
        String text = etInput == null || etInput.getText() == null ? "" : etInput.getText().toString().trim();
        boolean hasContent = !text.isEmpty() || !attachments.isEmpty();
        btnSend.setVisibility(hasContent ? View.VISIBLE : View.GONE);
        btnVoice.setVisibility(hasContent ? View.GONE : View.VISIBLE);
    }

    private void stopStreaming() {
        requestSeq++;
        webSearchPending = false;
        if (currentHandle != null) currentHandle.cancel();
        currentHandle = null;
        if (imageCall != null) {
            imageCall.cancel();
            imageCall = null;
        }
        setStreaming(false);
        if (!adapter.data().isEmpty()) {
            Msg last = adapter.data().get(adapter.data().size() - 1);
            if ("assistant".equals(last.role) && last.streaming) {
                last.streaming = false;
                if (last.content == null || last.content.trim().isEmpty()
                        || last.content.startsWith("正在生成图片")
                        || last.content.startsWith("正在理解")) {
                    last.content = "已停止生成";
                }
                adapter.notifyLastChanged();
                saveCurrentConversation();
            }
        }
        tvHint.setText(R.string.ui_stopped);
    }

    @Override protected void onResume() {
        super.onResume();
        if (!appliedLanguage.equals(AppLanguage.currentTag(this))
                || Math.abs(appliedFontScale - Prefs.fontScale(this)) > 0.01f) {
            recreate();
            return;
        }
        if (chatDrawer != null) UpdateManager.check(this);
    }

    @Override protected void onPause() {
        saveCurrentConversation();
        if (voiceReader != null) voiceReader.stop();
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (chatDrawer != null && chatDrawer.isDrawerOpen(historyDrawer)) {
            chatDrawer.closeDrawer(historyDrawer);
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        requestSeq++;
        saveCurrentConversation();
        if (currentHandle != null) currentHandle.cancel();
        if (imageCall != null) {
            imageCall.cancel();
            imageCall = null;
        }
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
            speechRecognizer = null;
        }
        if (voiceReader != null) voiceReader.shutdown();
        super.onDestroy();
    }
}
