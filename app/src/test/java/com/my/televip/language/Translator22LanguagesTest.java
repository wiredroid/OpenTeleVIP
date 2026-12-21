package com.my.televip.language;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class Translator22LanguagesTest {

    @Test
    public void all22LanguagePacksAreValidUtf8WithNoMojibake() throws Exception {
        assertEquals(22, Translator.BUNDLED_LANGUAGES.length);
        String[] required = {Keys.SettingsName, Keys.TabPrivacy, Keys.TabChats, Keys.TabAppearance, Keys.TabTools, Keys.SearchHint};
        for (String code : Translator.BUNDLED_LANGUAGES) {
            try (InputStream is = getClass().getClassLoader().getResourceAsStream("lang/" + code + ".json")) {
                assertNotNull("Missing lang pack: " + code, is);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
                String raw = new String(out.toByteArray(), StandardCharsets.UTF_8);
                JSONObject json = new JSONObject(raw);
                for (String k : required) {
                    assertTrue("Missing key " + k + " in " + code, json.has(k));
                }
                JSONArray names = json.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String key = names.getString(i);
                        String val = json.optString(key, "");
                        assertFalse("Mojibake detected in " + code + "." + key + ": " + val,
                                val.contains("\u00C3") || val.contains("\u00C2\u00B7") || val.contains("\uFFFD"));
                    }
                }
            }
        }
        assertTrue(Translator.isRTLLanguage("ar"));
        assertTrue(Translator.isRTLLanguage("fa"));
        assertTrue(Translator.isRTLLanguage("ur"));
        assertEquals("3\u670812\u65E5", Translator.formatMonthDay("ja", 3, 12));
        assertEquals("3\uC6D4 12\uC77C", Translator.formatMonthDay("ko", 3, 12));
        assertEquals("OpenTeleVIP", Translator.stripEmoji("\uD83D\uDEF8 OpenTeleVIP"));
    }
}
