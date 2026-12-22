package com.my.televip.features;

import android.util.SparseArray;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.ClientChecker;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.messages.MessageStorage;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;
import com.my.televip.virtuals.androidx.LongSparseArray;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.messenger.MessagesController;
import com.my.televip.virtuals.messenger.MessagesStorage;
import com.my.televip.virtuals.messenger.NotificationCenter;
import com.my.televip.virtuals.tgnet.TLRPC;
import com.my.televip.virtuals.ui.Cells.ChatMessageCell;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

public class ShowDeletedMessages {

    public static final int FLAG_DELETED = 1 << 31;

    private static final ThreadLocal<int[]> IN_OWN_DELETE = ThreadLocal.withInitial(() -> new int[1]);
    private static final java.util.Map<Long, Long> LAST_REINJECT_MS = new java.util.concurrent.ConcurrentHashMap<>();

    public static boolean isEnable = false;

    /** Switching it off takes effect at once: the hooks stay, and let everything through. */
    private static boolean enabled() {
        return ConfigManager.showDeletedMessages != null && ConfigManager.showDeletedMessages.isEnable();
    }

    public static void markMessagesDeletedForController(MessagesStorage messagesStorage, long dialogId, ArrayList<Integer> delMsg) {
        MessageStorage.markMessagesDeleted(messagesStorage, dialogId, delMsg);
    }

    public static void init()
    {
        try {
            if (ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER) != null) {
                Method[] messagesControllerMethods = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER).getDeclaredMethods();
                List<String> methodNames = new ArrayList<>();

                for (Method method : messagesControllerMethods)
                    if (method.getParameterCount() == 5 && method.getParameterTypes()[0] == ArrayList.class && method.getParameterTypes()[1] == ArrayList.class && method.getParameterTypes()[2] == ArrayList.class && method.getParameterTypes()[3] == boolean.class && method.getParameterTypes()[4] == int.class)
                        methodNames.add(method.getName());

                if (methodNames.size() != 1)
                    Logger.w("Failed to hook processUpdateArray! Reason: " + (methodNames.isEmpty() ? "No method found" : "Multiple methods found") + ", " + Utils.issue);
                else {
                    String methodName = methodNames.get(0);

                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER), methodName, ArrayList.class, ArrayList.class, ArrayList.class, boolean.class, int.class, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (!enabled()) return;
                            try {
                                MessagesController messagesController = new MessagesController(param.thisObject);
                                CopyOnWriteArrayList<Object> updates = new CopyOnWriteArrayList<>(Utils.castList(param.args[0], Object.class));
                                if (!updates.isEmpty()) {
                                    ArrayList<Object> newUpdates = new ArrayList<>();

                                    for (Object item : updates) {
                                        boolean updateDeleteChannelMessages;
                                        boolean updateDeleteMessages;
                                        if (!ClientChecker.isTgnetObfuscated()) {
                                            updateDeleteChannelMessages = item.getClass().getName().contains("TL_updateDeleteChannelMessages");
                                            updateDeleteMessages = item.getClass().getName().contains("TL_updateDeleteMessages");
                                        } else {
                                            updateDeleteChannelMessages = item.getClass().equals(ClassLoad.getClass(ClassNames.TL_UPDATE_DELETE_CHANNEL_MESSAGES));
                                            updateDeleteMessages = item.getClass().equals(ClassLoad.getClass(ClassNames.TL_UPDATE_DELETE_MESSAGES));
                                        }

                                        if (!updateDeleteChannelMessages && !updateDeleteMessages && !isSecretDeleteUpdate(item)) {
                                            newUpdates.add(item);
                                        }

                                        if (updateDeleteChannelMessages) {
                                            TLRPC.TL_updateDeleteChannelMessages channelMessages = new TLRPC.TL_updateDeleteChannelMessages(item);

                                            LongSparseArray dialogMessage = messagesController.getDialogMessage();

                                            ArrayList<Object> dialogMessages = dialogMessage.get(-channelMessages.getChannelID());
                                            if (dialogMessages != null) {
                                                for (final Object msgObj : dialogMessages) {
                                                    if (msgObj == null) continue;
                                                    TLRPC.Message owner = new MessageObject(msgObj).getMessageOwner();
                                                    if (owner != null && channelMessages.getMessages().contains(owner.getID())) {
                                                        owner.setFlags(owner.getFlags() | FLAG_DELETED);
                                                    }
                                                }
                                            }

                                            markMessagesDeletedForController(messagesController.getMessagesStorage(), -channelMessages.getChannelID(), channelMessages.getMessages());
                                            unpinIfDeleted(messagesController.getMessagesController(), -channelMessages.getChannelID(), channelMessages.getMessages());
                                        }

                                        if (updateDeleteMessages) {
                                            ArrayList<Integer> messages = new TLRPC.TL_updateDeleteMessages(item).getMessages();
                                            SparseArray<Object> dialogMessages = messagesController.getDialogMessagesByIds();
                                            for (int id : messages) {
                                                Object msgObj = dialogMessages.get(id);
                                                if (msgObj == null) {
                                                    continue;
                                                } else {
                                                    TLRPC.Message owner = new MessageObject(msgObj).getMessageOwner();
                                                    if (owner != null) owner.setFlags(owner.getFlags() | FLAG_DELETED);
                                                }
                                            }
                                            markMessagesDeletedForController(messagesController.getMessagesStorage(), 0, messages);
                                        }

                                    }
                                    param.args[0] = newUpdates;
                                }

                            } catch (Throwable throwable) {
                                Logger.e(throwable);
                            }
                        }
                    });
                }
            }

        } catch (Throwable e){
            Logger.e(e);
        }
    }

    /** Clears pinned_msg_id on a chat if its pinned message was deleted so the pinned bar moves on. */
    private static void unpinIfDeleted(Object mcObj, long dialogId, ArrayList<Integer> deletedIds) {
        if (mcObj == null || deletedIds == null || deletedIds.isEmpty() || dialogId >= 0) return;
        try {
            Method getChatFull = XReflect.findMethodExactIfExists(mcObj.getClass(), "getChatFull", long.class);
            if (getChatFull == null) return;
            Object info = getChatFull.invoke(mcObj, -dialogId);
            if (info == null) return;
            java.lang.reflect.Field pf = info.getClass().getField("pinned_msg_id");
            int pinnedId = pf.getInt(info);
            if (pinnedId > 0 && deletedIds.contains(pinnedId)) {
                pf.setInt(info, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isSecretDeleteUpdate(Object item) {
        if (item == null) return false;
        String n = item.getClass().getSimpleName();
        return n.contains("TL_decryptedMessageActionDeleteMessages")
                || n.contains("TL_decryptedMessageActionFlushHistory")
                || n.contains("TL_encryptedChatDiscarded");
    }

    public static void initProcessing() {
        try {
            if (!isEnable) {
                isEnable = true;

                Class<?> storageClass = ClassLoad.getClass(ClassNames.MESSAGES_STORAGE);
                Class<?>[] markParams = AutomationResolver.resolveObject("markMessagesAsDeleted", new Class<?>[]{long.class, java.util.ArrayList.class, boolean.class, boolean.class, int.class, int.class});
                Method markDeleted = XReflect.findMethodExactIfExists(storageClass,
                        AutomationResolver.resolve("MessagesStorage", "markMessagesAsDeleted", AutomationResolver.ResolverType.Method), markParams);
                if (markDeleted == null && storageClass != null) {
                    // iMe 13.4.7 appends a trailing ArrayList parameter.
                    Class<?>[] withList = Arrays.copyOf(markParams, markParams.length + 1);
                    withList[markParams.length] = ArrayList.class;
                    markDeleted = XReflect.findMethodExactIfExists(storageClass,
                            AutomationResolver.resolveOverload("MessagesStorage", "markMessagesAsDeletedJAZZIIA", "markMessagesAsDeleted"), withList);
                }
                if (markDeleted == null)
                    Logger.w("Failed to hook markMessagesAsDeleted! Reason: No method found, " + Utils.issue);
                else
                    HMethod.hookMethod(markDeleted, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (IN_OWN_DELETE.get()[0] == 0 && enabled()) {
                                param.setResult(null);
                            }
                        }
                    });

                Method removeDeletedMessagesFromNotifications = null;
                Class<?> ncClass = ClassLoad.getClass(ClassNames.NOTIFICATIONS_CONTROLLER);
                if (ncClass != null) {
                    for (Method method : ncClass.getDeclaredMethods())
                        if (method.getName().equals(AutomationResolver.resolve("NotificationsController", "removeDeletedMessagesFromNotifications", AutomationResolver.ResolverType.Method)))
                            removeDeletedMessagesFromNotifications = method;
                }

                if (removeDeletedMessagesFromNotifications == null)
                    Logger.w("Failed to hook removeDeletedMessagesFromNotifications! Reason: No method found, " + Utils.issue);
                else
                    HMethod.hookMethod(removeDeletedMessagesFromNotifications, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (enabled()) {
                                param.setResult(null);
                            }
                        }
                    });

                Class<?> messagesController = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER);
                Class<?>[] deleteParams = AutomationResolver.resolveObject("deleteMessages", new Class<?>[]{java.util.ArrayList.class,
                        java.util.ArrayList.class,
                        ClassLoad.getClass(ClassNames.TLRPC_ENCRYPTED_CHAT),
                        long.class,
                        boolean.class,
                        int.class,
                        boolean.class,
                        long.class,
                        ClassLoad.getClass(ClassNames.TL_OBJECT),
                        int.class,
                        boolean.class,
                        int.class});
                Method delete = XReflect.findMethodExactIfExists(messagesController,
                        AutomationResolver.resolve("MessagesController", "deleteMessages", AutomationResolver.ResolverType.Method), deleteParams);
                if (delete == null && messagesController != null) {
                    // Momogram 12.10.5 adds a completion callback at the end instead.
                    Class<?>[] withCallback = Arrays.copyOf(deleteParams, deleteParams.length + 1);
                    withCallback[deleteParams.length] = BiConsumer.class;
                    delete = XReflect.findMethodExactIfExists(messagesController,
                            AutomationResolver.resolveOverload("MessagesController", "deleteMessagesAAOJZIZJOIZIB", "deleteMessages"), withCallback);
                }
                if (delete == null && messagesController != null) {
                    // iMe 13.4.7 adds two Runnable callbacks at the end instead.
                    Class<?>[] withRunnables = Arrays.copyOf(deleteParams, deleteParams.length + 2);
                    withRunnables[deleteParams.length] = Runnable.class;
                    withRunnables[deleteParams.length + 1] = Runnable.class;
                    delete = XReflect.findMethodExactIfExists(messagesController,
                            AutomationResolver.resolveOverload("MessagesController", "deleteMessagesAAOJZIZJOIZIRR", "deleteMessages"), withRunnables);
                }
                if (delete == null)
                    Logger.w("Failed to hook deleteMessages! Reason: No method found, " + Utils.issue);
                else
                    HMethod.hookMethod(delete, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            IN_OWN_DELETE.get()[0]++;
                        }

                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            int[] depth = IN_OWN_DELETE.get();
                            if (depth[0] > 0) depth[0]--;
                        }
                    });

                HMethod.hookMethod(ClassLoad.getClass(ClassNames.NOTIFICATION_CENTER), AutomationResolver.resolve("NotificationCenter", "postNotificationName", AutomationResolver.ResolverType.Method), AutomationResolver.merge(AutomationResolver.resolveObject("postNotificationName", new Class<?>[]{int.class, Object[].class}), new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (IN_OWN_DELETE.get()[0] == 0 && enabled()) {
                            Integer id = null;
                            for (Object arg : param.args) {
                                if (arg instanceof Integer) {
                                    id = (Integer) arg;
                                    break;
                                }
                            }
                            if (id != null && id == NotificationCenter.getMessagesDeleted()) {
                                param.setResult(null);
                            }
                        }
                    }
                }));

                // Re-inject archived deleted messages after busy-group history reloads.
                Class<?> storageCls = ClassLoad.getClass(ClassNames.MESSAGES_STORAGE);
                if (storageCls != null) {
                    SaveEditsHistory.hookTolerant(true,
                            storageCls,
                            AutomationResolver.resolve("MessagesStorage", "putMessages", AutomationResolver.ResolverType.Method),
                            AutomationResolver.resolveObject("putMessages", new Class<?>[]{
                                    ClassLoad.getClass(ClassNames.TL_MESSAGES_MESSAGES), long.class, int.class, int.class, boolean.class, int.class, long.class}),
                            new AbstractMethodHook() {
                                @Override
                                protected void afterMethod(MethodHookParam param) {
                                    if (!enabled()) return;
                                    try {
                                        long dialogId = 0L;
                                        for (Object arg : param.args) {
                                            if (arg instanceof Long) {
                                                dialogId = (Long) arg;
                                                break;
                                            }
                                        }
                                        if (dialogId == 0L) return;
                                        long now = System.currentTimeMillis();
                                        Long prev = LAST_REINJECT_MS.get(dialogId);
                                        if (prev != null && now - prev < 10_000L) return;
                                        LAST_REINJECT_MS.put(dialogId, now);
                                        android.content.Context app = com.my.televip.application.ApplicationLoaderHook.getApplicationContext();
                                        if (app == null) return;
                                        final long targetDid = dialogId;
                                        MessageStorage.getStorage().post(() -> {
                                            try {
                                                java.util.List<com.my.televip.Database.DeletedMessageDatabase.Record> all =
                                                        com.my.televip.Database.DeletedMessageDatabase.get(app).getAllRecords();
                                                java.util.List<com.my.televip.Database.DeletedMessageDatabase.Record> matching = new ArrayList<>();
                                                for (com.my.televip.Database.DeletedMessageDatabase.Record r : all) {
                                                    if (r.dialogId == targetDid) matching.add(r);
                                                }
                                                if (!matching.isEmpty()) {
                                                    MessageStorage.reinjectDeletedMessages(matching);
                                                }
                                            } catch (Throwable ignored) {
                                            }
                                        });
                                    } catch (Throwable ignored) {
                                    }
                                }
                            });
                }

                ShowDeletedMessages.init();
            }
        } catch (Throwable e) {
            Logger.e(e);
        }

        if (enabled() && !ChatMessageCell.isEnable)
            ChatMessageCell.init();

    }

}