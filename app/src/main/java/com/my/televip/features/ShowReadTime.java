package com.my.televip.features;

import android.view.View;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.virtuals.messenger.MessagesController;
import com.my.televip.virtuals.messenger.UserConfig;
import com.my.televip.virtuals.tgnet.ConnectionsManager;
import com.my.televip.virtuals.tgnet.RequestDelegate;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fetches and caches exact read timestamps for outgoing private-chat messages (within 7 days)
 * via {@code TL_messages_getOutboxReadDate} without marking anything as read.
 */
public final class ShowReadTime {

    public static final String PREF_KEY = "ShowReadTime";
    private static final long SEVEN_DAYS_SEC = 7L * 24 * 3600;
    private static final long NEGATIVE_CACHE_TTL_MS = 30_000L;
    private static final int MAX_CACHE = 500;

    private static final class CacheEntry {
        final int readDateSec;
        final boolean permanent;
        final long storedAtMs;

        CacheEntry(int readDateSec, boolean permanent) {
            this.readDateSec = readDateSec;
            this.permanent = permanent;
            this.storedAtMs = System.currentTimeMillis();
        }
    }

    private static final Map<String, CacheEntry> CACHE = Collections.synchronizedMap(
            new LinkedHashMap<String, CacheEntry>(128, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
                    return size() > MAX_CACHE;
                }
            });
    private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final Set<Long> PRIVACY_SUPPRESSED_CHATS = ConcurrentHashMap.newKeySet();

    private ShowReadTime() {
    }

    public static boolean isEnabled() {
        return ConfigPreferences.getBoolean(PREF_KEY, false);
    }

    /** Returns formatted "Read HH:mm" if cached, or triggers a lazy background request and returns null. */
    public static String getOrFetchLabel(long dialogId, int msgId, int sentDateSec, boolean isOut, boolean isPrivateChat) {
        return getOrFetchLabel(dialogId, msgId, sentDateSec, isOut, isPrivateChat, null);
    }

    public static String getOrFetchLabel(long dialogId, int msgId, int sentDateSec, boolean isOut, boolean isPrivateChat, WeakReference<View> cellRef) {
        if (!isEnabled() || !isOut || !isPrivateChat || dialogId <= 0 || msgId <= 0) return null;
        long nowSec = System.currentTimeMillis() / 1000L;
        if (sentDateSec <= 0 || (nowSec - sentDateSec) > SEVEN_DAYS_SEC) return null;
        if (PRIVACY_SUPPRESSED_CHATS.contains(dialogId)) return null;

        int account = UserConfig.getSelectedAccount();
        String key = account + ":" + dialogId + ":" + msgId;
        CacheEntry entry = CACHE.get(key);
        if (entry != null) {
            if (entry.readDateSec > 0) return formatReadTime(entry.readDateSec);
            if (entry.permanent || (System.currentTimeMillis() - entry.storedAtMs) < NEGATIVE_CACHE_TTL_MS) {
                return null;
            }
        }
        if (IN_FLIGHT.add(key)) {
            requestReadDate(account, dialogId, msgId, key, cellRef);
        }
        return null;
    }

    private static void requestReadDate(int account, long userId, int msgId, String cacheKey, WeakReference<View> cellRef) {
        try {
            Object peer = resolveInputPeer(account, userId);
            if (peer == null) {
                IN_FLIGHT.remove(cacheKey);
                return;
            }
            Class<?> reqCls = Class.forName("org.telegram.tgnet.TLRPC$TL_messages_getOutboxReadDate",
                    false, com.my.televip.utils.Utils.classLoader);
            Object req = reqCls.getDeclaredConstructor().newInstance();
            reqCls.getField("peer").set(req, peer);
            reqCls.getField("msg_id").setInt(req, msgId);

            ConnectionsManager.getInstance(account).sendRequest(req,
                    RequestDelegate.run((response, error) -> {
                        IN_FLIGHT.remove(cacheKey);
                        if (error != null) {
                            String errText = readErrorText(error);
                            if (errText.contains("PRIVACY_RESTRICTED")) {
                                PRIVACY_SUPPRESSED_CHATS.add(userId);
                                CACHE.put(cacheKey, new CacheEntry(0, true));
                            } else if (errText.contains("MESSAGE_ID_INVALID") || errText.contains("MESSAGE_NOT_READ_YET")) {
                                CACHE.put(cacheKey, new CacheEntry(0, errText.contains("MESSAGE_ID_INVALID")));
                            } else {
                                CACHE.put(cacheKey, new CacheEntry(0, false));
                            }
                            return;
                        }
                        if (response != null) {
                            try {
                                Field df = response.getClass().getField("date");
                                int readDate = df.getInt(response);
                                if (readDate > 0) {
                                    CACHE.put(cacheKey, new CacheEntry(readDate, true));
                                    if (cellRef != null) {
                                        AndroidUtilities.runOnUIThread(() -> {
                                            View v = cellRef.get();
                                            if (v != null) {
                                                try {
                                                    com.my.televip.virtuals.ui.Cells.ChatMessageCell cell =
                                                            new com.my.televip.virtuals.ui.Cells.ChatMessageCell(v);
                                                    com.my.televip.virtuals.messenger.MessageObject mo = cell.getMessageObject();
                                                    if (mo != null && mo.getMessageObject() != null) {
                                                        String mt = com.my.televip.obfuscate.AutomationResolver.resolve(
                                                                "ChatMessageCell", "measureTime",
                                                                com.my.televip.obfuscate.AutomationResolver.ResolverType.Method);
                                                        Method m = XReflect.findMethodExactIfExists(
                                                                v.getClass(), mt, mo.getMessageObject().getClass());
                                                        if (m != null) m.invoke(v, mo.getMessageObject());
                                                    }
                                                } catch (Throwable ignored) {
                                                }
                                                v.requestLayout();
                                                v.invalidate();
                                            }
                                        });
                                    }
                                    return;
                                }
                            } catch (Throwable ignored) {
                            }
                            CACHE.put(cacheKey, new CacheEntry(0, false));
                        }
                    }));
        } catch (Throwable ignored) {
            IN_FLIGHT.remove(cacheKey);
        }
    }

    private static Object resolveInputPeer(int account, long userId) {
        try {
            MessagesController mcWrap = MessagesController.getInstance(account);
            if (mcWrap != null && mcWrap.getMessagesController() != null) {
                Object mc = mcWrap.getMessagesController();
                String getPeerName = AutomationResolver.resolveOverload(
                        "MessagesController", "getInputPeerJ", "getInputPeer");
                Method getPeer = XReflect.findMethodExactIfExists(mc.getClass(), getPeerName, long.class);
                if (getPeer != null) {
                    Object peer = getPeer.invoke(mc, userId);
                    if (peer != null) return peer;
                }
                String getUserName = AutomationResolver.resolveOverload(
                        "MessagesController", "getUserL", "getUser");
                Method getUser = XReflect.findMethodExactIfExists(mc.getClass(), getUserName, Long.class);
                if (getUser != null) {
                    Object user = getUser.invoke(mc, userId);
                    if (user != null) {
                        long accessHash = user.getClass().getField("access_hash").getLong(user);
                        Class<?> peerCls = XReflect.findClassIfExists(
                                AutomationResolver.resolve("org.telegram.tgnet.TLRPC$TL_inputPeerUser"),
                                com.my.televip.utils.Utils.classLoader);
                        if (peerCls == null) return null;
                        Object peer = peerCls.getDeclaredConstructor().newInstance();
                        String uidField = AutomationResolver.resolve("TLRPC$InputPeer", "user_id", AutomationResolver.ResolverType.Field);
                        peerCls.getField(uidField).setLong(peer, userId);
                        peerCls.getField("access_hash").setLong(peer, accessHash);
                        return peer;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String readErrorText(Object error) {
        try {
            Field tf = error.getClass().getField("text");
            Object v = tf.get(error);
            if (v instanceof String) return (String) v;
        } catch (Throwable ignored) {
        }
        return String.valueOf(error);
    }

    public static String formatReadTime(int readDateSec) {
        long ms = readDateSec * 1000L;
        Date d = new Date(ms);
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTime(d);
        boolean sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR);
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(d);
        if (sameDay) {
            return Translator.get(Keys.ReadAt, time);
        }
        String day = new SimpleDateFormat("dd MMM", Locale.getDefault()).format(d);
        return Translator.get(Keys.ReadAt, day + " " + time);
    }
}
