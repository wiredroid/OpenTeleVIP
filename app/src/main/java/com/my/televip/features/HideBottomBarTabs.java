package com.my.televip.features;

import android.view.View;
import android.view.ViewGroup;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Hides any bottom bar tab in Telegram 12+/13+ ({@code MainTabsActivity}) by name while
 * guaranteeing at least one tab always stays visible.
 * Verified against Telegram 13.x {@code checkUi_optionalTabsVisible(boolean)} and
 * {@code MainTabsLayout#setViewVisible(View, boolean, boolean)}.
 */
public final class HideBottomBarTabs {

    public static final String PREF_HIDDEN_TABS = "HiddenBottomTabs";
    // Order matches Telegram 13.x MainTabsActivity indices:
    // INDEX_CHATS=0, INDEX_NEWS=1, INDEX_CONTACTS=2, INDEX_SETTINGS=3, INDEX_CALLS=4, INDEX_PROFILE=5
    public static final String[] KNOWN_TAB_NAMES = {"Chats", "News", "Contacts", "Settings", "Calls", "Profile"};

    private static volatile boolean initialized = false;

    private HideBottomBarTabs() {
    }

    public static Set<String> getHiddenTabs() {
        String raw = ConfigPreferences.getString(PREF_HIDDEN_TABS);
        if (raw == null || raw.trim().isEmpty()) return Collections.emptySet();
        Set<String> out = new LinkedHashSet<>();
        for (String p : raw.split(",")) {
            String t = p.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    public static void setHiddenTabs(Set<String> tabs) {
        if (tabs == null || tabs.isEmpty()) {
            ConfigPreferences.remove(PREF_HIDDEN_TABS);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String t : tabs) {
            if (sb.length() > 0) sb.append(',');
            sb.append(t);
        }
        ConfigPreferences.putString(PREF_HIDDEN_TABS, sb.toString());
    }

    public static boolean toggleTab(String tabName, boolean hide) {
        Set<String> cur = new LinkedHashSet<>(getHiddenTabs());
        if (hide) {
            // Always keep at least one known tab visible
            if (!cur.contains(tabName) && cur.size() >= KNOWN_TAB_NAMES.length - 1) return false;
            cur.add(tabName);
        } else {
            cur.remove(tabName);
        }
        setHiddenTabs(cur);
        return true;
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> mainTabs = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.ui.MainTabsActivity"),
                    Utils.classLoader);
            if (mainTabs == null) return;
            String cvName = com.my.televip.obfuscate.AutomationResolver.resolve(
                    "BaseFragment", "createView", com.my.televip.obfuscate.AutomationResolver.ResolverType.Method);
            Method createView = XReflect.findMethodExactIfExists(mainTabs, cvName, android.content.Context.class);
            if (createView == null) {
                createView = XReflect.findMethodExactIfExists(mainTabs, "createView", android.content.Context.class);
            }
            if (createView != null) {
                HMethod.hookMethod(createView, new AbstractMethodHook() {
                    @Override
                    protected void afterMethod(MethodHookParam param) {
                        applyHiddenTabs(param.thisObject);
                    }
                });
            }
            int hookedNamed = 0;
            for (Method m : mainTabs.getDeclaredMethods()) {
                String n = m.getName();
                if ("checkUi_optionalTabsVisible".equals(n)
                        || "checkUi_tabsPosition".equals(n)
                        || "updateTabsVisibility".equals(n)
                        || "didReceivedNotification".equals(n)) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            applyHiddenTabs(param.thisObject);
                        }
                    });
                    if (!"didReceivedNotification".equals(n)) hookedNamed++;
                }
            }
            if (hookedNamed == 0) {
                for (Method m : mainTabs.getDeclaredMethods()) {
                    if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())
                            && m.getReturnType() == void.class
                            && m.getParameterCount() == 1
                            && m.getParameterTypes()[0] == boolean.class) {
                        HMethod.hookMethod(m, new AbstractMethodHook() {
                            @Override
                            protected void afterMethod(MethodHookParam param) {
                                applyHiddenTabs(param.thisObject);
                            }
                        });
                    }
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void applyHiddenTabs(Object mainTabsActivity) {
        Set<String> hidden = getHiddenTabs();
        if (hidden.isEmpty() || mainTabsActivity == null) return;
        try {
            Field tabsArrField = XReflect.findFieldIfExists(mainTabsActivity.getClass(), "tabs");
            if (tabsArrField == null) {
                Field unique = null;
                for (Field f : mainTabsActivity.getClass().getDeclaredFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())
                            && f.getType().isArray()
                            && View.class.isAssignableFrom(f.getType().getComponentType())) {
                        if (unique != null) {
                            unique = null;
                            break;
                        }
                        unique = f;
                    }
                }
                if (unique != null) {
                    unique.setAccessible(true);
                    tabsArrField = unique;
                }
            }
            Field tabsViewField = XReflect.findFieldIfExists(mainTabsActivity.getClass(), "tabsView");
            if (tabsViewField == null) {
                for (Field f : mainTabsActivity.getClass().getDeclaredFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())
                            && ViewGroup.class.isAssignableFrom(f.getType())
                            && findSetViewVisibleMethod(f.getType()) != null) {
                        f.setAccessible(true);
                        tabsViewField = f;
                        break;
                    }
                }
            }
            Object tabsViewObj = tabsViewField != null ? tabsViewField.get(mainTabsActivity) : null;
            Method setViewVisible = tabsViewObj != null
                    ? findSetViewVisibleMethod(tabsViewObj.getClass())
                    : null;

            Object arrObj = tabsArrField != null ? tabsArrField.get(mainTabsActivity) : null;
            if (arrObj instanceof View[]) {
                View[] tabs = (View[]) arrObj;
                int visibleCount = 0;
                for (View t : tabs) if (t != null && t.getVisibility() == View.VISIBLE) visibleCount++;
                for (int i = 0; i < tabs.length && i < KNOWN_TAB_NAMES.length; i++) {
                    View t = tabs[i];
                    if (t == null) continue;
                    boolean shouldHide = hidden.contains(KNOWN_TAB_NAMES[i]);
                    if (shouldHide && visibleCount > 1 && t.getVisibility() == View.VISIBLE) {
                        if (setViewVisible != null) {
                            try {
                                setViewVisible.invoke(tabsViewObj, t, false, false);
                            } catch (Throwable ignored) {
                            }
                        }
                        t.setVisibility(View.GONE);
                        visibleCount--;
                    }
                }
                return;
            }
        } catch (Throwable ignored) {
        }
        // Fallback: match by contentDescription inside tabsView.
        try {
            Field tabsField = XReflect.findFieldIfExists(mainTabsActivity.getClass(), "tabsView");
            if (tabsField == null) return;
            Object tabsObj = tabsField.get(mainTabsActivity);
            if (!(tabsObj instanceof ViewGroup)) return;
            ViewGroup tabsView = (ViewGroup) tabsObj;
            int total = tabsView.getChildCount();
            if (total <= 1) return;
            int visibleCount = total;
            for (int i = 0; i < total; i++) {
                View child = tabsView.getChildAt(i);
                CharSequence desc = child.getContentDescription();
                String label = desc == null ? "" : desc.toString();
                for (String h : hidden) {
                    if (visibleCount > 1 && label.equalsIgnoreCase(h)) {
                        child.setVisibility(View.GONE);
                        visibleCount--;
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Method findSetViewVisibleMethod(Class<?> tabsViewClass) {
        Method exact = XReflect.findMethodExactIfExists(tabsViewClass, "setViewVisible", View.class, boolean.class, boolean.class);
        if (exact != null) return exact;
        Method match = null;
        for (Method m : tabsViewClass.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())
                    && m.getReturnType() == void.class
                    && p.length == 3
                    && p[0] == View.class
                    && p[1] == boolean.class
                    && p[2] == boolean.class) {
                if (match != null) return null;
                match = m;
            }
        }
        if (match != null) match.setAccessible(true);
        return match;
    }
}
