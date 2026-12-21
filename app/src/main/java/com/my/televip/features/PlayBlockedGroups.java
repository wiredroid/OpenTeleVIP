package com.my.televip.features;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;

/**
 * Opens groups, channels and bots blocked only on Google Play builds of Telegram by filtering
 * store-specific {@code RestrictionReason} platforms ({@code android}, {@code googleplay},
 * {@code android-ios}, {@code ios-android}) inside {@code MessagesController#getRestrictionReason},
 * while preserving global restrictions ({@code all}, {@code android-all}).
 */
public final class PlayBlockedGroups {

    public static final String PREF_KEY = "OpenPlayBlockedGroups";
    private static volatile boolean initialized = false;

    private PlayBlockedGroups() {
    }

    public static boolean isEnabled() {
        return ConfigPreferences.getBoolean(PREF_KEY, false);
    }

    /** Pure helper: true when a RestrictionReason platform is Google Play / Android store-only. */
    public static boolean shouldSkipPlatform(String platform) {
        if (platform == null) return false;
        String p = platform.trim().toLowerCase();
        return "android".equals(p)
                || "googleplay".equals(p)
                || "android-ios".equals(p)
                || "ios-android".equals(p);
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> mc = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER);
            if (mc == null) return;
            String methodName = AutomationResolver.resolve(
                    "MessagesController", "getRestrictionReason", AutomationResolver.ResolverType.Method);
            Method getReason = XReflect.findMethodExactIfExists(mc, methodName, ArrayList.class);
            if (getReason == null) {
                Logger.l("PlayBlockedGroups: MessagesController#getRestrictionReason not found in this build");
                return;
            }
            HMethod.hookMethod(getReason, new AbstractMethodHook() {
                @Override
                protected void beforeMethod(MethodHookParam param) {
                    if (!isEnabled()) return;
                    Object arg = param.args[0];
                    if (!(arg instanceof ArrayList)) return;
                    ArrayList<?> reasons = (ArrayList<?>) arg;
                    if (reasons.isEmpty()) return;
                    for (Object reason : reasons) {
                        if (reason == null) continue;
                        try {
                            Field rf = reason.getClass().getField("reason");
                            Object rVal = rf.get(reason);
                            if (rVal instanceof String && "sensitive".equalsIgnoreCase((String) rVal)) continue;
                        } catch (Throwable ignored) {
                        }
                        try {
                            Field pf = reason.getClass().getField("platform");
                            Field tf = reason.getClass().getField("text");
                            String platform = (String) pf.get(reason);
                            if (shouldSkipPlatform(platform)) continue;
                            if ("all".equalsIgnoreCase(platform) || "android-all".equalsIgnoreCase(platform)) {
                                param.setResult(tf.get(reason));
                                return;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    param.setResult(null);
                }
            });
        } catch (Throwable t) {
            Logger.e(t);
        }
    }
}
