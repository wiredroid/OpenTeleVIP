package com.my.televip.features;

import android.content.SharedPreferences;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.diagnostics.HookHealth;
import com.my.televip.diagnostics.OptionalSymbols;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.virtuals.messenger.MessagesController;
import com.my.televip.virtuals.tgnet.TLConstructor;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Blocks Telegram's ads where they come from: the requests that fetch them.
 *
 * <ul>
 *   <li>{@code messages.getSponsoredMessages}: sponsored posts in channels and bot chats, and the
 *       ads the video player shows.</li>
 *   <li>{@code contacts.getSponsoredPeers}: the "Ad" results in chat search.</li>
 *   <li>{@code help.getPromoData}: the proxy sponsor / PSA channel pinned to the top of the chat
 *       list.</li>
 * </ul>
 *
 * <p>Dropped requests never reach the server, so no ad is downloaded and the client has nothing
 * to show. The promo channel needs more: one fetched before the module was enabled is saved and
 * comes back on every start, so the periodic promo check is replaced by removing it.</p>
 *
 * <p>Each barrier stands on its own, so an ad that gets past one is stopped by the next: an ad
 * request that is sent anyway (a client that sends it some other way, or a hook the client's
 * code outruns) gets the server's "no ads" answer in place of the real one, and a chat asking for
 * its sponsored posts is told there are none, whatever was fetched or cached.</p>
 */
public class AdBlock {

    private static final String[] AD_REQUESTS = {
            ClassNames.TL_MESSAGES_GET_SPONSORED_MESSAGES,
            ClassNames.TL_CONTACTS_GET_SPONSORED_PEERS,
            ClassNames.TL_HELP_GET_PROMO_DATA,
    };
    private static final int[] AD_CONSTRUCTORS = {
            TLConstructor.MESSAGES_GET_SPONSORED_MESSAGES,
            TLConstructor.CONTACTS_GET_SPONSORED_PEERS,
            TLConstructor.HELP_GET_PROMO_DATA,
    };

    /** Where checkPromoInfoInternal saves the promo channel, which the client restores on start. */
    private static final String[] PROMO_KEYS = {
            "proxy_dialog", "proxyDialogAddress", "nextPromoInfoCheckTime",
            "promo_dialog_type", "promo_psa_message", "promo_psa_type",
    };

    public static boolean isEnable = false;

    private static volatile Set<Class<?>> adRequests = Collections.emptySet();
    private static volatile Method removePromoDialog;
    private static volatile boolean promoRemovalFailed;

    public static final String PREF_USE_BUILTIN = "AdFilterBuiltin";
    public static final String PREF_CUSTOM_RULES = "AdFilterCustomRules";
    public static final String PREF_MESSAGE_BLOCKS = "AdFilterMessageBlocks";
    public static final String PREF_USE_REMOTE = "AdFilterRemoteEnabled";

    private static final AdFilterEngine FILTER_ENGINE = new AdFilterEngine();
    private static volatile boolean rulesLoaded = false;
    private static volatile Set<String> blockedMessageKeys = Collections.emptySet();

    /**
     * Extracts a stable identity key ({@code msg:<u|c|h>:<peerId>:<msgId>}) from raw components.
     * Returns {@code null} when {@code msgId == 0} or no peer ID is present.
     */
    public static String formatMessageKey(int msgId, long userId, long chatId, long channelId) {
        if (msgId == 0) return null;
        if (userId != 0) return "msg:u:" + userId + ":" + msgId;
        if (chatId != 0) return "msg:c:" + chatId + ":" + msgId;
        if (channelId != 0) return "msg:h:" + channelId + ":" + msgId;
        return null;
    }

    /** Stable identity key for "block this message" rules: peer (user/chat/channel) + message id. */
    public static String messageKey(com.my.televip.virtuals.tgnet.TLRPC.Message msg) {
        if (msg == null || msg.message == null) return null;
        try {
            int id = msg.getID();
            if (id == 0) return null;
            com.my.televip.virtuals.tgnet.TLRPC.Peer peer = msg.getPeer_id();
            if (peer == null || peer.isEmpty()) return null;
            return formatMessageKey(id, peer.getUser_id(), peer.getChat_id(), peer.getChannel_id());
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static AdFilterEngine engine() {
        if (!rulesLoaded) reloadRules();
        return FILTER_ENGINE;
    }

    public static void reloadRules() {
        rulesLoaded = true;
        java.util.List<String> combined = new java.util.ArrayList<>();
        try {
            if (com.my.televip.Configs.ConfigPreferences.getBoolean(PREF_USE_BUILTIN, true)) {
                String builtinText = com.my.televip.utils.ModuleResources.readText("adblock/builtin_rules.txt");
                if (builtinText != null && !builtinText.isEmpty()) {
                    combined.addAll(AdFilterEngine.parseLines(builtinText));
                }
            }
            String custom = com.my.televip.Configs.ConfigPreferences.getString(PREF_CUSTOM_RULES);
            if (custom != null && !custom.isEmpty()) {
                combined.addAll(AdFilterEngine.parseLines(custom));
            }
            // Rules created by long-pressing a message (kept apart from the custom ad list).
            // "msg:<peer>:<id>" entries hide one exact message identity; other lines are keywords.
            Set<String> keys = new HashSet<>();
            String messageBlocks = com.my.televip.Configs.ConfigPreferences.getString(PREF_MESSAGE_BLOCKS);
            if (messageBlocks != null && !messageBlocks.isEmpty()) {
                for (String line : AdFilterEngine.parseLines(messageBlocks)) {
                    if (line.startsWith("msg:")) keys.add(line);
                    else combined.add(line);
                }
            }
            blockedMessageKeys = keys;
            if (com.my.televip.Configs.ConfigPreferences.getBoolean(PREF_USE_REMOTE, false)) {
                String remote = com.my.televip.Configs.ConfigPreferences.getString(AdListUpdater.PREF_REMOTE_CACHE);
                if (remote != null && !remote.isEmpty()) {
                    combined.addAll(AdFilterEngine.parseLines(remote));
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
        FILTER_ENGINE.clearBlockedGroups();
        FILTER_ENGINE.setRules(combined);
        refreshOpenChats();
    }

    /** Notifies active Telegram chats to re-measure/redraw immediately when rules or toggle change. */
    public static void refreshOpenChats() {
        try {
            AndroidUtilities.runOnUIThread(() -> {
                // 1. Direct view-tree refresh works on every client (obfuscated or not).
                try {
                    android.content.Context ctx = com.my.televip.settings.controller.SettingsController.currentContext();
                    Class<?> cellCls = ClassLoad.getClass(ClassNames.CHAT_MESSAGE_CELL);
                    if (ctx instanceof android.app.Activity && cellCls != null) {
                        android.view.Window w = ((android.app.Activity) ctx).getWindow();
                        if (w != null && w.getDecorView() != null) {
                            String mtName = AutomationResolver.resolve("ChatMessageCell", "measureTime", AutomationResolver.ResolverType.Method);
                            refreshCellTree(w.getDecorView(), cellCls, mtName);
                        }
                    }
                } catch (Throwable ignored) {
                }
                // 2. Best-effort NotificationCenter ping for clients that keep updateInterfaces.
                try {
                    Class<?> ncCls = ClassLoad.getClass(ClassNames.NOTIFICATION_CENTER);
                    if (ncCls == null) return;
                    String getInstName = AutomationResolver.resolve("NotificationCenter", "getInstance", AutomationResolver.ResolverType.Method);
                    Method getInst = XReflect.findMethodExactIfExists(ncCls, getInstName, int.class);
                    String postName = AutomationResolver.resolve("NotificationCenter", "postNotificationName", AutomationResolver.ResolverType.Method);
                    Method post = XReflect.findMethodExactIfExists(ncCls, postName, int.class, Object[].class);
                    boolean swapped = false;
                    if (post == null) {
                        post = XReflect.findMethodExactIfExists(ncCls, postName, Object[].class, int.class);
                        swapped = post != null;
                    }
                    java.lang.reflect.Field uiField = XReflect.findFieldIfExists(ncCls, "updateInterfaces");
                    if (getInst == null || post == null || uiField == null) return;
                    int eventId = uiField.getInt(null);
                    for (int acc = 0; acc < 4; acc++) {
                        Object nc = getInst.invoke(null, acc);
                        if (nc != null) {
                            if (swapped) post.invoke(nc, new Object[]{0}, eventId);
                            else post.invoke(nc, eventId, new Object[]{0});
                        }
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void refreshCellTree(android.view.View view, Class<?> cellCls, String measureTimeName) {
        if (view == null) return;
        if (cellCls.isInstance(view)) {
            try {
                com.my.televip.virtuals.ui.Cells.ChatMessageCell cell =
                        new com.my.televip.virtuals.ui.Cells.ChatMessageCell(view);
                com.my.televip.virtuals.messenger.MessageObject mo = cell.getMessageObject();
                if (mo != null && mo.getMessageObject() != null && measureTimeName != null) {
                    Method mt = XReflect.findMethodExactIfExists(view.getClass(), measureTimeName, mo.getMessageObject().getClass());
                    if (mt == null) {
                        Class<?> moCls = ClassLoad.getClass(ClassNames.MESSAGE_OBJECT);
                        if (moCls != null) mt = XReflect.findMethodExactIfExists(view.getClass(), measureTimeName, moCls);
                    }
                    if (mt != null) {
                        mt.setAccessible(true);
                        mt.invoke(view, mo.getMessageObject());
                    }
                }
            } catch (Throwable ignored) {
            }
            view.requestLayout();
            view.invalidate();
            return;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                refreshCellTree(vg.getChildAt(i), cellCls, measureTimeName);
            }
        }
    }

    public static boolean isMessageBlocked(Object messageOwner) {
        if (!enabled() || messageOwner == null) return false;
        try {
            AdFilterEngine eng = engine();
            if (eng.ruleCount() == 0 && blockedMessageKeys.isEmpty()) return false;

            com.my.televip.virtuals.tgnet.TLRPC.Message wrapped =
                    new com.my.televip.virtuals.tgnet.TLRPC.Message(messageOwner);

            if (!blockedMessageKeys.isEmpty()) {
                String key = messageKey(wrapped);
                if (key != null && blockedMessageKeys.contains(key)) return true;
            }

            // Outgoing messages are not filtered, except in Saved Messages (self chat): forwarded
            // copies there are outgoing and must be blockable / restorable like any other message.
            try {
                if ((wrapped.getFlags() & 2) != 0 && !isSavedMessages(messageOwner)) return false;
            } catch (Throwable ignored) {
            }
            if (eng.ruleCount() == 0) return false;

            long groupedId = 0;
            try {
                java.lang.reflect.Field gf = messageOwner.getClass().getField("grouped_id");
                groupedId = gf.getLong(messageOwner);
            } catch (Throwable ignored) {
            }
            if (eng.isGroupBlocked(groupedId)) return true;

            MessageContent content = extractMessageContent(messageOwner);
            boolean hit = eng.matches(content.text, content.urls, content.handles);
            if (hit && groupedId != 0) eng.markGroupBlocked(groupedId);
            return hit;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** The text, URLs and usernames a message can be matched on. */
    public static final class MessageContent {
        public final String text;
        public final java.util.List<String> urls;
        public final java.util.List<String> handles;

        MessageContent(String text, java.util.List<String> urls, java.util.List<String> handles) {
            this.text = text;
            this.urls = urls;
            this.handles = handles;
        }

        public boolean hasMatchableContent() {
            if (text != null && !text.trim().isEmpty()) return true;
            return !urls.isEmpty() || !handles.isEmpty();
        }
    }

    /** Collects everything {@link AdFilterEngine#matches} looks at for one TLRPC.Message. */
    public static MessageContent extractMessageContent(Object messageOwner) {
        String text = null;
        try {
            text = new com.my.televip.virtuals.tgnet.TLRPC.Message(messageOwner).getMessage();
        } catch (Throwable ignored) {
        }

        java.util.List<String> urls = new java.util.ArrayList<>();
        java.util.List<String> handles = new java.util.ArrayList<>();
        // Extract @handles from message text
        if (text != null) {
            java.util.regex.Matcher hm = java.util.regex.Pattern.compile("@([A-Za-z0-9_]{4,32})").matcher(text);
            while (hm.find()) handles.add(hm.group(1));
        }
        // Extract URLs from message entities
        try {
            Object entsObj = messageOwner.getClass().getField("entities").get(messageOwner);
            if (entsObj instanceof java.util.List) {
                for (Object ent : (java.util.List<?>) entsObj) {
                    if (ent == null) continue;
                    try {
                        Object u = ent.getClass().getField("url").get(ent);
                        if (u instanceof String && !((String) u).isEmpty()) urls.add((String) u);
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        // Extract URL from media webpage preview
        try {
            Object media = messageOwner.getClass().getField("media").get(messageOwner);
            if (media != null) {
                Object wp = media.getClass().getField("webpage").get(media);
                if (wp != null) {
                    try {
                        Object u = wp.getClass().getField("url").get(wp);
                        if (u instanceof String && !((String) u).isEmpty()) urls.add((String) u);
                    } catch (Throwable ignored) {
                    }
                    try {
                        Object du = wp.getClass().getField("display_url").get(wp);
                        if (du instanceof String && !((String) du).isEmpty()) urls.add((String) du);
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        // Extract forward source name as handle candidate
        try {
            Object fwd = messageOwner.getClass().getField("fwd_from").get(messageOwner);
            if (fwd != null) {
                Object fn = fwd.getClass().getField("from_name").get(fwd);
                if (fn instanceof String && !((String) fn).isEmpty()) handles.add((String) fn);
            }
        } catch (Throwable ignored) {
        }
        // Extract inline keyboard button URLs if present
        try {
            java.lang.reflect.Field rm = messageOwner.getClass().getField("reply_markup");
            Object markup = rm.get(messageOwner);
            if (markup != null) {
                java.lang.reflect.Field rowsF = markup.getClass().getField("rows");
                Object rowsObj = rowsF.get(markup);
                if (rowsObj instanceof java.util.List) {
                    for (Object row : (java.util.List<?>) rowsObj) {
                        if (row == null) continue;
                        java.lang.reflect.Field btnsF = row.getClass().getField("buttons");
                        Object btnsObj = btnsF.get(row);
                        if (btnsObj instanceof java.util.List) {
                            for (Object btn : (java.util.List<?>) btnsObj) {
                                if (btn == null) continue;
                                try {
                                    java.lang.reflect.Field urlF = btn.getClass().getField("url");
                                    Object u = urlF.get(btn);
                                    if (u instanceof String && !((String) u).isEmpty()) urls.add((String) u);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return new MessageContent(text, urls, handles);
    }

    /** True when the message lives in Saved Messages (peer is the signed-in user). */
    private static boolean isSavedMessages(Object messageOwner) {
        try {
            com.my.televip.virtuals.tgnet.TLRPC.Message wrapped =
                    new com.my.televip.virtuals.tgnet.TLRPC.Message(messageOwner);
            com.my.televip.virtuals.tgnet.TLRPC.Peer peer = wrapped.getPeer_id();
            if (peer == null || peer.isEmpty()) return false;
            long peerUser = peer.getUser_id();
            if (peerUser == 0) return false;
            long self = selfUserId();
            return self != 0 && peerUser == self;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static long selfUserId() {
        return selfUserId(com.my.televip.virtuals.messenger.UserConfig.getSelectedAccount());
    }

    /** Returns the client user ID for {@code account} without caching across account switches. */
    public static long selfUserId(int account) {
        try {
            Class<?> uc = ClassLoad.getClass(ClassNames.USER_CONFIG);
            if (uc == null) return 0;
            Object[] instances = null;
            for (java.lang.reflect.Field f : uc.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getType().isArray()
                        && f.getType().getComponentType() == uc) {
                    f.setAccessible(true);
                    instances = (Object[]) f.get(null);
                    break;
                }
            }
            if (instances == null) return 0;
            if (account < 0 || account >= instances.length || instances[account] == null) return 0;
            return new com.my.televip.virtuals.messenger.UserConfig(instances[account]).getClientUserId();
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void init() {
        reloadRules();
        if (isEnable) return;
        isEnable = true;
        try {
            blockAdRequests();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            emptyAdAnswers();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            hideChatAds();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            removePromoChannel();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            if (com.my.televip.Configs.ConfigPreferences.getBoolean(PREF_USE_REMOTE, false)) {
                AdListUpdater.refreshAsync(false, null);
            }
        } catch (Throwable ignored) {
        }
        try {
            hideBlockedMessageCells();
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static boolean isBlockedCell(Object cellObj) {
        try {
            com.my.televip.virtuals.ui.Cells.ChatMessageCell cell =
                    new com.my.televip.virtuals.ui.Cells.ChatMessageCell(cellObj);
            com.my.televip.virtuals.messenger.MessageObject mo = cell.getMessageObject();
            return mo != null && mo.getMessageObject() != null && mo.getMessageOwner() != null
                    && isMessageBlocked(mo.getMessageOwner().message);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Collapses blocked ad cells to 0x0 and skips drawing so no gaps or stray buttons remain. */
    private static void hideBlockedMessageCells() {
        Class<?> cellClass = ClassLoad.getClass(ClassNames.CHAT_MESSAGE_CELL);
        if (cellClass == null) return;
        Method onMeasure = XReflect.findMethodExactIfExists(cellClass, "onMeasure", int.class, int.class);
        if (onMeasure != null) {
            HMethod.hookMethod(onMeasure, new AbstractMethodHook() {
                @Override
                protected void afterMethod(MethodHookParam param) {
                    if (!enabled() || !isBlockedCell(param.thisObject)) return;
                    try {
                        Method setDim = XReflect.findMethodExactIfExists(android.view.View.class,
                                "setMeasuredDimension", int.class, int.class);
                        if (setDim != null) {
                            setDim.setAccessible(true);
                            setDim.invoke(param.thisObject, 0, 0);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
        Method onDraw = XReflect.findMethodExactIfExists(cellClass, "onDraw", android.graphics.Canvas.class);
        if (onDraw != null) {
            HMethod.hookMethod(onDraw, new AbstractMethodHook() {
                @Override
                protected void beforeMethod(MethodHookParam param) {
                    if (enabled() && isBlockedCell(param.thisObject)) param.setResult(null);
                }
            });
        }

        // ChatActivity's list draws each cell's sender avatar itself in drawChild (outside onDraw),
        // so returning null here removes the leftover avatar of a blocked message.
        try {
            Method getAvatar = XReflect.findMethodExactIfExists(cellClass, "getAvatarImage");
            if (getAvatar != null) {
                HMethod.hookMethod(getAvatar, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (enabled() && isBlockedCell(param.thisObject)) param.setResult(null);
                    }
                });
                Logger.l("AdBlock: avatar hide hook installed");
            }
        } catch (Throwable t) {
            Logger.l("AdBlock: avatar hide hook failed: " + t);
        }

        // Hide pinned-ad bar in ChatActivity when the current pinned message matches ad rules.
        try {
            Class<?> chatCls = ClassLoad.getClass(ClassNames.CHAT_ACTIVITY);
            if (chatCls != null) {
                String updatePinnedName = AutomationResolver.resolve("ChatActivity", "updatePinnedMessageView", AutomationResolver.ResolverType.Method);
                for (Method m : chatCls.getDeclaredMethods()) {
                    if (!updatePinnedName.equals(m.getName())) continue;
                    Class<?>[] p = m.getParameterTypes();
                    if (!((p.length == 1 && p[0] == boolean.class)
                            || (p.length == 2 && p[0] == boolean.class && p[1] == int.class))) continue;
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (!enabled()) return;
                            try {
                                Object chatObj = param.thisObject;
                                if (chatObj == null) return;
                                java.lang.reflect.Field pidF = XReflect.findFieldIfExists(chatCls, "currentPinnedMessageId");
                                if (pidF == null) return;
                                int pinnedId = pidF.getInt(chatObj);
                                if (pinnedId == 0) return;

                                Object moObj = lookupPinnedMessage(chatCls, chatObj, pinnedId);
                                if (moObj == null) return;
                                com.my.televip.virtuals.messenger.MessageObject mo =
                                        new com.my.televip.virtuals.messenger.MessageObject(moObj);
                                if (mo.getMessageOwner() != null && isMessageBlocked(mo.getMessageOwner().message)) {
                                    android.view.View pinnedView = new com.my.televip.virtuals.ui.ChatActivity(chatObj).getPinnedMessageView();
                                    if (pinnedView != null && pinnedView.getVisibility() != android.view.View.GONE) {
                                        pinnedView.setVisibility(android.view.View.GONE);
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object lookupPinnedMessage(Class<?> chatCls, Object chatObj, int pinnedId) {
        try {
            java.lang.reflect.Field pmF = XReflect.findFieldIfExists(chatCls, "pinnedMessageObjects");
            if (pmF != null) {
                Object map = pmF.get(chatObj);
                if (map instanceof android.util.SparseArray) {
                    Object mo = ((android.util.SparseArray<?>) map).get(pinnedId);
                    if (mo != null) return mo;
                } else if (map != null) {
                    Method get = XReflect.findMethodExactIfExists(map.getClass(), "get", int.class);
                    if (get != null) {
                        Object mo = get.invoke(map, pinnedId);
                        if (mo != null) return mo;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field mdF = XReflect.findFieldIfExists(chatCls, "messagesDict");
            if (mdF != null) {
                Object arr = mdF.get(chatObj);
                if (arr instanceof android.util.SparseArray[]) {
                    android.util.SparseArray<?>[] dicts = (android.util.SparseArray<?>[]) arr;
                    if (dicts.length > 0 && dicts[0] != null) return dicts[0].get(pinnedId);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean enabled() {
        return ConfigManager.blockAds != null && ConfigManager.blockAds.isEnable();
    }

    private static void blockAdRequests() {
        Class<?> connectionsManager = ClassLoad.getClass(ClassNames.CONNECTIONS_MANAGER);
        if (connectionsManager == null) return;

        Set<Class<?>> requests = new HashSet<>();
        for (String name : AD_REQUESTS) {
            Class<?> request = ClassLoad.getClass(name);
            if (request != null) requests.add(request);
        }
        if (requests.isEmpty()) return;
        adRequests = requests;

        // Every request goes through sendRequestInternal on the stage queue, whichever sendRequest
        // overload the caller used.
        HMethod.hookMethod(connectionsManager,
                AutomationResolver.resolve("ConnectionsManager", "sendRequestInternal", AutomationResolver.ResolverType.Method),
                AutomationResolver.merge(AutomationResolver.resolveObject("sendRequestInternal", new Class<?>[]{ClassLoad.getClass(ClassNames.TL_OBJECT), ClassLoad.getClass(ClassNames.REQUEST_DELEGATE), ClassLoad.getClass(ClassNames.REQUEST_DELEGATE_TIMESTAMP), ClassLoad.getClass(ClassNames.QUICK_ACK_DELEGATE), ClassLoad.getClass(ClassNames.WRITE_TO_SOCKET_DELEGATE), int.class, int.class, int.class, boolean.class, int.class}), new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        Object request = param.args[0];
                        if (request != null && adRequests.contains(request.getClass()) && enabled() && isAdRequest(request)) {
                            // The caller's callback never runs: to it the ads are still loading.
                            param.setResult(null);
                        }
                    }
                }));
    }

    /** A renamed build may keep an ad request in one class with others: those are let through. */
    private static boolean isAdRequest(Object request) {
        for (int i = 0; i < AD_REQUESTS.length; i++) {
            if (TLConstructor.is(request, AD_REQUESTS[i], AD_CONSTRUCTORS[i])) return true;
        }
        return false;
    }

    /** Reads an ad request's answer as the server's "no ads" answer instead. */
    private static void emptyAdAnswers() {
        emptyAnswer(ClassNames.TL_MESSAGES_GET_SPONSORED_MESSAGES, TLConstructor.MESSAGES_GET_SPONSORED_MESSAGES,
                ClassNames.TL_MESSAGES_SPONSORED_MESSAGES_EMPTY);
        emptyAnswer(ClassNames.TL_CONTACTS_GET_SPONSORED_PEERS, TLConstructor.CONTACTS_GET_SPONSORED_PEERS,
                ClassNames.TL_CONTACTS_SPONSORED_PEERS_EMPTY);
    }

    private static void emptyAnswer(String requestName, int requestConstructor, String emptyName) {
        Class<?> request = ClassLoad.getClass(requestName);
        final Class<?> empty = ClassLoad.getClass(emptyName);
        Method read = request == null || empty == null ? null : answerReader(request);
        if (read == null) return;
        // Builds that never create the empty answer themselves (Nagram, Nekogram) keep the class
        // but not its constructor: it is then made without one.
        Constructor<?> constructor = null;
        try {
            constructor = empty.getDeclaredConstructor();
            constructor.setAccessible(true);
        } catch (NoSuchMethodException e) {
            Logger.l(empty.getName() + " has no constructor in this build; its empty answer is made without one");
        }
        final Constructor<?> create = constructor;
        try {
            if (create == null) XReflect.allocateInstance(empty);
        } catch (Throwable t) {
            Logger.e(t);
            return;
        }
        HMethod.hookMethod(read, new AbstractMethodHook() {
            @Override
            protected void afterMethod(MethodHookParam param) throws Throwable {
                Object answer = param.getResult();
                if (answer != null && !empty.isInstance(answer) && enabled()
                        && TLConstructor.is(param.thisObject, requestName, requestConstructor)) {
                    // The caller handles it like any answer without ads: it shows none and moves on.
                    param.setResult(create != null ? create.newInstance() : XReflect.allocateInstance(empty));
                }
            }
        });
    }

    /**
     * The request's deserializeResponse(stream, constructor, exception), by its shape: a request
     * class declares no other three-parameter method, and builds that rename it keep the shape.
     */
    private static Method answerReader(Class<?> request) {
        Method found = null;
        for (Method m : request.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 3 && p[1] == int.class && p[2] == boolean.class && m.getReturnType() != void.class
                    && !Modifier.isStatic(m.getModifiers())) {
                if (found != null) return null;
                found = m;
            }
        }
        if (found == null) Logger.w("No answer reader in " + request.getName());
        return found;
    }

    /** A chat asks MessagesController for its sponsored posts; there are none. */
    private static void hideChatAds() {
        Class<?> messagesController = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER);
        if (messagesController == null) return;
        String getSponsoredMessages = AutomationResolver.resolve("MessagesController", "getSponsoredMessages", AutomationResolver.ResolverType.Method);
        if (XReflect.findMethodExactIfExists(messagesController, getSponsoredMessages, long.class) == null
                && HookHealth.isOptional("MessagesController#getSponsoredMessages")) {
            HookHealth.missingMember("MessagesController#getSponsoredMessages");
            Logger.l("Not in this build: MessagesController#getSponsoredMessages ("
                    + OptionalSymbols.reason("MessagesController#getSponsoredMessages") + ")");
            return;
        }
        // It returns null for chats that never show ads (groups, users), which every caller handles.
        HMethod.hookMethod(messagesController,
                AutomationResolver.resolve("MessagesController", "getSponsoredMessages", AutomationResolver.ResolverType.Method),
                long.class, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (enabled()) param.setResult(null);
                    }
                });
    }

    private static void removePromoChannel() {
        Class<?> messagesController = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER);
        if (messagesController == null) return;

        removePromoDialog = XReflect.findMethodExactIfExists(messagesController,
                AutomationResolver.resolve("MessagesController", "removePromoDialog", AutomationResolver.ResolverType.Method));

        // Runs about once a second from updateTimerProc, and when the account or proxy changes. It
        // used to be hooked after the fact, by which time it had asked the server for the promo
        // channel, and the answer put the channel back right after it was removed.
        HMethod.hookMethod(messagesController,
                AutomationResolver.resolve("MessagesController", "checkPromoInfoInternal", AutomationResolver.ResolverType.Method),
                AutomationResolver.merge(AutomationResolver.resolveObject("checkPromoInfoInternal", new Class<?>[]{boolean.class}), new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (!enabled()) return;
                        param.setResult(null);
                        forgetSavedPromo();
                        final Object controller = param.thisObject;
                        if (removePromoDialog != null && !promoRemovalFailed) {
                            AndroidUtilities.runOnUIThread(() -> removePromoDialog(controller));
                        }
                    }
                }));
    }

    /** Takes a saved promo channel out of the chat list; a no-op once there is none. */
    private static void removePromoDialog(Object controller) {
        try {
            removePromoDialog.invoke(controller);
        } catch (Throwable t) {
            // Called every second: report it once instead of flooding the log.
            promoRemovalFailed = true;
            Logger.e(t);
        }
    }

    private static volatile SharedPreferences mainSettings;
    private static volatile boolean mainSettingsFailed;

    /** So the client does not load the promo channel again on its next start. */
    private static void forgetSavedPromo() {
        if (mainSettingsFailed) return;
        try {
            if (mainSettings == null) mainSettings = MessagesController.getGlobalMainSettings();
            if (mainSettings == null || !mainSettings.contains(PROMO_KEYS[0])) return;
            SharedPreferences.Editor editor = mainSettings.edit();
            for (String key : PROMO_KEYS) editor.remove(key);
            editor.apply();
        } catch (Throwable t) {
            mainSettingsFailed = true;
            Logger.e(t);
        }
    }
}
