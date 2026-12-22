package com.my.televip.features;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;
import com.my.televip.virtuals.messenger.FileLoader;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.messenger.MessagesController;
import com.my.televip.virtuals.messenger.UserConfig;
import com.my.televip.virtuals.tgnet.TLRPC;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Allows forwarding from restricted ({@code noforwards}) channels, groups and private chats
 * by rewriting forwarded requests into local copies (with optional "Forwarded from" attribution),
 * preserving album grouping and forum topic targets.
 */
public final class RestrictedForwarder {

    public static final String PREF_ATTRIBUTION = "ForwardCopyAttribution";
    private static volatile boolean initialized = false;
    private static final Set<Object> OWN_COPY_CALLS =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private RestrictedForwarder() {
    }

    public static boolean isAttributionEnabled() {
        return ConfigPreferences.getBoolean(PREF_ATTRIBUTION, true);
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> smh = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.messenger.SendMessagesHelper"),
                    Utils.classLoader);
            if (smh == null) return;
            Method fwdMethod = null;
            for (Method m : smh.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getReturnType() == int.class && p.length >= 2 && p[0] == ArrayList.class && p[1] == long.class) {
                    if ("sendMessage".equals(m.getName())) {
                        fwdMethod = m;
                        break;
                    }
                    if (fwdMethod == null) fwdMethod = m;
                }
            }
            if (fwdMethod != null) {
                HMethod.hookMethod(fwdMethod, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (ConfigManager.removesContentSaving == null
                                || !ConfigManager.removesContentSaving.isEnable()) return;
                        try {
                            ArrayList<?> msgs = (ArrayList<?>) param.args[0];
                            if (msgs == null || msgs.isEmpty()) return;
                            if (!OWN_COPY_CALLS.isEmpty() && OWN_COPY_CALLS.remove(msgs)) return;

                            boolean hasRestricted = false;
                            for (Object item : msgs) {
                                if (item == null) continue;
                                MessageObject mo = new MessageObject(item);
                                TLRPC.Message owner = mo.getMessageOwner();
                                if (owner == null || owner.message == null) continue;
                                if (isRestricted(mo, owner)) {
                                    hasRestricted = true;
                                    // Clear noforwards bit (TL_message.flags bit 14) and boolean field.
                                    int flags = owner.getFlags();
                                    if ((flags & (1 << 14)) != 0) owner.setFlags(flags & ~(1 << 14));
                                    try {
                                        String nfName = AutomationResolver.resolve("TLRPC$Message", "noforwards", AutomationResolver.ResolverType.Field);
                                        Field nf = XReflect.findFieldIfExists(owner.message.getClass(), nfName);
                                        if (nf != null && nf.getBoolean(owner.message)) nf.setBoolean(owner.message, false);
                                    } catch (Throwable ignored) {
                                    }
                                }
                            }

                            if (!hasRestricted) return;
                            long targetPeer = (long) param.args[1];
                            Object replyToTopMsg = findReplyToTopMsg(param.args);
                            if (sendAsCopies(param.thisObject, smh, msgs, targetPeer, replyToTopMsg)) {
                                param.setResult(0);
                            }
                        } catch (Throwable t) {
                            Logger.e(t);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static boolean isRestricted(MessageObject mo, TLRPC.Message owner) {
        if ((owner.getFlags() & (1 << 14)) != 0) return true;
        try {
            String nfName = AutomationResolver.resolve("TLRPC$Message", "noforwards", AutomationResolver.ResolverType.Field);
            Field nf = XReflect.findFieldIfExists(owner.message.getClass(), nfName);
            if (nf != null && nf.getBoolean(owner.message)) return true;
        } catch (Throwable ignored) {
        }
        RemovesContentSaving.setBypass(true);
        try {
            long dialogId = mo.getDialogId();
            if (dialogId != 0L) {
                Object mc = MessagesController.getInstance(UserConfig.getSelectedAccount()).getMessagesController();
                if (mc != null) {
                    String peerNoFwdName = AutomationResolver.resolve(
                            "MessagesController", "isPeerNoForwards", AutomationResolver.ResolverType.Method);
                    Method peerNoFwd = XReflect.findMethodExactIfExists(mc.getClass(), peerNoFwdName, long.class);
                    if (peerNoFwd != null && Boolean.TRUE.equals(peerNoFwd.invoke(mc, dialogId))) return true;
                    if (dialogId > 0) {
                        Method userNoFwd = XReflect.findMethodExactIfExists(mc.getClass(), "isUserNoForwards", long.class);
                        if (userNoFwd != null && Boolean.TRUE.equals(userNoFwd.invoke(mc, dialogId))) return true;
                    } else {
                        String chatNoFwdName = AutomationResolver.resolveOverload(
                                "MessagesController", "isChatNoForwardsJ", "isChatNoForwards");
                        Method chatNoFwd = XReflect.findMethodExactIfExists(mc.getClass(), chatNoFwdName, long.class);
                        if (chatNoFwd != null && Boolean.TRUE.equals(chatNoFwd.invoke(mc, -dialogId))) return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            RemovesContentSaving.setBypass(false);
        }
        return false;
    }

    private static Object findReplyToTopMsg(Object[] args) {
        if (args == null) return null;
        Class<?> moClass = ClassLoad.getClass(ClassNames.MESSAGE_OBJECT);
        if (moClass == null) return null;
        for (int i = 2; i < args.length; i++) {
            if (args[i] != null && moClass.isInstance(args[i])) {
                return args[i];
            }
        }
        return null;
    }

    private static boolean sendAsCopies(Object smhInstance, Class<?> smhClass, ArrayList<?> msgs,
                                        long targetPeer, Object replyToTopMsg) {
        int account = UserConfig.getSelectedAccount();
        FileLoader fl = null;
        try {
            fl = FileLoader.getInstance(account);
        } catch (Throwable ignored) {
        }

        // Preserve original message ordering and group albums by grouped_id
        Map<Long, List<MessageObject>> albums = new LinkedHashMap<>();
        List<Object> orderedItems = new ArrayList<>();
        for (Object item : msgs) {
            if (item == null) continue;
            MessageObject mo = new MessageObject(item);
            TLRPC.Message owner = mo.getMessageOwner();
            if (owner == null || owner.message == null) continue;
            long groupedId = readLong(owner.message, "grouped_id");
            if (groupedId != 0L) {
                if (!albums.containsKey(groupedId)) {
                    List<MessageObject> group = new ArrayList<>();
                    albums.put(groupedId, group);
                    orderedItems.add(group);
                }
                albums.get(groupedId).add(mo);
            } else {
                orderedItems.add(mo);
            }
        }

        boolean sentAny = false;
        for (Object entry : orderedItems) {
            if (entry instanceof MessageObject) {
                if (sendSingleCopy(smhInstance, smhClass, fl, (MessageObject) entry, targetPeer, replyToTopMsg, account)) {
                    sentAny = true;
                }
            } else if (entry instanceof List) {
                @SuppressWarnings("unchecked")
                List<MessageObject> group = (List<MessageObject>) entry;
                for (MessageObject mo : group) {
                    if (sendSingleCopy(smhInstance, smhClass, fl, mo, targetPeer, replyToTopMsg, account)) {
                        sentAny = true;
                    }
                }
            }
        }
        return sentAny;
    }

    private static boolean sendSingleCopy(Object smhInstance, Class<?> smhClass, FileLoader fl,
                                          MessageObject mo, long targetPeer, Object replyToTopMsg, int account) {
        TLRPC.Message owner = mo.getMessageOwner();
        if (owner == null || owner.message == null) return false;
        String text = owner.getMessage();
        String attribution = isAttributionEnabled()
                ? "\n\nForwarded from " + resolveSourceTitle(account, mo.getDialogId())
                : "";

        // Try sending downloaded local media first if present
        if (fl != null) {
            try {
                File f = fl.getPathToMessage(owner.message);
                if (f != null && f.isFile() && f.length() > 0) {
                    String caption = (text == null || text.isEmpty())
                            ? (isAttributionEnabled() ? "Forwarded from " + resolveSourceTitle(account, mo.getDialogId()) : null)
                            : (text + attribution);
                    if (sendLocalDocument(smhClass, f.getAbsolutePath(), targetPeer, caption, replyToTopMsg)) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // Fallback to clean text copy via SendMessagesHelper.SendMessageParams.of(...)
        if (text != null && !text.isEmpty()) {
            String copyText = text + attribution;
            return sendTextCopy(smhInstance, smhClass, copyText, targetPeer, replyToTopMsg);
        }
        return false;
    }

    private static boolean sendTextCopy(Object smhInstance, Class<?> smhClass, String text,
                                        long targetPeer, Object replyToTopMsg) {
        try {
            Class<?> paramsCls = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.messenger.SendMessagesHelper$SendMessageParams"),
                    Utils.classLoader);
            if (paramsCls == null) return false;
            String sendParamsName = com.my.televip.obfuscate.AutomationResolver.resolveOverload(
                    "SendMessagesHelper", "sendMessageP", "sendMessage");
            Method sendParamsMethod = XReflect.findMethodExactIfExists(smhClass, sendParamsName, paramsCls);
            if (sendParamsMethod == null) return false;
            Method bestFactory = null;
            boolean swappedArgs = false;
            for (Method of : paramsCls.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isStatic(of.getModifiers()) || of.getReturnType() != paramsCls) continue;
                Class<?>[] p = of.getParameterTypes();
                if (p.length >= 2 && p[0] == String.class && p[1] == long.class) {
                    if ("of".equals(of.getName())) {
                        bestFactory = of;
                        swappedArgs = false;
                        break;
                    }
                    if (bestFactory == null || (p.length >= 4 && bestFactory.getParameterCount() < 4)) {
                        bestFactory = of;
                        swappedArgs = false;
                    }
                } else if (bestFactory == null && p.length == 2 && p[0] == long.class && p[1] == String.class) {
                    bestFactory = of;
                    swappedArgs = true;
                }
            }
            if (bestFactory != null) {
                Class<?>[] p = bestFactory.getParameterTypes();
                Object[] callArgs = new Object[p.length];
                if (swappedArgs) {
                    callArgs[0] = targetPeer;
                    callArgs[1] = text;
                } else {
                    callArgs[0] = text;
                    callArgs[1] = targetPeer;
                    for (int i = 2; i < p.length; i++) {
                        if (i == 3 && p[i].isInstance(replyToTopMsg)) callArgs[i] = replyToTopMsg;
                        else if (p[i] == boolean.class) callArgs[i] = false;
                        else if (p[i] == int.class) callArgs[i] = 0;
                        else if (p[i] == long.class) callArgs[i] = 0L;
                        else callArgs[i] = null;
                    }
                }
                Object params = bestFactory.invoke(null, callArgs);
                if (params != null) {
                    sendParamsMethod.invoke(smhInstance, params);
                    return true;
                }
            }
        } catch (Throwable t) {
            Logger.w("RestrictedForwarder text copy failed: " + t);
        }
        return false;
    }

    private static boolean sendLocalDocument(Class<?> smhClass, String path, long targetPeer,
                                             String caption, Object replyToTopMsg) {
        int account = UserConfig.getSelectedAccount();
        // Telegram 13.x: prepareSendingDocument(AccountInstance, String path, String originalPath, Uri uri, String caption, String mime, long dialogId, ...)
        try {
            Class<?> aiCls = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.messenger.AccountInstance"),
                    Utils.classLoader);
            String aiGetInst = AutomationResolver.resolve(
                    "AccountInstance", "getInstance", AutomationResolver.ResolverType.Method);
            Object ai = aiCls != null ? XReflect.callStaticMethod(aiCls, aiGetInst, account) : null;
            if (ai != null) {
                Method docMethod = null;
                for (Method m : smhClass.getDeclaredMethods()) {
                    if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) || m.getReturnType() != void.class) continue;
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length >= 12 && p[0] == aiCls && p[1] == String.class && p[2] == String.class && p[6] == long.class) {
                        if ("prepareSendingDocument".equals(m.getName())) {
                            docMethod = m;
                            break;
                        }
                        if (docMethod == null) docMethod = m;
                    }
                }
                if (docMethod != null) {
                    Class<?>[] p = docMethod.getParameterTypes();
                    Object[] args = new Object[p.length];
                    args[0] = ai;
                    args[1] = path;
                    args[2] = path;
                    args[3] = null; // uri
                    args[4] = caption;
                    args[5] = null; // mime
                    args[6] = targetPeer;
                    args[7] = null; // replyToMsg
                    if (replyToTopMsg != null && p[8].isInstance(replyToTopMsg)) args[8] = replyToTopMsg;
                    for (int i = 9; i < p.length; i++) {
                        if (p[i] == boolean.class) args[i] = (i == 12); // notify = true
                        else if (p[i] == int.class) args[i] = 0;
                        else if (p[i] == long.class) args[i] = 0L;
                        else args[i] = null;
                    }
                    docMethod.invoke(null, args);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        // Legacy overload fallback
        try {
            for (Method m : smhClass.getDeclaredMethods()) {
                if (!"prepareSendingDocument".equals(m.getName())) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length >= 6 && p[0] == Object.class && p[1] == String.class) continue;
                if (p.length >= 4 && p[0] == String.class && p[1] == String.class && p[2] == long.class) {
                    Object[] args = new Object[p.length];
                    args[0] = path;
                    args[1] = path;
                    args[2] = targetPeer;
                    for (int i = 3; i < p.length; i++) {
                        if (p[i] == String.class && caption != null) {
                            args[i] = caption;
                            caption = null;
                        } else if (p[i] == boolean.class) args[i] = true;
                        else if (p[i] == int.class) args[i] = 0;
                        else if (p[i] == long.class) args[i] = 0L;
                        else args[i] = null;
                    }
                    m.invoke(null, args);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String resolveSourceTitle(int account, long dialogId) {
        try {
            Object mc = MessagesController.getInstance(account).getMessagesController();
            if (mc == null) return "Restricted Chat";
            if (dialogId < 0) {
                String getChatName = com.my.televip.obfuscate.AutomationResolver.resolveOverload(
                        "MessagesController", "getChatL", "getChat");
                Method getChat = XReflect.findMethodExactIfExists(mc.getClass(), getChatName, Long.class);
                if (getChat != null) {
                    Object chat = getChat.invoke(mc, -dialogId);
                    if (chat != null) {
                        Object t = chat.getClass().getField("title").get(chat);
                        if (t instanceof String && !((String) t).isEmpty()) return (String) t;
                    }
                }
            } else if (dialogId > 0) {
                String getUserName = com.my.televip.obfuscate.AutomationResolver.resolveOverload(
                        "MessagesController", "getUserL", "getUser");
                Method getUser = XReflect.findMethodExactIfExists(mc.getClass(), getUserName, Long.class);
                if (getUser != null) {
                    Object user = getUser.invoke(mc, dialogId);
                    if (user != null) {
                        Object fn = user.getClass().getField("first_name").get(user);
                        Object ln = user.getClass().getField("last_name").get(user);
                        String name = ((fn instanceof String ? (String) fn : "") + " "
                                + (ln instanceof String ? (String) ln : "")).trim();
                        if (!name.isEmpty()) return name;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "Restricted Chat";
    }

    private static long readLong(Object obj, String name) {
        try {
            Object v = obj.getClass().getField(name).get(obj);
            if (v instanceof Number) return ((Number) v).longValue();
        } catch (Throwable ignored) {
        }
        return 0L;
    }
}
