package com.mzy.osschat;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.Locale;

public class SettingsActivity extends Activity {
    private static final int REQ_LANGUAGE = 41;

    private LinearLayout content;
    private TextView languageValue;
    private TextView appearanceValue;
    private TextView fontSizeValue;
    private TextView personalizationValue;
    private ChatHistoryStore historyStore;

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_settings);

        View root = findViewById(R.id.settingsRoot);
        GlassUi.applyScreen(root);
        applyInsets(root);
        content = findViewById(R.id.settingsContent);
        historyStore = new ChatHistoryStore(this);

        findViewById(R.id.btnSettingsBack).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tvSettingsTitle)).setText(R.string.settings_title);

        buildAccountSection();
        buildAppSection();
        buildVoiceSection();
        buildAboutSection();
        buildHelpSection();
        buildLogoutSection();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshValues();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_LANGUAGE && resultCode == RESULT_OK) {
            recreate();
        }
    }

    private void applyInsets(View root) {
        int pl = root.getPaddingLeft();
        int pt = root.getPaddingTop();
        int pr = root.getPaddingRight();
        int pb = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = WindowInsetsCompat.toWindowInsetsCompat(insets, v)
                    .getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(pl, pt + bars.top, pr, pb + bars.bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    private void buildAccountSection() {
        addSection(getString(R.string.settings_account));
        LinearLayout card = addCard();
        addRow(card, R.drawable.ic_settings_account, getString(R.string.settings_account_manage), "",
                v -> showAccount());
        addDivider(card);
        addRow(card, R.drawable.ic_settings_data, getString(R.string.settings_data_manage), "",
                v -> showData());
    }

    private void buildAppSection() {
        addSection(getString(R.string.settings_app));
        LinearLayout card = addCard();
        languageValue = addRow(card, R.drawable.ic_settings_language, getString(R.string.settings_language),
                languageLabel(), v -> openLanguage());
        addDivider(card);
        appearanceValue = addRow(card, R.drawable.ic_settings_appearance, getString(R.string.settings_appearance),
                appearanceLabel(), v -> showAppearance());
        addDivider(card);
        fontSizeValue = addRowTextIcon(card, "AA", getString(R.string.settings_font_size),
                fontLabel(), v -> showFontSize());
        addDivider(card);
        personalizationValue = addRow(card, R.drawable.ic_settings_personalization,
                getString(R.string.ui_personalization_title), personalizationLabel(), v -> showPersonalization());
        addDivider(card);
        addRow(card, R.drawable.ic_settings_kb, getString(R.string.settings_knowledge), Prefs.kbName(this),
                v -> showKnowledgeBase());
    }

    private void buildVoiceSection() {
        addSection(getString(R.string.settings_voice));
        LinearLayout card = addCard();
        addRow(card, R.drawable.ic_settings_voice, getString(R.string.settings_voice_style),
                getString(R.string.settings_voice_system), v -> openSystemTts());
    }

    private void buildAboutSection() {
        addSection(getString(R.string.settings_about));
        LinearLayout card = addCard();
        addRow(card, R.drawable.ic_settings_update, getString(R.string.settings_check_update),
                BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                v -> UpdateManager.check(this, true));
        addDivider(card);
        addRow(card, R.drawable.ic_settings_terms, getString(R.string.settings_terms), "",
                v -> openInfo("agreement"));
    }

    private void buildHelpSection() {
        LinearLayout card = addCard();
        addRow(card, 0, getString(R.string.settings_help_feedback), "", v -> showHelp());
        addDivider(card);
        addRowTextIcon(card, "🔑", getString(R.string.ui_free_api_keys), "Gemini / Groq / SiliconFlow / 智谱 / 百炼 / OpenRouter",
                v -> showFreeKeyLinks());
    }

    private void showFreeKeyLinks() {
        String[] names = {
                "Google Gemini / AI Studio",
                "Groq",
                "SiliconFlow 硅基流动",
                "智谱 BigModel",
                "阿里云百炼",
                "OpenRouter"
        };
        String[] urls = {
                "https://aistudio.google.com/app/apikey",
                "https://console.groq.com/keys",
                "https://cloud.siliconflow.cn/account/ak",
                "https://open.bigmodel.cn/usercenter/apikeys",
                "https://bailian.console.aliyun.com/",
                "https://openrouter.ai/keys"
        };
        DsDialog.list(this, getString(R.string.ui_free_api_keys), names, which -> {
            if (which >= 0 && which < urls.length) openUrl(urls[which]);
        }, -1);
    }

    private void buildLogoutSection() {
        LinearLayout card = addCard();
        addRow(card, R.drawable.ic_settings_logout, getString(R.string.settings_logout), "",
                v -> confirmLogout());
    }

    private void addSection(String title) {
        TextView label = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(22);
        lp.bottomMargin = dp(8);
        label.setLayoutParams(lp);
        label.setText(title);
        label.setTextColor(0xFF8A8F98);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        content.addView(label);
    }

    private LinearLayout addCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(GlassUi.cardRes(this));
        card.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        content.addView(card);
        return card;
    }

    private TextView addRow(LinearLayout card, int iconRes, String title, String value, View.OnClickListener click) {
        TextView[] holder = new TextView[1];
        View row = LayoutInflater.from(this).inflate(R.layout.item_settings_row, card, false);
        ImageView icon = row.findViewById(R.id.ivRowIcon);
        TextView iconText = row.findViewById(R.id.tvRowIconText);
        if (iconRes != 0) {
            icon.setImageResource(iconRes);
            icon.setVisibility(View.VISIBLE);
            iconText.setVisibility(View.GONE);
        } else {
            icon.setVisibility(View.GONE);
            iconText.setText("?");
            iconText.setVisibility(View.VISIBLE);
        }
        ((TextView) row.findViewById(R.id.tvRowTitle)).setText(title);
        TextView tvValue = row.findViewById(R.id.tvRowValue);
        tvValue.setText(value);
        row.setOnClickListener(click);
        card.addView(row);
        holder[0] = tvValue;
        return tvValue;
    }

    private TextView addRowTextIcon(LinearLayout card, String icon, String title, String value, View.OnClickListener click) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_settings_row, card, false);
        ImageView image = row.findViewById(R.id.ivRowIcon);
        image.setVisibility(View.GONE);
        TextView iconText = row.findViewById(R.id.tvRowIconText);
        iconText.setText(icon);
        iconText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        iconText.setVisibility(View.VISIBLE);
        ((TextView) row.findViewById(R.id.tvRowTitle)).setText(title);
        TextView tvValue = row.findViewById(R.id.tvRowValue);
        tvValue.setText(value);
        row.setOnClickListener(click);
        card.addView(row);
        return tvValue;
    }

    private void addDivider(LinearLayout card) {
        View divider = new View(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.leftMargin = dp(54);
        divider.setLayoutParams(lp);
        divider.setBackgroundColor(0xFF26262A);
        card.addView(divider);
    }

    private void refreshValues() {
        if (languageValue != null) languageValue.setText(languageLabel());
        if (appearanceValue != null) appearanceValue.setText(appearanceLabel());
        if (fontSizeValue != null) fontSizeValue.setText(fontLabel());
        if (personalizationValue != null) personalizationValue.setText(personalizationLabel());
    }

    private String styleLabel(int style) {
        if (style == 1) return getString(R.string.ui_style_concise);
        if (style == 2) return getString(R.string.ui_style_detailed);
        return getString(R.string.ui_style_default);
    }

    private String personalizationLabel() {
        String glass = getString(Prefs.glassEnabled(this) ? R.string.ui_glass_on : R.string.ui_glass_off);
        if (!Prefs.hasPersonalization(this)) return glass;
        return glass + " · " + styleLabel(Prefs.replyStyle(this));
    }

    private void showPersonalization() {
        String nickname = Prefs.personalNickname(this);
        String instructions = Prefs.personalInstructions(this);
        String[] items = {
                getString(R.string.ui_glass_style) + " · "
                        + getString(Prefs.glassEnabled(this) ? R.string.ui_glass_on : R.string.ui_glass_off),
                getString(R.string.ui_personalization_style) + " · " + styleLabel(Prefs.replyStyle(this)),
                getString(R.string.ui_personalization_nickname) + " · "
                        + (nickname.isEmpty() ? getString(R.string.ui_personalization_not_set) : nickname),
                getString(R.string.ui_personalization_instructions) + " · "
                        + (instructions.isEmpty() ? getString(R.string.ui_personalization_not_set) : getString(R.string.ui_personalization_set)),
                getString(R.string.ui_personalization_reset)
        };
        DsDialog.list(this, getString(R.string.ui_personalization_title), items, which -> {
            if (which == 0) toggleGlass();
            else if (which == 1) chooseReplyStyle();
            else if (which == 2) editNickname();
            else if (which == 3) editInstructions();
            else if (which == 4) resetPersonalization();
        }, 4);
    }

    private void toggleGlass() {
        Prefs.setGlassEnabled(this, !Prefs.glassEnabled(this));
        Toast.makeText(this, R.string.ui_glass_saved, Toast.LENGTH_SHORT).show();
        recreate();
    }

    private void chooseReplyStyle() {
        String[] options = {getString(R.string.ui_style_default), getString(R.string.ui_style_concise),
                getString(R.string.ui_style_detailed)};
        int checked = Prefs.replyStyle(this);
        if (checked < 0 || checked > 2) checked = 0;
        DsDialog.singleChoice(this, getString(R.string.ui_personalization_style_title), options, checked, which -> {
            Prefs.setReplyStyle(this, which);
            refreshValues();
            Toast.makeText(this, R.string.ui_personalization_saved, Toast.LENGTH_SHORT).show();
        });
    }

    private void editNickname() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(inputLabel(getString(R.string.ui_personalization_nickname)));
        EditText input = inputBox(Prefs.personalNickname(this), getString(R.string.ui_personalization_nickname_hint));
        box.addView(input);
        DsDialog.custom(this, getString(R.string.ui_personalization_nickname), box,
                getString(R.string.settings_confirm), dialog -> {
                    Prefs.setPersonalNickname(this, input.getText().toString());
                    refreshValues();
                    Toast.makeText(this, R.string.ui_personalization_saved, Toast.LENGTH_SHORT).show();
                }, false);
    }

    private void editInstructions() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(inputLabel(getString(R.string.ui_personalization_instructions)));
        EditText input = inputBox(Prefs.personalInstructions(this), getString(R.string.ui_personalization_instructions_hint));
        input.setSingleLine(false);
        input.setMinLines(4);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        box.addView(input);
        DsDialog.custom(this, getString(R.string.ui_personalization_instructions), box,
                getString(R.string.settings_confirm), dialog -> {
                    Prefs.setPersonalInstructions(this, input.getText().toString());
                    refreshValues();
                    Toast.makeText(this, R.string.ui_personalization_saved, Toast.LENGTH_SHORT).show();
                }, false);
    }

    private void resetPersonalization() {
        DsDialog.message(this, getString(R.string.ui_personalization_reset),
                getString(R.string.ui_personalization_reset_confirm),
                getString(R.string.ui_personalization_reset), dialog -> {
                    Prefs.setPersonalNickname(this, "");
                    Prefs.setPersonalInstructions(this, "");
                    Prefs.setReplyStyle(this, 0);
                    refreshValues();
                    Toast.makeText(this, R.string.ui_personalization_saved, Toast.LENGTH_SHORT).show();
                }, true);
    }

    private String languageLabel() {
        String tag = AppLanguage.currentTag(this);
        if (tag.isEmpty()) {
            return getString(R.string.settings_system) + " · " + AppLanguage.displayName(this, "");
        }
        return AppLanguage.displayName(this, tag);
    }

    private String appearanceLabel() {
        return "dark".equals(Prefs.appearance(this))
                ? getString(R.string.settings_dark)
                : getString(R.string.settings_system);
    }

    private String fontLabel() {
        float s = Prefs.fontScale(this);
        if (s <= 0.95f) return getString(R.string.settings_small);
        if (s >= 1.12f) return getString(R.string.settings_large);
        return getString(R.string.settings_standard);
    }

    private void openLanguage() {
        startActivityForResult(new Intent(this, LanguageActivity.class), REQ_LANGUAGE);
    }

    private void showAppearance() {
        String[] options = {getString(R.string.settings_system), getString(R.string.settings_dark)};
        int checked = "dark".equals(Prefs.appearance(this)) ? 1 : 0;
        DsDialog.singleChoice(this, getString(R.string.settings_appearance), options, checked, which -> {
            Prefs.setAppearance(this, which == 1 ? "dark" : "system");
            refreshValues();
        });
    }

    private void showFontSize() {
        String[] options = {getString(R.string.settings_small), getString(R.string.settings_standard),
                getString(R.string.settings_large)};
        int checked = 1;
        float s = Prefs.fontScale(this);
        if (s <= 0.95f) checked = 0;
        else if (s >= 1.12f) checked = 2;
        DsDialog.singleChoice(this, getString(R.string.settings_font_title), options, checked, which -> {
            float scale = which == 0 ? 0.9f : (which == 2 ? 1.15f : 1.0f);
            Prefs.setFontScale(this, scale);
            recreate();
        });
    }

    private void showAccount() {
        String email = Prefs.email(this);
        if (email == null || email.trim().isEmpty()) email = "—";

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView note = new TextView(this);
        note.setText(R.string.settings_account_body);
        note.setTextColor(0xFF9A9FA8);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        box.addView(note);

        TextView emailView = new TextView(this);
        emailView.setText(email);
        emailView.setTextColor(0xFFF2F3F5);
        emailView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        emailView.setPadding(dp(16), dp(14), dp(16), dp(14));
        emailView.setBackgroundResource(R.drawable.bg_ds_input);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        emailView.setLayoutParams(lp);
        box.addView(emailView);

        DsDialog.base(this, getString(R.string.settings_account_title), box,
                getString(R.string.settings_confirm), null, null, false);
    }

    private void showData() {
        DsDialog.list(this, getString(R.string.settings_data_title),
                new String[]{getString(R.string.settings_data_clear)}, which -> {
                    DsDialog.message(this, getString(R.string.settings_data_title),
                            getString(R.string.settings_data_clear_confirm),
                            getString(R.string.settings_confirm), dialog -> {
                                historyStore.clearAll();
                                Toast.makeText(this, R.string.settings_data_clear, Toast.LENGTH_SHORT).show();
                            }, true);
                }, 0);
    }

    private void showKnowledgeBase() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(inputLabel(getString(R.string.settings_kb_id)));
        EditText id = inputBox(Prefs.kbId(this), getString(R.string.settings_kb_id));
        id.setInputType(InputType.TYPE_CLASS_TEXT);
        box.addView(id);
        box.addView(inputLabel(getString(R.string.settings_kb_name)));
        EditText name = inputBox(Prefs.kbName(this), getString(R.string.settings_kb_name));
        box.addView(name);
        TextView tip = new TextView(this);
        tip.setText(R.string.settings_kb_tip);
        tip.setTextColor(0xFF8A8F98);
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tip.setLineSpacing(dp(4), 1f);
        tip.setPadding(0, dp(12), 0, 0);
        box.addView(tip);
        DsDialog.custom(this, getString(R.string.settings_kb_title), box,
                getString(R.string.settings_confirm), dialog -> {
                    Prefs.setKbId(this, id.getText().toString());
                    Prefs.setKbName(this, name.getText().toString());
                }, false);
    }

    private TextView inputLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(0xFF9A9FA8);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(6);
        label.setLayoutParams(lp);
        return label;
    }

    private EditText inputBox(String value, String hint) {
        EditText input = new EditText(this);
        input.setText(value);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        input.setTextColor(0xFFF2F3F5);
        input.setHintTextColor(0xFF7E838C);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackgroundResource(R.drawable.bg_ds_input);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(2);
        input.setLayoutParams(lp);
        return input;
    }

    private void openSystemTts() {
        try {
            startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
                Toast.makeText(this, R.string.settings_voice_system, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showHelp() {
        DsDialog.list(this, getString(R.string.settings_help_title),
                new String[]{getString(R.string.settings_help_open), getString(R.string.settings_feedback_open)},
                which -> {
                    if (which == 0) openInfo("help");
                    else openUrl("https://siliconnel.top/oss-chat/feedback.html");
                }, -1);
    }

    private void openInfo(String type) {
        Intent i = new Intent(this, InfoActivity.class);
        i.putExtra(InfoActivity.EXTRA_TYPE, type);
        startActivity(i);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
    }

    private void confirmLogout() {
        DsDialog.message(this, getString(R.string.settings_logout), getString(R.string.settings_logout_confirm),
                getString(R.string.settings_logout), dialog -> {
                    historyStore.clearAll();
                    Prefs.logout(this);
                    Intent i = new Intent(this, LoginActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                    finish();
                }, true);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
