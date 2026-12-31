package com.my.televip;

import com.my.televip.compat.ClientCompatRegistry;
import com.my.televip.features.DeletedMessageMenu;
import com.my.televip.features.PhoneProtection;
import com.my.televip.language.Translator;
import com.my.televip.settings.ui.ThemeEngine;
import com.my.televip.updates.UpdateCheck;
import com.my.televip.virtuals.ui.Cells.ChatMessageCell;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Regression tests covering critical runtime bugs fixed during the hardening pass.
 */
public class RegressionHardeningTest {

    @Test
    public void stripEmojiPreservesSymbolsAndPunctuation() {
        assertEquals("© OpenTeleVIP · 25°C ± 2 → ₹100",
                Translator.stripEmoji("🔒 © OpenTeleVIP · 25°C ± 2 → ₹100 🛡️"));
        assertEquals("Hide seen", Translator.stripEmoji("👁️ Hide seen"));
        assertEquals("Plain text", Translator.stripEmoji("Plain text"));
    }

    @Test
    public void hasSecondsDistinguishesReadTimeFromSeconds() {
        assertFalse(ChatMessageCell.hasSeconds(null));
        assertFalse(ChatMessageCell.hasSeconds("14:42"));
        assertTrue(ChatMessageCell.hasSeconds("14:42:51"));
        // Regression: two separate HH:mm timestamps must NOT count as having seconds
        assertFalse(ChatMessageCell.hasSeconds("Read 14:45 14:42"));
        assertTrue(ChatMessageCell.hasSeconds("Read 14:45 14:42:51"));
        assertFalse(ChatMessageCell.hasSeconds("2:42 PM"));
        assertTrue(ChatMessageCell.hasSeconds("2:42:09 PM"));
    }

    @Test
    public void phoneProtectionDetectsFormattedAndTrailingDigits() {
        assertEquals("15551234567", PhoneProtection.digitsOnly("+1 (555) 123-4567"));
        assertTrue(PhoneProtection.containsPhoneNumber("Call me at 555-123-4567", "+15551234567"));
        assertTrue(PhoneProtection.containsPhoneNumber("My number is +1 555 123 4567", "15551234567"));
        assertFalse(PhoneProtection.containsPhoneNumber("Hello world", "+15551234567"));
        assertFalse(PhoneProtection.containsPhoneNumber("Code 12345", "+15551234567"));
        assertFalse(PhoneProtection.containsPhoneNumber("1234567", "12345"));
    }

    @Test
    public void deletedMessageMenuFiltersServerOptionsOnly() {
        assertTrue(DeletedMessageMenu.isServerOption(2));   // FORWARD
        assertTrue(DeletedMessageMenu.isServerOption(8));   // REPLY
        assertTrue(DeletedMessageMenu.isServerOption(12));  // EDIT
        assertTrue(DeletedMessageMenu.isServerOption(13));  // PIN
        assertTrue(DeletedMessageMenu.isServerOption(14));  // UNPIN
        assertTrue(DeletedMessageMenu.isServerOption(22));  // COPY_LINK
        assertTrue(DeletedMessageMenu.isServerOption(23));  // REPORT_CHAT
        assertTrue(DeletedMessageMenu.isServerOption(28));  // STATISTICS
        assertTrue(DeletedMessageMenu.isServerOption(115)); // VIEW_STATISTICS

        assertFalse(DeletedMessageMenu.isServerOption(1));  // DELETE (local ok)
        assertFalse(DeletedMessageMenu.isServerOption(3));  // COPY
        assertFalse(DeletedMessageMenu.isServerOption(4));  // SAVE_TO_GALLERY
        assertFalse(DeletedMessageMenu.isServerOption(6));  // SHARE
        assertFalse(DeletedMessageMenu.isServerOption(29)); // TRANSLATE
    }

    @Test
    public void clientCompatRegistryChecksStatuses() {
        String sample = "{\"checked\":\"2026-12-17\",\"clients\":{"
                + "\"org.telegram.messenger\":{\"name\":\"Telegram\",\"ok\":[\"13.4.6\"],\"broken\":[\"12.0.0\"],\"url\":\"https://telegram.org\"}}}";
        ClientCompatRegistry.loadFromJson(sample);
        assertEquals(ClientCompatRegistry.Status.TESTED_OK,
                ClientCompatRegistry.checkVersion("org.telegram.messenger", "13.4.6"));
        assertEquals(ClientCompatRegistry.Status.BROKEN,
                ClientCompatRegistry.checkVersion("org.telegram.messenger", "12.0.0"));
        assertEquals(ClientCompatRegistry.Status.UNKNOWN,
                ClientCompatRegistry.checkVersion("org.telegram.messenger", "14.0.0"));
        assertEquals(ClientCompatRegistry.Status.UNKNOWN,
                ClientCompatRegistry.checkVersion("unknown.pkg", "13.4.6"));
    }

    @Test
    public void updateCheckIntervalsAreExact() {
        long hour = 60L * 60 * 1000;
        long day = 24L * hour;
        assertEquals(0L, UpdateCheck.intervalFor(UpdateCheck.FREQ_EVERY_START));
        assertEquals(hour, UpdateCheck.intervalFor(UpdateCheck.FREQ_HOURLY));
        assertEquals(12L * hour, UpdateCheck.intervalFor(UpdateCheck.FREQ_12H));
        assertEquals(day, UpdateCheck.intervalFor(UpdateCheck.FREQ_DAILY));
        assertEquals(7L * day, UpdateCheck.intervalFor(UpdateCheck.FREQ_WEEKLY));
        assertEquals(Long.MAX_VALUE, UpdateCheck.intervalFor(UpdateCheck.FREQ_MANUAL));
    }

    @Test
    public void themeEngineHandlesOutOfRangeInputsSafely() {
        ThemeEngine.Palette p1 = ThemeEngine.build(-1, 0, -5, false);
        ThemeEngine.Palette p2 = ThemeEngine.build(99, 0xFF0EA5E9, 99, true);
        assertNotNull(p1);
        assertNotNull(p2);
        assertTrue(p2.dark);
    }

    @Test
    public void updateCheckParsesVersionFromChangelog() {
        assertEquals("2.2.1", UpdateCheck.parseVersionFromChangelog("# Changelog\n\n## 2.2.1 (Notes)\n- Fix\n\n## 2.2.0\n"));
        assertEquals("2.3.0", UpdateCheck.parseVersionFromChangelog("## v2.3.0 - Release\n"));
        assertEquals(null, UpdateCheck.parseVersionFromChangelog("No version heading here"));
    }

    @Test
    public void builtinAdRulesLoad250PlusWithoutFalsePositives() throws Exception {
        java.io.InputStream is = getClass().getClassLoader().getResourceAsStream("adblock/builtin_rules.txt");
        assertNotNull(is);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
        is.close();
        String text = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        com.my.televip.features.AdFilterEngine engine = new com.my.televip.features.AdFilterEngine();
        engine.setRules(com.my.televip.features.AdFilterEngine.parseLines(text));
        assertTrue("Expected >= 250 built-in rules, got " + engine.ruleCount(), engine.ruleCount() >= 250);
        // Positive matches across languages
        assertTrue(engine.matches("Claim free airdrop now!", null, null));
        assertTrue(engine.matches("免费领取airdrop", null, null));
        assertTrue(engine.matches("заработок без вложений", null, null));
        // Zero false positives on ordinary chat messages
        assertFalse(engine.matches("hello friend how are you", null, null));
        assertFalse(engine.matches("let's meet at 5pm for coffee", null, null));
        assertFalse(engine.matches("did you finish the homework?", null, null));
    }

    @Test
    public void moduleResourcesReadsFromZip() throws Exception {
        java.io.File tmp = java.io.File.createTempFile("otv-test-", ".apk");
        tmp.deleteOnExit();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(tmp))) {
            zos.putNextEntry(new java.util.zip.ZipEntry("compat.json"));
            zos.write("{\"checked\":\"2026-12-22\",\"clients\":{}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("assets/adblock/builtin_rules.txt"));
            zos.write("airdrop\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        String compat = com.my.televip.utils.ModuleResources.readTextFromZip(tmp.getAbsolutePath(), "compat.json");
        assertNotNull(compat);
        assertTrue(compat.contains("2026-12-22"));
        String rules = com.my.televip.utils.ModuleResources.readTextFromZip(tmp.getAbsolutePath(), "adblock/builtin_rules.txt");
        assertNotNull(rules);
        assertTrue(rules.contains("airdrop"));
    }

    @Test
    public void clientCompatRegistryAlwaysHas19VerifiedClients() {
        ClientCompatRegistry.loadFromJson("{\"checked\":\"2026-12-22\",\"clients\":{}}");
        java.util.List<ClientCompatRegistry.ClientEntry> all = ClientCompatRegistry.getAllClients();
        assertTrue("Expected >= 19 supported clients, got " + all.size(), all.size() >= 19);
        assertNotNull(ClientCompatRegistry.getClient("org.telegram.messenger"));
        assertNotNull(ClientCompatRegistry.getClient("org.telegram.messenger.beta"));
        assertNotNull(ClientCompatRegistry.getClient("tw.nekomimi.nekogram"));
        assertNotNull(ClientCompatRegistry.getClient("ua.entaytion.entinygram"));
        assertNotNull(ClientCompatRegistry.getClient("fork.risin42.nagramx"));
        assertNotNull(ClientCompatRegistry.getClient("ru.dahl.messenger"));
        assertEquals(null, ClientCompatRegistry.getClient("com.xplus.messenger"));
    }

    @Test
    public void moduleUpdateWatcherDetectsNewerVersion() {
        assertTrue(com.my.televip.updates.ModuleUpdateWatcher.isUpdatePending(409, 408));
        assertFalse(com.my.televip.updates.ModuleUpdateWatcher.isUpdatePending(409, 409));
        assertFalse(com.my.televip.updates.ModuleUpdateWatcher.isUpdatePending(407, 409));
    }

    @Test
    public void phoneProtectionFormatsAllPrivacyRules() {
        assertEquals("Unknown", PhoneProtection.formatPrivacyRuleNames(null));
        assertEquals("Unknown", PhoneProtection.formatPrivacyRuleNames(java.util.Collections.emptyList()));
        assertEquals("Everyone", PhoneProtection.formatPrivacyRuleNames(
                java.util.Collections.singletonList("TL_privacyValueAllowAll")));
        assertEquals("My contacts", PhoneProtection.formatPrivacyRuleNames(
                java.util.Collections.singletonList("TL_privacyValueAllowContacts")));
        assertEquals("Nobody", PhoneProtection.formatPrivacyRuleNames(
                java.util.Collections.singletonList("TL_privacyValueDisallowAll")));
        assertEquals("Nobody (+exceptions)", PhoneProtection.formatPrivacyRuleNames(
                java.util.Arrays.asList("TL_privacyValueAllowUsers", "TL_privacyValueDisallowAll")));
    }

    @Test
    public void hijriDateFormatsCalendarWithoutCrash() {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        // Should not throw IllegalArgumentException when passed a Calendar object
        com.my.televip.features.HijriDate.formatDate(cal, "22 December 2026 10:30 AM");
        assertTrue(true);
    }

    @Test
    public void localPeerAppearanceDefaultIsOff() {
        assertEquals(-1, com.my.televip.features.LocalPeerAppearance.getColorId());
    }

    @Test
    public void fingerprintsVersionBumpedForTelegram1346() {
        assertTrue(com.my.televip.obfuscate.resolve.TelegramFingerprints.VERSION >= 31);
    }

    @Test
    public void fingerprintsVersionBumpedForV225() {
        assertTrue(com.my.televip.obfuscate.resolve.TelegramFingerprints.VERSION >= 32);
        java.util.Map<String, String> owners = com.my.televip.obfuscate.resolve.TelegramFingerprints.owners();
        String[] expected = {
                "MediaController",
                "AccountInstance",
                "ActionBarMenu",
                "ChatPullingDownDrawable",
                "ReactionsContainerLayout",
                "SendMessagesHelper$SendMessageParams",
                "Theme$MessageDrawable",
                "BlurredBackgroundSourceRenderNode"
        };
        for (String owner : expected) {
            assertTrue("Missing owner in TelegramFingerprints: " + owner, owners.containsKey(owner));
        }
    }

    @Test
    public void fingerprintsVersionBumpedForV226() {
        assertTrue(com.my.televip.obfuscate.resolve.TelegramFingerprints.VERSION >= 33);
        assertNotNull(com.my.televip.diagnostics.OptionalSymbols.reason("SharedConfig#isAppUpdateAvailable"));
    }

    @Test
    public void fingerprintsVersionBumpedForV227AndPrivacyConstructorsMap() {
        assertTrue(com.my.televip.obfuscate.resolve.TelegramFingerprints.VERSION >= 34);
        assertNotNull(com.my.televip.diagnostics.OptionalSymbols.reason("MessagesController#getRestrictionReason"));
        assertEquals("TL_privacyValueAllowAll", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_ALL));
        assertEquals("TL_privacyValueAllowContacts", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_CONTACTS));
        assertEquals("TL_privacyValueDisallowAll", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_DISALLOW_ALL));
        assertEquals("TL_privacyValueAllowUsers", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_USERS));
        assertEquals("TL_privacyValueDisallowUsers", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_DISALLOW_USERS));
        assertEquals("TL_privacyValueAllowChatParticipants", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_CHAT_PARTICIPANTS));
        assertEquals("TL_privacyValueDisallowChatParticipants", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_DISALLOW_CHAT_PARTICIPANTS));
        assertEquals("TL_privacyValueAllowCloseFriends", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_CLOSE_FRIENDS));
        assertEquals("TL_privacyValueAllowPremium", com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_PREMIUM));
        assertEquals(null, com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(0x12345678));

        java.util.List<String> obfuscatedMapped = java.util.Arrays.asList(
                com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                        com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_DISALLOW_ALL),
                com.my.televip.features.PhoneProtection.privacyRuleNameForConstructor(
                        com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_USERS));
        assertEquals("Nobody (+exceptions)", com.my.televip.features.PhoneProtection.formatPrivacyRuleNames(obfuscatedMapped));
    }

    @Test
    public void profileActivityAsViewArrayHandlesNullArrayAndSingleView() {
        assertEquals(null, com.my.televip.virtuals.ui.ProfileActivity.asViewArray(null));
        Object[] existing = new Object[]{"a", "b"};
        assertTrue(existing == com.my.televip.virtuals.ui.ProfileActivity.asViewArray(existing));
        Object single = new Object();
        Object[] wrapped = com.my.televip.virtuals.ui.ProfileActivity.asViewArray(single);
        assertEquals(2, wrapped.length);
        assertEquals(null, wrapped[0]);
        assertTrue(single == wrapped[1]);
    }

    @Test
    public void fingerprintsVersionBumpedForV228AndMessageIdDuplicateGuard() {
        assertTrue(com.my.televip.obfuscate.resolve.TelegramFingerprints.VERSION >= 35);
        assertTrue(com.my.televip.obfuscate.resolve.TelegramFingerprints.owners().containsKey("DispatchQueue2"));
        assertNotNull(com.my.televip.diagnostics.OptionalSymbols.reason("org.telegram.messenger.DispatchQueue2"));
        assertNotNull(com.my.televip.diagnostics.OptionalSymbols.reason("DispatchQueue2#postRunnable"));
        assertFalse(ChatMessageCell.hasMessageId(null, 123));
        assertFalse(ChatMessageCell.hasMessageId("14:42", 123));
        assertTrue(ChatMessageCell.hasMessageId("ID 123 14:42", 123));
        assertTrue(ChatMessageCell.hasMessageId("14:42 | 123", 123));
        assertTrue(ChatMessageCell.hasMessageId("#123 14:42", 123));
        assertFalse(ChatMessageCell.hasMessageId("14:42", 0));
    }

    @Test
    public void restrictedForwarderUsesBit26NotBit14() {
        int bitPost = 1 << 14;
        int bitNoForwards = 1 << 26;
        assertEquals(bitNoForwards, com.my.televip.features.RestrictedForwarder.FLAG_NOFORWARDS);
        // Channel post flag (bit 14) must never be treated as restricted or cleared.
        assertFalse(com.my.televip.features.RestrictedForwarder.hasNoForwardsFlag(bitPost));
        assertTrue(com.my.televip.features.RestrictedForwarder.hasNoForwardsFlag(bitNoForwards));
        assertTrue(com.my.televip.features.RestrictedForwarder.hasNoForwardsFlag(bitPost | bitNoForwards));
        assertEquals(bitPost, com.my.televip.features.RestrictedForwarder.clearNoForwardsFlag(bitPost | bitNoForwards));
        assertEquals(bitPost, com.my.televip.features.RestrictedForwarder.clearNoForwardsFlag(bitPost));

        assertTrue(com.my.televip.features.RestrictedForwarder.isImageFile(new java.io.File("photo.JPG")));
        assertFalse(com.my.televip.features.RestrictedForwarder.isImageFile(new java.io.File("clip.mp4")));
        assertTrue(com.my.televip.features.RestrictedForwarder.isVideoFile(new java.io.File("clip.mp4")));
        assertFalse(com.my.televip.features.RestrictedForwarder.isVideoFile(new java.io.File("doc.pdf")));
    }

    @Test
    public void settingsIconsContainNoIpv4LikeSubstrings() throws Exception {
        java.util.regex.Pattern ipv4Like = java.util.regex.Pattern.compile("(?<![0-9.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![0-9.])");
        int stringConstants = 0;
        for (java.lang.reflect.Field f : com.my.televip.settings.ui.SettingsIcons.class.getDeclaredFields()) {
            int mods = f.getModifiers();
            if (java.lang.reflect.Modifier.isStatic(mods)
                    && java.lang.reflect.Modifier.isFinal(mods)
                    && f.getType() == String.class) {
                f.setAccessible(true);
                String val = (String) f.get(null);
                assertNotNull(val);
                assertFalse("IPv4-like substring in SettingsIcons." + f.getName() + ": " + val,
                        ipv4Like.matcher(val).find());
                stringConstants++;
            }
        }
        assertTrue("Expected >= 10 SVG icon constants, found " + stringConstants, stringConstants >= 10);
    }

    @Test
    public void adListUpdaterValidatesHttpsOnly() {
        assertTrue(com.my.televip.features.AdListUpdater.isValidRemoteUrl("https://example.com/rules.txt"));
        assertTrue(com.my.televip.features.AdListUpdater.isValidRemoteUrl("  https://cdn.example.org/list  "));
        assertFalse(com.my.televip.features.AdListUpdater.isValidRemoteUrl("http://example.com/rules.txt"));
        assertFalse(com.my.televip.features.AdListUpdater.isValidRemoteUrl("https://"));
        assertFalse(com.my.televip.features.AdListUpdater.isValidRemoteUrl("https://   "));
        assertFalse(com.my.televip.features.AdListUpdater.isValidRemoteUrl(""));
        assertFalse(com.my.televip.features.AdListUpdater.isValidRemoteUrl(null));
    }

    @Test
    public void albumFileSizesFormatsReadableUnits() {
        assertEquals("", com.my.televip.features.AlbumFileSizes.formatBytes(0));
        assertEquals("", com.my.televip.features.AlbumFileSizes.formatBytes(-5));
        assertEquals("512 B", com.my.televip.features.AlbumFileSizes.formatBytes(512));
        assertEquals("192 KB", com.my.televip.features.AlbumFileSizes.formatBytes(192 * 1024));
        assertEquals("2.5 MB", com.my.televip.features.AlbumFileSizes.formatBytes(2621440L));
        assertEquals("1.50 GB", com.my.televip.features.AlbumFileSizes.formatBytes(1610612736L));
    }

    @SuppressWarnings("unused")
    private static final class FakeSendMessagesHelper {
        public int sendMessage(java.util.ArrayList<?> msgs, long peer, boolean asAlbum, boolean hideName,
                               boolean notify, int scheduleDate, long quickReplyId) {
            return msgs.size();
        }

        public int sendMessage(java.util.ArrayList<?> msgs, long peer, boolean asAlbum, boolean hideName,
                               boolean notify, int scheduleDate, int payStars, Object replyTo,
                               int effectId, long quickReplyId, long monoForumId, Object suggestion) {
            return msgs.size();
        }
    }

    @SuppressWarnings("unused")
    private static final class FakeObfuscatedSendMessagesHelper {
        public int a(java.util.ArrayList<?> msgs, long peer, boolean b1, boolean b2, boolean b3,
                     int i1, int i2, Object o1, int i3, long l1, long l2, Object o2) {
            return msgs.size();
        }
    }

    @Test
    public void pr345HardeningChecksMessageKeysForwardResolutionAndLangPacks() throws Exception {
        // Message identity keys
        assertEquals("msg:u:12345:99", com.my.televip.features.AdBlock.formatMessageKey(99, 12345L, 0L, 0L));
        assertEquals("msg:c:67890:100", com.my.televip.features.AdBlock.formatMessageKey(100, 0L, 67890L, 0L));
        assertEquals("msg:h:111222:101", com.my.televip.features.AdBlock.formatMessageKey(101, 0L, 0L, 111222L));
        assertEquals(null, com.my.televip.features.AdBlock.formatMessageKey(0, 12345L, 0L, 0L));
        assertEquals(null, com.my.televip.features.AdBlock.formatMessageKey(55, 0L, 0L, 0L));

        // RestrictedForwarder overload selection across stock & R8-obfuscated SendMessagesHelper
        java.lang.reflect.Method m7 = com.my.televip.features.RestrictedForwarder.findForwardSendMethod(FakeSendMessagesHelper.class);
        assertNotNull(m7);
        assertEquals(7, m7.getParameterCount());
        Object[] args7 = com.my.televip.features.RestrictedForwarder.buildForwardArgs(m7, new java.util.ArrayList<>(), 42L);
        assertEquals(7, args7.length);
        assertEquals(42L, args7[1]);
        assertEquals(Boolean.FALSE, args7[2]);
        assertEquals(0, args7[5]);
        assertEquals(0L, args7[6]);

        java.lang.reflect.Method mObf = com.my.televip.features.RestrictedForwarder.findForwardSendMethod(FakeObfuscatedSendMessagesHelper.class);
        assertNotNull(mObf);
        assertEquals(12, mObf.getParameterCount());
        Object[] args12 = com.my.televip.features.RestrictedForwarder.buildForwardArgs(mObf, new java.util.ArrayList<>(), 77L);
        assertEquals(12, args12.length);
        assertEquals(77L, args12[1]);
        assertEquals(null, args12[7]);

        // All 22 bundled language packs must parse as valid JSON and contain the 8 new PR #4 keys
        String[] newKeys = {
                com.my.televip.language.Keys.BlockMessage,
                com.my.televip.language.Keys.BlockMessageEnabled,
                com.my.televip.language.Keys.BlockMessageNoText,
                com.my.televip.language.Keys.BlockMessageDone,
                com.my.televip.language.Keys.ForwardToSaved,
                com.my.televip.language.Keys.ForwardToSavedDone,
                com.my.televip.language.Keys.ForwardToSavedFailed,
                com.my.televip.language.Keys.ForwardToSavedEmpty
        };
        for (String lang : Translator.BUNDLED_LANGUAGES) {
            try (java.io.InputStream is = getClass().getClassLoader().getResourceAsStream("lang/" + lang + ".json")) {
                assertNotNull("Missing language pack: " + lang, is);
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
                org.json.JSONObject json = new org.json.JSONObject(new String(baos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
                for (String k : newKeys) {
                    assertTrue("Missing key " + k + " in lang/" + lang + ".json",
                            json.has(k) && !json.optString(k).isEmpty());
                }
            }
        }
    }
}
