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
        int dateSec = readIntField(msg.message, "date");
        if (dateSec > 0) sb.append("Sent: ").append(fmt.format(new Date(dateSec * 1000L))).append('\n');
        int editSec = readIntField(msg.message, "edit_date");
        if (editSec > 0) sb.append("Edited: ").append(fmt.format(new Date(editSec * 1000L))).append('\n');
        int views = readIntField(msg.message, "views");
        if (views > 0) sb.append("Views: ").append(views).append('\n');
        int forwards = readIntField(msg.message, "forwards");
        if (forwards > 0) sb.append("Forwards: ").append(forwards).append('\n');
        boolean deleted = (msg.getFlags() & ShowDeletedMessages.FLAG_DELETED) != 0;
        sb.append("Deleted: ").append(deleted ? "Yes" : "No").append('\n');

        AlertDialog d = new AlertDialog(context);
        d.setTitle(Translator.get(Keys.MessageDetails));
        d.setMessage(sb.toString().trim());
        d.setPositiveButton(Translator.get(Keys.Done), null);
        d.show();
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
