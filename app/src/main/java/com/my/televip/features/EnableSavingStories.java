package com.my.televip.features;

import com.my.televip.Class.ClassNames;
import com.my.televip.Class.ClassLoad;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;

public class EnableSavingStories {

    public static boolean isEnable = false;

    private static boolean enabled() {
        return ConfigManager.enableSavingStories != null && ConfigManager.enableSavingStories.isEnable();
    }

    public static void init() {
        try {
            if (!isEnable) {
                isEnable = true;

                if (ClassLoad.getClass(ClassNames.STORY_ITEM_HOLDER) != null) {
                    HMethod.hookMethod(ClassLoad.getClass(ClassNames.STORY_ITEM_HOLDER), AutomationResolver.resolve("PeerStoriesView$StoryItemHolder", "allowScreenshots", AutomationResolver.ResolverType.Method),
                            new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (enabled())
                                        param.setResult(true);
                                }
                            });
                }
                // Clear StoryItem.noforwards on deserialization so Save to Gallery / Share / Copy Link
                // work on ALL stories (including contacts, close friends and selected people).
                Class<?> storyItem = ClassLoad.getClass("org.telegram.tgnet.tl.TL_stories$StoryItem");
                if (storyItem != null) {
                    for (java.lang.reflect.Method m : storyItem.getDeclaredMethods()) {
                        if ("readParams".equals(m.getName())) {
                            HMethod.hookMethod(m, new AbstractMethodHook() {
                                @Override
                                protected void afterMethod(MethodHookParam param) {
                                    if (!enabled()) return;
                                    try {
                                        String nf = AutomationResolver.resolve("TL_stories$StoryItem", "noforwards", AutomationResolver.ResolverType.Field);
                                        com.my.televip.reflect.XReflect.setBooleanField(param.thisObject, nf, false);
                                    } catch (Throwable ignored) {
                                    }
                                }
                            });
                        }
                    }
                }
            }
        } catch (Throwable t){
            Logger.e(t);
        }
    }
}
