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
                // work on ALL stories (including contacts, close friends, selected people, and legacy layers).
                String nf = AutomationResolver.resolve("TL_stories$StoryItem", "noforwards", AutomationResolver.ResolverType.Field);
                Class<?> concreteStory = ClassLoad.getClass("org.telegram.tgnet.tl.TL_stories$TL_storyItem");
                if (concreteStory != null) {
                    for (java.lang.reflect.Method m : concreteStory.getDeclaredMethods()) {
                        if ("readParams".equals(m.getName())) {
                            HMethod.hookMethod(m, new AbstractMethodHook() {
                                @Override
                                protected void afterMethod(MethodHookParam param) {
                                    if (!enabled() || param.thisObject == null) return;
                                    clearStoryNoForwards(param.thisObject, nf);
                                }
                            });
                        }
                    }
                }
                Class<?> storyBase = ClassLoad.getClass("org.telegram.tgnet.tl.TL_stories$StoryItem");
                if (storyBase != null) {
                    for (java.lang.reflect.Method m : storyBase.getDeclaredMethods()) {
                        if ("TLdeserialize".equals(m.getName())) {
                            HMethod.hookMethod(m, new AbstractMethodHook() {
                                @Override
                                protected void afterMethod(MethodHookParam param) {
                                    if (!enabled() || param.getResult() == null) return;
                                    clearStoryNoForwards(param.getResult(), nf);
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

    private static void clearStoryNoForwards(Object story, String nfField) {
        try {
            com.my.televip.reflect.XReflect.setBooleanField(story, nfField, false);
        } catch (Throwable ignored) {
            try {
                com.my.televip.reflect.XReflect.setBooleanField(story, "noforwards", false);
            } catch (Throwable ignored2) {
            }
        }
    }
}
