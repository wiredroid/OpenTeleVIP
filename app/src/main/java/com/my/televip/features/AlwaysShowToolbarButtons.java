package com.my.televip.features;

import android.graphics.drawable.Drawable;
import android.view.View;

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
 * Keeps the Downloads and Proxy buttons visible at the top of the chat list ({@code DialogsActivity})
 * even when idle (stepping aside only while searching).
 * Verified against Telegram 13.x: {@code checkUi_itemDownloadsVisibility()} controls Downloads, and
 * Proxy moved into {@code proxyMenuSubItem} / {@code proxyDrawable} so we also expose a top-bar
 * shortcut item when {@code proxyItem} is absent.
 */
public final class AlwaysShowToolbarButtons {

    public static final String PREF_ALWAYS_DOWNLOADS = "AlwaysShowDownloads";
    public static final String PREF_ALWAYS_PROXY = "AlwaysShowProxy";
    private static final int PROXY_MENU_ID = 8353920;

    private static volatile boolean initialized = false;

    private AlwaysShowToolbarButtons() {
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> dialogs = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.ui.DialogsActivity"),
                    Utils.classLoader);
            if (dialogs == null) return;
            String cvName = AutomationResolver.resolve("BaseFragment", "createView", AutomationResolver.ResolverType.Method);
            Method createView = XReflect.findMethodExactIfExists(dialogs, cvName, android.content.Context.class);
            if (createView == null) {
                createView = XReflect.findMethodExactIfExists(dialogs, "createView", android.content.Context.class);
            }
            if (createView != null) {
                HMethod.hookMethod(createView, new AbstractMethodHook() {
                    @Override
                    protected void afterMethod(MethodHookParam param) {
                        ensureProxyShortcut(param.thisObject);
                        apply(param.thisObject);
                    }
                });
            }
            String updateProxyName = AutomationResolver.resolve(
                    "DialogsActivity", "updateProxyButton", AutomationResolver.ResolverType.Method);
            Method updateProxy = XReflect.findMethodExactIfExists(dialogs, updateProxyName, boolean.class, boolean.class);
            if (updateProxy != null) {
                HMethod.hookMethod(updateProxy, new AbstractMethodHook() {
                    @Override
                    protected void afterMethod(MethodHookParam param) {
                        apply(param.thisObject);
                    }
                });
            }
            String checkDownloadsName = AutomationResolver.resolve(
                    "DialogsActivity", "checkUi_itemDownloadsVisibility", AutomationResolver.ResolverType.Method);
            Method checkDownloads = XReflect.findMethodExactIfExists(dialogs, checkDownloadsName);
            if (checkDownloads != null) {
                HMethod.hookMethod(checkDownloads, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (ConfigPreferences.getBoolean(PREF_ALWAYS_DOWNLOADS, false) && !isSearching(param.thisObject)) {
                            String visField = AutomationResolver.resolve(
                                    "DialogsActivity", "downloadsItemVisible", AutomationResolver.ResolverType.Field);
                            setBooleanField(param.thisObject, visField, true);
                        }
                    }
                });
            }
            // Nekogram drops a search tab so hardcoded tab index opens Links instead of Downloads.
            if (com.my.televip.ClientChecker.check(com.my.televip.ClientChecker.ClientType.Nekogram)) {
                Class<?> searchPager = XReflect.findClassIfExists(
                        "org.telegram.ui.Components.SearchViewPager", Utils.classLoader);
                if (searchPager != null) {
                    Method openDownloads = XReflect.findMethodExactIfExists(searchPager, "openDownloadsTab", boolean.class);
                    if (openDownloads != null) {
                        HMethod.hookMethod(openDownloads, new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                try {
                                    Method scrollTo = XReflect.findMethodExactIfExists(searchPager, "scrollToPosition", int.class);
                                    Field tabsF = searchPager.getDeclaredField("viewPages");
                                    tabsF.setAccessible(true);
                                    Object pagesObj = tabsF.get(param.thisObject);
                                    if (scrollTo != null && pagesObj instanceof View[]) {
                                        View[] pages = (View[]) pagesObj;
                                        for (int i = 0; i < pages.length; i++) {
                                            if (pages[i] != null && String.valueOf(pages[i].getTag()).toLowerCase().contains("download")) {
                                                scrollTo.invoke(param.thisObject, i);
                                                param.setResult(null);
                                                return;
                                            }
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                    }
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    /** On Telegram 13.x where proxyItem was moved to the overflow menu, adds a direct toolbar item. */
    private static void ensureProxyShortcut(Object dialogsActivity) {
        if (!ConfigPreferences.getBoolean(PREF_ALWAYS_PROXY, false) || dialogsActivity == null) return;
        try {
            // Legacy forks already have proxyItem
            if (XReflect.findFieldIfExists(dialogsActivity.getClass(), "proxyItem") != null) return;
            Field abField = XReflect.findFieldIfExists(dialogsActivity.getClass(), "actionBar");
            if (abField == null) {
                Class<?> abCls = com.my.televip.Class.ClassLoad.getClass(com.my.televip.Class.ClassNames.ACTION_BAR);
                if (abCls != null) {
                    Field unique = null;
                    for (Class<?> c = dialogsActivity.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                        for (Field f : c.getDeclaredFields()) {
                            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getType() == abCls) {
                                if (unique != null) {
                                    unique = null;
                                    c = Object.class;
                                    break;
                                }
                                unique = f;
                            }
                        }
                    }
                    if (unique != null) {
                        unique.setAccessible(true);
                        abField = unique;
                    }
                }
            }
            String pdName = AutomationResolver.resolve(
                    "DialogsActivity", "proxyDrawable", AutomationResolver.ResolverType.Field);
            Field pdField = XReflect.findFieldIfExists(dialogsActivity.getClass(), pdName);
            if (abField == null || pdField == null) return;
            Object actionBar = abField.get(dialogsActivity);
            Object proxyDrawable = pdField.get(dialogsActivity);
            if (actionBar == null || !(proxyDrawable instanceof Drawable)) return;

            String createMenuName = AutomationResolver.resolve(
                    "ActionBar", "createMenu", AutomationResolver.ResolverType.Method);
            Method createMenu = XReflect.findMethodExactIfExists(actionBar.getClass(), createMenuName);
            if (createMenu == null) return;
            Object menu = createMenu.invoke(actionBar);
            if (menu == null) return;

            String getItemName = AutomationResolver.resolve(
                    "ActionBarMenu", "getItem", AutomationResolver.ResolverType.Method);
            Method getItem = XReflect.findMethodExactIfExists(menu.getClass(), getItemName, int.class);
            if (getItem != null && getItem.invoke(menu, PROXY_MENU_ID) != null) return;

            String addItemName = AutomationResolver.resolveOverload(
                    "ActionBarMenu", "addItemID", "addItem");
            Method addItem = XReflect.findMethodExactIfExists(menu.getClass(), addItemName, int.class, Drawable.class);
            Object added;
            if (addItem != null) {
                added = addItem.invoke(menu, PROXY_MENU_ID, proxyDrawable);
            } else {
                addItem = XReflect.findMethodExactIfExists(menu.getClass(), addItemName, Drawable.class, int.class);
                if (addItem == null) return;
                added = addItem.invoke(menu, proxyDrawable, PROXY_MENU_ID);
            }
            if (added instanceof View) {
                View v = (View) added;
                v.setContentDescription("Proxy");
                v.setOnClickListener(clickView -> {
                    try {
                        Class<?> proxyAct = XReflect.findClassIfExists("org.telegram.ui.ProxyListActivity", Utils.classLoader);
                        if (proxyAct == null) return;
                        Object frag = proxyAct.getDeclaredConstructor().newInstance();
                        Class<?> bfClass = XReflect.findClassIfExists(
                                com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.ui.ActionBar.BaseFragment"),
                                Utils.classLoader);
                        Method present = XReflect.findMethodExactIfExists(dialogsActivity.getClass(),
                                "presentFragment", bfClass != null ? bfClass : Object.class);
                        if (present == null && bfClass != null) {
                            Method unique = null;
                            for (Class<?> c = dialogsActivity.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                                for (Method m : c.getDeclaredMethods()) {
                                    if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())
                                            && m.getReturnType() == boolean.class
                                            && m.getParameterCount() == 1
                                            && m.getParameterTypes()[0] == bfClass) {
                                        if (unique != null) {
                                            unique = null;
                                            c = Object.class;
                                            break;
                                        }
                                        unique = m;
                                    }
                                }
                            }
                            if (unique != null) {
                                unique.setAccessible(true);
                                present = unique;
                            }
                        }
                        if (present != null) {
                            present.invoke(dialogsActivity, frag);
                        }
                    } catch (Throwable t) {
                        Logger.e(t);
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private static void apply(Object dialogsActivity) {
        if (dialogsActivity == null || isSearching(dialogsActivity)) return;
        if (ConfigPreferences.getBoolean(PREF_ALWAYS_DOWNLOADS, false)) {
            String visField = AutomationResolver.resolve(
                    "DialogsActivity", "downloadsItemVisible", AutomationResolver.ResolverType.Field);
            String checkMethod = AutomationResolver.resolve(
                    "DialogsActivity", "checkUi_itemDownloadsVisibility", AutomationResolver.ResolverType.Method);
            String itemField = AutomationResolver.resolve(
                    "DialogsActivity", "downloadsItem", AutomationResolver.ResolverType.Field);
            setBooleanField(dialogsActivity, visField, true);
            invokeNoArg(dialogsActivity, checkMethod);
            showItemField(dialogsActivity, itemField);
        }
        if (ConfigPreferences.getBoolean(PREF_ALWAYS_PROXY, false)) {
            setBooleanField(dialogsActivity, "proxyItemVisible", true);
            showItemField(dialogsActivity, "proxyItem");
        }
    }

    private static boolean isSearching(Object dialogsActivity) {
        try {
            Field f = XReflect.findFieldIfExists(dialogsActivity.getClass(), "searching");
            return f != null && f.getBoolean(dialogsActivity);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void setBooleanField(Object obj, String name, boolean value) {
        try {
            Field f = XReflect.findFieldIfExists(obj.getClass(), name);
            if (f != null) f.setBoolean(obj, value);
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
            Field f = XReflect.findFieldIfExists(dialogsActivity.getClass(), fieldName);
            if (f == null) return;
            Object v = f.get(dialogsActivity);
            if (v instanceof View) {
                ((View) v).setVisibility(View.VISIBLE);
            }
        } catch (Throwable ignored) {
        }
    }
}
