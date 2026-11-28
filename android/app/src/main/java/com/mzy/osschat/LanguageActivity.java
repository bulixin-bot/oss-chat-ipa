package com.mzy.osschat;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class LanguageActivity extends Activity {
    private static final int TYPE_HEADER = 0;
    private static final int TYPE_LANG = 1;

    private final List<Row> rows = new ArrayList<>();
    private LanguageAdapter adapter;
    private String query = "";

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_language);

        View root = findViewById(R.id.languageRoot);
        applyInsets(root);
        findViewById(R.id.btnLanguageBack).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tvLanguageTitle)).setText(R.string.settings_choose_language);
        EditText search = findViewById(R.id.etLanguageSearch);
        search.setHint(R.string.settings_search_language);
        ListView list = findViewById(R.id.lvLanguages);
        adapter = new LanguageAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Row row = rows.get(position);
            if (row.type != TYPE_LANG) return;
            Prefs.setLanguage(this, row.lang.tag);
            setResult(RESULT_OK);
            finish();
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                rebuild();
            }
        });
        rebuild();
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

    private void rebuild() {
        rows.clear();
        String current = AppLanguage.currentTag(this);
        if (query.isEmpty()) {
            rows.add(Row.header(getString(R.string.settings_common_languages)));
            rows.add(Row.lang(new AppLanguage.Lang("", systemName(), "")));
            for (AppLanguage.Lang lang : AppLanguage.common(this)) {
                rows.add(Row.lang(lang));
            }
            rows.add(Row.header(getString(R.string.settings_all_languages)));
            Set<String> commonTags = new HashSet<>();
            commonTags.add("");
            for (String tag : AppLanguage.COMMON) commonTags.add(tag);
            for (AppLanguage.Lang lang : AppLanguage.all(this)) {
                if (!commonTags.contains(lang.tag)) rows.add(Row.lang(lang));
            }
        } else {
            List<AppLanguage.Lang> all = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            all.add(new AppLanguage.Lang("", systemName(), ""));
            seen.add("");
            for (AppLanguage.Lang lang : AppLanguage.common(this)) {
                if (seen.add(lang.tag)) all.add(lang);
            }
            for (AppLanguage.Lang lang : AppLanguage.all(this)) {
                if (seen.add(lang.tag)) all.add(lang);
            }
            for (AppLanguage.Lang lang : all) {
                if (matches(lang)) rows.add(Row.lang(lang));
            }
        }
        adapter.notifyDataSetChanged();
    }

    private boolean matches(AppLanguage.Lang lang) {
        if (query.isEmpty()) return true;
        String name = lang.name == null ? "" : lang.name.toLowerCase(Locale.ROOT);
        String english = lang.englishName == null ? "" : lang.englishName.toLowerCase(Locale.ROOT);
        String tag = lang.tag == null ? "" : lang.tag.toLowerCase(Locale.ROOT);
        return name.contains(query) || english.contains(query) || tag.contains(query);
    }

    private String systemName() {
        return getString(R.string.settings_system) + " · " + AppLanguage.displayName(this, "");
    }

    static class Row {
        int type;
        String header;
        AppLanguage.Lang lang;

        static Row header(String value) {
            Row r = new Row();
            r.type = TYPE_HEADER;
            r.header = value;
            return r;
        }

        static Row lang(AppLanguage.Lang value) {
            Row r = new Row();
            r.type = TYPE_LANG;
            r.lang = value;
            return r;
        }
    }

    private class LanguageAdapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int position) { return rows.get(position).type; }
        @Override public boolean isEnabled(int position) { return rows.get(position).type == TYPE_LANG; }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            Row row = rows.get(position);
            if (row.type == TYPE_HEADER) {
                TextView header;
                if (convertView instanceof TextView) header = (TextView) convertView;
                else header = (TextView) LayoutInflater.from(LanguageActivity.this)
                        .inflate(R.layout.item_language_header, parent, false);
                header.setText(row.header);
                return header;
            }
            View view = convertView;
            if (view == null || view instanceof TextView) {
                view = LayoutInflater.from(LanguageActivity.this).inflate(R.layout.item_language, parent, false);
            }
            TextView name = view.findViewById(R.id.tvLanguageName);
            TextView code = view.findViewById(R.id.tvLanguageCode);
            TextView check = view.findViewById(R.id.tvLanguageCheck);
            name.setText(row.lang.name);
            code.setText(row.lang.tag.isEmpty() ? "SYS" : row.lang.tag);
            boolean selected = row.lang.tag.equals(AppLanguage.currentTag(LanguageActivity.this));
            check.setVisibility(selected ? View.VISIBLE : View.GONE);
            return view;
        }
    }
}
