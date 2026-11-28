package com.mzy.osschat;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class InfoActivity extends Activity {
    public static final String EXTRA_TYPE = "type";

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_info);

        View root = findViewById(R.id.infoRoot);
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

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        TextView title = findViewById(R.id.tvInfoTitle);
        TextView body = findViewById(R.id.tvInfoBody);
        String type = getIntent().getStringExtra(EXTRA_TYPE);
        if (type == null) type = "help";
        int raw;
        boolean chinese = useChineseInfo();
        if ("agreement".equals(type)) {
            title.setText(R.string.ui_agreement);
            raw = chinese ? R.raw.user_agreement : R.raw.user_agreement_en;
        } else if ("privacy".equals(type)) {
            title.setText(R.string.ui_privacy);
            raw = chinese ? R.raw.privacy_policy : R.raw.privacy_policy_en;
        } else {
            title.setText(R.string.ui_help);
            raw = chinese ? R.raw.help : R.raw.help_en;
        }
        body.setText(readRaw(raw));
    }

    private boolean useChineseInfo() {
        String tag = AppLanguage.currentTag(this);
        if (tag != null && !tag.trim().isEmpty()) {
            return tag.toLowerCase(Locale.ROOT).startsWith("zh");
        }
        try {
            Locale locale = getResources().getConfiguration().getLocales().get(0);
            return locale != null && "zh".equalsIgnoreCase(locale.getLanguage());
        } catch (Exception ignored) {
            return false;
        }
    }

    private String readRaw(int id) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(getResources().openRawResource(id), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString().trim();
        } catch (Exception e) {
            return getString(R.string.ui_info_read_failed, e.getMessage());
        }
    }
}
