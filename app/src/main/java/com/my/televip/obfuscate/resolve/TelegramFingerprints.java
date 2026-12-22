package com.my.televip.obfuscate.resolve;

import static com.my.televip.obfuscate.resolve.Body.*;
import static com.my.televip.obfuscate.resolve.Classes.*;
import static com.my.televip.obfuscate.resolve.Symbol.cls;
import static com.my.televip.obfuscate.resolve.Symbol.field;
import static com.my.televip.obfuscate.resolve.Symbol.method;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything TeleVip needs from a Telegram-based client, described so it can be found in a build
 * that renamed it.
 *
 * <p>The vocabulary - which classes, which member keys - is exactly the one the static per-client
 * tables use, so the result slots into {@code ResolverRegistry} in their place. Each symbol is
 * looked up by its real name first; the fingerprint is only consulted when the build renamed it.
 * The fingerprints describe Telegram's code, not one fork's, so they apply to any client built on
 * it; a fork only needs its own table where it has diverged.</p>
 *
 * <p>Change {@link #VERSION} whenever a fingerprint changes, so mappings cached on devices from an
 * older description are thrown away rather than trusted.</p>
 */
public final class TelegramFingerprints {

    public static final int VERSION = 35;

    private TelegramFingerprints() {
    }

    /**
     * Call sites name some overloaded methods by their plain name; this is the overload they mean,
     * as a member key.
     */
    private static final Map<String, String> METHOD_KEYS = new HashMap<>();

    static {
        METHOD_KEYS.put("Browser#openUrl", "openUrlCS");
        METHOD_KEYS.put("MessagesController#storyEntitiesAllowed2", "storyEntitiesAllowedO");
        METHOD_KEYS.put("StoriesController#hasStories2", "hasStoriesJ");
        METHOD_KEYS.put("PhotoViewer#setIsAboutToSwitchToIndex", "setIsAboutToSwitchToIndexIZZZ");
        METHOD_KEYS.put("MessagesStorage#markMessagesAsDeleted", "markMessagesAsDeletedJAZZII");
        METHOD_KEYS.put("MessagesController#deleteMessages", "deleteMessagesAAOJZIZJOIZI");
        METHOD_KEYS.put("MessageObject#getDialogId", "getDialogIdO");
        METHOD_KEYS.put("TextSettingsCell#setTextAndValue", "setTextAndValueCCZZ");
        METHOD_KEYS.put("MessagesStorage#putMessages", "putMessagesOJIIZIJ");
        METHOD_KEYS.put("MessagesController#isChatNoForwards", "isChatNoForwardsO");
        METHOD_KEYS.put("ChatActivity#updatePinnedMessageView", "updatePinnedMessageViewZI");
        METHOD_KEYS.put("PhotoViewer#openPhoto", "openPhotoOJJJOZ");
        METHOD_KEYS.put("SettingsActivity$SettingCell$Factory#of", "ofIIIICC");
        METHOD_KEYS.put("HeaderCell#setText", "setTextC");
        METHOD_KEYS.put("DispatchQueue#postRunnable", "postRunnableR");
        METHOD_KEYS.put("DispatchQueue2#postRunnable", "postRunnableR");
        METHOD_KEYS.put("SQLitePreparedStatement#bindByteBuffer", "bindByteBufferIO");
        METHOD_KEYS.put("SQLitePreparedStatement#bindLong", "bindLongIJ");
        METHOD_KEYS.put("LongSparseArray#get", "getJ");
        METHOD_KEYS.put("FileLoader#getPathToMessage", "getPathToMessageO");
    }

    /** The member key a call site means by {@code owner#name}: the name itself unless overloaded. */
    public static String methodKey(String owner, String name) {
        String key = METHOD_KEYS.get(owner + "#" + name);
        return key == null ? name : key;
    }

    /** Owner simple names as the call sites write them, to full original names. */
    public static Map<String, String> owners() {
        Map<String, String> o = new HashMap<>();
        o.put("AccountInstance", "org.telegram.messenger.AccountInstance");
        o.put("ActionBar", "org.telegram.ui.ActionBar.ActionBar");
        o.put("ActionBar$ActionBarMenuOnItemClick", "org.telegram.ui.ActionBar.ActionBar$ActionBarMenuOnItemClick");
        o.put("ActionBarMenu", "org.telegram.ui.ActionBar.ActionBarMenu");
        o.put("ActionBarMenuItem", "org.telegram.ui.ActionBar.ActionBarMenuItem");
        o.put("AndroidUtilities", "org.telegram.messenger.AndroidUtilities");
        o.put("AppGlobalConfig", "org.telegram.messenger.AppGlobalConfig");
        o.put("ApplicationLoader", "org.telegram.messenger.ApplicationLoader");
        o.put("BaseController", "org.telegram.messenger.BaseController");
        o.put("BaseFragment", "org.telegram.ui.ActionBar.BaseFragment");
        o.put("BlurredBackgroundSourceRenderNode", "org.telegram.ui.Components.blur3.source.BlurredBackgroundSourceRenderNode");
        o.put("Browser", "org.telegram.messenger.browser.Browser");
        o.put("ChatActivity", "org.telegram.ui.ChatActivity");
        o.put("ChatActivity$ChatMessageCellDelegate", "org.telegram.ui.ChatActivity$ChatMessageCellDelegate");
        o.put("ChatMessageCell", "org.telegram.ui.Cells.ChatMessageCell");
        o.put("ChatMessageCell$MessageAccessibilityNodeProvider", "org.telegram.ui.Cells.ChatMessageCell$MessageAccessibilityNodeProvider");
        o.put("ChatPullingDownDrawable", "org.telegram.ui.ChatPullingDownDrawable");
        o.put("ConnectionsManager", "org.telegram.tgnet.ConnectionsManager");
        o.put("ContactsController", "org.telegram.messenger.ContactsController");
        o.put("DialogsActivity", "org.telegram.ui.DialogsActivity");
        o.put("DispatchQueue", "org.telegram.messenger.DispatchQueue");
        o.put("DispatchQueue2", "org.telegram.messenger.DispatchQueue2");
        o.put("DrawerLayoutAdapter", "org.telegram.ui.Adapters.DrawerLayoutAdapter");
        o.put("DrawerLayoutContainer", "org.telegram.ui.ActionBar.DrawerLayoutContainer");
        o.put("FastDateFormat", "org.telegram.messenger.time.FastDateFormat");
        o.put("FileLoadOperation", "org.telegram.messenger.FileLoadOperation");
        o.put("FileLoader", "org.telegram.messenger.FileLoader");
        o.put("HeaderCell", "org.telegram.ui.Cells.HeaderCell");
        o.put("ImageReceiver", "org.telegram.messenger.ImageReceiver");
        o.put("LaunchActivity", "org.telegram.ui.LaunchActivity");
        o.put("LiteMode", "org.telegram.messenger.LiteMode");
        o.put("LocaleController", "org.telegram.messenger.LocaleController");
        o.put("LongSparseArray", "androidx.collection.LongSparseArray");
        o.put("MainTabsActivity", "org.telegram.ui.MainTabsActivity");
        o.put("MediaController", "org.telegram.messenger.MediaController");
        o.put("MessageObject", "org.telegram.messenger.MessageObject");
        o.put("MessagesController", "org.telegram.messenger.MessagesController");
        o.put("MessagesStorage", "org.telegram.messenger.MessagesStorage");
        o.put("NativeByteBuffer", "org.telegram.tgnet.NativeByteBuffer");
        o.put("NotificationCenter", "org.telegram.messenger.NotificationCenter");
        o.put("NotificationsController", "org.telegram.messenger.NotificationsController");
        o.put("PeerStoriesView$StoryItemHolder", "org.telegram.ui.Stories.PeerStoriesView$StoryItemHolder");
        o.put("PhoneFormat", "org.telegram.PhoneFormat.PhoneFormat");
        o.put("PhotoViewer", "org.telegram.ui.PhotoViewer");
        o.put("PhotoViewer$PhotoViewerProvider", "org.telegram.ui.PhotoViewer$PhotoViewerProvider");
        o.put("PhotoViewer$PlaceProviderObject", "org.telegram.ui.PhotoViewer$PlaceProviderObject");
        o.put("ProfileActivity", "org.telegram.ui.ProfileActivity");
        o.put("QuickAckDelegate", "org.telegram.tgnet.QuickAckDelegate");
        o.put("ReactionsContainerLayout", "org.telegram.ui.Components.ReactionsContainerLayout");
        o.put("RequestDelegate", "org.telegram.tgnet.RequestDelegate");
        o.put("RequestDelegateTimestamp", "org.telegram.tgnet.RequestDelegateTimestamp");
        o.put("SQLiteCursor", "org.telegram.SQLite.SQLiteCursor");
        o.put("SQLiteDatabase", "org.telegram.SQLite.SQLiteDatabase");
        o.put("SQLitePreparedStatement", "org.telegram.SQLite.SQLitePreparedStatement");
        o.put("SecretMediaViewer", "org.telegram.ui.SecretMediaViewer");
        o.put("SettingsActivity", "org.telegram.ui.SettingsActivity");
        o.put("SettingsActivity$SettingCell", "org.telegram.ui.SettingsActivity$SettingCell");
        o.put("SettingsActivity$SettingCell$Factory", "org.telegram.ui.SettingsActivity$SettingCell$Factory");
        o.put("ShadowSectionCell", "org.telegram.ui.Cells.ShadowSectionCell");
        o.put("SharedConfig", "org.telegram.messenger.SharedConfig");
        o.put("SimpleTextView", "org.telegram.ui.ActionBar.SimpleTextView");
        o.put("StoriesController", "org.telegram.ui.Stories.StoriesController");
        o.put("TLObject", "org.telegram.tgnet.TLObject");
        o.put("TLRPC$Chat", "org.telegram.tgnet.TLRPC$Chat");
        o.put("TLRPC$ChatFull", "org.telegram.tgnet.TLRPC$ChatFull");
        o.put("TLRPC$EncryptedChat", "org.telegram.tgnet.TLRPC$EncryptedChat");
        o.put("TLRPC$InputPeer", "org.telegram.tgnet.TLRPC$InputPeer");
        o.put("TLRPC$Message", "org.telegram.tgnet.TLRPC$Message");
        o.put("TLRPC$Peer", "org.telegram.tgnet.TLRPC$Peer");
        o.put("TLRPC$TL_channels_readHistory", "org.telegram.tgnet.TLRPC$TL_channels_readHistory");
        o.put("TLRPC$TL_inputPeerChat", "org.telegram.tgnet.TLRPC$TL_inputPeerChat");
        o.put("TLRPC$TL_inputPeerUser", "org.telegram.tgnet.TLRPC$TL_inputPeerUser");
        o.put("TLRPC$TL_message_secret", "org.telegram.tgnet.TLRPC$TL_message_secret");
        o.put("TLRPC$TL_messages_messages", "org.telegram.tgnet.TLRPC$TL_messages_messages");
        o.put("TLRPC$TL_peerChannel", "org.telegram.tgnet.TLRPC$TL_peerChannel");
        o.put("TLRPC$TL_peerChat", "org.telegram.tgnet.TLRPC$TL_peerChat");
        o.put("TLRPC$TL_peerUser", "org.telegram.tgnet.TLRPC$TL_peerUser");
        o.put("TLRPC$TL_user", "org.telegram.tgnet.TLRPC$TL_user");
        o.put("TLRPC$TL_channels_readMessageContents", "org.telegram.tgnet.TLRPC$TL_channels_readMessageContents");
        o.put("TLRPC$TL_inputPeerChannel", "org.telegram.tgnet.TLRPC$TL_inputPeerChannel");
        o.put("TLRPC$TL_messages_affectedMessages", "org.telegram.tgnet.TLRPC$TL_messages_affectedMessages");
        o.put("TLRPC$TL_messages_getUnreadReactions", "org.telegram.tgnet.TLRPC$TL_messages_getUnreadReactions");
        o.put("TLRPC$TL_messages_readDiscussion", "org.telegram.tgnet.TLRPC$TL_messages_readDiscussion");
        o.put("TLRPC$TL_messages_readEncryptedHistory", "org.telegram.tgnet.TLRPC$TL_messages_readEncryptedHistory");
        o.put("TLRPC$TL_messages_readHistory", "org.telegram.tgnet.TLRPC$TL_messages_readHistory");
        o.put("TLRPC$TL_messages_readMessageContents", "org.telegram.tgnet.TLRPC$TL_messages_readMessageContents");
        o.put("TLRPC$TL_messages_sendMedia", "org.telegram.tgnet.TLRPC$TL_messages_sendMedia");
        o.put("TLRPC$TL_messages_sendMessage", "org.telegram.tgnet.TLRPC$TL_messages_sendMessage");
        o.put("TLRPC$TL_messages_sendMultiMedia", "org.telegram.tgnet.TLRPC$TL_messages_sendMultiMedia");
        o.put("TLRPC$TL_messages_sendPaidReaction", "org.telegram.tgnet.TLRPC$TL_messages_sendPaidReaction");
        o.put("TLRPC$TL_messages_sendReaction", "org.telegram.tgnet.TLRPC$TL_messages_sendReaction");
        o.put("TLRPC$TL_messages_setEncryptedTyping", "org.telegram.tgnet.TLRPC$TL_messages_setEncryptedTyping");
        o.put("TLRPC$TL_messages_setTyping", "org.telegram.tgnet.TLRPC$TL_messages_setTyping");
        o.put("TLRPC$User", "org.telegram.tgnet.TLRPC$User");
        o.put("TLRPC$UserFull", "org.telegram.tgnet.TLRPC$UserFull");
        o.put("TLRPC$TL_userFull", "org.telegram.tgnet.TLRPC$TL_userFull");
        o.put("TLRPC$messages_Messages", "org.telegram.tgnet.TLRPC$messages_Messages");
        o.put("TL_account$updateStatus", "org.telegram.tgnet.tl.TL_account$updateStatus");
        o.put("TL_stories$StoryItem", "org.telegram.tgnet.tl.TL_stories$StoryItem");
        o.put("TL_stories$TL_storyItem", "org.telegram.tgnet.tl.TL_stories$TL_storyItem");
        o.put("TLRPC$TL_channel", "org.telegram.tgnet.TLRPC$TL_channel");
        o.put("TLRPC$TL_chatFull", "org.telegram.tgnet.TLRPC$TL_chatFull");
        o.put("TLRPC$TL_message", "org.telegram.tgnet.TLRPC$TL_message");
        o.put("TLRPC$TL_documentAttributeAudio", "org.telegram.tgnet.TLRPC$TL_documentAttributeAudio");
        o.put("TLRPC$DocumentAttribute", "org.telegram.tgnet.TLRPC$DocumentAttribute");
        o.put("TL_stories$TL_stories_incrementStoryViews", "org.telegram.tgnet.tl.TL_stories$TL_stories_incrementStoryViews");
        o.put("TL_stories$TL_stories_readStories", "org.telegram.tgnet.tl.TL_stories$TL_stories_readStories");
        o.put("TL_update$TL_updateDeleteChannelMessages", "org.telegram.tgnet.tl.TL_update$TL_updateDeleteChannelMessages");
        o.put("TL_update$TL_updateDeleteMessages", "org.telegram.tgnet.tl.TL_update$TL_updateDeleteMessages");
        o.put("TextCheckCell", "org.telegram.ui.Cells.TextCheckCell");
        o.put("TextSettingsCell", "org.telegram.ui.Cells.TextSettingsCell");
        o.put("Theme", "org.telegram.ui.ActionBar.Theme");
        o.put("Theme$MessageDrawable", "org.telegram.ui.ActionBar.Theme$MessageDrawable");
        o.put("Theme$ResourcesProvider", "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
        o.put("SearchAdapterHelper", "org.telegram.ui.Adapters.SearchAdapterHelper");
        o.put("SendMessagesHelper", "org.telegram.messenger.SendMessagesHelper");
        o.put("SendMessagesHelper$SendMessageParams", "org.telegram.messenger.SendMessagesHelper$SendMessageParams");
        o.put("TranslateController", "org.telegram.messenger.TranslateController");
        o.put("UItem", "org.telegram.ui.Components.UItem");
        o.put("UItem$UItemFactory", "org.telegram.ui.Components.UItem$UItemFactory");
        o.put("UniversalAdapter", "org.telegram.ui.Components.UniversalAdapter");
        o.put("UserConfig", "org.telegram.messenger.UserConfig");
        o.put("Utilities", "org.telegram.messenger.Utilities");
        o.put("WriteToSocketDelegate", "org.telegram.tgnet.WriteToSocketDelegate");
        return Collections.unmodifiableMap(o);
    }

    /** A TL class, by the constructor id it writes (see {@link Classes#serializingConstant}). */
    private static Symbol tl(String name, long constructor) {
        return cls(name).from(serializingConstant(constructor));
    }

    public static List<Symbol> all() {
        List<Symbol> s = new ArrayList<>();
        messenger(s);
        keptInRecentBuilds(s);
        classes(s);
        settings(s);
        actionBar(s);
        cells(s);
        chat(s);
        profile(s);
        photoViewer(s);
        stories(s);
        misc(s);
        return s;
    }

    /**
     * Core classes official Telegram keeps but some forks (Cherrygram) rename, found by strings
     * only they load.
     */
    private static void messenger(List<Symbol> s) {
        // Nekogram 12.10.5+ strips log strings and splits the class; the typeface loader stays.
        s.add(cls("org.telegram.messenger.AndroidUtilities")
                .from(declaringStrings("Could not get typeface '", "sms listener registered"),
                        declaringStrings("Could not get typeface '", "no space left on device")));
        s.add(cls("org.telegram.messenger.ApplicationLoader")
                .from(declaringStrings("app initied", "screen state = ")));
        s.add(cls("org.telegram.messenger.FileLoadOperation")
                .from(declaringStrings("unable to rename temp = ", "setIsPreloadVideoOperation "),
                        declaringStrings(" file reference expired ", "setIsPreloadVideoOperation ")));
        s.add(cls("org.telegram.messenger.FileLoader")
                .from(declaringStrings("create load operation fileName=", "fileUploadQueue")));
        // Formats every number the app shows; it alone loads the formats table.
        s.add(cls("org.telegram.PhoneFormat.PhoneFormat").from(declaringStrings("PhoneFormats.dat")));
        s.add(method("PhoneFormat", "format").sig("java.lang.String", "java.lang.String").isStatic(false));
        s.add(cls("org.telegram.messenger.LocaleController")
                .from(declaringStrings("LOC_ERR: formatDateChat", "formatterBannedUntil24H")));
        // Builds that look their strings up by resource id (Momogram) keep its music-search query.
        s.add(cls("org.telegram.messenger.MessageObject")
                .from(declaringStrings("EventLogEditedGroupTitle", "ActionUserScoredInGame"),
                        declaringStrings("&entity=song&limit=4", " featuring ")));
        s.add(cls("org.telegram.messenger.MessagesController")
                .from(declaringStrings("inapp_update_check_delay", "saved_gifs_limit_default"),
                        declaringStrings("inapp_update_check_delay", "storiesPosting"),
                        declaringStrings("transcribeButtonPressed", "shortcut_widget"))
                .where(hasField(false, "android.util.SparseArray"),
                        hasField(false, "android.content.SharedPreferences")));
        s.add(cls("org.telegram.messenger.MessagesStorage")
                .from(declaringStrings("Try create new database = ", "DELETE FROM stickers_v2")));
        // Where those debug-only strings are stripped: the class holding hundreds of int event ids.
        s.add(cls("org.telegram.messenger.NotificationCenter")
                .from(declaringStrings("addObserver allowed only from MAIN thread", "postNotificationName allowed only from MAIN thread"),
                        withStaticFields("int", 300))
                .where(anyOf(hasMethod(false, "void", "int", "boolean", "java.lang.Object[]"),
                        hasMethod(false, "void", "boolean", "int", "java.lang.Object[]"),     // Momogram
                        hasMethod(false, "void", "java.lang.Object[]", "int", "boolean"))));  // Graph Messenger
        s.add(cls("org.telegram.messenger.NotificationsController")
                .from(declaringStrings("showExtraNotifications: [", "resetNotificationSound")));
        s.add(cls("org.telegram.messenger.SharedConfig")
                .from(declaringStrings("devicePerformanceClass", "forceDisableTabletMode")));
        // Graph Messenger keeps its dialog offsets under keys of its own, "3dialogsLoadOffset...".
        s.add(cls("org.telegram.messenger.UserConfig")
                .from(declaringStrings("2dialogsLoadOffsetChatId", "sharingMyLocationUntil"),
                        declaringStrings("3dialogsLoadOffsetChatId", "sharingMyLocationUntil")));
        s.add(cls("org.telegram.messenger.time.FastDateFormat")
                .from(declaringStrings("FastDateFormat[")));
        s.add(cls("org.telegram.tgnet.TLRPC$Message")
                .from(declaringStrings("legacy_layer", "poll_with_media=")));
    }

    /**
     * Symbols official Telegram keeps the real names of. Forks that rename them (Cherrygram) are
     * resolved by the fingerprints; the few still without one show up as missing in the hook
     * health report on such a fork rather than being guessed at.
     */
    private static void keptInRecentBuilds(List<Symbol> s) {
        // SQLite's natives keep their names in every build, so the wrappers are known by them.
        String cursor = "org.telegram.SQLite.SQLiteCursor", statement = "org.telegram.SQLite.SQLitePreparedStatement";
        // ConnectionsManager's natives call back into it by name, so its members keep theirs too.
        String connections = "org.telegram.tgnet.ConnectionsManager";
        String msg = "org.telegram.tgnet.TLRPC$Message", document = "org.telegram.tgnet.TLRPC$Document";
        // MessagesStorage holds the queue the DB uses (DispatchQueue2 in Telegram 13.4+);
        // Utilities also holds Thread-typed queues in 12.x. DispatchQueue2 carries an instance
        // ArrayList queue; DispatchQueue never does.
        s.add(cls("org.telegram.messenger.DispatchQueue")
                .from(fieldTypesOf("org.telegram.messenger.Utilities"),
                        fieldTypesOf("org.telegram.messenger.MessagesStorage"))
                .where(extendsType("java.lang.Thread"), isNot(hasField(false, "java.util.ArrayList"))));
        s.add(cls("org.telegram.messenger.DispatchQueue2")
                .from(fieldTypesOf("org.telegram.messenger.MessagesStorage"),
                        fieldTypesOf("org.telegram.messenger.Utilities"))
                .where(extendsType("java.lang.Thread"), hasField(false, "java.util.ArrayList")));
        // sendRequestInternal(object, onComplete, onCompleteTimestamp, onQuickAck, onWriteToSocket,
        // flags, datacenterId, connectionType, immediate, requestToken). Nekogram 12.10.5+ inlines it
        // into sendRequest's lambda, which takes the same parameters - and is what to hook there.
        String send = "ConnectionsManager#sendRequestInternal", any = Symbol.ANY;
        // EntinyGram splits Telegram's original sendRequestInternal into inu_sendRequestInternal and
        // wraps it with sendRequestInternal; match the wrapper when present, else the native caller.
        s.add(method("ConnectionsManager", "sendRequestInternalNative").isStatic(false)
                .sig("void", "org.telegram.tgnet.TLObject", any, any, any, any, "int", "int", "int", "boolean", "int")
                .where(callsAnyNamed("native_sendRequest")));
        s.add(method("ConnectionsManager", "sendRequestInternal").isStatic(false)
                .sig("void", "org.telegram.tgnet.TLObject", any, any, any, any, "int", "int", "int", "boolean", "int")
                .where(notSynthetic(), callsSymbol("ConnectionsManager#sendRequestInternalNative"))
                .orElse(method("ConnectionsManager", "sendRequestInternal").isStatic(false)
                        .sig("void", "org.telegram.tgnet.TLObject", any, any, any, any, "int", "int", "int", "boolean", "int")
                        .where(callsAnyNamed("native_sendRequest"))));
        s.add(cls("org.telegram.tgnet.RequestDelegate").from(paramTypeOf(connections, send, 1)).where(isInterface()));
        s.add(method("RequestDelegate", "run").sig("void", "org.telegram.tgnet.TLObject", any));
        s.add(cls("org.telegram.tgnet.QuickAckDelegate").from(paramTypeOf(connections, send, 3))
                .where(isInterface()));
        s.add(cls("org.telegram.tgnet.RequestDelegateTimestamp")
                .from(paramTypeOf(connections, send, 2)).where(isInterface()));
        // Concrete types the abstract parents are found from.
        s.add(tl("org.telegram.tgnet.TLRPC$TL_chat", 0x41cbf256));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_encryptedChat", 0x61f0d4c7));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_peerUser", 0x59511722));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_user", 0xb1b8cc83));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_messages", 0x1d73e7ea));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_inputChannel", 0xf35aec28));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_dialog", 0xfc89f7f3));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_document", 0x8fd4c4d8));
        // The story recorder serializes an audio attribute of its own with the same id.
        s.add(cls("org.telegram.tgnet.TLRPC$TL_documentAttributeAudio").from(serializingConstant(0x9852f9c6))
                .where(inherits("org.telegram.tgnet.TLObject")));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_fileLocationToBeDeprecated", 0xbc7fc6cd));
        s.add(cls("org.telegram.tgnet.TLObject")
                .from(superclassOf("org.telegram.tgnet.TLRPC$TL_messages_readHistory")));
        s.add(cls("org.telegram.tgnet.TLRPC$Chat").from(superclassOf("org.telegram.tgnet.TLRPC$TL_chat")));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_chatFull", 0x2633421b));
        s.add(cls("org.telegram.tgnet.TLRPC$ChatFull").from(superclassOf("org.telegram.tgnet.TLRPC$TL_chatFull")));
        s.add(cls("org.telegram.tgnet.TLRPC$EncryptedChat")
                .from(superclassOf("org.telegram.tgnet.TLRPC$TL_encryptedChat")));
        s.add(cls("org.telegram.tgnet.TLRPC$InputPeer")
                .from(superclassOf("org.telegram.tgnet.TLRPC$TL_inputPeerChannel")));
        s.add(cls("org.telegram.tgnet.TLRPC$Peer").from(superclassOf("org.telegram.tgnet.TLRPC$TL_peerUser")));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_channels_readHistory", 0xcc104937));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_channels_readMessageContents", 0xeab5dc38));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_inputPeerChannel", 0x27bcbbfc));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_affectedMessages", 0x84d19185));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_readDiscussion", 0xf731a9f4));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_readEncryptedHistory", 0x7f4b690a));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_readHistory", 0x0e306d3a));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_readMessageContents", 0x36a73f77));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_sendMedia", 0x0330e77f));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_sendMessage", 0xfef48f62));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_sendMultiMedia", 0x1bf89d74));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_sendPaidReaction", 0x58bbcb50));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_sendReaction", 0xd30d78d4));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_setEncryptedTyping", 0x791451ed));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_setTyping", 0x58943ee2));
        s.add(cls("org.telegram.tgnet.TLRPC$User").from(superclassOf("org.telegram.tgnet.TLRPC$TL_user")));
        s.add(cls("org.telegram.tgnet.TLRPC$TL_userFull")
                .from(serializingConstant(0x12c774ad),
                        serializingConstant(0xb90c2afd),
                        serializingConstant(0x06cbe645)));
        s.add(cls("org.telegram.tgnet.TLRPC$UserFull").from(superclassOf("org.telegram.tgnet.TLRPC$TL_userFull")));
        s.add(cls("org.telegram.tgnet.TLRPC$messages_Messages")
                .from(superclassOf("org.telegram.tgnet.TLRPC$TL_messages_messages")));
        s.add(cls("org.telegram.tgnet.TLRPC$InputChannel")
                .from(superclassOf("org.telegram.tgnet.TLRPC$TL_inputChannel")));
        s.add(cls("org.telegram.tgnet.OutputSerializedData")
                .from(paramTypeWhere("org.telegram.tgnet.TLObject", "void", (String) null)).where(isInterface()));
        s.add(cls("org.telegram.tgnet.TLRPC$Dialog").from(superclassOf("org.telegram.tgnet.TLRPC$TL_dialog")));
        s.add(cls("org.telegram.tgnet.TLRPC$Document").from(superclassOf("org.telegram.tgnet.TLRPC$TL_document")));
        s.add(cls("org.telegram.tgnet.TLRPC$DocumentAttribute")
                .from(superclassOf("org.telegram.tgnet.TLRPC$TL_documentAttributeAudio")));
        s.add(cls("org.telegram.tgnet.InputSerializedData")
                .from(paramTypeWhere("org.telegram.tgnet.TLRPC$Message", "org.telegram.tgnet.TLRPC$Message",
                        null, "int", "boolean")));
        s.add(cls("org.telegram.tgnet.WriteToSocketDelegate").from(paramTypeOf(connections, send, 4))
                .where(isInterface()));
        s.add(cls("org.telegram.tgnet.tl.TL_account$updateStatus").from(serializingConstant(1713919532)));
        // The requests that fetch ads: messages.getSponsoredMessages, contacts.getSponsoredPeers and
        // help.getPromoData.
        s.add(cls("org.telegram.tgnet.TLRPC$TL_messages_getSponsoredMessages").from(serializingConstant(0x3d6ce850)));
        s.add(cls("org.telegram.tgnet.TLRPC$TL_contacts_getSponsoredPeers").from(serializingConstant(0xb6c8c393)));
        s.add(cls("org.telegram.tgnet.TLRPC$TL_help_getPromoData").from(serializingConstant(0xc0977421)));
        // messages.getUnreadReactions: the next liked message, which a forum topic's reactions button asks for.
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_getUnreadReactions", 0xbd7f90ac));
        // The "no ads" answers to the first two, which stand in for a real answer that gets through.
        s.add(tl("org.telegram.tgnet.TLRPC$TL_messages_sponsoredMessagesEmpty", 0x1839490f));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_contacts_sponsoredPeersEmpty", 0xea32b4b1));
        s.add(cls("org.telegram.tgnet.tl.TL_stories$TL_stories_incrementStoryViews")
                .from(serializingConstant(-1308456197)));
        s.add(cls("org.telegram.tgnet.tl.TL_stories$TL_stories_readStories").from(serializingConstant(-1521034552)));
        s.add(cls("org.telegram.tgnet.tl.TL_update$TL_updateDeleteChannelMessages")
                .from(serializingConstant(-1020437742)));
        s.add(cls("org.telegram.tgnet.tl.TL_update$TL_updateDeleteMessages").from(serializingConstant(-1576161051)));
        // Graph Messenger keeps a copy in a second static Context; onCreate sets the real one first.
        s.add(field("ApplicationLoader", "applicationContext").isStatic(true)
                .type("android.content.Context").onlyOneOfType()
                .orElse(field("ApplicationLoader", "applicationContext").isStatic(true)
                        .type("android.content.Context").writtenBy("ApplicationLoader#onCreate", 0)));
        s.add(method("ApplicationLoader", "onCreate").sig("void"));   // Application#onCreate: never renamed
        // Nekogram 12.10.5+ narrows the request counts to byte.
        s.add(field("FileLoadOperation", "downloadChunkSizeBig").type("int").intLike()
                .writtenBy("FileLoadOperation#updateParams", 0));
        s.add(field("FileLoadOperation", "maxCdnParts").type("int").intLike()
                .writtenBy("FileLoadOperation#updateParams", 3));
        s.add(field("FileLoadOperation", "maxDownloadRequests").type("int").intLike()
                .writtenBy("FileLoadOperation#updateParams", 1));
        s.add(field("FileLoadOperation", "maxDownloadRequestsBig").type("int").intLike()
                .writtenBy("FileLoadOperation#updateParams", 2));
        // onDeviceConfigurationChange stores the system locale first, then the one in use.
        s.add(method("LocaleController", "onDeviceConfigurationChange").sig("void", "android.content.res.Configuration"));
        s.add(field("LocaleController", "currentLocale").type("java.util.Locale")
                .writtenBy("LocaleController#onDeviceConfigurationChange", 1));
        s.add(field("LocaleController", "isRTL").keyedBy("LocaleController#recreateFormatters", "iw_"));
        // cleanup() clears the per-account state field by field; its SparseArrays come in the
        // order dialogsByFolder, dialogMessagesByIds, dialogFiltersById. Plus Messenger clears its
        // own folder lists in between, so only those deleteMessages also reads count: of
        // cleanup's, it reads dialogMessagesByIds alone. Without deleteMessages, the second one.
        // Graph Messenger 12.10 builds take an int there.
        s.add(method("MessagesController", "cleanup").sig("void")
                .where(string("transcribeButtonPressed"), string("shortcut_widget")));
        s.add(method("MessagesController", "cleanupI").named("cleanup").sig("void", "int")
                .where(string("transcribeButtonPressed"), string("shortcut_widget")));
        String[] deleters = {"MessagesController#deleteMessagesAAOJZIZJOIZI", "MessagesController#deleteMessagesAAOJZIZJOIZIB",
                "MessagesController#deleteMessagesAAOJZIZJOIZIRR"};
        s.add(field("MessagesController", "dialogMessagesByIds").type("android.util.SparseArray")
                .readBy("MessagesController#cleanup", 0).alsoReadBy(1, deleters)
                .orElse(field("MessagesController", "dialogMessagesByIds").type("android.util.SparseArray")
                        .readBy("MessagesController#cleanupI", 0).alsoReadBy(1, deleters)));
        // Marks a dialog's cached messages deleted: dialogMessage.get(id), then obj.deleted = true
        // for each Integer id that matches.
        s.add(method("MessagesController", "markDialogMessageAsDeleted").sig("void", "long", "java.util.ArrayList")
                .anyOrder()
                .where(notSynthetic(), refersTo("java.lang.Integer"), writesFieldOfType("org.telegram.messenger.MessageObject", "boolean")));
        // Event ids are assigned in declaration order from 1; forks append theirs after Telegram's.
        s.add(method("NotificationCenter", "<clinit>").isStatic(true).sig("void"));
        // deleteMessages posts messagesDeleted after any other event it reads (quickRepliesUpdated);
        // Telegram 10.x does the work in the ten-parameter overload. Where R8 folds the read into
        // a constant (Nekogram 12.10.5+), the id it posts picks the field holding that value. The
        // id itself differs between builds - 7 in Telegram 12.10, 8 in Nekogram (it declares an
        // event of its own first), 5 in Telegram 10.x - so it is never assumed.
        s.add(field("NotificationCenter", "messagesDeleted").isStatic(true).type("int")
                .lastReadBy("MessagesController#deleteMessagesAAOJZIZJOIZI", "MessagesController#deleteMessagesAAOJZIZJOIZIB",
                        "MessagesController#deleteMessagesAAOJZIZJOIZIRR", "MessagesController#deleteMessagesAAOJZIZJOI")
                .postedThrough("NotificationCenter#postNotificationName"));
        s.add(method("UserConfig", "setCurrentUserClientId").sig("void")
                .where(calledBy("UserConfig#setCurrentUser"), writesFieldOfType("org.telegram.messenger.UserConfig", "long")));
        s.add(field("UserConfig", "clientUserId").type("long").writtenBy("UserConfig#setCurrentUser", 0)
                .orElse(field("UserConfig", "clientUserId").type("long").writtenBy("UserConfig#setCurrentUserClientId", 0)));
        // Graph Messenger keeps no "selectedAccount" preference; SearchAdapterHelper, whose names
        // it keeps, starts on the selected account.
        s.add(field("UserConfig", "selectedAccount").keyedBy("UserConfig#loadConfig", "selectedAccount")
                .orElse(field("UserConfig", "selectedAccount").isStatic(true).type("int")
                        .readBy("SearchAdapterHelper#<init>", 0)));
        s.add(method("SearchAdapterHelper", "<init>").sig("void", "boolean"));
        s.add(field("Utilities", "stageQueue").keyedBy("Utilities#<clinit>", "stageQueue"));
        // TL fields, for builds that rename them (Nekogram 12.9-12.10.1, 12.10.5+): the n-th
        // field of a type that a class's serializeToStream reads, in the order the schema writes them.
        String peer = "org.telegram.tgnet.TLRPC$Peer", inputPeer = "org.telegram.tgnet.TLRPC$InputPeer";
        for (String c : new String[]{"TL_peerUser", "TL_peerChat", "TL_peerChannel", "TL_inputPeerUser",
                "TL_inputPeerChat", "TL_inputPeerChannel", "TL_message_secret", "TL_user", "TL_messages_messages",
                "TL_messages_readHistory", "TL_channels_readHistory", "TL_messages_affectedMessages",
                "TL_messages_readDiscussion", "TL_messages_sendMedia", "TL_messages_sendMessage",
                "TL_messages_sendMultiMedia", "TL_messages_sendPaidReaction", "TL_messages_sendReaction",
                "TL_messages_getUnreadReactions"}) {
            s.add(method("TLRPC$" + c, "serializeToStream").sig("void", "org.telegram.tgnet.OutputSerializedData"));
        }
        s.add(tl("org.telegram.tgnet.TLRPC$TL_peerChat", 0x36c6019a));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_peerChannel", 0xa2a5371e));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_inputPeerUser", 0xdde8a54c));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_inputPeerChat", 0x35a95cb9));
        s.add(tl("org.telegram.tgnet.TLRPC$TL_message_secret", 0x555555fa));
        s.add(field("TLRPC$Peer", "user_id").type("long").readBy("TLRPC$TL_peerUser#serializeToStream", 0));
        s.add(field("TLRPC$Peer", "chat_id").type("long").readBy("TLRPC$TL_peerChat#serializeToStream", 0));
        s.add(field("TLRPC$Peer", "channel_id").type("long").readBy("TLRPC$TL_peerChannel#serializeToStream", 0));
        s.add(field("TLRPC$InputPeer", "user_id").type("long").readBy("TLRPC$TL_inputPeerUser#serializeToStream", 0));
        s.add(field("TLRPC$InputPeer", "chat_id").type("long").readBy("TLRPC$TL_inputPeerChat#serializeToStream", 0));
        s.add(field("TLRPC$InputPeer", "channel_id").type("long")
                .readBy("TLRPC$TL_inputPeerChannel#serializeToStream", 0));
        // Boolean flags, by the bit their class's serializer folds them into its flags word with.
        s.add(tl("org.telegram.tgnet.TLRPC$TL_message", 0x7600b9d3));
        // 0xd49f34c6 is TL_channel_layer232 from Telegram 13.1 on, a subclass of the new TL_channel.
        s.add(cls("org.telegram.tgnet.TLRPC$TL_channel").from(serializingConstantOrItsNewerLayer(0xd49f34c6)));
        for (String c : new String[]{"TLRPC$TL_message", "TLRPC$TL_channel", "TL_stories$TL_storyItem",
                "TLRPC$TL_documentAttributeAudio"}) {
            s.add(method(c, "serializeToStream").sig("void", "org.telegram.tgnet.OutputSerializedData"));
        }
        s.add(field("TLRPC$Message", "noforwards").flagOf("TLRPC$TL_message#serializeToStream", 26));
        s.add(field("TLRPC$Chat", "restricted").flagOf("TLRPC$TL_channel#serializeToStream", 9));
        s.add(field("TLRPC$User", "premium").flagOf("TLRPC$TL_user#serializeToStream", 28));
        s.add(field("TLRPC$DocumentAttribute", "voice").flagOf("TLRPC$TL_documentAttributeAudio#serializeToStream", 10));
        s.add(field("TL_stories$StoryItem", "noforwards").flagOf("TL_stories$TL_storyItem#serializeToStream", 10));
        s.add(field("TL_stories$StoryItem", "pinned").flagOf("TL_stories$TL_storyItem#serializeToStream", 5));
        // message_secret: flags, id, ttl, from_id.user_id, peer_id, message.
        String secret = "TLRPC$TL_message_secret#serializeToStream";
        s.add(field("TLRPC$Message", "flags").type("int").readBy(secret, 0));
        s.add(field("TLRPC$Message", "id").type("int").readBy(secret, 1));
        s.add(field("TLRPC$Message", "ttl").type("int").readBy(secret, 2));
        s.add(field("TLRPC$Message", "date").type("int").readBy(secret, 3));
        s.add(field("TLRPC$Message", "from_id").type(peer).readBy(secret, 0));
        s.add(field("TLRPC$Message", "peer_id").type(peer).readBy(secret, 1));
        s.add(field("TLRPC$Message", "message").type("java.lang.String").readBy(secret, 0));
        // user: username (checked for null first), first_name, last_name, username, phone.
        s.add(field("TLRPC$User", "phone").type("java.lang.String").readBy("TLRPC$TL_user#serializeToStream", 3));
        s.add(field("TLRPC$messages_Messages", "messages").type("java.util.ArrayList")
                .readBy("TLRPC$TL_messages_messages#serializeToStream", 0));
        s.add(field("TLRPC$TL_channels_readHistory", "channel").type("org.telegram.tgnet.TLRPC$InputChannel")
                .readBy("TLRPC$TL_channels_readHistory#serializeToStream", 0));
        s.add(field("TLRPC$TL_channels_readHistory", "max_id").type("int")
                .readBy("TLRPC$TL_channels_readHistory#serializeToStream", 0));
        s.add(field("TLRPC$TL_messages_affectedMessages", "pts").type("int")
                .readBy("TLRPC$TL_messages_affectedMessages#serializeToStream", 0));
        s.add(field("TLRPC$TL_messages_affectedMessages", "pts_count").type("int")
                .readBy("TLRPC$TL_messages_affectedMessages#serializeToStream", 1));
        s.add(field("TLRPC$TL_messages_readHistory", "max_id").type("int")
                .readBy("TLRPC$TL_messages_readHistory#serializeToStream", 0));
        // getUnreadReactions: flags, peer, then top_msg_id when flag 0 is set.
        String unreadReactions = "TLRPC$TL_messages_getUnreadReactions";
        s.add(field(unreadReactions, "flags").type("int").readBy(unreadReactions + "#serializeToStream", 0));
        s.add(field(unreadReactions, "top_msg_id").type("int").readBy(unreadReactions + "#serializeToStream", 1));
        s.add(field(unreadReactions, "peer").type(inputPeer).readBy(unreadReactions + "#serializeToStream", 0));
        for (String c : new String[]{"TL_messages_readHistory", "TL_messages_readDiscussion", "TL_messages_sendMedia",
                "TL_messages_sendMessage", "TL_messages_sendMultiMedia", "TL_messages_sendPaidReaction",
                "TL_messages_sendReaction"}) {
            s.add(field("TLRPC$" + c, "peer").type(inputPeer).readBy("TLRPC$" + c + "#serializeToStream", 0));
        }
        s.add(field("TL_account$updateStatus", "offline").type("boolean").onlyOneOfType());
        s.add(field("TL_update$TL_updateDeleteChannelMessages", "channel_id").type("long").onlyOneOfType());
        s.add(field("TL_update$TL_updateDeleteChannelMessages", "messages")
                .type("java.util.ArrayList").onlyOneOfType());
        s.add(field("TL_update$TL_updateDeleteMessages", "messages").type("java.util.ArrayList").onlyOneOfType());
        s.add(field("MessagesController", "dialogMessage").type("androidx.collection.LongSparseArray")
                .readBy("MessagesController#markDialogMessageAsDeleted", 0));
        s.add(method("SQLiteCursor", "byteBufferValue").sig("org.telegram.tgnet.NativeByteBuffer", "int"));
        // Calls the statement's dispose, or its finalizeQuery where R8 inlined dispose.
        s.add(method("SQLiteCursor", "dispose").sig("void").where(callCount(1),
                Body.any(callsSymbol("SQLitePreparedStatement#dispose"), callsSymbol("SQLitePreparedStatement#finalizeQuery"))));
        s.add(method("SQLiteCursor", "intValue").sig("int", "int").where(callsNamed(cursor, "columnIntValue")));
        s.add(method("SQLiteCursor", "longValue").sig("long", "int").where(callsNamed(cursor, "columnLongValue")));
        s.add(method("SQLiteCursor", "next").sig("boolean").where(string("sqlite busy")));
        s.add(method("SQLiteDatabase", "executeFast").sig(statement, "java.lang.String"));
        s.add(method("SQLiteDatabase", "queryFinalized").sig(cursor, "java.lang.String", "java.lang.Object[]"));
        s.add(method("SQLitePreparedStatement", "bindByteBufferIB").named("bindByteBuffer")
                .sig("void", "int", "java.nio.ByteBuffer").where(callsNamed(statement, "bindByteBuffer")));
        s.add(method("SQLitePreparedStatement", "bindByteBufferIO").named("bindByteBuffer")
                .sig("void", "int", "org.telegram.tgnet.NativeByteBuffer").where(callsNamed(statement, "bindByteBuffer")));
        s.add(method("SQLitePreparedStatement", "bindByteBufferJIBI").named("bindByteBuffer"));
        s.add(method("SQLitePreparedStatement", "bindInteger").sig("void", "int", "int")
                .where(callsNamed(statement, "bindInt")));
        s.add(method("SQLitePreparedStatement", "bindLongIJ").named("bindLong")
                .sig("void", "int", "long").where(callsNamed(statement, "bindLong")));
        s.add(method("SQLitePreparedStatement", "bindLongJIJ").named("bindLong"));
        s.add(method("SQLitePreparedStatement", "finalizeQuery").sig("void").where(string("sqlite query ")));
        s.add(method("SQLitePreparedStatement", "dispose").sig("void")
                .where(callsSymbol("SQLitePreparedStatement#finalizeQuery"), callCount(1)));
        s.add(method("SQLitePreparedStatement", "requery").sig("void").where(callsNamed(statement, "reset")));
        s.add(method("SQLitePreparedStatement", "step").sig("int").where(callsNamed(statement, "step")));
        s.add(method("SQLitePreparedStatement", "stepJ").named("step"));
        // Caches isTabletForce(), which R8 inlines in some builds (Nekogram 12.10.5+): getBoolean(R.bool.isTablet).
        s.add(method("AndroidUtilities", "isTabletInternal").sig("boolean")
                .where(writesFieldOfType("org.telegram.messenger.AndroidUtilities", "java.lang.Boolean"),
                        Body.any(callsSibling("boolean"), calls("android.content.res.Resources", "boolean", "int"))));
        s.add(method("DispatchQueue", "postRunnableR").named("postRunnable").sig("boolean", "java.lang.Runnable")
                .voidable()
                .where(callsSibling("boolean", "java.lang.Runnable", "long")));
        s.add(method("DispatchQueue", "postRunnableRJ").named("postRunnable")
                .sig("boolean", "java.lang.Runnable", "long"));
        s.add(method("DispatchQueue2", "postRunnableRJ").named("postRunnable")
                .sig("boolean", "java.lang.Runnable", "long"));
        s.add(method("DispatchQueue2", "postRunnableR").named("postRunnable")
                .sig("boolean", "java.lang.Runnable").voidable()
                .where(callsSymbol("DispatchQueue2#postRunnableRJ")));
        s.add(method("FileLoadOperation", "updateParams").sig("void")
                .where(Body.any(constant(2097152000), constant(2098200576))));
        // start(stream, offset, preload): picks 8 download connections over 2 when isPremium says so.
        s.add(method("FileLoadOperation", "startSJZ").named("start").sig("boolean", Symbol.ANY, "long", "boolean")
                .where(callsSymbol("UserConfig#isPremium")));
        // Nekogram 13 moves that part of start into a method of its own.
        s.add(method("FileLoadOperation", "startConnections").sig("void")
                .where(callsSymbol("UserConfig#isPremium")));
        s.add(method("FileLoader", "getInstance").sig("org.telegram.messenger.FileLoader", "int"));
        s.add(method("FileLoader", "getPathToMessageO").named("getPathToMessage")
                .sig("java.io.File", "org.telegram.tgnet.TLRPC$Message"));
        s.add(method("FileLoader", "getPathToMessageOZ").named("getPathToMessage")
                .sig("java.io.File", "org.telegram.tgnet.TLRPC$Message", "boolean"));
        s.add(method("FileLoader", "getPathToMessageOZZ").named("getPathToMessage")
                .sig("java.io.File", "org.telegram.tgnet.TLRPC$Message", "boolean", "boolean"));
        s.add(method("ImageReceiver", "getImageLocation").sig("org.telegram.messenger.ImageLocation")
                .where(touchesField("org.telegram.messenger.ImageReceiver", "currentImageLocation"), callCount(0)));
        // (int[], int) in Nekogram 12.10.5+.
        s.add(method("LocaleController", "formatShortNumber").sig("java.lang.String", "int", "int[]").anyOrder());
        s.add(method("LocaleController", "formatYearMont").sig("java.lang.String", "long", "boolean")
                .where(string("LOC_ERR"), string(" "), not(constant(5))));
        s.add(method("LocaleController", "getInstance").sig("org.telegram.messenger.LocaleController"));
        s.add(method("MessageObject", "canForwardMessage").sig("boolean")
                .where(refersTo("org.telegram.tgnet.TLRPC$TL_message_secret"), touchesField("org.telegram.tgnet.TLRPC$Message", "noforwards")));
        s.add(method("MessageObject", "getDialogId").sig("long")
                .where(callsSymbol("MessageObject#getDialogIdO"), callCount(1)));
        // Caches the id it works out in message.dialog_id - the one static long(Message) that writes
        // a long of the message.
        s.add(method("MessageObject", "getDialogIdO").named("getDialogId")
                .sig("long", "org.telegram.tgnet.TLRPC$Message")
                .where(writesFieldOfType("org.telegram.tgnet.TLRPC$Message", "long")));
        s.add(field("MessageObject", "messageOwner").type("org.telegram.tgnet.TLRPC$Message").onlyOneOfType());
        s.add(method("MessageObject", "isMusic").sig("boolean")
                .where(callsSymbol("MessageObject#isMusicMessage")));
        s.add(method("MessageObject", "isSecret").sig("boolean")
                .where(refersTo("org.telegram.tgnet.TLRPC$TL_message_secret"), callCount(0)));
        // isVoiceOnce also reads the message's ttl against 0x7FFFFFFF.
        s.add(method("MessageObject", "isVoice").sig("boolean")
                .where(callsSymbol("MessageObject#isVoiceMessage"), callCount(1), not(constant(0x7FFFFFFF))));
        s.add(method("MessagesController", "checkPromoInfoInternal").sig("void", "boolean")
                .where(string("proxy_enabled")));
        s.add(method("MessagesController", "deleteMessagesAAOJIZI").named("deleteMessages")
                .sig("void", "java.util.ArrayList", "java.util.ArrayList", "org.telegram.tgnet.TLRPC$EncryptedChat", "long", "int", "boolean", "int"));
        s.add(method("MessagesController", "deleteMessagesAAOJIZIZ").named("deleteMessages")
                .sig("void", "java.util.ArrayList", "java.util.ArrayList", "org.telegram.tgnet.TLRPC$EncryptedChat", "long", "int", "boolean", "int", "boolean"));
        s.add(method("MessagesController", "deleteMessagesAAOJZIZJOI").named("deleteMessages")
                .sig("void", "java.util.ArrayList", "java.util.ArrayList", "org.telegram.tgnet.TLRPC$EncryptedChat", "long", "boolean", "int", "boolean", "long", "org.telegram.tgnet.TLObject", "int"));
        s.add(method("MessagesController", "deleteMessagesAAOJZIZJOIZI").named("deleteMessages")
                .sig("void", "java.util.ArrayList", "java.util.ArrayList", "org.telegram.tgnet.TLRPC$EncryptedChat", "long", "boolean", "int", "boolean", "long", "org.telegram.tgnet.TLObject", "int", "boolean", "int"));
        // With a completion callback added at the end (Momogram 12.10.5), in place of the one above.
        s.add(method("MessagesController", "deleteMessagesAAOJZIZJOIZIB").named("deleteMessages")
                .sig("void", "java.util.ArrayList", "java.util.ArrayList", "org.telegram.tgnet.TLRPC$EncryptedChat", "long", "boolean", "int", "boolean", "long", "org.telegram.tgnet.TLObject", "int", "boolean", "int", "java.util.function.BiConsumer"));
        // With two Runnable callbacks added at the end (iMe 13.4.7).
        s.add(method("MessagesController", "deleteMessagesAAOJZIZJOIZIRR").named("deleteMessages")
                .sig("void", "java.util.ArrayList", "java.util.ArrayList", "org.telegram.tgnet.TLRPC$EncryptedChat", "long", "boolean", "int", "boolean", "long", "org.telegram.tgnet.TLObject", "int", "boolean", "int", "java.lang.Runnable", "java.lang.Runnable"));
        // The constructor opens the Notifications, mainconfig and emoji preferences, in that order.
        s.add(method("MessagesController", "<init>").sig("void", "int")
                .orElse(method("MessagesController", "<init>").sig("void", "int", "boolean")));
        s.add(field("MessagesController", "notificationsPreferences").type("android.content.SharedPreferences")
                .writtenBy("MessagesController#<init>", 0));
        s.add(field("MessagesController", "mainPreferences").type("android.content.SharedPreferences")
                .writtenBy("MessagesController#<init>", 1));
        // Graph Messenger opens "mainconfig" itself instead of returning mainPreferences.
        s.add(method("MessagesController", "getGlobalMainSettings").isStatic(true)
                .sig("android.content.SharedPreferences")
                .where(Body.any(touchesFieldSymbol("MessagesController.mainPreferences"), string("mainconfig"))));
        s.add(method("MessagesController", "getNotificationsSettings").sig("android.content.SharedPreferences", "int")
                .where(touchesFieldSymbol("MessagesController.notificationsPreferences")));
        // Queues the "delete after viewing" task: a 16-byte buffer tagged 102.
        s.add(method("MessagesController", "createDeleteShowOnceTask").sig("long", "long", "int").anyOrder()
                .where(constant(102)));   // (int, long) in Nekogram 12.10.5+
        s.add(method("MessagesController", "markMessageAsRead2")
                .sig("void", "long", "int", "org.telegram.tgnet.TLRPC$InputChannel", "int", "long", "boolean"));
        s.add(method("MessagesController", "getInputChannelJ").named("getInputChannel")
                .sig("org.telegram.tgnet.TLRPC$InputChannel", "long"));
        s.add(method("MessagesController", "getInputChannelO").named("getInputChannel")
                .sig("org.telegram.tgnet.TLRPC$InputChannel", "org.telegram.tgnet.TLRPC$Chat"));
        s.add(method("MessagesController", "getInputChannelO2").named("getInputChannel")
                .sig("org.telegram.tgnet.TLRPC$InputChannel", "org.telegram.tgnet.TLRPC$InputPeer"));
        s.add(method("MessagesController", "getInstance").sig("org.telegram.messenger.MessagesController", "int"));
        // Marks a mention seen once it is on screen, or a voice message played: the one method taking
        // a MessageObject that makes both readMessageContents requests.
        s.add(method("MessagesController", "markMessageContentAsRead").sig("void", "org.telegram.messenger.MessageObject")
                .where(refersTo("org.telegram.tgnet.TLRPC$TL_channels_readMessageContents"),
                        refersTo("org.telegram.tgnet.TLRPC$TL_messages_readMessageContents")));
        // The sponsored posts a chat shows: cached for five minutes, else fetched. Its return type
        // is an inner class nothing else names.
        s.add(method("MessagesController", "getSponsoredMessages").sig(Symbol.ANY, "long")
                .where(refersTo("org.telegram.tgnet.TLRPC$TL_messages_getSponsoredMessages")));
        // The next message with unread reactions in a chat or topic: (dialogId, topicId, count, callback).
        // Its lambda takes the same parameters and makes the request; the method itself does not.
        // Telegram 13.x shares it with poll votes as getNextReactionMentionInternal, with a flag.
        s.add(method("MessagesController", "getNextReactionMention").sig("void", "long", "long", "int", Symbol.ANY)
                .anyOrder().where(notSynthetic(), not(refersTo("org.telegram.tgnet.TLRPC$TL_messages_getUnreadReactions"))));
        s.add(method("MessagesController", "getNextReactionMentionInternal")
                .sig("void", "long", "long", "int", "boolean", Symbol.ANY).anyOrder()
                .where(notSynthetic(), not(refersTo("org.telegram.tgnet.TLRPC$TL_messages_getUnreadReactions"))));
        s.add(method("MessagesController", "isChatNoForwardsJ").named("isChatNoForwards").sig("boolean", "long")
                .where(callsSymbol("MessagesController#isChatNoForwardsO"),
                        not(callsSibling("boolean", "org.telegram.tgnet.TLRPC$UserFull")),
                        not(callsExternal("boolean"))));
        s.add(method("MessagesController", "isChatNoForwardsO").named("isChatNoForwards")
                .sig("boolean", "org.telegram.tgnet.TLRPC$Chat")
                .where(not(callsSibling("boolean", "org.telegram.tgnet.TLRPC$Chat"))));
        // Its log line is stripped in some builds; it also waits up to 1500 ms for missing updates.
        s.add(method("MessagesController", "processNewDifferenceParams").sig("void", "int", "int", "int", "int")
                .where(Body.any(string(" pts_count = "), constant(1500))));
        // Without seq, which only ever reached the log (Nagram; Nekogram 12.10.5+).
        s.add(method("MessagesController", "processNewDifferenceParamsIII").named("processNewDifferenceParams")
                .sig("void", "int", "int", "int")
                .where(Body.any(string("processNewDifferenceParams seq = -1 pts = "), string("processNewDifferenceParams pts = "),
                        Body.all(constant(1500), not(string(" channeldId = "))))));
        s.add(method("MessagesController", "removePromoDialog").sig("void")
                .where(notSynthetic(), touchesField("org.telegram.tgnet.TLRPC$Chat", "restricted"),
                        writesFieldOfType("org.telegram.messenger.MessagesController", "org.telegram.tgnet.TLRPC$Dialog"),
                        callsSibling("void", "org.telegram.tgnet.TLRPC$Dialog")));
        s.add(method("MessagesController", "storiesEnabled").sig("boolean")
                .where(touchesFieldSymbol("MessagesController.storiesPosting")));
        s.add(method("MessagesController", "storyEntitiesAllowed").sig("boolean")
                .where(Body.any(touchesFieldSymbol("MessagesController.storiesEntities"),
                        touchesFieldSymbol("AppGlobalConfig.storiesEntities"))));
        s.add(method("MessagesController", "storyEntitiesAllowedO").named("storyEntitiesAllowed")
                .sig("boolean", "org.telegram.tgnet.TLRPC$User")
                .where(string("premium"), touchesField("org.telegram.tgnet.TLRPC$User", "premium")));
        s.add(method("MessagesController", "getRestrictionReason")
                .sig("java.lang.String", "java.util.ArrayList")
                .where(string("android-all"), string("sensitive")));
        s.add(method("MessagesController", "pinDialog")
                .sig("boolean", "long", "boolean", "org.telegram.tgnet.TLRPC$InputPeer", "long"));
        s.add(method("MessagesController", "getDialogs")
                .sig("java.util.ArrayList", "int"));
        s.add(field("MessagesController", "dialogs_dict")
                .type("androidx.collection.LongSparseArray").readBy("MessagesController#pinDialog", 0));
        s.add(method("MessagesController", "sortDialogsL").named("sortDialogs")
                .sig("void", "androidx.collection.LongSparseArray").where(calledBy("MessagesController#pinDialog")));
        s.add(method("MessagesController", "sortDialogsM").named("sortDialogs")
                .sig("void", "java.util.HashMap").where(calledBy("MessagesController#pinDialog")));
        s.add(method("MessagesController", "getInputPeerJ").named("getInputPeer")
                .sig("org.telegram.tgnet.TLRPC$InputPeer", "long"));
        s.add(method("MessagesController", "getUserL").named("getUser")
                .sig("org.telegram.tgnet.TLRPC$User", "java.lang.Long"));
        s.add(method("MessagesController", "getChatL").named("getChat")
                .sig("org.telegram.tgnet.TLRPC$Chat", "java.lang.Long"));
        s.add(method("MessagesController", "isPeerNoForwards").sig("boolean", "long")
                .where(not(callsExternal("boolean")),
                        Body.any(
                                callsSymbol("MessagesController#isChatNoForwardsJ"),
                                Body.all(callsSymbol("MessagesController#isChatNoForwardsO"),
                                        callsSibling("boolean", "org.telegram.tgnet.TLRPC$UserFull")))));
        s.add(method("MessagesController", "processLoadedDialogs")
                .sig("void", "org.telegram.tgnet.TLRPC$messages_Dialogs", "java.util.ArrayList", "java.util.ArrayList",
                        "int", "int", "int", "int", "boolean", "boolean", "boolean"));
        s.add(field("NotificationCenter", "dialogsNeedReload").isStatic(true).type("int")
                .readBy("MessagesController#pinDialog", 0));
        s.add(method("MessagesStorage", "getDatabase").sig("org.telegram.SQLite.SQLiteDatabase"));
        // Telegram 13.4+ adds deferredIndexDatabase; clearLocalDatabase only reads the real one.
        s.add(method("MessagesStorage", "clearLocalDatabaseBody").sig("void").where(string("DELETE FROM stickers_v2")));
        // Where R8 inlines the two getters (Nekogram 12.10.5+), the fields they return.
        s.add(field("MessagesStorage", "database").type("org.telegram.SQLite.SQLiteDatabase").onlyOneOfType()
                .orElse(field("MessagesStorage", "database").type("org.telegram.SQLite.SQLiteDatabase")
                        .readBy("MessagesStorage#clearLocalDatabaseBody", 0)));
        s.add(field("MessagesStorage", "storageQueue").type("org.telegram.messenger.DispatchQueue").onlyOneOfType()
                .orElse(field("MessagesStorage", "storageQueue").type("org.telegram.messenger.DispatchQueue2").onlyOneOfType()));
        // The statement handle: what finalizeQuery hands to the native finalize.
        s.add(field("SQLitePreparedStatement", "sqliteStatementHandle").type("long")
                .handedTo("SQLitePreparedStatement#finalizeQuery", "finalize"));
        s.add(method("MessagesStorage", "getInstance").sig("org.telegram.messenger.MessagesStorage", "int"));
        s.add(method("MessagesStorage", "getStorageQueue").sig("org.telegram.messenger.DispatchQueue")
                .orElse(method("MessagesStorage", "getStorageQueue").sig("org.telegram.messenger.DispatchQueue2")));
        s.add(method("MessagesStorage", "markMessagesAsDeletedJAZZII").named("markMessagesAsDeleted")
                .sig("java.util.ArrayList", "long", "java.util.ArrayList", "boolean", "boolean", "int", "int"));
        s.add(method("MessagesStorage", "markMessagesAsDeletedJAZZIIA").named("markMessagesAsDeleted")
                .sig("java.util.ArrayList", "long", "java.util.ArrayList", "boolean", "boolean", "int", "int", "java.util.ArrayList"));
        s.add(method("MessagesStorage", "markMessagesAsDeletedJIZZ").named("markMessagesAsDeleted")
                .sig("java.util.ArrayList", "long", "int", "boolean", "boolean"));
        s.add(method("MessagesStorage", "putMessagesAZZZIIJ").named("putMessages")
                .sig("void", "java.util.ArrayList", "boolean", "boolean", "boolean", "int", "int", "long"));
        s.add(method("MessagesStorage", "putMessagesAZZZIZIJ").named("putMessages")
                .sig("void", "java.util.ArrayList", "boolean", "boolean", "boolean", "int", "boolean", "int", "long"));
        s.add(method("MessagesStorage", "putMessagesOJIIZIJ").named("putMessages")
                .sig("void", "org.telegram.tgnet.TLRPC$messages_Messages", "long", "int", "int", "boolean", "int", "long")
                .anyOrder()     // grouped by type in Nagram and Nekogram 12.10.5+
                .where(touchesFieldSymbol("MessagesStorage.storageQueue")));   // not its body's lambda
        s.add(method("NotificationCenter", "getInstance").isStatic(true)
                .sig("org.telegram.messenger.NotificationCenter", "int"));
        s.add(method("NotificationCenter", "postNotificationName").sig("void", "int", "java.lang.Object[]")
                .anyOrder()
                .where(Body.any(callsSibling("void", "int", "boolean", "java.lang.Object[]"),
                        callsSibling("void", "boolean", "int", "java.lang.Object[]"),     // Momogram
                        callsSibling("void", "java.lang.Object[]", "int", "boolean"))));  // Graph Messenger
        s.add(method("NotificationsController", "removeDeletedMessagesFromNotifications")
                .sig("void", "androidx.collection.LongSparseArray", "boolean"));
        s.add(method("SharedConfig", "isAppUpdateAvailable").sig("boolean")
                .where(calls("android.content.pm.PackageManager", "android.content.pm.PackageInfo", "java.lang.String", "int")));
        // void where it always answers true (Nekogram 12.10.5+).
        s.add(method("SharedConfig", "setNewAppVersionAvailable")
                .sig("boolean", "org.telegram.tgnet.TLRPC$TL_help_appUpdate").voidable());
        s.add(method("UserConfig", "getClientUserId").sig("long")
                .where(touchesFieldSymbol("UserConfig.currentUser"), callCount(0)));
        s.add(method("UserConfig", "getCurrentUser").sig("org.telegram.tgnet.TLRPC$User"));
        s.add(method("UserConfig", "isPremium").sig("boolean")
                .where(touchesFieldSymbol("UserConfig.currentUser"), touchesField("org.telegram.tgnet.TLRPC$User", "premium")));
        s.add(method("FastDateFormat", "formatD").named("format").sig("java.lang.String", "java.util.Date"));
        s.add(method("FastDateFormat", "formatJ").named("format").sig("java.lang.String", "long"));
        s.add(method("FastDateFormat", "formatOSF").named("format")
                .sig("java.lang.StringBuffer", "java.lang.Object", "java.lang.StringBuffer", "java.text.FieldPosition"));
        s.add(method("TLRPC$Message", "TLdeserialize")
                .sig("org.telegram.tgnet.TLRPC$Message", "org.telegram.tgnet.InputSerializedData", "int", "boolean"));
        // R8 narrows the stream's type to the shared base of the byte buffers (Nekogram 12.10.5+).
        s.add(method("TLRPC$Message", "readAttachPath").sig("void", Symbol.ANY, "long").where(string("poll_with_media=")));
        s.add(field("UserConfig", "currentUser").type("org.telegram.tgnet.TLRPC$User").onlyOneOfType());
        s.add(method("UserConfig", "setCurrentUser").sig("void", "org.telegram.tgnet.TLRPC$User")
                .where(callsSibling("void", "org.telegram.tgnet.TLRPC$User", "org.telegram.tgnet.TLRPC$User")));
        s.add(method("UserConfig", "loadConfig").sig("void")
                .where(string("selectedAccount"), string("2dialogsLoadOffsetId")));
        s.add(method("Utilities", "<clinit>").sig("void"));
        s.add(method("LocaleController", "recreateFormatters").sig("void").where(string("iw_")));
        s.add(field("MessagesController", "storiesPosting").keyedBy("MessagesController#<init>", "storiesPosting"));
        s.add(field("MessagesController", "storiesEntities").keyedBy("MessagesController#<init>", "storiesEntities"));
        s.add(method("MessageObject", "isVoiceDocument").sig("boolean", document)
                .where(touchesField("org.telegram.tgnet.TLRPC$DocumentAttribute", "voice"), callCount(2)));
        s.add(method("MessageObject", "isMusicDocument").sig("boolean", document).where(string("audio/flac")));
        // isVoiceOnce has the same shape but also checks for secret messages.
        s.add(method("MessageObject", "isVoiceMessage").sig("boolean", msg)
                .where(callsSymbol("MessageObject#isVoiceDocument"), not(refersTo("org.telegram.tgnet.TLRPC$TL_message_secret"))));
        s.add(method("MessageObject", "isMusicMessage").sig("boolean", msg)
                .where(callsSymbol("MessageObject#isMusicDocument")));
        s.add(method("FileLoader", "getLocalFile").sig("java.io.File", "org.telegram.messenger.ImageLocation"));
        s.add(cls("org.telegram.messenger.BaseController").from(superclassOf("org.telegram.messenger.MessagesController")));
        s.add(cls("org.telegram.messenger.AppGlobalConfig")
                .from(returnTypeOf("org.telegram.messenger.BaseController", "getAppGlobalConfig")));
        s.add(method("AppGlobalConfig", "<init>").where(string("storiesEntities")));
        s.add(field("AppGlobalConfig", "storiesEntities").keyedBy("AppGlobalConfig#<init>", "storiesEntities"));
        s.add(cls("org.telegram.messenger.ContactsController")
                .from(returnTypeOf("org.telegram.messenger.BaseController", "getContactsController")));
        s.add(cls("org.telegram.messenger.SendMessagesHelper")
                .from(returnTypeOf("org.telegram.messenger.BaseController", "getSendMessagesHelper")));
        s.add(cls("org.telegram.messenger.AccountInstance")
                .from(returnTypeOf("org.telegram.messenger.BaseController", "getAccountInstance")));
        s.add(method("AccountInstance", "getInstance").isStatic(true)
                .sig("org.telegram.messenger.AccountInstance", "int"));
        s.add(cls("org.telegram.messenger.SendMessagesHelper$SendMessageParams")
                .from(paramTypesOf("org.telegram.messenger.SendMessagesHelper"))
                .where(extendsType("java.lang.Object"), staticFactories(7),
                        hasField(false, "org.telegram.messenger.MessageObject"),
                        hasField(false, "java.lang.String"), hasField(false, "long")));
        s.add(method("SendMessagesHelper", "sendMessageP").named("sendMessage")
                .sig("void", "org.telegram.messenger.SendMessagesHelper$SendMessageParams"));
        s.add(method("ContactsController", "getInstance").isStatic(true)
                .sig("org.telegram.messenger.ContactsController", "int"));
        s.add(method("ContactsController", "getPrivacyRules")
                .sig("java.util.ArrayList", "int"));
        s.add(method("ContactsController", "setPrivacyRules")
                .sig("void", "java.util.ArrayList", "int").anyOrder());
        s.add(method("ContactsController", "loadPrivacySettingsZ").named("loadPrivacySettings")
                .sig("void", "boolean").where(refersTo("org.telegram.tgnet.tl.TL_account$getPrivacy")));
        s.add(cls("org.telegram.messenger.TranslateController")
                .from(declaringStrings("pending translation +", " poll message"))
                .where(inherits("org.telegram.messenger.BaseController")));
        s.add(method("TranslateController", "isChatTranslateEnabled").sig("boolean")
                .where(string("translate_chat_button")));
        s.add(method("TranslateController", "isContextTranslateEnabled").sig("boolean")
                .where(string("translate_button")));
        s.add(method("TranslateController", "isFeatureAvailable").sig("boolean")
                .where(callsSymbol("TranslateController#isChatTranslateEnabled")));
        s.add(method("TranslateController", "isFeatureAvailableJ").named("isFeatureAvailable")
                .sig("boolean", "long").where(callsSymbol("TranslateController#isChatTranslateEnabled")));
        s.add(method("TranslateController", "isTranslatingDialog").sig("boolean", "long")
                .where(callsSymbol("TranslateController#isFeatureAvailableJ"),
                        callsNamed("android.util.LongSparseArray", "get")));
        s.add(method("TranslateController", "toggleTranslatingDialog").sig("boolean", "long", "boolean")
                .voidable().where(callsSymbol("TranslateController#isTranslatingDialog")));
        s.add(method("TranslateController", "getDialogTranslateTo").sig("java.lang.String", "long")
                .where(string("nb"), string("no")));
        s.add(method("MediaController", "playMessageZ").named("playMessage")
                .sig("boolean", "org.telegram.messenger.MessageObject", "boolean")
                .where(string("media_saved_pos")));
        s.add(method("MediaController", "playMessage").sig("boolean", "org.telegram.messenger.MessageObject")
                .where(Body.any(string("media_saved_pos"), callsSymbol("MediaController#playMessageZ"))));
        s.add(method("SharedConfig", "measureDevicePerformanceClass").isStatic(true).sig("int")
                .where(string("device performance info selected_class = ")));
        s.add(method("SharedConfig", "getDevicePerformanceClass").isStatic(true).sig("int")
                .where(callsSymbol("SharedConfig#measureDevicePerformanceClass")));
        s.add(cls("org.telegram.messenger.LiteMode")
                .from(declaringStrings("autoplay_video_liteforce", "lite_mode_battery_level")));
        s.add(method("BaseController", "getUserConfig").sig("org.telegram.messenger.UserConfig"));
        s.add(method("BaseFragment", "getUserConfig").sig("org.telegram.messenger.UserConfig"));
        // BaseFragment's overridables keep their names on most builds; where R8 renames them
        // (Nekogram 12.9-12.10.1), the base declaration is pinned by shape and overrides follow it.
        String ctx = "android.content.Context", view = "android.view.View", ev = "android.view.MotionEvent";
        s.add(method("BaseFragment", "createView").sig(view, ctx).where(callCount(0)));
        s.add(method("BaseFragment", "isSwipeBackEnabled").isStatic(false).sig("boolean", ev));
        for (String fragment : new String[]{"ChatActivity", "ProfileActivity"}) {
            s.add(method(fragment, "createView").sig(view, ctx).where(overrides("BaseFragment#createView")));
            s.add(method(fragment, "isSwipeBackEnabled").isStatic(false).sig("boolean", ev)
                    .where(overrides("BaseFragment#isSwipeBackEnabled")));
        }
    }

    // ------------------------------------------------------------------ classes

    private static void classes(List<Symbol> s) {
        // Official Telegram builds rename these too; each loads strings no other class does.
        // Forkgram Classic has no welcome-message limit; the other two strings are enough there.
        s.add(cls("org.telegram.ui.ChatActivity")
                .from(declaringStrings("WelcomeMessagesLimit", "processLoadedDiscussionMessage reset history",
                        "AwaitingEncryption"),
                        declaringStrings("processLoadedDiscussionMessage reset history", "AwaitingEncryption")));
        // Plus Messenger copies the debug menu holding both strings into PlusUtils and ProfileActivity.
        // Graph Messenger names the debug menu's items by their string keys and copies the menu
        // into another screen, which has no premium grace-period check.
        s.add(cls("org.telegram.ui.SettingsActivity")
                .from(declaringStrings("disable shadows in settings", "enable debug view metrics"),
                        declaringStrings("DebugMenuEnableLogs", "app start time = ", "PREMIUM_GRACE"),
                        declaringStrings("store bundled ", "PREMIUM_GRACE"),
                        declaringStrings("account_list_collapsed", "PREMIUM_GRACE"),
                        declaringStrings("https://play.google.com/store/apps/details?id=es.rafalense.telegram.themes", "PREMIUM_GRACE"))
                .where(inherits("org.telegram.ui.ActionBar.BaseFragment")));
        s.add(cls("org.telegram.ui.DialogsActivity")
                .from(declaringStrings("addToGroupAlertString", "allowSwitchAccount"))
                .where(inherits("org.telegram.ui.ActionBar.BaseFragment")));
        s.add(cls("org.telegram.ui.MainTabsActivity")
                .from(declaringStrings("askAboutContacts2", "AccDescrUnreadCount", "hasMainTabs"))
                .where(inherits("org.telegram.ui.ActionBar.BaseFragment")));

        // Helpers: not used by call sites directly, but other fingerprints anchor on them.
        s.add(cls("org.telegram.ui.ActionBar.BaseFragment")
                .from(rootSuperclassOf("org.telegram.ui.ChatActivity")));
        // getColor(int) and getPaint(String): no other interface a fragment holds has both.
        s.add(cls("org.telegram.ui.ActionBar.Theme$ResourcesProvider")
                .from(fieldTypeOf("org.telegram.ui.ActionBar.BaseFragment", "resourceProvider"),
                        fieldTypesOf("org.telegram.ui.ActionBar.BaseFragment"))
                .where(isInterface(), hasMethod(false, "int", "int"), hasMethod(false, "android.graphics.Paint", "java.lang.String")));

        s.add(cls("androidx.collection.LongSparseArray")
                .from(fieldTypeOf("org.telegram.messenger.MessagesController", "dialogMessage"),
                        fieldTypesOf("org.telegram.messenger.MessagesController"))
                .where(implementsType("java.lang.Cloneable"), hasField(false, "long[]"),
                        hasField(false, "java.lang.Object[]")));
        s.add(cls("org.telegram.messenger.browser.Browser")
                .from(declaringStrings("com.duckduckgo.mobile.android", "vivaldi-browser")));
        // Nagram 1253+ also has a settings screen reading both keys; only Theme holds the paints.
        s.add(cls("org.telegram.ui.ActionBar.Theme")
                .from(declaringStrings("autoNightScheduleByLocation", "autoNightLastSunCheckDay"))
                .where(hasField(true, "android.text.TextPaint")));
        s.add(cls("org.telegram.ui.Stories.StoriesController")
                .from(returnTypeOf("org.telegram.messenger.MessagesController", "getStoriesController"),
                        declaringStrings("stories_stealth_mode", "last_stories_state_hidden")));
    }

    // ----------------------------------------------------------------- settings

    private static void settings(List<Symbol> s) {
        String uitem = "org.telegram.ui.Components.UItem";
        // UItem's API is a large set of static factories (asHeader, asCheck, asButton, ...);
        // nothing else a settings screen touches looks like that.
        // Nekogram 12.10.5+ folds the settings callbacks into merged lambdas; UniversalFragment,
        // which keeps its name there, still declares them.
        String universalFragment = "org.telegram.ui.Components.UniversalFragment";
        s.add(cls(uitem)
                .from(paramTypesOf("org.telegram.ui.SettingsActivity"),
                        paramTypeWhere(universalFragment, "void", null, "android.view.View"))
                .where(staticFactories(15)));
        // Built in createView as new UniversalRecyclerView(this, fillItems, onClick, onLongClick).
        s.add(method("SettingsActivity", "createView").sig("android.view.View", "android.content.Context")
                .where(overrides("BaseFragment#createView")));
        s.add(cls("org.telegram.ui.Components.UniversalRecyclerView")
                .from(instantiatedBySymbol("SettingsActivity#createView"))
                .where(hasConstructorFrom("org.telegram.ui.ActionBar.BaseFragment", 4)));
        s.add(cls("org.telegram.ui.SettingsActivity$SettingCell$Factory")
                .from(declaringMethod(uitem, "int", "int", "int", "int", "java.lang.CharSequence", "java.lang.CharSequence", "java.lang.CharSequence")));
        s.add(cls("org.telegram.ui.Components.UItem$UItemFactory")
                .from(superclassOf("org.telegram.ui.SettingsActivity$SettingCell$Factory")));
        // UItemFactory's two overrides; Cherrygram renames them. R8 drops the unused classGuid
        // int param in Telegram 13.4+.
        s.add(method("SettingsActivity$SettingCell$Factory", "createView").sig("android.view.View",
                "android.content.Context", Symbol.ANY, "int", "int", "org.telegram.ui.ActionBar.Theme$ResourcesProvider").reads(0));
        s.add(method("SettingsActivity$SettingCell$Factory", "bindView").sig("void",
                "android.view.View", uitem, "boolean", "org.telegram.ui.Components.UniversalAdapter", Symbol.ANY));
        // createView builds the cell; Forkgram 12.10.4 moves that into a sibling returning it.
        s.add(cls("org.telegram.ui.SettingsActivity$SettingCell")
                .from(instantiatedBySymbol("SettingsActivity$SettingCell$Factory#createView"),
                        returnTypesOf("org.telegram.ui.SettingsActivity$SettingCell$Factory"))
                .where(extendsType("android.widget.LinearLayout"), hasField(false, "android.widget.ImageView")));
        s.add(cls("org.telegram.ui.Components.UniversalAdapter")
                .from(paramTypeWhere("org.telegram.ui.SettingsActivity", "void", "java.util.ArrayList", null),
                        paramTypesOf("org.telegram.ui.SettingsActivity$SettingCell$Factory"),
                        paramTypeWhere(universalFragment, "void", "java.util.ArrayList", null))
                .where(hasMethod(false, uitem, "int"),
                        isNot(inherits("android.view.ViewGroup"))));

        // Telegram 12.10.5 has both static, taking the fragment first and without the parameters
        // they never read: fillItems(activity, list) and onClick(activity, item). The hooks find
        // the list and the item by type.
        s.add(method("SettingsActivity", "fillItems")
                .sig("void", "java.util.ArrayList", "org.telegram.ui.Components.UniversalAdapter").reads(0)
                .staticized().where(calls(uitem, uitem, "int")));
        // Forkgram keeps an instance onClick behind a static forwarder; hook the one doing the work.
        s.add(method("SettingsActivity", "onClick")
                .sig("void", uitem, "android.view.View", "int", "float", "float").reads(0).staticized()
                .where(not(callsSibling("void", uitem, "android.view.View", "int", "float", "float"))));
        s.add(method("SettingsActivity$SettingCell", "set")
                .sig("void", "int", "int", "int", "java.lang.CharSequence", "java.lang.CharSequence", "java.lang.CharSequence"));
        // Factory.of assigns item.id, iconResId, text, subtext, textValue in that order.
        String of7 = "SettingsActivity$SettingCell$Factory#ofIIIICCC";
        s.add(field("UItem", "id").type("int").writtenBy(of7, 0));
        s.add(field("UItem", "text").type("java.lang.CharSequence").writtenBy(of7, 0));
        s.add(field("UItem", "subtext").type("java.lang.CharSequence").writtenBy(of7, 1));
        s.add(field("SettingsActivity$SettingCell", "iconView")
                .type("android.widget.ImageView").onlyOneOfType());
        s.add(method("SettingsActivity$SettingCell$Factory", "ofIIIIC").named("of").isStatic(true)
                .sig(uitem, "int", "int", "int", "int", "java.lang.CharSequence"));
        s.add(method("SettingsActivity$SettingCell$Factory", "ofIIIICC").named("of").isStatic(true)
                .sig(uitem, "int", "int", "int", "int", "java.lang.CharSequence", "java.lang.CharSequence"));
        s.add(method("SettingsActivity$SettingCell$Factory", "ofIIIICCC").named("of").isStatic(true)
                .sig(uitem, "int", "int", "int", "int", "java.lang.CharSequence", "java.lang.CharSequence", "java.lang.CharSequence"));
    }

    // ---------------------------------------------------------------- action bar

    private static void actionBar(List<Symbol> s) {
        String ami = "org.telegram.ui.ActionBar.ActionBarMenuItem";
        String sub = "org.telegram.ui.ActionBar.ActionBarMenuSubItem";
        String item = "org.telegram.ui.ActionBar.ActionBarMenuItem$Item";
        String rp = "org.telegram.ui.ActionBar.Theme$ResourcesProvider";
        String drawable = "android.graphics.drawable.Drawable";

        s.add(cls("org.telegram.ui.ActionBar.ActionBar")
                .from(fieldTypeOf("org.telegram.ui.ActionBar.BaseFragment", "actionBar"),
                        fieldTypesOf("org.telegram.ui.ActionBar.BaseFragment"))
                .where(extendsType("android.widget.FrameLayout"),
                        hasField(false, "org.telegram.ui.ActionBar.BaseFragment")));
        // A tiny listener class every fragment subclasses: onItemClick(int) and canOpenMenu().
        s.add(cls("org.telegram.ui.ActionBar.ActionBar$ActionBarMenuOnItemClick")
                .from(fieldTypesOf("org.telegram.ui.ActionBar.ActionBar"))
                .where(extendsType("java.lang.Object"), hasMethod(false, "void", "int"),
                        hasMethod(false, "boolean"), methodCountAtMost(4)));
        s.add(method("ActionBar", "setActionBarMenuOnItemClick")
                .sig("void", "org.telegram.ui.ActionBar.ActionBar$ActionBarMenuOnItemClick"));
        s.add(cls("org.telegram.ui.ActionBar.ActionBarMenu")
                .from(returnTypesOf("org.telegram.ui.ActionBar.ActionBar"))
                .where(extendsType("android.widget.LinearLayout")));
        s.add(method("ActionBar", "createMenu").sig("org.telegram.ui.ActionBar.ActionBarMenu")
                .where(callsNamed("android.view.ViewGroup", "addView")));
        s.add(method("ActionBarMenu", "getItem")
                .sig("org.telegram.ui.ActionBar.ActionBarMenuItem", "int"));
        s.add(method("ActionBarMenu", "addItemID").named("addItem")
                .sig("org.telegram.ui.ActionBar.ActionBarMenuItem", "int", drawable).anyOrder());
        s.add(method("DialogsActivity", "updateProxyButton").sig("void", "boolean", "boolean")
                .where(string("proxy_enabled")));
        s.add(method("DialogsActivity", "checkUi_itemDownloadsVisibility").sig("void")
                .where(calledBy("DialogsActivity#updateProxyButton")));
        s.add(field("DialogsActivity", "downloadsItemVisible").type("boolean")
                .writtenBy("DialogsActivity#updateProxyButton", 0));
        s.add(field("DialogsActivity", "downloadsItem")
                .type("org.telegram.ui.ActionBar.ActionBarMenuItem")
                .readBy("DialogsActivity#checkUi_itemDownloadsVisibility", 0));
        s.add(field("DialogsActivity", "proxyDrawable").type(drawable).narrowed()
                .readBy("DialogsActivity#updateProxyButton", 0));

        // The menu button tells accessibility it is an ImageButton (icon) or a Button (text).
        // Its old helper overloads (addSubItem(int, CharSequence), ...) are gone in newer builds.
        s.add(cls(ami)
                .from(declaringStrings("android.widget.ImageButton", "android.widget.Button"))
                .where(inherits("android.widget.FrameLayout"), loadsString("android.widget.ImageButton"),
                        loadsString("android.widget.Button")));
        s.add(cls(sub)
                .from(returnTypeWhere(ami, "int", "int", "java.lang.CharSequence"),
                        returnTypeWhere(ami, "int", "int", "java.lang.String"))
                .where(extendsType("android.widget.FrameLayout")));
        // lazilyAddSubItem(int, int, CharSequence); R8 narrows the text to String when only
        // strings are passed.
        s.add(cls(item)
                .from(returnTypeWhere(ami, "int", "int", "java.lang.CharSequence"),
                        returnTypeWhere(ami, "int", "int", "java.lang.String"))
                .where(extendsType("java.lang.Object")));

        s.add(method("ActionBarMenuItem", "addSubItemIC").named("addSubItem").sig("android.widget.TextView", "int", "java.lang.CharSequence"));
        s.add(method("ActionBarMenuItem", "addSubItemIIC").named("addSubItem").sig(sub, "int", "int", "java.lang.CharSequence")
                .narrowedStrings().where(constantTimes(0, 2))
                .orElse(method("ActionBarMenuItem", "addSubItemIIC").named("addSubItem").sig(sub, "int", "int", "java.lang.CharSequence")
                        .narrowedStrings()));
        s.add(method("ActionBarMenuItem", "addSubItemIICO").named("addSubItem").sig(sub, "int", "int", "java.lang.CharSequence", rp));
        s.add(method("ActionBarMenuItem", "addSubItemIICZ").named("addSubItem").sig(sub, "int", "int", "java.lang.CharSequence", "boolean"));
        s.add(method("ActionBarMenuItem", "addSubItemIIDCZZ").named("addSubItem")
                .sig(sub, "int", "int", drawable, "java.lang.CharSequence", "boolean", "boolean"));
        s.add(method("ActionBarMenuItem", "addSubItemIIDCZZO").named("addSubItem")
                .sig(sub, "int", "int", drawable, "java.lang.CharSequence", "boolean", "boolean", rp));
        s.add(method("ActionBarMenuItem", "addSubItemIV").named("addSubItem").sig("android.view.View", "int", "android.view.View"));
        s.add(method("ActionBarMenuItem", "addSubItemIVII").named("addSubItem").sig("void", "int", "android.view.View", "int", "int"));
        s.add(method("ActionBarMenuItem", "addSubItemVII").named("addSubItem").sig("void", "android.view.View", "int", "int"));
        s.add(method("ActionBarMenuItem", "lazilyAddSubItemIDC").named("lazilyAddSubItem").sig(item, "int", drawable, "java.lang.CharSequence"));
        s.add(method("ActionBarMenuItem", "addSubItem").sig(sub, "int", "int", "java.lang.CharSequence")
                .narrowedStrings().where(constantTimes(0, 2))
                .orElse(method("ActionBarMenuItem", "addSubItem").sig(sub, "int", "int", "java.lang.CharSequence")
                        .narrowedStrings()));
        s.add(method("ActionBarMenuItem", "lazilyAddSubItem").sig(item, "int", "int", "java.lang.CharSequence")
                .narrowedStrings());
        s.add(method("ActionBarMenuItem", "lazilyAddSubItemIIC").named("lazilyAddSubItem").sig(item, "int", "int", "java.lang.CharSequence")
                .narrowedStrings());
        s.add(method("ActionBarMenuItem", "lazilyAddSubItemIIDCZZ").named("lazilyAddSubItem")
                .sig(item, "int", "int", drawable, "java.lang.CharSequence", "boolean", "boolean"));
    }

    // -------------------------------------------------------------------- cells

    private static void cells(List<Symbol> s) {
        String rp = "org.telegram.ui.ActionBar.Theme$ResourcesProvider";
        s.add(cls("org.telegram.ui.Cells.HeaderCell")
                .from(subclassesOf("android.widget.FrameLayout"))
                .where(hasMethod(false, "void", "java.lang.CharSequence"), hasMethod(false, "void", "java.lang.CharSequence", "boolean"),
                        hasConstructor("android.content.Context", "int", "int", "int", "int", "boolean", "boolean", rp)));
        // setText(text) forwards to setText(text, false); setText2 has the same shape.
        s.add(method("HeaderCell", "setTextC").named("setText").sig("void", "java.lang.CharSequence")
                .where(callsSymbol("HeaderCell#setTextCZ")));
        s.add(method("HeaderCell", "setTextCZ").named("setText").sig("void", "java.lang.CharSequence", "boolean"));

        s.add(cls("org.telegram.ui.Cells.TextCheckCell")
                .from(subclassesOf("android.widget.FrameLayout"))
                // setTextAndCheck may be narrowed to String in some builds (iMe 13.4.7).
                // Look-alikes (TextCheckCell2, radio cells, NagramX's TextSettingsCell)
                // lack the switch or the circular reveal animation.
                .where(hasConstructor("android.content.Context"),
                        anyOf(hasMethod(false, "void", "java.lang.CharSequence", "boolean", "boolean"),
                                hasMethod(false, "void", "java.lang.String", "boolean", "boolean")),
                        hasField(false, "org.telegram.ui.Components.Switch"), loadsString("animationProgress")));
        s.add(method("TextCheckCell", "isChecked").sig("boolean"));
        s.add(method("TextCheckCell", "setChecked").sig("void", "boolean")
                .where(calls("org.telegram.ui.Components.Switch", "void", "boolean", "boolean")));
        s.add(method("TextCheckCell", "setTextAndCheck").narrowedStrings().sig("void", "java.lang.CharSequence", "boolean", "boolean"));
        // The setters start with textView.setText(...), so the first view they read is it - a
        // TextView, or Telegram's SimpleTextView (Momogram), whose valueTextView is the TextView.
        s.add(field("TextCheckCell", "textView").type("android.widget.TextView")
                .orType("org.telegram.ui.ActionBar.SimpleTextView").readBy("TextCheckCell#setTextAndCheck", 0));
        s.add(method("TextCheckCell", "setTextAndValueAndCheck").narrowedStrings()
                .sig("void", "java.lang.CharSequence", "java.lang.CharSequence", "boolean", "boolean", "boolean"));

        s.add(cls("org.telegram.ui.Cells.TextSettingsCell")
                .from(subclassesOf("android.widget.FrameLayout"))
                .where(hasConstructor("android.content.Context"), hasConstructorAnyOrder("android.content.Context", "int", rp),
                        hasMethod(false, "void", "java.lang.CharSequence", "boolean"),
                        hasMethod(false, "void", "java.lang.CharSequence", "java.lang.CharSequence", "boolean", "boolean")));
        // setValue(CharSequence, boolean) has the same shape; only setText redraws for the divider.
        s.add(method("TextSettingsCell", "setText").sig("void", "java.lang.CharSequence", "boolean")
                .where(callsAnyNamed("setWillNotDraw")));
        s.add(field("TextSettingsCell", "textView").type("android.widget.TextView").readBy("TextSettingsCell#setText", 0));
        s.add(method("TextSettingsCell", "setTextAndValueCCZ").named("setTextAndValue").sig("void", "java.lang.CharSequence", "java.lang.CharSequence", "boolean"));
        s.add(method("TextSettingsCell", "setTextAndValueCCZZ").named("setTextAndValue").sig("void", "java.lang.CharSequence", "java.lang.CharSequence", "boolean", "boolean"));

        s.add(cls("org.telegram.ui.Cells.ShadowSectionCell")
                .from(subclassesOf("android.view.View"))
                .where(hasConstructor("android.content.Context", "int", "int", rp)));
    }

    // --------------------------------------------------------------------- chat

    private static void profile(List<Symbol> s) {
        String p = "org.telegram.ui.ProfileActivity";
        String stv = "org.telegram.ui.ActionBar.SimpleTextView";

        // A View with setText(CharSequence) / setText(CharSequence, boolean) both returning
        // whether the text changed - the shape no other view has.
        s.add(cls(stv)
                .from(returnTypeWhere(p, "boolean"), subclassesOf("android.view.View"))
                .where(extendsType("android.view.View"),
                        hasMethod(false, "boolean", "java.lang.CharSequence"),
                        hasMethod(false, "boolean", "java.lang.CharSequence", "boolean"),
                        hasMethod(false, "java.lang.CharSequence")));
        s.add(method("SimpleTextView", "setText").sig("boolean", "java.lang.CharSequence"));
        s.add(method("SimpleTextView", "getText").sig("java.lang.CharSequence"));

        // onFragmentCreate: userId = arguments.getLong("user_id"); chatId = ...("chat_id").
        s.add(method("ProfileActivity", "onFragmentCreate"));
        s.add(field("ProfileActivity", "userId").type("long").writtenBy("ProfileActivity#onFragmentCreate", 0));
        s.add(field("ProfileActivity", "chatId").type("long").writtenBy("ProfileActivity#onFragmentCreate", 1));
        // Field initialisers: nameTextView = new SimpleTextView[2]; onlineTextView = new SimpleTextView[4].
        // (Bundle) only delegates to (Bundle, SharedMediaPreloader), which runs the initialisers.
        // Telegram 13.4+ uses single SimpleTextView / AnimatedClickableSmallTextView fields assigned in createView.
        s.add(method("ProfileActivity", "<init>").where(usesOpcode(0x23)));
        s.add(field("ProfileActivity", "nameTextView").type(stv + "[]").writtenBy("ProfileActivity#<init>", 0)
                .orElse(field("ProfileActivity", "nameTextView").type(stv).narrowed().writtenBy("ProfileActivity#createView", 0)));
        s.add(field("ProfileActivity", "onlineTextView").type(stv + "[]").writtenBy("ProfileActivity#<init>", 1)
                .orElse(field("ProfileActivity", "onlineTextView").type(stv).narrowed().writtenBy("ProfileActivity#createView", 1)));

        // Rebuilds the three-dot menu; the only (boolean) method offering "delete topics".
        s.add(method("ProfileActivity", "createActionBarMenu").sig("void", "boolean").where(string("DeleteTopics")));
        s.add(field("ProfileActivity", "otherItem").type("org.telegram.ui.ActionBar.ActionBarMenuItem").narrowed()
                .readBy("ProfileActivity#createActionBarMenu", 0));
        // Fills in name, status and avatar; the only (boolean) method counting bot users.
        s.add(method("ProfileActivity", "updateProfileData").sig("void", "boolean").where(string("BotUsers")));
    }

    private static void chat(List<Symbol> s) {
        String cell = "org.telegram.ui.Cells.ChatMessageCell";
        String mo = "org.telegram.messenger.MessageObject";
        s.add(cls("org.telegram.ui.Cells.ChatMessageCell$MessageAccessibilityNodeProvider")
                .from(declaringStrings("AccActionEnterSelectionMode", "AccDescrMsgNotPlayed"))
                .where(extendsType("android.view.accessibility.AccessibilityNodeProvider")));
        s.add(cls(cell)
                .from(fieldTypesOf("org.telegram.ui.Cells.ChatMessageCell$MessageAccessibilityNodeProvider"))
                .where(inherits("android.view.ViewGroup")));
        s.add(method("ChatMessageCell", "getMessageObject").sig(mo).where(callsNothing()));
        // The only (MessageObject) method that labels imported messages.
        s.add(method("ChatMessageCell", "measureTime").sig("void", mo).where(string("ImportedMessage")));
        // measureTime builds currentTimeString first, then measures it:
        // timeTextWidth = timeWidth = ceil(chat_timePaint.measureText(currentTimeString)).
        s.add(field("ChatMessageCell", "currentTimeString").type("android.text.SpannableStringBuilder")
                .orType("java.lang.CharSequence").writtenBy("ChatMessageCell#measureTime", 0));
        s.add(field("ChatMessageCell", "timeWidth").type("int").writtenBy("ChatMessageCell#measureTime", 0).atLeast(2));
        s.add(field("ChatMessageCell", "timeTextWidth").type("int").writtenBy("ChatMessageCell#measureTime", 1).atLeast(2));

        // Call sites ask for these by their plain names.
        s.add(method("ChatActivity", "fillMessageMenu")
                .sig("void", mo, "java.util.ArrayList", "java.util.ArrayList", "java.util.ArrayList")
                .orElse(method("ChatActivity", "fillMessageMenu")
                        .sig("void", mo, "java.util.ArrayList", "java.util.ArrayList", "java.util.ArrayList",
                                "java.util.ArrayList", "java.util.ArrayList", "java.util.ArrayList")
                        .orElse(method("ChatActivity", "fillMessageMenu")
                                .sig("void", mo, "java.util.ArrayList", "java.util.ArrayList", "java.util.ArrayList",
                                        "java.util.HashMap"))));
        s.add(method("ChatActivity", "scrollToMessageId").sig("void", "int", "int", "boolean", "int", "boolean", "int"));
        // processSelectedOption starts with "if (selectedObject == null ...) return".
        s.add(field("ChatActivity", "selectedObject").type(mo).readBy("ChatActivity#processSelectedOption", 0));
        // The three-dot menu is the item createView fills with lazily added entries; forks add
        // action bar items of their own, so the order they are created in says nothing.
        s.add(field("ChatActivity", "headerItem").type("org.telegram.ui.ActionBar.ActionBarMenuItem")
                .handedTo("ChatActivity#createView", "ActionBarMenuItem#lazilyAddSubItem")
                .orElse(field("ChatActivity", "headerItem").type("org.telegram.ui.ActionBar.ActionBarMenuItem")
                        .handedTo("ChatActivity#createView", "ActionBarMenuItem#lazilyAddSubItem").atLeast(2)));

        // Builds the pinned bar lazily for updatePinnedMessageView: the one void() helper it calls
        // that stores a new anonymous FrameLayout in a field (its debug-name literal is stripped).
        s.add(method("ChatActivity", "createPinnedMessageView").sig("void")
                .where(calledBy("ChatActivity#updatePinnedMessageViewZI"),
                        storesNewSubclassOf("org.telegram.ui.ChatActivity", "android.widget.FrameLayout")));
        s.add(field("ChatActivity", "pinnedMessageView").type("android.widget.FrameLayout").narrowed()
                .writtenBy("ChatActivity#createPinnedMessageView", 0));
        // The one boolean query over the selection that reads a message's noforwards flag.
        s.add(method("ChatActivity", "hasSelectedNoforwardsMessage").sig("boolean")
                .where(touchesField("org.telegram.tgnet.TLRPC$Message", "noforwards")));
        // The context-menu dispatcher: one switch over the OPTION_* constants, including ones
        // (revenue-sharing ads, speed promo, gift) no other int handler switches on - all three
        // there since Telegram 11.9.
        s.add(method("ChatActivity", "processSelectedOption").sig("void", "int")
                .where(switchKey(33), switchKey(103), switchKey(108)));
        s.add(method("ChatActivity", "scrollToMessageIdIIZIZI").named("scrollToMessageId")
                .sig("void", "int", "int", "boolean", "int", "boolean", "int"));
        s.add(method("ChatActivity", "scrollToMessageIdIIZIZIIR").named("scrollToMessageId")
                .sig("void", "int", "int", "boolean", "int", "boolean", "int", "java.lang.Integer", "java.lang.Runnable"));
        s.add(method("ChatActivity", "scrollToMessageIdIIZIZIIABR").named("scrollToMessageId")
                .sig("void", "int", "int", "boolean", "int", "boolean", "int", "java.lang.Integer", "byte[]", "java.lang.Runnable"));
        // Each is pinned by the kept MessagesController call it makes; R8 may narrow the returned
        // Runnable to the lambda class, which the call site's before-hook does not care about.
        s.add(method("ChatActivity", "sendSecretMediaDelete").sig("java.lang.Runnable", mo).narrowedReturn().staticized()
                .where(callsSymbol("MessagesController#createDeleteShowOnceTask")));
        s.add(method("ChatActivity", "sendSecretMessageRead").sig("java.lang.Runnable", mo, "boolean").narrowedReturn()
                .where(callsSymbol("MessagesController#markMessageAsRead2")));
        // (boolean, int) compares the top pin against the dismissed one saved under "pin_<dialog>".
        // 12.10.3 has it as (int, boolean).
        s.add(method("ChatActivity", "updatePinnedMessageViewZI").named("updatePinnedMessageView")
                .sig("void", "boolean", "int").anyOrder()
                .where(string("pin_"), Body.any(callsSymbol("MessagesController#getNotificationsSettings"),
                        touchesFieldSymbol("MessagesController.notificationsPreferences"))));   // inlined in Nekogram 12.10.5+
        // (boolean) only forwards to it; R8 may inline it, in which case hooking (boolean, int) is enough.
        s.add(method("ChatActivity", "updatePinnedMessageViewZ").named("updatePinnedMessageView").sig("void", "boolean")
                .where(callsSymbol("ChatActivity#updatePinnedMessageViewZI"), callCount(1)));

        // ChatActivity's cell delegate. Many screens implement the delegate interface; this one
        // holds its ChatActivity, and its didPressImage flags media for the downloads list.
        // R8 may drop didPressImage's fullPreview flag, so look for both shapes. Nekogram 12.10.5
        // renames putInDownloadsStore too: there it is the tap handler that sets a flag on the message.
        Body pressesImage = any(touchesField(mo, "putInDownloadsStore"),
                Body.all(shaped("void", 3, cell, "float", "float", "boolean"), writesFieldOfType(mo, "boolean")));
        s.add(cls("org.telegram.ui.ChatActivity$ChatMessageCellDelegate")
                .from(declaringMethod("void", cell, "float", "float", "boolean"),
                        declaringMethod("void", cell, "float", "float"))
                .where(someMethod(pressesImage)));
        // The hook reads only the cell (args[0]); the real parameter list is published for it.
        s.add(method("ChatActivity$ChatMessageCellDelegate", "didPressImage")
                .sig("void", cell, "float", "float", "boolean").reads(0).where(pressesImage));
    }

    // ------------------------------------------------------------- photo viewer

    private static void photoViewer(List<Symbol> s) {
        String pv = "org.telegram.ui.PhotoViewer";
        String provider = "org.telegram.ui.PhotoViewer$PhotoViewerProvider";
        String place = "org.telegram.ui.PhotoViewer$PlaceProviderObject";
        String mo = "org.telegram.messenger.MessageObject";
        String loc = "org.telegram.tgnet.TLRPC$FileLocation";
        String imgLoc = "org.telegram.messenger.ImageLocation";
        String chat = "org.telegram.ui.ChatActivity";
        String blocks = "org.telegram.ui.PhotoViewer$PageBlocksAdapter";
        String fragment = "org.telegram.ui.ActionBar.BaseFragment";
        String rp = "org.telegram.ui.ActionBar.Theme$ResourcesProvider";

        s.add(cls(loc).from(superclassOf("org.telegram.tgnet.TLRPC$TL_fileLocationToBeDeprecated")));
        s.add(cls(imgLoc).from(declaringStrings("[richmedia] strippedKey=", " fullObject=")));
        s.add(cls(provider)
                .from(declaringMethod(null, mo, loc, "int", "boolean", "boolean"),
                        paramTypeWhere("org.telegram.ui.SecretMediaViewer", "void", mo, null,
                                "java.lang.Runnable", "java.lang.Runnable"))
                .where(isInterface()));
        s.add(cls(place).from(returnTypeWhere(provider, mo, loc, "int", "boolean", "boolean")));
        s.add(field("PhotoViewer$PlaceProviderObject", "imageReceiver")
                .type("org.telegram.messenger.ImageReceiver").onlyOneOfType());
        s.add(method("PhotoViewer$PhotoViewerProvider", "getPlaceForPhoto").sig(place, mo, loc, "int", "boolean", "boolean"));
        // Named by openPhoto(int, PageBlocksAdapter, provider) - or, once R8 has inlined that
        // overload, by the one openPhoto every overload funnels into.
        s.add(cls(blocks)
                .from(paramTypeWhere(pv, "boolean", "int", null, provider),
                        paramTypeWhere(pv, "boolean", mo, loc, imgLoc, imgLoc, "java.util.ArrayList",
                                "java.util.ArrayList", "java.util.ArrayList", "int", provider, chat,
                                "long", "long", "long", "boolean", null, "java.lang.Integer"),
                        paramTypeWhere(pv, "boolean", mo, loc, imgLoc, imgLoc, "java.util.ArrayList",
                                "java.util.ArrayList", "java.util.List", "int", provider, chat,
                                "long", "long", "long", "boolean", null, "java.lang.Integer"))
                .where(isInterface()));

        // getPipInstance and the like only return a field; getInstance creates the viewer.
        s.add(method("PhotoViewer", "getInstance").isStatic(true).sig(pv).where(refersTo(pv)));
        s.add(method("PhotoViewer", "openPhotoAIJJJO").named("openPhoto")
                .sig("boolean", "java.util.ArrayList", "int", "long", "long", "long", provider));
        s.add(method("PhotoViewer", "openPhotoAIO").named("openPhoto").sig("boolean", "java.util.ArrayList", "int", provider));
        s.add(method("PhotoViewer", "openPhotoIOO").named("openPhoto").sig("boolean", "int", blocks, provider));
        s.add(method("PhotoViewer", "openPhotoOIOJJJO").named("openPhoto")
                .sig("boolean", mo, "int", chat, "long", "long", "long", provider));
        s.add(method("PhotoViewer", "openPhotoOJJJOZ").named("openPhoto")
                .sig("boolean", mo, "long", "long", "long", provider, "boolean"));
        s.add(method("PhotoViewer", "openPhotoOO").named("openPhoto").sig("boolean", loc, provider));
        s.add(method("PhotoViewer", "openPhotoOOJJJO").named("openPhoto")
                .sig("boolean", mo, chat, "long", "long", "long", provider));
        s.add(method("PhotoViewer", "openPhotoOOO").named("openPhoto").sig("boolean", loc, imgLoc, provider));
        s.add(method("PhotoViewer", "openPhotoOOOOAAAIOOJJJZOI").named("openPhoto")
                .sig("boolean", mo, loc, imgLoc, imgLoc, "java.util.ArrayList", "java.util.ArrayList", Symbol.ANY,
                        "int", provider, chat, "long", "long", "long", "boolean", Symbol.ANY, "java.lang.Integer"));
        // Symbol.ANY: R8 merges PageBlocksAdapter's one implementation into a shared class (Nekogram 12.10.5+).
        s.add(method("PhotoViewer", "setIsAboutToSwitchToIndexIZZ").named("setIsAboutToSwitchToIndex")
                .sig("void", "int", "boolean", "boolean"));
        // A look-alike (int, boolean, boolean, boolean) exists; only this one names YouTube videos.
        // R8 reorders parameters to (boolean, boolean, boolean, int) in Telegram 13.4+.
        s.add(method("PhotoViewer", "setIsAboutToSwitchToIndexIZZZ").named("setIsAboutToSwitchToIndex")
                .sig("void", "int", "boolean", "boolean", "boolean").anyOrder().where(string("YouTube")));
        s.add(method("PhotoViewer", "setParentActivityA").named("setParentActivity").sig("void", "android.app.Activity"));
        s.add(method("PhotoViewer", "setParentActivityAO").named("setParentActivity").sig("void", "android.app.Activity", rp));
        s.add(method("PhotoViewer", "setParentActivityAOO").named("setParentActivity")
                .sig("void", "android.app.Activity", fragment, rp).anyOrder());   // (fragment, rp, Activity) in Nekogram 12.10.5+
        // Forks add their own items to the menu setParentActivity builds, but switching photos
        // still toggles the picture-in-picture item first and the gallery item second.
        s.add(field("PhotoViewer", "galleryButton").type("org.telegram.ui.ActionBar.ActionBarMenuSubItem")
                .readBy("PhotoViewer#setIsAboutToSwitchToIndexIZZZ", 1).atLeast(5)
                .orElse(field("PhotoViewer", "galleryButton").type("org.telegram.ui.ActionBar.ActionBarMenuSubItem")
                        .readBy("PhotoViewer#setIsAboutToSwitchToIndexIZZZ", 0).atLeast(5)));
        s.add(method("PhotoViewer", "setParentActivityO").named("setParentActivity").sig("void", fragment));
        s.add(method("PhotoViewer", "setParentActivityOO").named("setParentActivity").sig("void", fragment, rp));

        // The Activity's content view. Not "the only FrameLayout field": R8 narrows it to its
        // anonymous subclass, leaving the tablet-only shadowTablet as the sole plain FrameLayout.
        s.add(field("LaunchActivity", "frameLayout").type("android.widget.FrameLayout")
                .handedTo("onCreate", "setContentView"));

        // The drawer's item list (Forkgram Classic's settings entry): the one void() building Items.
        s.add(method("DrawerLayoutAdapter", "resetItems").sig("void")
                .where(callsNamed("org.telegram.ui.Adapters.DrawerLayoutAdapter$Item", "<init>"), notSynthetic()));
        // resetItems clears and refills accountNumbers first, then items.
        s.add(field("DrawerLayoutAdapter", "items").type("java.util.ArrayList").readBy("DrawerLayoutAdapter#resetItems", 1));

        s.add(method("SecretMediaViewer", "closePhoto").sig("boolean", "boolean", "boolean"));
        s.add(method("SecretMediaViewer", "openMedia")
                .sig("void", mo, provider, "java.lang.Runnable", "java.lang.Runnable"));
    }

    // ------------------------------------------------------------------ stories

    private static void stories(List<Symbol> s) {

        // allowScreenshots(): false for noforwards stories, and for pinned ones of a noforwards
        // chat - the only boolean() in the app reading both flags of a story item.
        Body screenshots = Body.all(touchesField("org.telegram.tgnet.tl.TL_stories$StoryItem", "noforwards"),
                touchesField("org.telegram.tgnet.tl.TL_stories$StoryItem", "pinned"));
        // Some forks rename the tl.* classes; a TL object's constructor id pins it anyway.
        s.add(cls("org.telegram.tgnet.tl.TL_stories$TL_storyItem").from(serializingConstant(379894076)));
        s.add(cls("org.telegram.tgnet.tl.TL_stories$StoryItem")
                .from(superclassOf("org.telegram.tgnet.tl.TL_stories$TL_storyItem")));
        s.add(cls("org.telegram.tgnet.tl.TL_stories$TL_peerStories").from(serializingConstant(-1707742823)));
        s.add(cls("org.telegram.tgnet.tl.TL_stories$PeerStories")
                .from(superclassOf("org.telegram.tgnet.tl.TL_stories$TL_peerStories")));
        s.add(cls("org.telegram.ui.Stories.PeerStoriesView$StoryItemHolder")
                .from(declaringMethodWhere(screenshots, "boolean")));
        s.add(method("PeerStoriesView$StoryItemHolder", "allowScreenshots").sig("boolean").where(screenshots));
        String peerStories = "org.telegram.tgnet.tl.TL_stories$PeerStories";
        s.add(method("StoriesController", "hasStoriesJ").named("hasStories").sig("boolean", "long")
                .where(callsSibling(peerStories, "long"), callsSibling("boolean", "long"),
                        callsNamed("java.util.ArrayList", "isEmpty")));
        // hasStories(): "stories in the dialog list, or the user's own". R8 may inline it away
        // entirely, and a lookalike (hasOnlySelfStories) also checks the list, so the fingerprint
        // excludes anything that inspects individual peers.
        s.add(method("StoriesController", "hasStories").sig("boolean")
                .where(callsSibling("boolean"), callsNamed("java.util.ArrayList", "size"),
                        not(touchesField(peerStories, "peer"))));
    }

    // --------------------------------------------------------------------- misc

    private static void misc(List<Symbol> s) {
        String browser = "org.telegram.messenger.browser.Browser";
        String progress = "org.telegram.messenger.browser.Browser$Progress";
        String ctx = "android.content.Context";
        String uri = "android.net.Uri";

        s.add(method("LongSparseArray", "getJ").named("get").sig("java.lang.Object", "long"));
        s.add(method("LongSparseArray", "getJO").named("get").sig("java.lang.Object", "long", "java.lang.Object"));

        s.add(cls(progress).from(paramTypeWhere(browser, "void", ctx, uri, "boolean", "boolean", "boolean",
                null, "java.lang.String", "boolean", "boolean", "boolean"),
                paramTypeWhere(browser, "void", ctx, uri, "boolean", "boolean", "boolean",
                        null, "java.lang.String", "boolean", "boolean", "boolean", "boolean")));
        // openUrlInSystemBrowser has the same signature, but it goes straight to the ten-parameter
        // (or 11-parameter in Telegram 13.4+) overload with allowCustom false. openUrl(Context, String)
        // goes through openUrl(Context, Uri, true) - or, where R8 inlines every step (Nekogram 12.10.5+),
        // calls the ten-parameter one with allowCustom and tryTelegraph both true: two loads of 1 where the other has one.
        s.add(method("Browser", "openUrlCS").named("openUrl").isStatic(true).sig("void", ctx, "java.lang.String")
                .where(callsNamed("android.net.Uri", "parse"),
                        Body.any(Body.all(
                        not(callsSibling("void", ctx, uri, "boolean", "boolean", "boolean", progress,
                                "java.lang.String", "boolean", "boolean", "boolean")),
                        not(callsSibling("void", ctx, uri, "boolean", "boolean", "boolean", progress,
                                "java.lang.String", "boolean", "boolean", "boolean", "boolean"))),
                        constantTimes(1, 2))));
        s.add(method("Browser", "openUrlCSZ").named("openUrl").isStatic(true).sig("void", ctx, "java.lang.String", "boolean"));
        s.add(method("Browser", "openUrlCSZZ").named("openUrl").isStatic(true)
                .sig("void", ctx, "java.lang.String", "boolean", "boolean"));
        s.add(method("Browser", "openUrlCU").named("openUrl").isStatic(true).sig("void", ctx, uri));
        s.add(method("Browser", "openUrlCUZ").named("openUrl").isStatic(true).sig("void", ctx, uri, "boolean"));
        s.add(method("Browser", "openUrlCUZZ").named("openUrl").isStatic(true).sig("void", ctx, uri, "boolean", "boolean"));
        s.add(method("Browser", "openUrlCUZZO").named("openUrl").isStatic(true)
                .sig("void", ctx, uri, "boolean", "boolean", progress));
        s.add(method("Browser", "openUrlCUZZZOSZZZ").named("openUrl").isStatic(true)
                .sig("void", ctx, uri, "boolean", "boolean", "boolean", progress, "java.lang.String", "boolean", "boolean", "boolean"));

        // "return currentTheme.isDark()": one call, returned as is. isCurrentThemeDay is the same
        // call negated (xor-int/lit8 ..., 1), or two calls where getActiveTheme() is not inlined.
        s.add(method("Theme", "isCurrentThemeDark").isStatic(true).sig("boolean")
                .where(callCount(1), not(usesOpcode(0xdf)), not(callsSibling("boolean"))));
        // measureTime also touches chat_unlockExtendedMediaTextPaint, but reads chat_timePaint first.
        // Graph Messenger types its chat paints with a TextPaint subclass of its own.
        s.add(field("Theme", "chat_timePaint").isStatic(true).type("android.text.TextPaint").narrowed()
                .readBy("ChatMessageCell#measureTime", 0));
        s.add(cls("org.telegram.ui.ChatPullingDownDrawable")
                .from(fieldTypesOf("org.telegram.ui.ChatActivity"),
                        declaringMethod("org.telegram.tgnet.TLRPC$Dialog", "long", "int", "int", "boolean", "int[]"))
                .where(hasMethod(true, "org.telegram.tgnet.TLRPC$Dialog", "long", "int", "int", "boolean", "int[]")));
        s.add(method("ChatPullingDownDrawable", "getNextUnreadDialog").isStatic(true)
                .sig("org.telegram.tgnet.TLRPC$Dialog", "long", "int", "int", "boolean", "int[]"));
        s.add(cls("org.telegram.ui.Components.ReactionsContainerLayout")
                .from(declaringStrings("transitionProgress"))
                .where(extendsType("android.widget.FrameLayout"),
                        hasMethod(false, "void", "org.telegram.messenger.MessageObject", "org.telegram.tgnet.TLRPC$ChatFull", "boolean")));
        s.add(method("ReactionsContainerLayout", "setMessage")
                .sig("void", "org.telegram.messenger.MessageObject", "org.telegram.tgnet.TLRPC$ChatFull", "boolean"));
        s.add(cls("org.telegram.ui.ActionBar.Theme$MessageDrawable")
                .from(fieldTypesOf("org.telegram.ui.ActionBar.Theme"))
                .where(extendsType("android.graphics.drawable.Drawable"),
                        hasMethod(false, "void", "android.graphics.Canvas", "android.graphics.Paint")));
        s.add(cls("org.telegram.ui.Components.blur3.source.BlurredBackgroundSourceRenderNode")
                .from(declaringMethod("void", "float"))
                .where(extendsType("java.lang.Object"),
                        hasField(false, "android.graphics.RenderNode"),
                        hasField(false, "android.graphics.RecordingCanvas"),
                        someMethod(callsNamed("android.graphics.RenderEffect", "createBlurEffect"))));
        s.add(method("BlurredBackgroundSourceRenderNode", "setBlurRadius").sig("void", "float")
                .where(callsNamed("android.graphics.RenderEffect", "createBlurEffect")));
    }
}
