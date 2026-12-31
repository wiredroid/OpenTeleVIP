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
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Allows forwarding from restricted ({@code noforwards}) channels, groups and private chats
 * by rewriting forwarded requests into local copies (with optional "Forwarded from" attribution),
 * preserving album grouping and forum topic targets.
 */
public final class RestrictedForwarder {

    /**
     * Telegram TL schema bit for {@code TL_message.noforwards} ({@code noforwards:flags.26?true}).
     * Bit 14 is {@code post:flags.14?true} (channel post) and must never be treated as restricted.
     */
    public static final int FLAG_NOFORWARDS = 1 << 26;

    public static final String PREF_ATTRIBUTION = "ForwardCopyAttribution";
    private static volatile boolean initialized = false;
    private static final Set<Object> OWN_COPY_CALLS =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
    private static final ThreadLocal<Boolean> FORCE_ACTIVE = new ThreadLocal<>();

    /**
     * Scopes a single forward call (such as Forward to Saved Messages) to allow local copy
     * forwarding even when the global Removes Content Saving toggle is currently off.
     */
    public static void setForceActive(boolean active) {
        if (active) FORCE_ACTIVE.set(Boolean.TRUE);
        else FORCE_ACTIVE.remove();
    }

    private static boolean isActive() {
        return Boolean.TRUE.equals(FORCE_ACTIVE.get())
                || (ConfigManager.removesContentSaving != null && ConfigManager.removesContentSaving.isEnable());
    }

    private RestrictedForwarder() {
    }

    public static boolean hasNoForwardsFlag(int flags) {
        return (flags & FLAG_NOFORWARDS) != 0;
    }

    public static int clearNoForwardsFlag(int flags) {
        return flags & ~FLAG_NOFORWARDS;
    }

    public static boolean isImageFile(File file) {
        if (file == null) return false;
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
                || name.endsWith(".webp") || name.endsWith(".heic") || name.endsWith(".heif");
    }

    public static boolean isVideoFile(File file) {
        if (file == null) return false;
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".mp4") || name.endsWith(".mov") || name.endsWith(".mkv")
                || name.endsWith(".webm") || name.endsWith(".3gp") || name.endsWith(".m4v");
    }

    private static final class LocalMediaItem {
        final File file;
        final boolean isVideo;
        final boolean isPhotoOrVideo;
        String caption;

        LocalMediaItem(File file, boolean isVideo, boolean isPhotoOrVideo, String caption) {
            this.file = file;
            this.isVideo = isVideo;
            this.isPhotoOrVideo = isPhotoOrVideo;
            this.caption = caption;
        }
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
            List<Method> namedFwdMethods = new ArrayList<>();
            Method widestFallback = null;
            for (Method m : smh.getDeclaredMethods()) {
                if (Modifier.isStatic(m.getModifiers())) continue;
                Class<?>[] p = m.getParameterTypes();
                if (m.getReturnType() == int.class && p.length >= 2 && p[0] == ArrayList.class && p[1] == long.class) {
                    if ("sendMessage".equals(m.getName())) {
                        namedFwdMethods.add(m);
                    } else if (widestFallback == null || p.length > widestFallback.getParameterCount()) {
                        widestFallback = m;
                    }
                }
            }
            List<Method> targets = new ArrayList<>();
            if (!namedFwdMethods.isEmpty()) {
                targets.addAll(namedFwdMethods);
            } else if (widestFallback != null) {
                targets.add(widestFallback);
            }
            if (!targets.isEmpty()) {
                AbstractMethodHook hook = new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (!isActive()) return;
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
                                    // Clear noforwards bit (TL_message.flags bit 26) and boolean field.
                                    int flags = owner.getFlags();
                                    if (hasNoForwardsFlag(flags)) {
                                        owner.setFlags(clearNoForwardsFlag(flags));
                                    }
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
                };
                for (Method fwdMethod : targets) {
                    HMethod.hookMethod(fwdMethod, hook);
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static boolean isRestricted(MessageObject mo, TLRPC.Message owner) {
        if (hasNoForwardsFlag(owner.getFlags())) return true;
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

    /** True when forwarding this message is restricted by its message flag or its chat's setting. */
    public static boolean isMessageRestricted(MessageObject mo) {
        if (mo == null) return false;
        TLRPC.Message owner = mo.getMessageOwner();
        if (owner == null || owner.message == null) return false;
        return isRestricted(mo, owner);
    }

    /**
     * Invokes {@code SendMessagesHelper#sendMessage(ArrayList, long, ...)} across Telegram 11–13.x
     * and R8-obfuscated builds (7-arg through 13-arg overloads), routing restricted messages through
     * local copy forwarding without mutating global preferences.
     */
    public static boolean forwardMessages(int account, ArrayList<Object> rawMessages, long targetPeer, boolean allowRestrictedCopy) {
        if (rawMessages == null || rawMessages.isEmpty() || targetPeer == 0L) return false;
        try {
            Class<?> smh = XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.SendMessagesHelper"),
                    Utils.classLoader);
            if (smh == null) return false;
            Object helper = findSendMessagesHelperInstance(smh, account);
            Method send = findForwardSendMethod(smh);
            if (helper == null || send == null) return false;
            Object[] args = buildForwardArgs(send, rawMessages, targetPeer);
            send.setAccessible(true);
            if (allowRestrictedCopy) {
                init();
                setForceActive(true);
            }
            try {
                send.invoke(helper, args);
                return true;
            } finally {
                if (allowRestrictedCopy) setForceActive(false);
            }
        } catch (Throwable t) {
            Logger.e(t);
            return false;
        }
    }

    private static Object findSendMessagesHelperInstance(Class<?> smh, int account) {
        try {
            Method getInst = XReflect.findMethodExactIfExists(smh, "getInstance", int.class);
            if (getInst == null) {
                for (Method m : smh.getDeclaredMethods()) {
                    if (Modifier.isStatic(m.getModifiers()) && m.getReturnType() == smh
                            && m.getParameterCount() == 1 && m.getParameterTypes()[0] == int.class) {
                        getInst = m;
                        break;
                    }
                }
            }
            if (getInst != null) {
                getInst.setAccessible(true);
                return getInst.invoke(null, account);
            }
            Class<?> aiCls = XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.AccountInstance"),
                    Utils.classLoader);
            if (aiCls != null) {
                String aiGetInst = AutomationResolver.resolve(
                        "AccountInstance", "getInstance", AutomationResolver.ResolverType.Method);
                Object ai = XReflect.callStaticMethod(aiCls, aiGetInst, account);
                if (ai != null) {
                    for (Method m : aiCls.getDeclaredMethods()) {
                        if (!Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 0 && m.getReturnType() == smh) {
                            m.setAccessible(true);
                            return m.invoke(ai);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Selects the cleanest {@code sendMessage(ArrayList, long, boolean, boolean, boolean, ...)} overload. */
    public static Method findForwardSendMethod(Class<?> smh) {
        if (smh == null) return null;
        Method exact7Named = null;
        Method shortestNamed = null;
        Method exact7Any = null;
        Method widestAny = null;
        for (Method m : smh.getDeclaredMethods()) {
            if (Modifier.isStatic(m.getModifiers()) || m.getReturnType() != int.class) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length < 7 || p[0] != ArrayList.class || p[1] != long.class
                    || p[2] != boolean.class || p[3] != boolean.class || p[4] != boolean.class
                    || p[5] != int.class) {
                continue;
            }
            boolean isNamed = "sendMessage".equals(m.getName());
            if (p.length == 7 && p[6] == long.class) {
                if (isNamed) exact7Named = m;
                else if (exact7Any == null) exact7Any = m;
            }
            if (isNamed) {
                if (shortestNamed == null || p.length < shortestNamed.getParameterCount()) {
                    shortestNamed = m;
                }
            } else {
                if (widestAny == null || p.length > widestAny.getParameterCount()) {
                    widestAny = m;
                }
            }
        }
        if (exact7Named != null) return exact7Named;
        if (shortestNamed != null) return shortestNamed;
        if (exact7Any != null) return exact7Any;
        return widestAny;
    }

    /** Builds safe default arguments for any {@code sendMessage(ArrayList, long, ...)} overload. */
    public static Object[] buildForwardArgs(Method send, ArrayList<?> rawMessages, long targetPeer) {
        Class<?>[] p = send.getParameterTypes();
        Object[] args = new Object[p.length];
        args[0] = rawMessages;
        args[1] = targetPeer;
        for (int i = 2; i < p.length; i++) {
            if (p[i] == boolean.class) args[i] = false;
            else if (p[i] == int.class) args[i] = 0;
            else if (p[i] == long.class) args[i] = 0L;
            else args[i] = null;
        }
        return args;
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
                if (sendAlbumCopy(smhInstance, smhClass, fl, group, targetPeer, replyToTopMsg, account)) {
                    sentAny = true;
                }
            }
        }
        return sentAny;
    }

    private static boolean sendAlbumCopy(Object smhInstance, Class<?> smhClass, FileLoader fl,
                                         List<MessageObject> group, long targetPeer, Object replyToTopMsg, int account) {
        if (group == null || group.isEmpty()) return false;
        if (group.size() == 1) {
            return sendSingleCopy(smhInstance, smhClass, fl, group.get(0), targetPeer, replyToTopMsg, account);
        }

        List<LocalMediaItem> localItems = new ArrayList<>();
        StringBuilder combinedCaption = new StringBuilder();
        long sourceDialogId = 0L;
        int firstCaptionedLocalIdx = -1;

        for (MessageObject mo : group) {
            TLRPC.Message owner = mo.getMessageOwner();
            if (owner == null || owner.message == null) continue;
            if (sourceDialogId == 0L) sourceDialogId = mo.getDialogId();
            String text = owner.getMessage();
            File localFile = findLocalFile(fl, owner.message);
            if (localFile != null) {
                boolean isVideo = detectIsVideo(mo, localFile);
                boolean isPhotoOrVideo = isVideo || detectIsPhoto(mo, localFile);
                String itemCaption = (text != null && !text.isEmpty()) ? text : null;
                if (itemCaption != null && firstCaptionedLocalIdx < 0) {
                    firstCaptionedLocalIdx = localItems.size();
                }
                localItems.add(new LocalMediaItem(localFile, isVideo, isPhotoOrVideo, itemCaption));
            } else if (text != null && !text.isEmpty()) {
                if (combinedCaption.length() > 0) combinedCaption.append("\n");
                combinedCaption.append(text);
            }
        }

        String sourceTitle = resolveSourceTitle(account, sourceDialogId);
        boolean addAttribution = isAttributionEnabled();

        if (!localItems.isEmpty()) {
            // If an uncached item held the album caption, attach it to the first cached item.
            if (combinedCaption.length() > 0) {
                int targetIdx = firstCaptionedLocalIdx >= 0 ? firstCaptionedLocalIdx : 0;
                LocalMediaItem target = localItems.get(targetIdx);
                if (target.caption == null || target.caption.isEmpty()) {
                    target.caption = combinedCaption.toString();
                } else {
                    target.caption = target.caption + "\n" + combinedCaption;
                }
                if (firstCaptionedLocalIdx < 0) firstCaptionedLocalIdx = targetIdx;
            }

            if (addAttribution) {
                int attrIdx = firstCaptionedLocalIdx >= 0 ? firstCaptionedLocalIdx : 0;
                LocalMediaItem target = localItems.get(attrIdx);
                target.caption = (target.caption == null || target.caption.isEmpty())
                        ? "Forwarded from " + sourceTitle
                        : target.caption + "\n\nForwarded from " + sourceTitle;
            }

            boolean allPhotoOrVideo = true;
            for (LocalMediaItem item : localItems) {
                if (!item.isPhotoOrVideo) {
                    allPhotoOrVideo = false;
                    break;
                }
            }
            if (allPhotoOrVideo && sendLocalMediaGroup(smhClass, localItems, targetPeer, replyToTopMsg, account)) {
                return true;
            }

            boolean sentAny = false;
            for (LocalMediaItem item : localItems) {
                if (sendLocalDocument(smhClass, item.file.getAbsolutePath(), targetPeer, item.caption, replyToTopMsg)) {
                    sentAny = true;
                }
            }
            if (sentAny) return true;
        }

        if (combinedCaption.length() > 0) {
            String copyText = addAttribution
                    ? combinedCaption + "\n\nForwarded from " + sourceTitle
                    : combinedCaption.toString();
            return sendTextCopy(smhInstance, smhClass, copyText, targetPeer, replyToTopMsg);
        }
        return false;
    }

    private static boolean sendSingleCopy(Object smhInstance, Class<?> smhClass, FileLoader fl,
                                          MessageObject mo, long targetPeer, Object replyToTopMsg, int account) {
        TLRPC.Message owner = mo.getMessageOwner();
        if (owner == null || owner.message == null) return false;
        String text = owner.getMessage();
        String sourceTitle = resolveSourceTitle(account, mo.getDialogId());
        String attribution = isAttributionEnabled()
                ? "\n\nForwarded from " + sourceTitle
                : "";

        // Try sending downloaded local media first if present
        File f = findLocalFile(fl, owner.message);
        if (f != null) {
            String caption = (text == null || text.isEmpty())
                    ? (isAttributionEnabled() ? "Forwarded from " + sourceTitle : null)
                    : (text + attribution);
            boolean isVideo = detectIsVideo(mo, f);
            boolean isPhotoOrVideo = isVideo || detectIsPhoto(mo, f);
            if (isPhotoOrVideo) {
                List<LocalMediaItem> single = Collections.singletonList(
                        new LocalMediaItem(f, isVideo, true, caption));
                if (sendLocalMediaGroup(smhClass, single, targetPeer, replyToTopMsg, account)) {
                    return true;
                }
            }
            if (sendLocalDocument(smhClass, f.getAbsolutePath(), targetPeer, caption, replyToTopMsg)) {
                return true;
            }
        }

        // Fallback to clean text copy via SendMessagesHelper.SendMessageParams.of(...)
        if (text != null && !text.isEmpty()) {
            String copyText = text + attribution;
            return sendTextCopy(smhInstance, smhClass, copyText, targetPeer, replyToTopMsg);
        }
        return false;
    }

    private static File findLocalFile(FileLoader fl, Object tlMessage) {
        if (fl == null || tlMessage == null) return null;
        try {
            File f = fl.getPathToMessage(tlMessage);
            if (f != null && f.isFile() && f.length() > 0) return f;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean detectIsVideo(MessageObject mo, File file) {
        try {
            Object raw = mo.getMessageObject();
            if (raw != null) {
                Method m = XReflect.findMethodExactIfExists(raw.getClass(), "isVideo");
                if (m != null && m.getReturnType() == boolean.class) {
                    return Boolean.TRUE.equals(m.invoke(raw));
                }
            }
        } catch (Throwable ignored) {
        }
        return isVideoFile(file);
    }

    private static boolean detectIsPhoto(MessageObject mo, File file) {
        try {
            Object raw = mo.getMessageObject();
            if (raw != null) {
                Method m = XReflect.findMethodExactIfExists(raw.getClass(), "isPhoto");
                if (m != null && m.getReturnType() == boolean.class) {
                    return Boolean.TRUE.equals(m.invoke(raw));
                }
            }
        } catch (Throwable ignored) {
        }
        return isImageFile(file);
    }

    private static boolean sendLocalMediaGroup(Class<?> smhClass, List<LocalMediaItem> items,
                                                 long targetPeer, Object replyToTopMsg, int account) {
        if (items == null || items.isEmpty()) return false;
        try {
            Class<?> smiCls = XReflect.findClassIfExists(
                    "org.telegram.messenger.SendMessagesHelper$SendingMediaInfo",
                    Utils.classLoader);
            if (smiCls == null) return false;
            Constructor<?> ctor = smiCls.getDeclaredConstructor();
            ctor.setAccessible(true);
            Field pathField = XReflect.findFieldIfExists(smiCls, "path");
            Field isVideoField = XReflect.findFieldIfExists(smiCls, "isVideo");
            Field captionField = XReflect.findFieldIfExists(smiCls, "caption");
            if (pathField == null || isVideoField == null || captionField == null
                    || pathField.getType() != String.class
                    || isVideoField.getType() != boolean.class
                    || captionField.getType() != String.class) {
                return false;
            }

            Class<?> aiCls = XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.AccountInstance"),
                    Utils.classLoader);
            if (aiCls == null) return false;
            String aiGetInst = AutomationResolver.resolve(
                    "AccountInstance", "getInstance", AutomationResolver.ResolverType.Method);
            Object ai = XReflect.callStaticMethod(aiCls, aiGetInst, account);
            if (ai == null) return false;

            Method bestMethod = null;
            for (Method m : smhClass.getDeclaredMethods()) {
                if (!Modifier.isStatic(m.getModifiers()) || m.getReturnType() != void.class) continue;
                if (!"prepareSendingMedia".equals(m.getName())) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length >= 15
                        && p[0] == aiCls
                        && p[1] == ArrayList.class
                        && p[2] == long.class
                        && p[7] == boolean.class
                        && p[8] == boolean.class) {
                    if (bestMethod == null || p.length < bestMethod.getParameterCount()) {
                        bestMethod = m;
                    }
                }
            }
            if (bestMethod == null) return false;

            ArrayList<Object> mediaList = new ArrayList<>(items.size());
            for (LocalMediaItem item : items) {
                Object info = ctor.newInstance();
                pathField.set(info, item.file.getAbsolutePath());
                isVideoField.setBoolean(info, item.isVideo);
                if (item.caption != null && !item.caption.isEmpty()) {
                    captionField.set(info, item.caption);
                }
                mediaList.add(info);
            }

            Class<?>[] p = bestMethod.getParameterTypes();
            Object[] args = new Object[p.length];
            args[0] = ai;
            args[1] = mediaList;
            args[2] = targetPeer;
            args[3] = null; // replyToMsg
            args[4] = (replyToTopMsg != null && p[4].isInstance(replyToTopMsg)) ? replyToTopMsg : null;
            args[5] = null; // storyItem
            args[6] = null; // quote
            args[7] = false; // forceDocument
            args[8] = (mediaList.size() > 1); // groupMedia
            args[9] = null; // editingMessageObject
            boolean notifyAssigned = false;
            for (int i = 10; i < p.length; i++) {
                if (p[i] == boolean.class) {
                    if (!notifyAssigned) {
                        args[i] = true; // notify
                        notifyAssigned = true;
                    } else {
                        args[i] = false;
                    }
                } else if (p[i] == int.class) {
                    args[i] = 0;
                } else if (p[i] == long.class) {
                    args[i] = 0L;
                } else {
                    args[i] = null;
                }
            }
            bestMethod.setAccessible(true);
            bestMethod.invoke(null, args);
            return true;
        } catch (Throwable t) {
            Logger.w("RestrictedForwarder prepareSendingMedia failed, falling back: " + t);
            return false;
        }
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
