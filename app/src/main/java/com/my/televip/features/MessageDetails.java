package com.my.televip.features;

import android.content.Context;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.settings.controller.SettingsController;
import com.my.televip.virtuals.ActionBar.AlertDialog;
import com.my.televip.virtuals.SettingsIconResolver;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.tgnet.TLRPC;
import com.my.televip.virtuals.ui.ChatActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * Adds a "Message Details" menu action showing ID, exact sent/edit timestamps with seconds,
 * views, forwards, and deleted status.
 */
public final class MessageDetails {

    public static final String PREF_KEY = "MessageDetails";
    private static final int OPTION_MESSAGE_DETAILS = 8353912;
    private static volatile boolean initialized = false;

    private MessageDetails() {
    }

    public static boolean isEnabled() {
        return ConfigPreferences.getBoolean(PREF_KEY, false);
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> chatClass = ClassLoad.getClass(ClassNames.CHAT_ACTIVITY);
            if (chatClass == null) return;
            SaveEditsHistory.hookTolerant(false,
                    chatClass,
                    AutomationResolver.resolve("ChatActivity", "fillMessageMenu", AutomationResolver.ResolverType.Method),
                    AutomationResolver.resolveObject("fillMessageMenu", new Class<?>[]{
                            ClassLoad.getClass(ClassNames.MESSAGE_OBJECT), ArrayList.class, ArrayList.class, ArrayList.class}),
                    new AbstractMethodHook() {
                        @Override
                        @SuppressWarnings("unchecked")
                        protected void afterMethod(MethodHookParam param) {
                            if (!isEnabled()) return;
                            try {
                                SaveEditsHistory.MenuLists lists = SaveEditsHistory.extractMenuLists(param.args);
                                if (lists != null && !lists.options.contains(OPTION_MESSAGE_DETAILS)) {
                                    lists.items.add(Translator.get(Keys.MessageDetails));
                                    lists.options.add(OPTION_MESSAGE_DETAILS);
                                    Context ctx = SettingsController.currentContext();
                                    if (lists.addIcon && ctx != null) {
                                        lists.icons.add(SettingsIconResolver.getIconSettings(ctx));
                                    }
                                }
                            } catch (Throwable t) {
                                Logger.e(t);
                            }
                        }
                    });

            HMethod.hookMethod(chatClass,
                    AutomationResolver.resolve("ChatActivity", "processSelectedOption", AutomationResolver.ResolverType.Method),
                    AutomationResolver.merge(AutomationResolver.resolveObject("processSelectedOption", new Class<?>[]{int.class}),
                            new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (!isEnabled()) return;
                                    if (((int) param.args[0]) != OPTION_MESSAGE_DETAILS) return;
                                    param.setResult(null);
                                    ChatActivity chat = new ChatActivity(param.thisObject);
                                    show(SettingsController.currentContext(), chat.getSelectedObject());
                                }
                            }));
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    public static void show(Context context, MessageObject mo) {
        if (context == null || mo == null || mo.getMessageOwner() == null) return;
        TLRPC.Message msg = mo.getMessageOwner();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        StringBuilder sb = new StringBuilder();
        sb.append("Message ID: ").append(msg.getID()).append('\n');
        long dialogId = mo.getDialogId();
        if (dialogId != 0L) sb.append("Dialog ID: ").append(dialogId).append('\n');
        long fromId = 0L;
        try {
            TLRPC.Peer fp = msg.getFrom_id();
            if (fp != null && !fp.isEmpty()) {
                if (fp.getUser_id() != 0L) fromId = fp.getUser_id();
                else if (fp.getChat_id() != 0L) fromId = -fp.getChat_id();
                else if (fp.getChannel_id() != 0L) fromId = -fp.getChannel_id();
            }
        } catch (Throwable ignored) {
        }
        if (fromId == 0L) fromId = readPeerId(msg.message, "from_id");
        if (fromId != 0L) sb.append("Sender ID: ").append(fromId).append('\n');
        int replyId = readNestedInt(msg.message, "reply_to", "reply_to_msg_id");
        if (replyId > 0) sb.append("Reply to: #").append(replyId).append('\n');
        int dateSec = 0;
        try {
            dateSec = msg.getDate();
        } catch (Throwable ignored) {
            dateSec = readIntField(msg.message, "date");
        }
        if (dateSec > 0) sb.append("Sent: ").append(fmt.format(new Date(dateSec * 1000L))).append('\n');
        int editSec = readIntField(msg.message, "edit_date");
        if (editSec > 0) sb.append("Edited: ").append(fmt.format(new Date(editSec * 1000L))).append('\n');
        String mediaDesc = describeMedia(msg.message);
        if (!mediaDesc.isEmpty()) sb.append("Media: ").append(mediaDesc).append('\n');
        int views = readIntField(msg.message, "views");
        if (views > 0) sb.append("Views: ").append(views).append('\n');
        int forwards = readIntField(msg.message, "forwards");
        if (forwards > 0) sb.append("Forwards: ").append(forwards).append('\n');
        String fwdName = readNestedString(msg.message, "fwd_from", "from_name");
        if (fwdName != null && !fwdName.isEmpty()) sb.append("Forwarded from: ").append(fwdName).append('\n');
        int reactTotal = countReactions(msg.message);
        if (reactTotal > 0) sb.append("Reactions: ").append(reactTotal).append('\n');
        boolean deleted = (msg.getFlags() & ShowDeletedMessages.FLAG_DELETED) != 0;
        sb.append("Deleted: ").append(deleted ? "Yes" : "No");

        final String report = sb.toString().trim();
        AlertDialog d = new AlertDialog(context);
        d.setTitle(Translator.get(Keys.MessageDetails));
        d.setMessage(report);
        d.setPositiveButton(Translator.get(Keys.Done), null);
        d.setNeutralButton("Copy", AlertDialog.click(() -> {
            try {
                android.content.ClipboardManager cm =
                        (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Message Details", report));
                android.widget.Toast.makeText(context, "Copied message details", android.widget.Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        }));
        d.show();
    }

    private static long readPeerId(Object obj, String field) {
        if (obj == null) return 0L;
        try {
            Object peer = obj.getClass().getField(field).get(obj);
            if (peer == null) return 0L;
            long uid = peer.getClass().getField("user_id").getLong(peer);
            if (uid != 0L) return uid;
            long cid = peer.getClass().getField("chat_id").getLong(peer);
            if (cid != 0L) return -cid;
            long chid = peer.getClass().getField("channel_id").getLong(peer);
            if (chid != 0L) return -chid;
        } catch (Throwable ignored) {
        }
        return 0L;
    }

    private static int readNestedInt(Object obj, String outer, String inner) {
        if (obj == null) return 0;
        try {
            Object o = obj.getClass().getField(outer).get(obj);
            return o == null ? 0 : o.getClass().getField(inner).getInt(o);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static String readNestedString(Object obj, String outer, String inner) {
        if (obj == null) return null;
        try {
            Object o = obj.getClass().getField(outer).get(obj);
            if (o == null) return null;
            Object v = o.getClass().getField(inner).get(o);
            return v instanceof String ? (String) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String describeMedia(Object msgObj) {
        if (msgObj == null) return "";
        try {
            Object media = msgObj.getClass().getField("media").get(msgObj);
            if (media == null) return "";
            String n = media.getClass().getSimpleName();
            if (n.contains("Empty")) return "";
            Object doc = null;
            try {
                doc = media.getClass().getField("document").get(media);
            } catch (Throwable ignored) {
            }
            if (doc != null) {
                long sz = doc.getClass().getField("size").getLong(doc);
                String szStr = AlbumFileSizes.formatBytes(sz);
                return "Document" + (szStr.isEmpty() ? "" : " (" + szStr + ")");
            }
            if (n.contains("Photo")) return "Photo";
            if (n.contains("Geo")) return "Location";
            if (n.contains("Contact")) return "Contact";
            if (n.contains("Poll")) return "Poll";
            return n.replace("TL_messageMedia", "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static int countReactions(Object msgObj) {
        if (msgObj == null) return 0;
        try {
            Object reactions = msgObj.getClass().getField("reactions").get(msgObj);
            if (reactions == null) return 0;
            Object results = reactions.getClass().getField("results").get(reactions);
            if (!(results instanceof java.util.List)) return 0;
            int total = 0;
            for (Object rc : (java.util.List<?>) results) {
                if (rc == null) continue;
                try {
                    total += rc.getClass().getField("count").getInt(rc);
                } catch (Throwable ignored) {
                }
            }
            return total;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int readIntField(Object obj, String field) {
        if (obj == null) return 0;
        try {
            return obj.getClass().getField(field).getInt(obj);
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
