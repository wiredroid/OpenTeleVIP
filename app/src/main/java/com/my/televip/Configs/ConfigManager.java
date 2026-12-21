package com.my.televip.Configs;

import android.content.Context;

import com.my.televip.ClientChecker;
import com.my.televip.Clients.Telegraph;
import com.my.televip.features.AdBlock;
import com.my.televip.features.DisableChannelSwipeBack;
import com.my.televip.features.DisableNumberRounding;
import com.my.televip.features.DisableProfileSwipeBack;
import com.my.televip.features.DisableStories;
import com.my.televip.features.DownloadSpeed;
import com.my.televip.features.EnableSavingStories;
import com.my.televip.features.FixTLError;
import com.my.televip.features.GhostMode;
import com.my.televip.features.HidePhone;
import com.my.televip.features.HidePinnedMessages;
import com.my.televip.features.HideUpdateApp;
import com.my.televip.features.HijriDate;
import com.my.televip.features.PreventMedia;
import com.my.televip.features.RemovesContentSaving;
import com.my.televip.features.SaveEditsHistory;
import com.my.televip.features.SecretMediaSave;
import com.my.televip.features.ShowDeletedMessages;
import com.my.televip.features.TelePremium;
import com.my.televip.features.TopicReactions;
import com.my.televip.features.VoiceToMusicHook;
import com.my.televip.features.otherFeatures.AlwaysSaveMedia;
import com.my.televip.features.otherFeatures.CopyNameHook;
import com.my.televip.features.otherFeatures.EditOnlineTextView;
import com.my.televip.features.otherFeatures.FeatureInitializer;
import com.my.televip.language.Keys;
import com.my.televip.logging.Logger;
import com.my.televip.virtuals.ui.Cells.ChatMessageCell;

import java.util.ArrayList;
import java.util.List;


public class ConfigManager {
    

    private static final List<ConfigItem> items = new ArrayList<>();


    // GhostMode
    public static ConfigItem ghostModeSettings;
    public static ConfigItem hideSeenPrivateChat;
    public static ConfigItem hideSeenChannel;
    public static ConfigItem hideSeen;
    public static ConfigItem markReadAfterSend;
    public static ConfigItem hideTyping;
    public static ConfigItem hideStoryView;
    public static ConfigItem hidePhone;
    public static ConfigItem hideOnline;
    public static ConfigItem onlineInfo;

    public static ConfigItem shadows;

    // Stories
    public static ConfigItem stories;
    public static ConfigItem disableStories;

    // Messages
    public static ConfigItem messages;
    public static ConfigItem showDeletedMessages;
    public static ConfigItem showMessageId;
    public static ConfigItem saveEditsHistory;
    public static ConfigItem clearSavedData;

    // Connections
    public static ConfigItem connections;
    public static ConfigItem downloadSpeed;

    // Media
    public static ConfigItem media;
    public static ConfigItem secretMediaSave;
    public static ConfigItem preventMedia;
    public static ConfigItem enableSavingStories;
    public static ConfigItem enableVoiceMessageSaving;

    //UI
    public static ConfigItem ui;
    public static ConfigItem hidePinnedMessages;
    public static ConfigItem disableChannelSwipeBack;
    public static ConfigItem disableProfileSwipeBack;
    public static ConfigItem blockAds;
    public static ConfigItem showUserID;
    public static ConfigItem customCalendar;

    // Other Features
    public static ConfigItem otherFeatures;
    public static ConfigItem removesContentSaving;
    public static ConfigItem telegramPremium;
    public static ConfigItem disableNumberRounding;
    public static ConfigItem hideUpdateApp;
    public static ConfigItem fixTLError;
    public static ConfigItem checkForUpdates;

    // Button
    public static ConfigItem btnLanguage;
    public static ConfigItem btnCheckForUpdates;
    public static ConfigItem btnChannel;
    public static ConfigItem btnRestartApp;

    private static final java.util.Map<String, Boolean> BOOT_RESTART_STATE = new java.util.HashMap<>();

    public static void loadAndRead(Context context){
        ConfigPreferences.init();
        load(context);
        snapshotRestartState();
        readFeature(context);
    }

    private static void snapshotRestartState() {
        BOOT_RESTART_STATE.clear();
        for (ConfigItem item : items) {
            if (item == null) continue;
            if (item.getType() == ConfigItem.SWITCH && item.isRestartRequired() && item.getKey() != null) {
                BOOT_RESTART_STATE.put(item.getKey(), item.isEnable());
            }
        }
        // Track new restart-required preference keys as well
        String[] extraKeys = {
                com.my.televip.features.PlayBlockedGroups.PREF_KEY,
                com.my.televip.features.TelegramLiquidGlass.PREF_LIQUID_GLASS,
                com.my.televip.features.TelegramLiquidGlass.PREF_FORCE_LOW_END,
                com.my.televip.features.AlwaysShowToolbarButtons.PREF_ALWAYS_DOWNLOADS,
                com.my.televip.features.AlwaysShowToolbarButtons.PREF_ALWAYS_PROXY
        };
        for (String k : extraKeys) {
            boolean def = com.my.televip.features.TelegramLiquidGlass.PREF_LIQUID_GLASS.equals(k)
                    && com.my.televip.features.TelegramLiquidGlass.defaultEnabled();
            BOOT_RESTART_STATE.put(k, ConfigPreferences.getBoolean(k, def));
        }
    }

    /** True only when {@code newValue} differs from the value active when the client started. */
    public static boolean needsRestartFor(String key, boolean newValue) {
        Boolean boot = BOOT_RESTART_STATE.get(key);
        return boot != null && boot.booleanValue() != newValue;
    }

    /**
     * Updates both {@link ConfigPreferences} and the in-memory {@link ConfigItem} tree so live
     * feature hooks immediately observe toggles made inside the new 4-tab SettingsActivity.
     */
    public static void syncToggle(String key, boolean enabled) {
        ConfigPreferences.putBoolean(key, enabled);
        boolean matched = false;
        for (ConfigItem item : items) {
            if (item == null) continue;
            if (item.getType() == ConfigItem.EXPANDABLE_SWITCH && item.getChildren() != null) {
                boolean childMatched = false;
                boolean anyChild = false;
                for (ConfigItem child : item.getChildren()) {
                    if (child == null) continue;
                    if (key.equals(child.getKey())) {
                        child.setEnable(enabled);
                        if (enabled) runSafely(child::run);
                        childMatched = true;
                        matched = true;
                    }
                    if (child.isEnable()) anyChild = true;
                }
                if (childMatched) {
                    item.setEnable(anyChild);
                }
            } else if (key.equals(item.getKey())) {
                item.setEnable(enabled);
                if (enabled) runSafely(item::run);
                matched = true;
            }
        }
    }

    public static void load(Context context) {
        items.clear();

        // GhostMode
        ghostModeSettings = new ConfigItem(ConfigItem.HEADER, Keys.GhostModeSettings);
        items.add(ghostModeSettings);

        List<ConfigItem> childrenHideSeen = new ArrayList<>();

        hideSeenPrivateChat = new ConfigItem(ConfigItem.SWITCH, Keys.HideSeenPrivateChat, ConfigPreferences.getBoolean(Keys.HideSeenPrivateChat), GhostMode::init);
        childrenHideSeen.add(hideSeenPrivateChat);

        hideSeenChannel = new ConfigItem(ConfigItem.SWITCH, Keys.HideSeenChannel, ConfigPreferences.getBoolean(Keys.HideSeenChannel), GhostMode::init);
        childrenHideSeen.add(hideSeenChannel);

        hideSeen = new ConfigItem(ConfigItem.EXPANDABLE_SWITCH, Keys.HideSeen, childrenHideSeen);
        items.add(hideSeen);

        markReadAfterSend = new ConfigItem(ConfigItem.SWITCH, Keys.MarkReadAfterSend, ConfigPreferences.getBoolean(Keys.MarkReadAfterSend), GhostMode::init);
        items.add(markReadAfterSend);

        hideTyping = new ConfigItem(ConfigItem.SWITCH, Keys.HideTyping, ConfigPreferences.getBoolean(Keys.HideTyping), GhostMode::init);
        items.add(hideTyping);

        hideStoryView = new ConfigItem(ConfigItem.SWITCH, Keys.HideStoryView, ConfigPreferences.getBoolean(Keys.HideStoryView), GhostMode::init);
        items.add(hideStoryView);

        hidePhone = new ConfigItem(ConfigItem.SWITCH, Keys.HidePhone, true, ConfigPreferences.getBoolean(Keys.HidePhone), HidePhone::init);
        items.add(hidePhone);

        hideOnline = new ConfigItem(ConfigItem.SWITCH, Keys.HideOnline, true, ConfigPreferences.getBoolean(Keys.HideOnline), GhostMode::init);
        items.add(hideOnline);

        onlineInfo = new ConfigItem(ConfigItem.INFO, Keys.OfflineVisibilityInfo);
        items.add(onlineInfo);

        shadows = new ConfigItem(ConfigItem.DIVIDER);
        items.add(shadows);

        // Stories
        stories = new ConfigItem(ConfigItem.HEADER, Keys.StoriesSettings);
        items.add(stories);

        disableStories = new ConfigItem(ConfigItem.SWITCH, Keys.DisableStories, true, ConfigPreferences.getBoolean(Keys.DisableStories), DisableStories::init);
        items.add(disableStories);

        items.add(shadows);

        // Messages
        messages = new ConfigItem(ConfigItem.HEADER, Keys.MessagesSettings);
        items.add(messages);

        showDeletedMessages = new ConfigItem(ConfigItem.SWITCH, Keys.ShowDeletedMessages, ConfigPreferences.getBoolean(Keys.ShowDeletedMessages), ShowDeletedMessages::initProcessing);
        items.add(showDeletedMessages);

        if (!ClientChecker.check(ClientChecker.ClientType.NagramX)) {
            showMessageId = new ConfigItem(ConfigItem.SWITCH, Keys.ShowMessageID, ConfigPreferences.getBoolean(Keys.ShowMessageID), ChatMessageCell::init);
            items.add(showMessageId);
        }

        saveEditsHistory = new ConfigItem(ConfigItem.SWITCH, Keys.SaveEditsHistory, ConfigPreferences.getBoolean(Keys.SaveEditsHistory), () -> SaveEditsHistory.init(context));
        items.add(saveEditsHistory);

        // Nothing TeleVip keeps has to stay forever: one tap deletes it all.
        clearSavedData = new ConfigItem(ConfigItem.TEXT, Keys.ClearSavedData);
        items.add(clearSavedData);

        items.add(shadows);

        // Connections
        connections = new ConfigItem(ConfigItem.HEADER, Keys.ConnectionsSettings);
        items.add(connections);

        downloadSpeed = new ConfigItem(ConfigItem.SWITCH, Keys.DownloadSpeed, ConfigPreferences.getBoolean(Keys.DownloadSpeed), DownloadSpeed::init);
        items.add(downloadSpeed);

        items.add(shadows);

        // Media
        media = new ConfigItem(ConfigItem.HEADER, Keys.MediaSettings);
        items.add(media);

        if (!ClientChecker.check(ClientChecker.ClientType.Nekogram) && !ClientChecker.check(ClientChecker.ClientType.Cherrygram)) {
            secretMediaSave = new ConfigItem(ConfigItem.SWITCH, Keys.SecretMediaSave, ConfigPreferences.getBoolean(Keys.SecretMediaSave), SecretMediaSave::init);
            items.add(secretMediaSave);
        }

        preventMedia = new ConfigItem(ConfigItem.SWITCH, Keys.PreventMedia, ConfigPreferences.getBoolean(Keys.PreventMedia), PreventMedia::init);
        items.add(preventMedia);

        enableSavingStories = new ConfigItem(ConfigItem.SWITCH, Keys.EnableSavingStories, ConfigPreferences.getBoolean(Keys.EnableSavingStories), EnableSavingStories::init);
        items.add(enableSavingStories);

        enableVoiceMessageSaving = new ConfigItem(ConfigItem.SWITCH, Keys.EnableVoiceMessageSaving, ConfigPreferences.getBoolean(Keys.EnableVoiceMessageSaving), VoiceToMusicHook::init);
        items.add(enableVoiceMessageSaving);

        items.add(shadows);

        // UI
        ui = new ConfigItem(ConfigItem.HEADER, Keys.UiSettings);
        items.add(ui);

        hidePinnedMessages = new ConfigItem(ConfigItem.SWITCH, Keys.HidePinnedMessages, ConfigPreferences.getBoolean(Keys.HidePinnedMessages), HidePinnedMessages::init);
        items.add(hidePinnedMessages);

        disableChannelSwipeBack = new ConfigItem(ConfigItem.SWITCH, Keys.DisableChannelSwipeBack, ConfigPreferences.getBoolean(Keys.DisableChannelSwipeBack), DisableChannelSwipeBack::init);
        items.add(disableChannelSwipeBack);

        disableProfileSwipeBack = new ConfigItem(ConfigItem.SWITCH, Keys.DisableProfileSwipeBack, ConfigPreferences.getBoolean(Keys.DisableProfileSwipeBack), DisableProfileSwipeBack::init);
        items.add(disableProfileSwipeBack);

        // "Hide proxy sponsor" grew into this switch; carry its setting over.
        if (ConfigPreferences.getBoolean(Keys.HideProxySponsor)) {
            ConfigPreferences.putBoolean(Keys.BlockAds, true);
            ConfigPreferences.putBoolean(Keys.HideProxySponsor, false);
        }
        // On until the user turns it off.
        blockAds = new ConfigItem(ConfigItem.SWITCH, Keys.BlockAds, true, ConfigPreferences.getBoolean(Keys.BlockAds, true), AdBlock::init);
        items.add(blockAds);

        if (!ClientChecker.check(ClientChecker.ClientType.Telegraph) && !ClientChecker.check(ClientChecker.ClientType.Nekogram) && !ClientChecker.check(ClientChecker.ClientType.Cherrygram)) {
            showUserID = new ConfigItem(ConfigItem.SWITCH, Keys.ShowUserID, ConfigPreferences.getBoolean(Keys.ShowUserID), () -> EditOnlineTextView.init(context));
            items.add(showUserID);
            customCalendar = new ConfigItem(ConfigItem.TEXT, Keys.Calendar, true, HijriDate::init);
            items.add(customCalendar);
        }

        items.add(shadows);

        // Other Features
        otherFeatures = new ConfigItem(ConfigItem.HEADER, Keys.OtherFeaturesSettings);
        items.add(otherFeatures);

        removesContentSaving = new ConfigItem(ConfigItem.SWITCH, Keys.RemovesContentSaving, ConfigPreferences.getBoolean(Keys.RemovesContentSaving), RemovesContentSaving::init);
        items.add(removesContentSaving);

        telegramPremium = new ConfigItem(ConfigItem.SWITCH, Keys.TelegramPremium, ConfigPreferences.getBoolean(Keys.TelegramPremium), TelePremium::init);
        items.add(telegramPremium);

        if (!ClientChecker.check(ClientChecker.ClientType.Telegraph)) {
            disableNumberRounding = new ConfigItem(ConfigItem.SWITCH, Keys.DisableNumberRounding, "5.3K -> 5300", ConfigPreferences.getBoolean(Keys.DisableNumberRounding), DisableNumberRounding::init);
            fixTLError = new ConfigItem(ConfigItem.SWITCH, Keys.FixTLError, ConfigPreferences.getBoolean(Keys.FixTLError), FixTLError::init);
            items.add(disableNumberRounding);
            // Momogram updates itself through its own updater, which this switch does not reach.
            if (!ClientChecker.check(ClientChecker.ClientType.Momogram)) {
                hideUpdateApp = new ConfigItem(ConfigItem.SWITCH, Keys.HideUpdateApp, true, ConfigPreferences.getBoolean(Keys.HideUpdateApp), HideUpdateApp::init);
                items.add(hideUpdateApp);
            }
            items.add(fixTLError);
        }

        // On until the user turns it off; read by UpdateCheck at start, so it needs no action here.
        checkForUpdates = new ConfigItem(ConfigItem.SWITCH, Keys.CheckForUpdates, ConfigPreferences.getBoolean(Keys.CheckForUpdates, true), null);
        items.add(checkForUpdates);

        items.add(shadows);

        // The language, update, invite and restart buttons share a card.
        btnLanguage = new ConfigItem(ConfigItem.TEXT, Keys.Language);
        items.add(btnLanguage);

        btnCheckForUpdates = new ConfigItem(ConfigItem.TEXT, Keys.CheckForUpdatesNow);
        items.add(btnCheckForUpdates);

        btnChannel = new ConfigItem(ConfigItem.TEXT, Keys.TeleVipGroup);
        items.add(btnChannel);

        btnRestartApp = new ConfigItem(ConfigItem.TEXT, Keys.RestartApp);
        items.add(btnRestartApp);

        items.add(shadows);

        // Last, on a card of its own.
        items.add(new ConfigItem(ConfigItem.TEXT, Keys.Support));

        items.add(shadows);

    }

    public static List<ConfigItem> getItems() {
        return items;
    }

    public static void readFeature(Context context) {
        try {
            for (ConfigItem item : items) {
                if (item == null) continue;
                // A group's switches (Hide seen's) start their features too: skipping them left
                // Ghost Mode off after a restart when Hide seen was its only option on.
                if (item.getType() == ConfigItem.EXPANDABLE_SWITCH) {
                    for (ConfigItem child : item.getChildren()) {
                        if (child != null && child.isEnable()) child.run();
                    }
                    continue;
                }
                if (item.getType() != ConfigItem.SWITCH && item.getCustomCalendar() == 0) continue;
                if (item.isEnable()) runSafely(item::run);
            }

            if (!ClientChecker.check(ClientChecker.ClientType.Telegraph) && !ClientChecker.check(ClientChecker.ClientType.Nekogram) && !ClientChecker.check(ClientChecker.ClientType.Cherrygram)) {
                runSafely(() -> FeatureInitializer.init(context));
                runSafely(() -> CopyNameHook.init(context));
                runSafely(() -> EditOnlineTextView.init(context));
            }
            runSafely(ChatMessageCell::init);
            runSafely(AlwaysSaveMedia::init);
            runSafely(TopicReactions::init);
            // Its viewer hook also offers Save with Prevent media off.
            runSafely(PreventMedia::init);

            // OpenTeleVIP v2.2.0 feature modules (each fault-isolated)
            runSafely(() -> com.my.televip.features.LocalReadPositions.init(context));
            runSafely(com.my.televip.features.PhoneProtection::init);
            runSafely(() -> com.my.televip.features.DeletedMessageMenu.init(context));
            runSafely(com.my.televip.features.MessageDetails::init);
            runSafely(com.my.televip.features.AlbumFileSizes::init);
            runSafely(com.my.televip.features.LocalPinnedChats::init);
            runSafely(com.my.televip.features.LocalPeerAppearance::init);
            runSafely(com.my.televip.features.RestrictedForwarder::init);
            runSafely(com.my.televip.features.PlayBlockedGroups::init);
            runSafely(com.my.televip.features.ChatTranslate::init);
            runSafely(com.my.televip.features.DisablePullUpNextChannel::init);
            runSafely(com.my.televip.features.HideBottomBarTabs::init);
            runSafely(com.my.televip.features.AlwaysShowToolbarButtons::init);
            runSafely(com.my.televip.features.HideLanguageSuggestion::apply);
            runSafely(com.my.televip.features.TelegramLiquidGlass::init);
            runSafely(com.my.televip.features.ClientUpdateCompatCheck::init);
            runSafely(com.my.televip.features.SecretMediaButtons::initVoiceAndRoundVideo);

            if (ClientChecker.check(ClientChecker.ClientType.Telegraph)) runSafely(Telegraph::removeAd);

        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    private static void runSafely(Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    public static boolean isGhostMode(){
        return (hideSeen != null && hideSeen.isEnable()) ||
                (hideStoryView != null && hideStoryView.isEnable()) ||
                (hideTyping != null && hideTyping.isEnable()) ||
                (hideOnline != null && hideOnline.isEnable()) ||
                (markReadAfterSend != null && markReadAfterSend.isEnable());

    }

}
