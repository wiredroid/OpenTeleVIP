package com.my.televip.features;

import com.my.televip.Class.ClassNames;
import com.my.televip.ClientChecker;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.utils.Utils;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.Class.ClassLoad;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.logging.Logger;

import com.my.televip.reflect.XReflect;

public class TelePremium {

    public static boolean isEnable = false;

    /** Set while a download starts, so isPremium answers for the account itself there. */
    private static final ThreadLocal<int[]> IN_DOWNLOAD_START = ThreadLocal.withInitial(() -> new int[1]);

    /**
     * A download asks isPremium how many connections to open: 8 for Premium, 2 otherwise. Told
     * yes for an account without Premium, it opened 8, which Telegram's servers answer with waits:
     * a 67 MB file took 23-27 s instead of 19-21 s on Nekogram. Downloads get the real answer.
     */
    private static void keepDownloadsAsTheAccount() {
        Class<?> operation = ClassLoad.getClass(ClassNames.FILE_LOAD_OPERATION);
        if (operation == null) return;
        String start = AutomationResolver.resolveOverload("FileLoadOperation", "startSJZ", "start");
        String connections = AutomationResolver.resolve("FileLoadOperation", "startConnections", AutomationResolver.ResolverType.Method);
        boolean hooked = false;
        for (java.lang.reflect.Method method : operation.getDeclaredMethods()) {
            Class<?>[] p = method.getParameterTypes();
            boolean isStart = method.getName().equals(start) && method.getReturnType() == boolean.class
                    && p.length == 3 && p[1] == long.class && p[2] == boolean.class;
            boolean isConnections = !"startConnections".equals(connections) && method.getName().equals(connections)
                    && method.getReturnType() == void.class && p.length == 0;
            if (!isStart && !isConnections) continue;
            HMethod.hookMethod(method, new AbstractMethodHook() {
                @Override
                protected void beforeMethod(MethodHookParam param) {
                    IN_DOWNLOAD_START.get()[0]++;
                }

                @Override
                protected void afterMethod(MethodHookParam param) {
                    IN_DOWNLOAD_START.get()[0]--;
                }
            });
            hooked = true;
        }
        if (hooked) return;
        Logger.w("Telegram Premium: FileLoadOperation#start not found, downloads use the Premium connection count");
    }

    /**
     * When Local Telegram Premium is enabled on a non-real-Premium account, Telegram lets story
     * captions exceed 200 characters and story periods be 6/12/48h, which the server rejects.
     * Clamp them back to standard account limits so story posting always succeeds.
     */
    private static void hookStoryPostingSafety() {
        try {
            Class<?> cm = ClassLoad.getClass(ClassNames.CONNECTIONS_MANAGER);
            if (cm == null) return;
            HMethod.hookMethod(cm,
                    AutomationResolver.resolve("ConnectionsManager", "sendRequestInternal", AutomationResolver.ResolverType.Method),
                    AutomationResolver.merge(AutomationResolver.resolveObject("sendRequestInternal",
                            new Class<?>[]{ClassLoad.getClass(ClassNames.TL_OBJECT), ClassLoad.getClass(ClassNames.REQUEST_DELEGATE),
                                    ClassLoad.getClass(ClassNames.REQUEST_DELEGATE_TIMESTAMP), ClassLoad.getClass(ClassNames.QUICK_ACK_DELEGATE),
                                    ClassLoad.getClass(ClassNames.WRITE_TO_SOCKET_DELEGATE), int.class, int.class, int.class, boolean.class, int.class}),
                            new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (ConfigManager.telegramPremium == null || !ConfigManager.telegramPremium.isEnable()) return;
                                    if (com.my.televip.virtuals.messenger.UserConfig.hasRealPremium()) return;
                                    Object req = param.args[0];
                                    if (req == null) return;
                                    String name = req.getClass().getSimpleName();
                                    if (name.contains("TL_stories_sendStory")) {
                                        try {
                                            java.lang.reflect.Field pf = req.getClass().getField("period");
                                            int period = pf.getInt(req);
                                            if (period > 0 && period != 86400) {
                                                pf.setInt(req, 86400);
                                            }
                                        } catch (Throwable ignored) {
                                        }
                                        try {
                                            java.lang.reflect.Field cf = req.getClass().getField("caption");
                                            Object capObj = cf.get(req);
                                            if (capObj instanceof String && ((String) capObj).length() > 200) {
                                                cf.set(req, ((String) capObj).substring(0, 200));
                                            }
                                        } catch (Throwable ignored) {
                                        }
                                    } else if (name.contains("TL_messages_transcribeAudio")
                                            && param.args.length > 1 && param.args[1] != null) {
                                        final Object origDelegate = param.args[1];
                                        Class<?> iface = ClassLoad.getClass(ClassNames.REQUEST_DELEGATE);
                                        if (iface == null && origDelegate.getClass().getInterfaces().length > 0) {
                                            iface = origDelegate.getClass().getInterfaces()[0];
                                        }
                                        if (iface != null) {
                                            param.args[1] = java.lang.reflect.Proxy.newProxyInstance(
                                                    iface.getClassLoader(), new Class<?>[]{iface}, (proxy, method, args) -> {
                                                        if (method.getDeclaringClass() == Object.class) {
                                                            String mn = method.getName();
                                                            if ("equals".equals(mn)) return args != null && args.length == 1 && proxy == args[0];
                                                            if ("hashCode".equals(mn)) return System.identityHashCode(proxy);
                                                            return "OpenTeleVIP$TranscribeDelegate";
                                                        }
                                                        if (args != null && args.length >= 2 && args[1] != null) {
                                                            String err = String.valueOf(args[1]);
                                                            try {
                                                                Object t = args[1].getClass().getField("text").get(args[1]);
                                                                if (t instanceof String) err = (String) t;
                                                            } catch (Throwable ignored) {
                                                            }
                                                            if (err.contains("PREMIUM_ACCOUNT_REQUIRED")) {
                                                                com.my.televip.application.AndroidUtilities.runOnUIThread(() -> {
                                                                    android.content.Context ctx =
                                                                            com.my.televip.settings.controller.SettingsController.currentContext();
                                                                    if (ctx != null) {
                                                                        android.widget.Toast.makeText(ctx,
                                                                                "Voice-to-text requires a real Telegram Premium subscription",
                                                                                android.widget.Toast.LENGTH_LONG).show();
                                                                    }
                                                                });
                                                            }
                                                        }
                                                        return method.invoke(origDelegate, args);
                                                    });
                                        }
                                    }
                                }
                            }));
            // Keep colored folder tags enabled locally when Local Telegram Premium is ON.
            // Telegram 13.x stores folderTags via MessagesController#setFolderTags(boolean).
            Class<?> mcCls = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER);
            if (mcCls != null) {
                java.lang.reflect.Method setTags = XReflect.findMethodExactIfExists(mcCls, "setFolderTags", boolean.class);
                if (setTags != null) {
                    HMethod.hookMethod(setTags, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (ConfigManager.telegramPremium == null || !ConfigManager.telegramPremium.isEnable()) return;
                            boolean value = Boolean.TRUE.equals(param.args[0]);
                            if (value) {
                                com.my.televip.Configs.ConfigPreferences.putBoolean("LocalFolderTags", true);
                            } else if (com.my.televip.Configs.ConfigPreferences.getBoolean("LocalFolderTags", false)) {
                                // Only block server-driven resets; UI toggles still work via stack trace check
                                StackTraceElement[] stack = Thread.currentThread().getStackTrace();
                                boolean fromUi = false;
                                for (StackTraceElement el : stack) {
                                    String cls = el.getClassName();
                                    if (cls.contains("FiltersSetupActivity") || cls.contains("Folder")) {
                                        fromUi = true;
                                        break;
                                    }
                                }
                                if (fromUi) {
                                    com.my.televip.Configs.ConfigPreferences.putBoolean("LocalFolderTags", false);
                                } else {
                                    param.args[0] = true;
                                }
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    public static void init() {
        try {
            if (!isEnable) {
                isEnable = true;

                if (ClassLoad.getClass(ClassNames.USER_CONFIG) != null) {

                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.USER_CONFIG), AutomationResolver.resolve("UserConfig", "isPremium", AutomationResolver.ResolverType.Method), new AbstractMethodHook() {
                        @Override
                        public void beforeMethod(AbstractMethodHook.MethodHookParam param) {
                            if (ConfigManager.telegramPremium != null && ConfigManager.telegramPremium.isEnable() && IN_DOWNLOAD_START.get()[0] == 0) param.setResult(true);
                        }
                    });
                    keepDownloadsAsTheAccount();
                    hookStoryPostingSafety();
                }
                if (ClientChecker.check(ClientChecker.ClientType.iMe) || ClientChecker.check(ClientChecker.ClientType.iMeWeb)) {
                    Class<?> ForkPremiumPreferencClass = XReflect.findClassIfExists("com.iMe.storage.data.locale.prefs.impl.ForkPremiumPreference", Utils.classLoader);
                    if (ForkPremiumPreferencClass != null) {
                        HMethod.hookMethod(ForkPremiumPreferencClass, "isPremium", new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                if (ConfigManager.telegramPremium != null && ConfigManager.telegramPremium.isEnable())
                                    param.setResult(true);
                            }
                        });
                    }
                }
            }
        } catch (Throwable t){
            Logger.e(t);
        }
    }

}
