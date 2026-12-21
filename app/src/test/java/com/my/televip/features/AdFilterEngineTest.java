package com.my.televip.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class AdFilterEngineTest {

    @Test
    public void matchesMultiLanguageAndNormalizesHomoglyphsAndZeroWidth() {
        AdFilterEngine engine = new AdFilterEngine();
        engine.setRules(Arrays.asList(
                "free crypto giveaway",
                "电报会员代充",
                "заработок без вложений",
                "ربح مضمون يوميا",
                "@scam_channel",
                "t.me/kuai"
        ));

        // Zero-width chars stripped + Cyrillic homoglyph folded ("frее" with Cyrillic е)
        assertTrue(engine.matches("fr\u200B\u0435e crypto giv\u0435away!", null, null));
        assertTrue(engine.matches("低价电报会员代充秒到", null, null));
        assertTrue(engine.matches("Заработок без вложений сегодня", null, null));
        assertTrue(engine.matches("فرصة ربح مضمون يوميا", null, null));

        // Exact handle & URL boundary: t.me/kuai must NOT match t.me/kuaishou
        assertTrue(engine.matches("Join https://t.me/kuai now", null, null));
        assertFalse(engine.matches("Watch https://t.me/kuaishou video", null, null));

        // Inline button URL matching
        assertTrue(engine.matches("Normal text", Collections.singletonList("https://t.me/scam_channel"), null));
        // Username list matching
        assertTrue(engine.matches("Normal text", null, Collections.singletonList("@scam_channel")));
    }

    @Test
    public void albumGroupingBlocksSiblings() {
        AdFilterEngine engine = new AdFilterEngine();
        assertFalse(engine.isGroupBlocked(12345L));
        engine.markGroupBlocked(12345L);
        assertTrue(engine.isGroupBlocked(12345L));
        engine.clearBlockedGroups();
        assertFalse(engine.isGroupBlocked(12345L));
    }

    @Test
    public void phoneProtectionDetectsNumberInText() {
        assertTrue(PhoneProtection.containsPhoneNumber("Call me at +1 (555) 123-4567", "+15551234567"));
        assertFalse(PhoneProtection.containsPhoneNumber("Meeting at 14:30 room 4", "+15551234567"));
        assertEquals("15551234567", PhoneProtection.digitsOnly("+1 (555) 123-4567"));
    }
}
