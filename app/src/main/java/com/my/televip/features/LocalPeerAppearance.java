package com.my.televip.features;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;

import java.lang.reflect.Field;

/**
 * Local-only accent name color and profile emoji preferences applied to your own
 * {@code TLRPC.User} object across chats and profiles on this device.
 */
public final class LocalPeerAppearance {

    public static final String PREF_COLOR_ID = "LocalProfileColorId";
    public static final String PREF_EMOJI_LABEL = "LocalProfileEmoji";
    private static volatile boolean initialized = false;

    private LocalPeerAppearance() {
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> uc = ClassLoad.getClass(ClassNames.USER_CONFIG);
            if (uc == null) return;
            HMethod.hookMethod(uc,
                    AutomationResolver.resolve("UserConfig", "getCurrentUser", AutomationResolver.ResolverType.Method),
                    new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            int colorId = getColorId();
                            if (colorId < 0) return;
                            Object user = param.getResult();
                            if (user == null) return;
                            try {
                                Field cf = user.getClass().getField("color");
                                Object peerColor = cf.get(user);
                                if (peerColor == null) {
                                    Class<?> pcCls = com.my.televip.reflect.XReflect.findClassIfExists(
                                            "org.telegram.tgnet.TLRPC$TL_peerColor", com.my.televip.utils.Utils.classLoader);
                                    if (pcCls != null) {
                                        peerColor = pcCls.getDeclaredConstructor().newInstance();
                                        pcCls.getField("flags").setInt(peerColor, 1);
                                        cf.set(user, peerColor);
                                    }
                                }
                                if (peerColor != null) {
                                    peerColor.getClass().getField("color").setInt(peerColor, colorId);
                                    try {
                                        Field f2 = user.getClass().getField("flags2");
                                        f2.setInt(user, f2.getInt(user) | 256);
                                    } catch (Throwable ignored) {
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    public static int getColorId() {
        return ConfigPreferences.getInt(PREF_COLOR_ID, -1);
    }

    public static void setColorId(int colorId) {
        ConfigPreferences.putInt(PREF_COLOR_ID, colorId);
    }

    public static String getEmoji() {
        String e = ConfigPreferences.getString(PREF_EMOJI_LABEL);
        return e == null ? "" : e;
    }

    public static void setEmoji(String emoji) {
        ConfigPreferences.putString(PREF_EMOJI_LABEL, emoji == null ? "" : emoji.trim());
    }
}
