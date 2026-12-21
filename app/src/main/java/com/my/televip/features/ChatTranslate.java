package com.my.televip.features;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;

import java.lang.reflect.Method;

/**
 * Translate enhancements:
 * <ul>
 *   <li><b>Translate bar in chats</b> &amp; <b>Translate in message menu</b>: when ON, forces
 *       Telegram's translator UI visible; when OFF, leaves Telegram's own setting untouched.</li>
 *   <li><b>Auto-translate chats</b>: automatically translates incoming chats when a target
 *       language is enabled, while respecting per-chat "Show original".</li>
 * </ul>
 * Automatically hides itself on clients without {@code TranslateController} (e.g., Turrit 1.9).
 */
public final class ChatTranslate {

    public static final String PREF_TRANSLATE_BAR = "ForceTranslateBar";
    public static final String PREF_TRANSLATE_MENU = "ForceTranslateMenu";
    public static final String PREF_AUTO_TRANSLATE = "AutoTranslateChats";
    public static final String PREF_AUTO_TRANSLATE_LANG = "AutoTranslateLang"; // "" = same as Telegram

    private static volatile boolean initialized = false;
    private static volatile Boolean supported;
    private static final java.util.Set<Long> OPTED_OUT_DIALOGS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ChatTranslate() {
    }

    public static boolean isSupported() {
        Boolean s = supported;
        if (s != null) return s;
        boolean found = XReflect.findClassIfExists(
                com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.messenger.TranslateController"),
                Utils.classLoader) != null;
        supported = found;
        return found;
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> tc = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.messenger.TranslateController"),
                    Utils.classLoader);
            if (tc == null) {
                supported = false;
                return;
            }
            supported = true;

            String barName = AutomationResolver.resolve(
                    "TranslateController", "isChatTranslateEnabled", AutomationResolver.ResolverType.Method);
            Method barEnabled = XReflect.findMethodExactIfExists(tc, barName);
            if (barEnabled != null) {
                HMethod.hookMethod(barEnabled, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (ConfigPreferences.getBoolean(PREF_TRANSLATE_BAR, false)) {
                            param.setResult(true);
                        }
                    }
                });
            }

            String menuName = AutomationResolver.resolve(
                    "TranslateController", "isContextTranslateEnabled", AutomationResolver.ResolverType.Method);
            Method menuEnabled = XReflect.findMethodExactIfExists(tc, menuName);
            if (menuEnabled != null) {
                HMethod.hookMethod(menuEnabled, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (ConfigPreferences.getBoolean(PREF_TRANSLATE_MENU, false)) {
                            param.setResult(true);
                        }
                    }
                });
            }

            String availName = AutomationResolver.resolve(
                    "TranslateController", "isFeatureAvailable", AutomationResolver.ResolverType.Method);
            Method featureAvailable = XReflect.findMethodExactIfExists(tc, availName);
            if (featureAvailable != null) {
                HMethod.hookMethod(featureAvailable, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (ConfigPreferences.getBoolean(PREF_TRANSLATE_BAR, false)
                                || ConfigPreferences.getBoolean(PREF_TRANSLATE_MENU, false)
                                || ConfigPreferences.getBoolean(PREF_AUTO_TRANSLATE, false)) {
                            param.setResult(true);
                        }
                    }
                });
            }

            String availDialogName = AutomationResolver.resolveOverload(
                    "TranslateController", "isFeatureAvailableJ", "isFeatureAvailable");
            Method featureAvailableDialog = XReflect.findMethodExactIfExists(tc, availDialogName, long.class);
            if (featureAvailableDialog != null) {
                HMethod.hookMethod(featureAvailableDialog, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (ConfigPreferences.getBoolean(PREF_TRANSLATE_BAR, false)
                                || ConfigPreferences.getBoolean(PREF_TRANSLATE_MENU, false)
                                || ConfigPreferences.getBoolean(PREF_AUTO_TRANSLATE, false)) {
                            param.setResult(true);
                        }
                    }
                });
            }

            String toggleName = AutomationResolver.resolve(
                    "TranslateController", "toggleTranslatingDialog", AutomationResolver.ResolverType.Method);
            Method toggleTranslating = XReflect.findMethodExactIfExists(tc, toggleName, long.class, boolean.class);
            if (toggleTranslating != null) {
                HMethod.hookMethod(toggleTranslating, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        long dialogId = (long) param.args[0];
                        boolean enabled = (boolean) param.args[1];
                        if (enabled) OPTED_OUT_DIALOGS.remove(dialogId);
                        else OPTED_OUT_DIALOGS.add(dialogId);
                    }
                });
            }

            String isTransName = AutomationResolver.resolve(
                    "TranslateController", "isTranslatingDialog", AutomationResolver.ResolverType.Method);
            Method isTranslating = XReflect.findMethodExactIfExists(tc, isTransName, long.class);
            Method detectedLang = XReflect.findMethodExactIfExists(tc, "getDialogDetectedLanguage", long.class);
            if (isTranslating != null) {
                HMethod.hookMethod(isTranslating, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (ConfigPreferences.getBoolean(PREF_AUTO_TRANSLATE, false)) {
                            long dialogId = (long) param.args[0];
                            if (OPTED_OUT_DIALOGS.contains(dialogId)) return;
                            if (detectedLang != null) {
                                try {
                                    Object det = detectedLang.invoke(param.thisObject, dialogId);
                                    if (det instanceof String && !((String) det).isEmpty()) {
                                        String target = ConfigPreferences.getString(PREF_AUTO_TRANSLATE_LANG);
                                        if (target == null || target.isEmpty()) {
                                            target = java.util.Locale.getDefault().getLanguage();
                                        }
                                        if (target != null && target.equalsIgnoreCase((String) det)) {
                                            return;
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                            param.setResult(true);
                        }
                    }
                });
            }

            String transToName = AutomationResolver.resolve(
                    "TranslateController", "getDialogTranslateTo", AutomationResolver.ResolverType.Method);
            Method translateTo = XReflect.findMethodExactIfExists(tc, transToName, long.class);
            if (translateTo != null) {
                HMethod.hookMethod(translateTo, new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (!ConfigPreferences.getBoolean(PREF_AUTO_TRANSLATE, false)) return;
                        String target = ConfigPreferences.getString(PREF_AUTO_TRANSLATE_LANG);
                        if (target != null && !target.isEmpty()) {
                            param.setResult(target);
                        }
                    }
                });
            }

            // Swallow unexpected translation failures so sheets never crash on non-Premium accounts.
            for (Method m : tc.getDeclaredMethods()) {
                if ("processTranslation".equals(m.getName()) || "pushToTranslate".equals(m.getName())) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (param.getThrowable() != null) {
                                Logger.w("ChatTranslate swallowed error in " + m.getName() + ": " + param.getThrowable());
                                param.setResult(null);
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
