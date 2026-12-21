package com.my.televip.features;

import android.view.View;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Keeps the Downloads and Proxy buttons visible at the top of the chat list ({@code DialogsActivity})
 * even when idle (stepping aside only while searching).
 */
public final class AlwaysShowToolbarButtons {

    public static final String PREF_ALWAYS_DOWNLOADS = "AlwaysShowDownloads";
    public static final String PREF_ALWAYS_PROXY = "AlwaysShowProxy";

    private static volatile boolean initialized = false;

    private AlwaysShowToolbarButtons() {
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> dialogs = XReflect.findClassIfExists("org.telegram.ui.DialogsActivity", Utils.classLoader);
            if (dialogs == null) return;
            Method createView = XReflect.findMethodExactIfExists(dialogs, "createView", android.content.Context.class);
            if (createView != null) {
                HMethod.hookMethod(createView, new AbstractMethodHook() {
                    @Override
                    protected void afterMethod(MethodHookParam param) {
                        apply(param.thisObject);
                    }
                });
            }
            Method updateProxy = XReflect.findMethodExactIfExists(dialogs, "updateProxyButton", boolean.class, boolean.class);
            if (updateProxy != null) {
                HMethod.hookMethod(updateProxy, new AbstractMethodHook() {
                    @Override
                    protected void afterMethod(MethodHookParam param) {
                        apply(param.thisObject);
                    }
                });
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void apply(Object dialogsActivity) {
        if (isSearching(dialogsActivity)) return;
        if (ConfigPreferences.getBoolean(PREF_ALWAYS_DOWNLOADS, false)) {
            setBooleanField(dialogsActivity, "downloadsItemVisible", true);
            invokeNoArg(dialogsActivity, "checkUi_itemDownloadsVisibility");
            showItemField(dialogsActivity, "downloadsItem");
        }
        if (ConfigPreferences.getBoolean(PREF_ALWAYS_PROXY, false)) {
            setBooleanField(dialogsActivity, "proxyItemVisible", true);
            showItemField(dialogsActivity, "proxyItem");
        }
    }

    private static boolean isSearching(Object dialogsActivity) {
        try {
            Field f = dialogsActivity.getClass().getDeclaredField("searching");
            f.setAccessible(true);
            return f.getBoolean(dialogsActivity);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void setBooleanField(Object obj, String name, boolean value) {
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.setBoolean(obj, value);
        } catch (Throwable ignored) {
        }
    }

    private static void invokeNoArg(Object obj, String name) {
        try {
            Method m = XReflect.findMethodExactIfExists(obj.getClass(), name);
            if (m != null) {
                m.setAccessible(true);
                m.invoke(obj);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void showItemField(Object dialogsActivity, String fieldName) {
        try {
            Field f = dialogsActivity.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            Object v = f.get(dialogsActivity);
            if (v instanceof View) {
                ((View) v).setVisibility(View.VISIBLE);
            }
        } catch (Throwable ignored) {
        }
    }
}
