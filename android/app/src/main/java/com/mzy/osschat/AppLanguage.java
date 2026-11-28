package com.mzy.osschat;

import android.content.Context;
import android.content.res.Configuration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 应用语言：系统默认、原生语言名展示、ISO 639-1 全量列表、上下文包装。 */
public final class AppLanguage {
    public static final String SYSTEM = "";
    private static final Locale DEVICE_DEFAULT = Locale.getDefault();

    public static final String[] COMMON = new String[]{
            "zh-CN", "zh-TW", "en", "ja", "ko", "es", "fr", "de", "ru", "ar",
            "pt", "it", "hi", "bn", "ta", "te", "mr", "gu", "pa", "ur",
            "th", "vi", "id", "ms", "fil", "tr", "nl", "pl", "uk", "fa",
            "he", "sw", "ro", "hu", "cs", "el", "sv", "da", "no", "fi"
    };

    private static final Map<String, String> NATIVE = new HashMap<>();
    static {
        NATIVE.put("zh-CN", "简体中文");
        NATIVE.put("zh-TW", "繁體中文");
        NATIVE.put("en", "English");
        NATIVE.put("ja", "日本語");
        NATIVE.put("ko", "한국어");
        NATIVE.put("es", "Español");
        NATIVE.put("fr", "Français");
        NATIVE.put("de", "Deutsch");
        NATIVE.put("ru", "Русский");
        NATIVE.put("ar", "العربية");
        NATIVE.put("pt", "Português");
        NATIVE.put("it", "Italiano");
        NATIVE.put("hi", "हिन्दी");
        NATIVE.put("bn", "বাংলা");
        NATIVE.put("ta", "தமிழ்");
        NATIVE.put("te", "తెలుగు");
        NATIVE.put("mr", "मराठी");
        NATIVE.put("gu", "ગુજરાતી");
        NATIVE.put("pa", "ਪੰਜਾਬੀ");
        NATIVE.put("ur", "اردو");
        NATIVE.put("th", "ไทย");
        NATIVE.put("vi", "Tiếng Việt");
        NATIVE.put("id", "Bahasa Indonesia");
        NATIVE.put("ms", "Bahasa Melayu");
        NATIVE.put("fil", "Filipino");
        NATIVE.put("tr", "Türkçe");
        NATIVE.put("nl", "Nederlands");
        NATIVE.put("pl", "Polski");
        NATIVE.put("uk", "Українська");
        NATIVE.put("fa", "فارسی");
        NATIVE.put("he", "עברית");
        NATIVE.put("sw", "Kiswahili");
        NATIVE.put("ro", "Română");
        NATIVE.put("hu", "Magyar");
        NATIVE.put("cs", "Čeština");
        NATIVE.put("el", "Ελληνικά");
        NATIVE.put("sv", "Svenska");
        NATIVE.put("da", "Dansk");
        NATIVE.put("no", "Norsk");
        NATIVE.put("fi", "Suomi");
    }

    public static final class Lang {
        public final String tag;
        public final String name;
        public final String englishName;

        Lang(String tag, String name, String englishName) {
            this.tag = tag;
            this.name = name;
            this.englishName = englishName;
        }
    }

    private AppLanguage() {
    }

    public static String currentTag(Context c) {
        String v = Prefs.language(c);
        return v == null ? SYSTEM : v;
    }

    public static Locale localeFor(String tag) {
        if (tag == null || tag.trim().isEmpty()) return DEVICE_DEFAULT;
        Locale l = Locale.forLanguageTag(tag);
        if (l == null || l.getLanguage() == null || l.getLanguage().isEmpty()) return Locale.getDefault();
        return l;
    }

    public static Locale currentLocale(Context c) {
        return localeFor(currentTag(c));
    }

    /** 语言名称使用该语言自己的写法；界面文案由资源文件翻译。 */
    public static String displayName(Context c, String tag) {
        if (tag == null || tag.trim().isEmpty()) {
            return DEVICE_DEFAULT.getDisplayName(DEVICE_DEFAULT);
        }
        Locale l = localeFor(tag);
        String n = NATIVE.get(tag);
        if (n != null) return n;
        String nativeName = l.getDisplayName(l);
        if (nativeName != null && !nativeName.trim().isEmpty()) return nativeName;
        return l.getDisplayLanguage(Locale.ENGLISH);
    }

    public static Context wrap(Context base) {
        Locale locale = currentTag(base).isEmpty() ? DEVICE_DEFAULT : localeFor(currentTag(base));
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        config.fontScale = Prefs.fontScale(base);
        return base.createConfigurationContext(config);
    }

    public static List<Lang> common(Context c) {
        List<Lang> out = new ArrayList<>();
        for (String tag : COMMON) out.add(item(tag));
        return out;
    }

    public static List<Lang> all(Context c) {
        Map<String, Lang> map = new HashMap<>();
        for (String tag : Locale.getISOLanguages()) {
            if (tag == null || tag.trim().isEmpty()) continue;
            Lang item = item(tag);
            if (item.name == null || item.name.trim().isEmpty()) continue;
            map.put(item.tag, item);
        }
        for (String tag : COMMON) map.put(tag, item(tag));
        List<Lang> out = new ArrayList<>(map.values());
        Collections.sort(out, new Comparator<Lang>() {
            @Override public int compare(Lang a, Lang b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    private static Lang item(String tag) {
        Locale l = localeFor(tag);
        String nativeName = NATIVE.get(tag);
        if (nativeName == null) nativeName = l.getDisplayName(l);
        if (nativeName == null || nativeName.trim().isEmpty() || nativeName.equalsIgnoreCase(tag)) {
            nativeName = l.getDisplayLanguage(Locale.ENGLISH);
        }
        if (nativeName == null || nativeName.trim().isEmpty()) nativeName = tag;
        String english = l.getDisplayLanguage(Locale.ENGLISH);
        return new Lang(tag, nativeName, english == null ? "" : english);
    }
}
