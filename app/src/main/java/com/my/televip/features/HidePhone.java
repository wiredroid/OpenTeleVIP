package com.my.televip.features;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.virtuals.messenger.UserConfig;
import com.my.televip.virtuals.tgnet.TLRPC;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class HidePhone {

    public static boolean isEnable = false;

    /** Real phone numbers cached before masking so PhoneProtection can detect accidental sharing. */
    private static final Map<Long, String> CACHED_PHONES = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<>();

    public static String getCachedPhone(long userId) {
        return CACHED_PHONES.get(userId);
    }

    public static void init() {
        try {
            if (!isEnable) {
                isEnable = true;

                if (ClassLoad.getClass(ClassNames.USER_CONFIG) != null) {
                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.USER_CONFIG), AutomationResolver.resolve("UserConfig", "getClientUserId", AutomationResolver.ResolverType.Method), new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (Boolean.TRUE.equals(IN_HOOK.get())) return;
                            IN_HOOK.set(Boolean.TRUE);
                            try {
                                UserConfig userConfig = new UserConfig(param.thisObject);
                                TLRPC.User user = userConfig.getCurrentUser();
                                if (user != null && user.getUser() != null) {
                                    String phone = user.getPhone();
                                    if (phone != null && !phone.isEmpty()) {
                                        long uid = param.getResult() instanceof Long ? (Long) param.getResult() : 0L;
                                        if (uid != 0) CACHED_PHONES.putIfAbsent(uid, phone);
                                        if (ConfigManager.hidePhone != null && ConfigManager.hidePhone.isEnable()) {
                                            user.setPhone(null);
                                        }
                                    }
                                }
                            } catch (Throwable ignored) {
                            } finally {
                                IN_HOOK.remove();
                            }
                        }
                    });
                }

                // Screens that print "+" + phone show "+null": display "Number hidden" instead.
                if (ClassLoad.getClass(ClassNames.PHONE_FORMAT) != null) {
                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.PHONE_FORMAT), AutomationResolver.resolve("PhoneFormat", "format", AutomationResolver.ResolverType.Method), String.class, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (ConfigManager.hidePhone != null && ConfigManager.hidePhone.isEnable() && "+null".equals(param.args[0])) {
                                param.setResult(Translator.get(Keys.PhoneHidden));
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }
}
