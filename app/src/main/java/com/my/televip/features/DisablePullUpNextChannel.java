package com.my.televip.features;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Prevents pulling up at the bottom of a channel from jumping to the next unread channel.
 * Verified against Telegram 13.x {@code ChatPullingDownDrawable}: {@code needDrawBottomPanel()},
 * {@code draw(...)}, {@code runOnAnimationFinish(Runnable)}, and {@code emptyStub}.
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
            Class<?> drawable = XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.ui.ChatPullingDownDrawable"),
                    Utils.classLoader);
            if (drawable == null) return;
            String nextName = AutomationResolver.resolve(
                    "ChatPullingDownDrawable", "getNextUnreadDialog", AutomationResolver.ResolverType.Method);
            Method getNext = XReflect.findMethodExactIfExists(drawable, nextName, long.class, int.class, int.class, boolean.class, int[].class);
            if (getNext != null) {
                HMethod.hookMethod(getNext, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (isEnabled()) param.setResult(null);
                    }
                });
            }
            Method needDraw = XReflect.findMethodExactIfExists(drawable, "needDrawBottomPanel");
            if (needDraw != null) {
                HMethod.hookMethod(needDraw, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (isEnabled()) param.setResult(false);
                    }
                });
            }
            boolean hookedDraw = false;
            for (Method m : drawable.getDeclaredMethods()) {
                String n = m.getName();
                if ("draw".equals(n) && m.getReturnType() == void.class) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (isEnabled()) param.setResult(null);
                        }
                    });
                    hookedDraw = true;
                } else if ("runOnAnimationFinish".equals(n) && m.getParameterCount() == 1) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (isEnabled()) param.setResult(null);
                        }
                    });
                } else if (("updateDialog".equals(n) || "updateTopic".equals(n))) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (!isEnabled() || param.thisObject == null) return;
                            try {
                                Field f = drawable.getDeclaredField("emptyStub");
                                f.setAccessible(true);
                                f.setBoolean(param.thisObject, true);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            }
            if (!hookedDraw) {
                for (Method m : drawable.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())
                            && m.getReturnType() == void.class
                            && p.length >= 1
                            && p[0] == android.graphics.Canvas.class) {
                        HMethod.hookMethod(m, new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                if (isEnabled()) param.setResult(null);
                            }
                        });
                    }
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }
}
