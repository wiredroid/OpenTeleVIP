package com.my.televip.features;

import android.content.Context;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.ui.ChatActivity;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Cleans up the long-press context menu on kept deleted messages so server-dependent actions
 * (Reply, Forward, Edit, Pin, Copy Link, Report, Repeat) are hidden while Copy, Delete, Save,
 * Share and Translate remain available.
 */
public final class DeletedMessageMenu {

    private static volatile boolean initialized = false;

    private DeletedMessageMenu() {
    }

    public static void init(Context context) {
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
                            try {
                                ChatActivity chat = new ChatActivity(param.thisObject);
                                MessageObject mo = chat.getSelectedObject();
                                if (mo == null || mo.getMessageOwner() == null) return;
                                if ((mo.getMessageOwner().getFlags() & ShowDeletedMessages.FLAG_DELETED) == 0) return;

                                SaveEditsHistory.MenuLists lists = SaveEditsHistory.extractMenuLists(param.args);
                                if (lists == null) return;

                                for (int i = lists.items.size() - 1; i >= 0; i--) {
                                    int opt = i < lists.options.size() && lists.options.get(i) != null ? lists.options.get(i) : -1;
                                    CharSequence label = lists.items.get(i);
                                    String lower = label == null ? "" : label.toString().toLowerCase(Locale.US);
                                    if (isServerOption(opt) || isServerAction(lower)) {
                                        lists.items.remove(i);
                                        if (i < lists.options.size()) lists.options.remove(i);
                                        if (lists.icons != null && i < lists.icons.size()) lists.icons.remove(i);
                                    }
                                }
                            } catch (Throwable t) {
                                Logger.e(t);
                            }
                        }
                    });
            guardTranslateController();
            hideReactionBarOnDeleted();
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    /** Hides the reaction bar on kept deleted messages because reactions require the server. */
    private static void hideReactionBarOnDeleted() {
        try {
            Class<?> rcl = com.my.televip.reflect.XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.ui.Components.ReactionsContainerLayout"),
                    com.my.televip.utils.Utils.classLoader);
            Class<?> moCls = ClassLoad.getClass(ClassNames.MESSAGE_OBJECT);
            if (rcl == null || moCls == null) return;
            String setMsgName = AutomationResolver.resolve(
                    "ReactionsContainerLayout", "setMessage", AutomationResolver.ResolverType.Method);
            Class<?> chatFullCls = com.my.televip.reflect.XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.tgnet.TLRPC$ChatFull"),
                    com.my.televip.utils.Utils.classLoader);
            java.lang.reflect.Method setMsg = chatFullCls != null
                    ? com.my.televip.reflect.XReflect.findMethodExactIfExists(rcl, setMsgName, moCls, chatFullCls, boolean.class)
                    : null;
            if (setMsg == null) {
                for (java.lang.reflect.Method m : rcl.getDeclaredMethods()) {
                    if (setMsgName.equals(m.getName()) && m.getParameterCount() >= 1
                            && m.getParameterTypes()[0] == moCls) {
                        setMsg = m;
                        break;
                    }
                }
            }
            if (setMsg == null) {
                for (java.lang.reflect.Method m : rcl.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (m.getReturnType() == void.class && p.length == 3
                            && p[0] == moCls && p[2] == boolean.class) {
                        setMsg = m;
                        break;
                    }
                }
            }
            if (setMsg != null) {
                HMethod.hookMethod(setMsg, new AbstractMethodHook() {
                    @Override
                    protected void afterMethod(MethodHookParam param) {
                        if (!(param.thisObject instanceof android.view.View) || param.args[0] == null) return;
                        try {
                            android.view.View view = (android.view.View) param.thisObject;
                            MessageObject mo = new MessageObject(param.args[0]);
                            boolean deleted = mo.getMessageOwner() != null
                                    && (mo.getMessageOwner().getFlags() & ShowDeletedMessages.FLAG_DELETED) != 0;
                            if (deleted) {
                                view.setTag(0x5456444C, Boolean.TRUE);
                                view.setVisibility(android.view.View.GONE);
                            } else if (Boolean.TRUE.equals(view.getTag(0x5456444C))) {
                                view.setTag(0x5456444C, null);
                                view.setVisibility(android.view.View.VISIBLE);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    /** Prevents TranslateController crashes when translating kept deleted messages (e.g. Nekogram). */
    private static void guardTranslateController() {
        try {
            Class<?> tc = com.my.televip.reflect.XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.TranslateController"),
                    com.my.televip.utils.Utils.classLoader);
            if (tc == null) return;
            for (java.lang.reflect.Method m : tc.getDeclaredMethods()) {
                String n = m.getName();
                if ("poll".equals(n) || "pushToTranslate".equals(n)) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (param.getThrowable() != null) {
                                Logger.w("TranslateController guard swallowed error in " + n + ": " + param.getThrowable());
                                param.setResult(null);
                            }
                        }
                    });
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Language-independent Telegram ChatActivity OPTION_* IDs that require a live server message. */
    public static boolean isServerOption(int opt) {
        return opt == 2   // OPTION_FORWARD
                || opt == 8   // OPTION_REPLY
                || opt == 12  // OPTION_EDIT
                || opt == 13  // OPTION_PIN
                || opt == 14  // OPTION_UNPIN
                || opt == 22  // OPTION_COPY_LINK
                || opt == 23  // OPTION_REPORT_CHAT
                || opt == 28  // OPTION_STATISTICS
                || opt == 115; // OPTION_VIEW_STATISTICS
    }

    private static boolean isServerAction(String lower) {
        return lower.equals("reply") || lower.equals("forward") || lower.equals("edit")
                || lower.equals("pin") || lower.equals("unpin") || lower.equals("copy link")
                || lower.equals("report") || lower.equals("repeat") || lower.startsWith("forward ");
    }
}
