package com.my.televip.features;

import android.view.View;

import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;

import java.lang.reflect.Method;

/**
 * Defensive crash guards for known client bugs triggered under Telegram 13.2+ animations.
 */
public final class CrashGuards {

    private static volatile boolean initialized = false;

    private CrashGuards() {
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            guardRecyclerChildHelperUnhide();
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    /**
     * Telegram 13.2.2+ occasionally throws IllegalArgumentException("trying to unhide a view
     * that was not hidden") inside RecyclerView's ChildHelper#unhide while animating messages.
     */
    private static void guardRecyclerChildHelperUnhide() {
        Class<?> childHelper = XReflect.findClassIfExists("androidx.recyclerview.widget.ChildHelper", Utils.classLoader);
        if (childHelper == null) return;
        for (Method m : childHelper.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 1 && p[0] == View.class && m.getReturnType() == void.class) {
                HMethod.hookMethod(m, new AbstractMethodHook() {
                    @Override
                    protected void afterMethod(MethodHookParam param) {
                        Throwable err = param.getThrowable();
                        if (err instanceof IllegalArgumentException
                                && err.getMessage() != null
                                && err.getMessage().contains("trying to unhide a view that was not hidden")) {
                            Logger.w("CrashGuard: swallowed ChildHelper.unhide IllegalArgumentException");
                            param.setResult(null);
                        }
                    }
                });
            }
        }
    }
}
