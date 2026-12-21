package com.my.televip.language;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.logging.Logger;
import com.my.televip.virtuals.messenger.LocaleController;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads and resolves all 22 OpenTeleVIP language packs with RTL support (ar, fa, ur),
 * CJK date formatting, English search fallback, and relative time formatting.
 */
public class Translator {

    private static final String LANG_DIR = "lang/";

    public static final String[] BUNDLED_LANGUAGES = {
            "en", "ar", "fa", "ur", "tr", "zh", "ja", "ko", "hi", "bn", "ta",
            "th", "vi", "ms", "id", "fr", "es", "de", "it", "ru", "uk", "pt"
    };

    public static final String[] PICKER_LANGUAGES = BUNDLED_LANGUAGES;

    public static final String[] REGION_ASIA = {"ar", "fa", "ur", "tr", "zh", "ja", "ko", "hi", "bn", "ta", "th", "vi", "ms", "id"};
    public static final String[] REGION_EUROPE = {"en", "fr", "es", "de", "it", "ru", "uk"};
    public static final String[] REGION_AMERICAS = {"pt"};

    private static final String LANGUAGE_PREF = "Language";
    private static final Map<String, JSONObject> langMap = new HashMap<>();
    private static LocaleController localeController;

    public static void init() {
        try {
            loadAllLanguages();
            localeController = new LocaleController();
        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    private static void loadAllLanguages() {
        int loaded = loadFromClassLoader();
        if (loaded == 0) loaded = loadFromModuleApk();
        if (loaded == 0) Logger.w("no language pack could be loaded, falling back to raw keys");
    }

    private static int loadFromClassLoader() {
        int loaded = 0;
        try {
            ClassLoader loader = Translator.class.getClassLoader();
            if (loader == null) return 0;
            for (String code : listLanguages(loader)) {
                try (InputStream is = loader.getResourceAsStream(LANG_DIR + code + ".json")) {
                    if (is == null) continue;
                    langMap.put(code, new JSONObject(readFully(is)));
                    loaded++;
                } catch (Throwable e) {
                    Logger.e(e);
                }
            }
        } catch (Throwable e) {
            Logger.e(e);
        }
        return loaded;
    }

    private static Set<String> listLanguages(ClassLoader loader) {
        Set<String> codes = new LinkedHashSet<>();
        try (InputStream index = loader.getResourceAsStream(LANG_DIR + "languages.txt")) {
            if (index != null) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(index, StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty() && !line.startsWith("#")) codes.add(line);
                }
            }
        } catch (Throwable ignored) {
        }
        for (String fallback : BUNDLED_LANGUAGES) codes.add(fallback);
        return codes;
    }

    private static int loadFromModuleApk() {
        String modulePath = com.my.televip.utils.Utils.modulePath;
        if (modulePath == null || modulePath.isEmpty()) return 0;
        int loaded = 0;
        try (ZipFile zipFile = new ZipFile(modulePath)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".json")) continue;
                if (!name.startsWith(LANG_DIR) && !name.startsWith("assets/lang/")) continue;
                String langCode = name.substring(name.lastIndexOf('/') + 1, name.lastIndexOf('.'));
                try (InputStream is = zipFile.getInputStream(entry)) {
                    langMap.put(langCode, new JSONObject(readFully(is)));
                    loaded++;
                }
            }
        } catch (Throwable e) {
            Logger.e(e);
        }
        return loaded;
    }

    private static String readFully(InputStream is) throws Exception {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int bytesRead;
        while ((bytesRead = is.read(buffer)) != -1) baos.write(buffer, 0, bytesRead);
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }

    public static String getPickedLanguage() {
        try {
            String picked = ConfigPreferences.getString(LANGUAGE_PREF);
            return picked == null ? "" : picked;
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static void setPickedLanguage(String code) {
        if (code == null || code.isEmpty()) {
            ConfigPreferences.remove(LANGUAGE_PREF);
        } else {
            ConfigPreferences.putString(LANGUAGE_PREF, code);
        }
    }

    private static String clientLanguage() {
        if (localeController == null) return null;
        try {
            Locale locale = localeController.getCurrentLocale();
            return locale == null ? null : locale.getLanguage();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String getLanguage() {
        String picked = getPickedLanguage();
        if (!picked.isEmpty() && langMap.containsKey(picked)) return picked;
        return clientLanguage();
    }

    private static JSONObject currentPack() {
        String lang = getLanguage();
        return lang == null ? null : langMap.get(lang);
    }

    public static boolean isRTL() {
        String picked = getPickedLanguage();
        if (!picked.isEmpty() && langMap.containsKey(picked)) return isRTLLanguage(picked);
        try {
            return LocaleController.isRTL();
        } catch (Throwable ignored) {
            return isRTLLanguage(clientLanguage());
        }
    }

    public static boolean isRTLLanguage(String lang) {
        return "ar".equals(lang) || "fa".equals(lang) || "ur".equals(lang);
    }

    public static boolean isDayFirst() {
        String lang = getLanguage();
        if (lang == null || !langMap.containsKey(lang)) return isRTL();
        return !"en".equals(lang) && !"zh".equals(lang) && !"ja".equals(lang) && !"ko".equals(lang);
    }

    /** Formats a month and day appropriately for CJK vs Western/RTL locales. */
    public static String formatMonthDay(String lang, int month1Based, int day) {
        if ("zh".equals(lang) || "ja".equals(lang)) {
            return month1Based + "\u6708" + day + "\u65E5";
        }
        if ("ko".equals(lang)) {
            return month1Based + "\uC6D4 " + day + "\uC77C";
        }
        return day + "/" + month1Based;
    }

    public static String nativeName(String code) {
        switch (code) {
            case "en": return "English";
            case "ar": return "العربية";
            case "fa": return "فارسی";
            case "ur": return "اردو";
            case "tr": return "Türkçe";
            case "zh": return "简体中文";
            case "ja": return "日本語";
            case "ko": return "한국어";
            case "hi": return "हिन्दी";
            case "bn": return "বাংলা";
            case "ta": return "தமிழ்";
            case "th": return "ไทย";
            case "vi": return "Tiếng Việt";
            case "ms": return "Bahasa Melayu";
            case "id": return "Bahasa Indonesia";
            case "fr": return "Français";
            case "es": return "Español";
            case "de": return "Deutsch";
            case "it": return "Italiano";
            case "ru": return "Русский";
            case "uk": return "Українська";
            case "pt": return "Português (Brasil)";
            default: return code;
        }
    }

    public static String englishText(String key) {
        JSONObject en = langMap.get("en");
        if (en != null && en.has(key)) return en.optString(key);
        return key;
    }

    public static String formatRelativeTime(long timestampMs) {
        if (timestampMs <= 0) return "";
        long diffSec = Math.max(0, (System.currentTimeMillis() - timestampMs) / 1000L);
        if (diffSec < 60) return get(Keys.JustNow);
        long min = diffSec / 60;
        if (min < 60) return get(Keys.MinutesAgo, min);
        long hours = min / 60;
        if (hours < 24) return get(Keys.HoursAgo, hours);
        return get(Keys.DaysAgo, hours / 24);
    }

    /** Removes decorative emojis from menu/settings strings when HideMenuEmojis is enabled. */
    public static String stripEmoji(String text) {
        if (text == null || text.isEmpty()) return text;
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            boolean isEmoji = cp >= 0x1F000
                    || (cp >= 0x2600 && cp <= 0x27BF)
                    || (cp >= 0x2B50 && cp <= 0x2B55)
                    || cp == 0xFE0F
                    || cp == 0x200D;
            if (isEmoji) {
                i += Character.charCount(cp);
                continue;
            }
            sb.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        return sb.toString().replaceAll(" {2,}", " ").trim();
    }

    public static void withTextDirection(Runnable build) {
        boolean swapped = false;
        boolean clientRtl = false;
        try {
            clientRtl = LocaleController.isRTL();
            boolean rtl = isRTL();
            if (rtl != clientRtl) {
                swappedClientRtl = clientRtl;
                LocaleController.setRTL(rtl);
                swapped = true;
            }
        } catch (Throwable e) {
            Logger.e(e);
        }
        try {
            build.run();
        } finally {
            if (swapped) {
                swappedClientRtl = null;
                try {
                    LocaleController.setRTL(clientRtl);
                } catch (Throwable e) {
                    Logger.e(e);
                }
            }
        }
    }

    private static volatile Boolean swappedClientRtl;

    public static boolean isClientRTL() {
        Boolean swapped = swappedClientRtl;
        return swapped != null ? swapped : LocaleController.isRTL();
    }

    public static String get(String key) {
        String text = optional(key);
        return text != null ? text : key;
    }

    public static String optional(String key) {
        if (key == null) return null;
        try {
            JSONObject langJson = currentPack();
            if (langJson != null && langJson.has(key)) return langJson.optString(key);
            JSONObject enJson = langMap.get("en");
            if (enJson != null && enJson.has(key)) return enJson.optString(key);
        } catch (Throwable e) {
            Logger.e(e);
        }
        return null;
    }

    public static String get(String key, Object... args) {
        String text = get(key);
        if (args == null || args.length == 0) return text;
        try {
            return String.format(text, args);
        } catch (Throwable e) {
            Logger.e(e);
            return text;
        }
    }
}
