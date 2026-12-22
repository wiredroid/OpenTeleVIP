package com.my.televip.features;


import com.my.televip.Class.ClassNames;
import com.my.televip.ClientChecker;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.Class.ClassLoad;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.logging.Logger;

public class RemovesContentSaving {

    public static boolean isEnable = false;
    private static final ThreadLocal<Boolean> BYPASS = new ThreadLocal<>();

    /** Temporarily bypasses noforwards spoofing so RestrictedForwarder can detect real server restrictions. */
    public static void setBypass(boolean bypass) {
        if (bypass) BYPASS.set(Boolean.TRUE);
        else BYPASS.remove();
    }

    private static boolean active() {
        return !Boolean.TRUE.equals(BYPASS.get())
                && ConfigManager.removesContentSaving != null
                && ConfigManager.removesContentSaving.isEnable();
    }

    public static void init() {
        try {
            if (!isEnable) {
                isEnable = true;

                if (ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER) != null) {
                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER), AutomationResolver.resolve("MessagesController", "isChatNoForwards", AutomationResolver.ResolverType.Method), AutomationResolver.merge(AutomationResolver.resolveObject("isChatNoForwards", new Class<?>[]{ClassLoad.getClass(ClassNames.TLRPC_CHAT)}), new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (active())
                                param.setResult(false);
                        }
                    }));
                    // Telegram 12.5+/13.2+ private-chat Disable Sharing checks (all overloads):
                    Class<?> mcCls = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER);
                    String peerNoFwd = AutomationResolver.resolve("MessagesController", "isPeerNoForwards", AutomationResolver.ResolverType.Method);
                    for (java.lang.reflect.Method m : mcCls.getDeclaredMethods()) {
                        String n = m.getName();
                        boolean match = "isPeerNoForwards".equals(n) || "isUserNoForwards".equals(n)
                                || (peerNoFwd.equals(n) && m.getReturnType() == boolean.class
                                        && m.getParameterCount() == 1 && m.getParameterTypes()[0] == long.class);
                        if (match) {
                            HMethod.hookMethod(m, new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (active()) {
                                        param.setResult(false);
                                    }
                                }
                            });
                        }
                    }
                }

                // Clear WindowManager.LayoutParams.FLAG_SECURE so screenshots work in restricted chats.
                try {
                    HMethod.hookMethod(android.view.Window.class, "setFlags", int.class, int.class, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (ConfigManager.removesContentSaving != null && ConfigManager.removesContentSaving.isEnable()) {
                                int flags = (int) param.args[0];
                                int mask = (int) param.args[1];
                                if ((mask & android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0) {
                                    param.args[0] = flags & ~android.view.WindowManager.LayoutParams.FLAG_SECURE;
                                }
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }

                if (ClassLoad.getClass(ClassNames.CHAT_ACTIVITY) != null && !ClientChecker.check(ClientChecker.ClientType.NagramXF)) {
                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.CHAT_ACTIVITY), AutomationResolver.resolve("ChatActivity", "hasSelectedNoforwardsMessage", AutomationResolver.ResolverType.Method), new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (active())
                                param.setResult(false);
                        }
                    });
                }

                if (ClassLoad.getClass(ClassNames.MESSAGE_OBJECT) != null) {
                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.MESSAGE_OBJECT), AutomationResolver.resolve("MessageObject", "canForwardMessage", AutomationResolver.ResolverType.Method), new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (ConfigManager.removesContentSaving != null && ConfigManager.removesContentSaving.isEnable())
                                param.setResult(true);
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

}
