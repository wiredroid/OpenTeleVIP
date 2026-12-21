package com.my.televip.features;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;

import java.lang.reflect.Method;

/**
 * Prevents pulling up at the bottom of a channel from jumping to the next unread channel.
 */
public final class DisablePullUpNextChannel {

    public static final String PREF_KEY = "DisablePullUpNextChannel";
    private static volatile boolean initialized = false;

    private DisablePullUpNextChannel() {
    }

    public static boolean isEnabled() {
        return ConfigPreferences.getBoolean(PREF_KEY, false);
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> drawable = XReflect.findClassIfExists("org.telegram.ui.ChatPullingDownDrawable", Utils.classLoader);
            if (drawable == null) return;
            Method needDraw = XReflect.findMethodExactIfExists(drawable, "needDraw");
            if (needDraw != null) {
                HMethod.hookMethod(needDraw, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (isEnabled()) param.setResult(false);
                    }
                });
            }
            for (Method m : drawable.getDeclaredMethods()) {
                if ("showBottomPanel".equals(m.getName()) && m.getReturnType() == void.class) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (isEnabled()) param.setResult(null);
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }
}
