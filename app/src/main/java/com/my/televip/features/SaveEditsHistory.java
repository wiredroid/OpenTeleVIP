package com.my.televip.features;

import android.content.Context;
import android.text.method.ScrollingMovementMethod;
import android.widget.ScrollView;
import android.widget.TextView;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.ClientChecker;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.Database.MessageDatabase;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.calendar.ConverterCalendar;
import com.my.televip.diagnostics.HookHealth;
import com.my.televip.hooks.HMethod;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.virtuals.ActionBar.AlertDialog;
import com.my.televip.virtuals.SQLite.SQLiteCursor;
import com.my.televip.virtuals.SQLite.SQLiteDatabase;
import com.my.televip.virtuals.SettingsIconResolver;
import com.my.televip.virtuals.Theme;
import com.my.televip.virtuals.messenger.BaseController;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.messenger.MessagesStorage;
import com.my.televip.virtuals.messenger.UserConfig;
import com.my.televip.virtuals.tgnet.NativeByteBuffer;
import com.my.televip.virtuals.tgnet.TLRPC;
import com.my.televip.virtuals.ui.BaseFragment;
import com.my.televip.virtuals.ui.ChatActivity;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Locale;

public class SaveEditsHistory {

    private static MessageDatabase messageDatabase;

    public static boolean isEnable = false;

    static final class MenuLists {
        final ArrayList<Integer> icons;
        final ArrayList<CharSequence> items;
        final ArrayList<Integer> options;
        final boolean addIcon;

        MenuLists(ArrayList<Integer> icons, ArrayList<CharSequence> items, ArrayList<Integer> options, boolean addIcon) {
            this.icons = icons;
            this.items = items;
            this.options = options;
            this.addIcon = addIcon;
        }
    }

    @SuppressWarnings("unchecked")
    static MenuLists extractMenuLists(Object[] args) {
        if (args == null) return null;
        boolean telegraph = ClientChecker.check(ClientChecker.ClientType.Telegraph);
        int base = telegraph ? 2 : 1;
        if (args.length <= base + 2) return null;
        Object aIcons = args[base];
        Object aItems = args[base + 1];
        Object aOptions = args[base + 2];
        if (!(aItems instanceof ArrayList) || !(aOptions instanceof ArrayList)) return null;
        ArrayList<Integer> icons = aIcons instanceof ArrayList ? (ArrayList<Integer>) aIcons : null;
        boolean addIcon = icons != null && !ClientChecker.check(ClientChecker.ClientType.Nagram);
        return new MenuLists(icons, (ArrayList<CharSequence>) aItems, (ArrayList<Integer>) aOptions, addIcon);
    }

    private static Context activeContext(Context fallback) {
        Context ctx = com.my.televip.settings.controller.SettingsController.currentContext();
        return ctx != null ? ctx : fallback;
    }

    private static boolean enabled() {
        return ConfigManager.saveEditsHistory != null && ConfigManager.saveEditsHistory.isEnable();
    }

    public static void init(Context context) {
        try {
            if (!isEnable) {
                isEnable = true;
                messageDatabase = MessageDatabase.get(context);

                if (ClassLoad.getClass(ClassNames.CHAT_ACTIVITY) != null) {

                    hookTolerant(false,
                            ClassLoad.getClass(ClassNames.CHAT_ACTIVITY), AutomationResolver.resolve("ChatActivity", "fillMessageMenu", AutomationResolver.ResolverType.Method), AutomationResolver.resolveObject("fillMessageMenu", new Class<?>[]{ClassLoad.getClass(ClassNames.MESSAGE_OBJECT), ArrayList.class, ArrayList.class, ArrayList.class}), new AbstractMethodHook() {
                                @Override
                                protected void afterMethod(MethodHookParam param) {
                                    if (enabled()) {
                                        ChatActivity chatActivity = new ChatActivity(param.thisObject);

                                        if (chatActivity.getSelectedObject() != null) {
                                            MessageObject messageObject = chatActivity.getSelectedObject();

                                            if (messageObject.getMessageOwner() != null) {

                                                TLRPC.Message message = messageObject.getMessageOwner();
                                                if (message != null && message.getID() > 0) {
                                                    long account = accountOf(param.thisObject);
                                                    long dialogId = getDialogId(message);

                                                    if (dialogId != 0 && messageDatabase.getMessage(account, dialogId, message.getID()) != null) {
                                                        MenuLists lists = extractMenuLists(param.args);
                                                        if (lists != null && !lists.options.contains(8353847)) {
                                                            lists.items.add(Translator.get(Keys.EditsHistory));
                                                            lists.options.add(8353847);
                                                            if (lists.addIcon) {
                                                                lists.icons.add(SettingsIconResolver.getIconSettings(activeContext(context)));
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            });

                    HMethod.hookMethod(
                            ClassLoad.getClass(ClassNames.CHAT_ACTIVITY), AutomationResolver.resolve("ChatActivity", "processSelectedOption", AutomationResolver.ResolverType.Method), AutomationResolver.merge(AutomationResolver.resolveObject("processSelectedOption", new Class<?>[]{int.class}), new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (enabled()) {
                                        int option = (int) param.args[0];
                                        ChatActivity chatActivity = new ChatActivity(param.thisObject);

                                        if (option == 8353847) {

                                            if (chatActivity.getSelectedObject() != null) {
                                                MessageObject messageObject = chatActivity.getSelectedObject();

                                                if (messageObject.getMessageOwner() != null) {

                                                    TLRPC.Message message = messageObject.getMessageOwner();
                                                    long account = accountOf(param.thisObject);
                                                    long dialogId = getDialogId(message);
                                                    if (message.message != null && message.getID() > 0 && message.getMessage() != null) {

                                                        if (dialogId != 0 && messageDatabase.searchMessage(account, dialogId, message.getID())) {
                                                            Context active = activeContext(context);
                                                            AlertDialog alertDialog = new AlertDialog(active);
                                                            alertDialog.setTitle(Translator.get(Keys.EditsHistory));

                                                            TextView textView = new TextView(active);

                                                            int maxMsgCount = messageDatabase.getMaxMessageCount(account, dialogId, message.getID());

                                                            StringBuilder builder = new StringBuilder();

                                                            if (maxMsgCount > 1) {

                                                                for (int i = 1; i <= maxMsgCount; i++) {

                                                                    String msg = messageDatabase.getMessage(account, dialogId, message.getID(), i);

                                                                    if (msg != null) {

                                                                        long messageDate = messageDatabase.getMessageDate(account, dialogId, message.getID(), i);

                                                                        if (builder.length() > 0) builder.append("\n");
                                                                        if (messageDate != 0) {
                                                                            String date = ConverterCalendar.formatDate(messageDate);

                                                                            builder.append(Translator.get(Keys.Message)).append(i).append(" ").append(date).append("\n");
                                                                        }
                                                                        builder.append(msg).append("\n");
                                                                    }
                                                                }
                                                            } else {
                                                                long messageDate = messageDatabase.getMessageDate(account, dialogId, message.getID(), 1);

                                                                if (messageDate != 0) {
                                                                    String date = ConverterCalendar.formatDate(messageDate);

                                                                    builder.append(date).append("\n");
                                                                }
                                                                builder.append(messageDatabase.getMessage(account, dialogId, message.getID()));
                                                            }

                                                            textView.setText(builder.toString());
                                                            textView.setPadding(32, 32, 32, 32);
                                                            textView.setTextSize(16);
                                                            textView.setTextColor(Theme.getTextColor());
                                                            textView.setMovementMethod(new ScrollingMovementMethod());
                                                            textView.setTextIsSelectable(true);

                                                            ScrollView scrollView = new ScrollView(active);
                                                            scrollView.addView(textView);
                                                            alertDialog.setView(scrollView);
                                                            alertDialog.setPositiveButton(Translator.get(Keys.Done), null);
                                                            alertDialog.show();
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }));
                }

                if (ClassLoad.getClass(ClassNames.MESSAGES_STORAGE) != null) {
                    hookTolerant(true,
                            ClassLoad.getClass(ClassNames.MESSAGES_STORAGE), AutomationResolver.resolve("MessagesStorage", "putMessages", AutomationResolver.ResolverType.Method), AutomationResolver.resolveObject("putMessages", new Class<?>[]{ClassLoad.getClass(ClassNames.TL_MESSAGES_MESSAGES), long.class, int.class, int.class, boolean.class, int.class, long.class}), new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (enabled()) {
                                        // R8 groups the parameters by type in some builds (Nagram, Nekogram 12.10.5+),
                                        // keeping their order within a type: load_type is still the first int.
                                        Integer load_type = null;
                                        Object messagesObject = null;
                                        Class<?> messagesClass = ClassLoad.getClass(ClassNames.TL_MESSAGES_MESSAGES);
                                        for (Object arg : param.args) {
                                            if (load_type == null && arg instanceof Integer) load_type = (Integer) arg;
                                            else if (messagesObject == null && messagesClass != null && messagesClass.isInstance(arg)) messagesObject = arg;
                                        }

                                        if (load_type != null && load_type == -2) {
                                            Object messagesStorageObject = param.thisObject;

                                            if (messagesObject != null) {
                                                // Read on the storage queue, just ahead of the write the client
                                                // queues next, and never from the caller's (often the main)
                                                // thread, where it raced the client's own database work.
                                                final Object edited = messagesObject;
                                                MessagesStorage messagesStorage = new MessagesStorage(messagesStorageObject);
                                                messagesStorage.getStorageQueue().postRunnable(() -> saveOldTexts(messagesStorageObject, edited));
                                            }
                                        }
                                    }
                                }
                            });
                }

                // Capture group/offline edits inside MessagesController#processUpdateArray
                Class<?> mcClass = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER);
                if (mcClass != null) {
                    for (Method m : mcClass.getDeclaredMethods()) {
                        Class<?>[] p = m.getParameterTypes();
                        if (p.length == 5 && p[0] == ArrayList.class && p[1] == ArrayList.class
                                && p[2] == ArrayList.class && p[3] == boolean.class && p[4] == int.class) {
                            HMethod.hookMethod(m, new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (!enabled()) return;
                                    try {
                                        ArrayList<?> updates = (ArrayList<?>) param.args[0];
                                        if (updates == null || updates.isEmpty()) return;
                                        for (Object u : updates) {
                                            if (u == null) continue;
                                            String n = u.getClass().getSimpleName();
                                            if (!n.contains("TL_updateEditMessage") && !n.contains("TL_updateEditChannelMessage")) continue;
                                            Object msgObj = u.getClass().getField("message").get(u);
                                            if (msgObj == null) continue;
                                            TLRPC.Message msg = new TLRPC.Message(msgObj);
                                            long dialogId = getDialogId(msg);
                                            int msgId = msg.getID();
                                            if (dialogId == 0 || msgId <= 0) continue;
                                            Object mcObj = param.thisObject;
                                            long clientUserId = new BaseController(mcObj).getUserConfig().getClientUserId();
                                            MessagesStorage ms = new com.my.televip.virtuals.messenger.MessagesController(mcObj).getMessagesStorage();
                                            if (ms != null) {
                                                ms.getStorageQueue().postRunnable(() -> saveSingleOldText(ms, clientUserId, dialogId, msgId, msg.getMessage()));
                                            }
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                }
                            });
                            break;
                        }
                    }
                }

                // Capture edits the user makes to their own outgoing messages (unobfuscated builds)
                Class<?> smhClass = XReflect.findClassIfExists(
                        AutomationResolver.resolve("org.telegram.messenger.SendMessagesHelper"),
                        com.my.televip.utils.Utils.classLoader);
                if (smhClass != null) {
                    for (Method m : smhClass.getDeclaredMethods()) {
                        if (!"editMessage".equals(m.getName())) continue;
                        HMethod.hookMethod(m, new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                if (!enabled() || param.args == null) return;
                                try {
                                    Class<?> moClass = ClassLoad.getClass(ClassNames.MESSAGE_OBJECT);
                                    for (Object arg : param.args) {
                                        if (arg != null && moClass != null && moClass.isInstance(arg)) {
                                            MessageObject mo = new MessageObject(arg);
                                            TLRPC.Message owner = mo.getMessageOwner();
                                            if (owner != null && owner.getID() > 0 && owner.getMessage() != null) {
                                                long dialogId = getDialogId(owner);
                                                long clientUserId = new BaseController(param.thisObject).getUserConfig().getClientUserId();
                                                if (dialogId != 0) {
                                                    messageDatabase.addMessage(clientUserId, dialogId, owner.getID(), owner.getMessage());
                                                }
                                            }
                                            break;
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                    }
                }

                // Capture outgoing edits across both R8-obfuscated and unobfuscated builds via TL_messages_editMessage
                Class<?> cmClass = ClassLoad.getClass(ClassNames.CONNECTIONS_MANAGER);
                if (cmClass != null) {
                    HMethod.hookMethod(cmClass,
                            AutomationResolver.resolve("ConnectionsManager", "sendRequestInternal", AutomationResolver.ResolverType.Method),
                            AutomationResolver.merge(AutomationResolver.resolveObject("sendRequestInternal",
                                    new Class<?>[]{ClassLoad.getClass(ClassNames.TL_OBJECT), ClassLoad.getClass(ClassNames.REQUEST_DELEGATE),
                                            ClassLoad.getClass(ClassNames.REQUEST_DELEGATE_TIMESTAMP), ClassLoad.getClass(ClassNames.QUICK_ACK_DELEGATE),
                                            ClassLoad.getClass(ClassNames.WRITE_TO_SOCKET_DELEGATE), int.class, int.class, int.class, boolean.class, int.class}),
                                    new AbstractMethodHook() {
                                        @Override
                                        protected void beforeMethod(MethodHookParam param) {
                                            if (!enabled() || param.args == null || param.args.length == 0) return;
                                            Object req = param.args[0];
                                            if (req == null || !req.getClass().getSimpleName().contains("TL_messages_editMessage")) return;
                                            try {
                                                Object peerObj = XReflect.getObjectField(req, "peer");
                                                if (peerObj == null) return;
                                                TLRPC.InputPeer ip = new TLRPC.InputPeer(peerObj);
                                                long dialogId = 0L;
                                                if (ip.getUser_id() != 0L) dialogId = ip.getUser_id();
                                                else if (ip.getChat_id() != 0L) dialogId = -ip.getChat_id();
                                                else if (ip.getChannel_id() != 0L) dialogId = -ip.getChannel_id();
                                                int msgId = XReflect.getIntField(req, "id");
                                                Object msgObj = XReflect.getObjectField(req, "message");
                                                String newText = msgObj instanceof String ? (String) msgObj : null;
                                                if (dialogId == 0L || msgId <= 0 || newText == null) return;
                                                int account = UserConfig.getSelectedAccount();
                                                long clientUserId = new BaseController(param.thisObject).getUserConfig().getClientUserId();
                                                com.my.televip.virtuals.messenger.MessagesController mcWrap =
                                                        com.my.televip.virtuals.messenger.MessagesController.getInstance(account);
                                                if (mcWrap == null || mcWrap.getMessagesController() == null) return;
                                                MessagesStorage ms = mcWrap.getMessagesStorage();
                                                if (ms != null) {
                                                    final long fid = dialogId;
                                                    final int fmid = msgId;
                                                    final String ftext = newText;
                                                    ms.getStorageQueue().postRunnable(() -> saveSingleOldText(ms, clientUserId, fid, fmid, ftext));
                                                }
                                            } catch (Throwable ignored) {
                                            }
                                        }
                                    }));
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    /** Keeps the stored text of a single edited message when its text changed. */
    private static void saveSingleOldText(MessagesStorage messagesStorage, long clientUserId,
                                          long dialogId, int msgId, String newText) {
        if (newText == null || messageDatabase == null) return;
        SQLiteCursor cursor = null;
        try {
            SQLiteDatabase sqLiteDatabase = messagesStorage.getDatabase();
            cursor = sqLiteDatabase.queryFinalized(String.format(Locale.US,
                    "SELECT data FROM messages_v2 WHERE mid = %d AND uid = %d", msgId, dialogId), new Object[]{});
            if (!cursor.next()) return;
            NativeByteBuffer data = cursor.byteBufferValue(0);
            if (data.nativeByteBuffer == null) return;
            TLRPC.Message oldMessage = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
            if (oldMessage != null) oldMessage.readAttachPath(data, clientUserId);
            data.reuse();
            if (oldMessage != null && oldMessage.getMessage() != null && !oldMessage.getMessage().equals(newText)) {
                messageDatabase.addMessage(clientUserId, dialogId, msgId, oldMessage.getMessage());
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) cursor.dispose();
        }
    }

    /** Keeps the stored text of each edited message that the edit changes. */
    private static void saveOldTexts(Object messagesStorageObject, Object messagesObject) {
        try {
            MessagesStorage messagesStorage = new MessagesStorage(messagesStorageObject);
            TLRPC.messages_Messages messages = new TLRPC.messages_Messages(messagesObject);
            long clientUserId = new BaseController(messagesStorageObject).getUserConfig().getClientUserId();
            SQLiteDatabase sqLiteDatabase = messagesStorage.getDatabase();
            ArrayList<Object> list = messages.getMessages();
            for (int a = 0, count = list.size(); a < count; a++) {
                TLRPC.Message message = new TLRPC.Message(list.get(a));
                SQLiteCursor cursor = null;
                try {
                    cursor = sqLiteDatabase.queryFinalized(String.format(Locale.US, "SELECT data FROM messages_v2 WHERE mid = %d AND uid = %d", message.getID(), MessageObject.getDialogId(message)), new Object[]{});
                    if (!cursor.next()) continue;
                    NativeByteBuffer data = cursor.byteBufferValue(0);
                    if (data.nativeByteBuffer == null) continue;
                    TLRPC.Message oldMessage = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    oldMessage.readAttachPath(data, clientUserId);
                    data.reuse();
                    long dialogId = getDialogId(message);
                    if (oldMessage.getMessage() != null && message.getMessage() != null
                            && !oldMessage.getMessage().equals(message.getMessage()) && dialogId != 0) {
                        messageDatabase.addMessage(clientUserId, dialogId, oldMessage.getID(), oldMessage.getMessage());
                    }
                } catch (Throwable t) {
                    Logger.e(t);
                } finally {
                    // A cursor left open keeps its statement, and the read it holds, alive.
                    if (cursor != null) cursor.dispose();
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    /**
     * Hooks {@code name} with these parameters, or - when a build has changed them - the one
     * method of that name taking them in another order ({@code anyOrder}, for a hook that reads
     * its arguments by type) or followed by more (a fork's extra parameter: Momogram's
     * fillMessageMenu). Anything else is left to the usual lookup, which reports it.
     */
    static void hookTolerant(boolean anyOrder, Class<?> owner, String name, Class<?>[] params, AbstractMethodHook hook) {
        if (owner == null) return;
        Method method = XReflect.findMethodExactIfExists(owner, name, params);
        if (method == null) {
            method = anyOrder ? XReflect.findMethodAnyOrderIfExists(owner, name, params)
                    : XReflect.findMethodWithMoreParamsIfExists(owner, name, params);
            if (method != null) Logger.l("signature differs, hooking " + method);
        }
        if (method != null) {
            HMethod.hookMethod(method, hook);
            HookHealth.resolved();
        } else {
            HMethod.hookMethod(owner, name, AutomationResolver.merge(params, hook));
        }
    }

    /** The user id of the account whose chat is open, so two accounts' histories never mix. */
    private static long accountOf(Object chatActivity) {
        try {
            return new BaseFragment(chatActivity).getUserConfig().getClientUserId();
        } catch (Throwable t) {
            Logger.e(t);
            return 0;
        }
    }

    /** TL_message's "out" flag: the account sent it. */
    private static final int MESSAGE_OUT = 1 << 1;

    /**
     * The chat a message is in, as the client numbers dialogs: a user's id for a private chat,
     * minus the group's or channel's id for the others. Message ids are only unique within that
     * chat (and, for private chats and small groups, the account), so history is kept per chat.
     * Worked out from the message itself: MessageObject.getDialogId is mis-mapped on some renamed
     * builds (Nekogram 12.10.5).
     */
    private static long getDialogId(TLRPC.Message message) {
        try {
            TLRPC.Peer peer = message.getPeer_id();
            if (!peer.isEmpty()) {
                if (peer.getChat_id() != 0) return -peer.getChat_id();
                if (peer.getChannel_id() != 0) return -peer.getChannel_id();
                if (peer.getUser_id() != 0) {
                    if ((message.getFlags() & MESSAGE_OUT) != 0) return peer.getUser_id();
                    long sender = getDialogId(message.getFrom_id());
                    return sender != 0 ? sender : peer.getUser_id();
                }
            }
        } catch (Throwable t) {
            // A build where peer_id is not mapped: the sender still tells most chats apart.
        }
        try {
            return getDialogId(message.getFrom_id());
        } catch (Throwable t) {
            return 0;
        }
    }

    /** A user's id, or minus a group's or channel's id. */
    private static long getDialogId(TLRPC.Peer peer) {
        if (peer == null || peer.isEmpty()) return 0;
        if (peer.getUser_id() != 0) return peer.getUser_id();
        if (peer.getChat_id() != 0) return -peer.getChat_id();
        if (peer.getChannel_id() != 0) return -peer.getChannel_id();
        return 0;
    }

}
