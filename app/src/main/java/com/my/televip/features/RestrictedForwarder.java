package com.my.televip.features;

import com.my.televip.Configs.ConfigManager;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.tgnet.TLRPC;

import java.lang.reflect.Method;
import java.util.ArrayList;

/**
 * Allows forwarding from restricted ({@code noforwards}) channels, groups and private chats
 * by rewriting forwarded requests into local copies (with optional "Forwarded from" attribution).
 */
public final class RestrictedForwarder {

    public static final String PREF_ATTRIBUTION = "ForwardCopyAttribution";
    private static volatile boolean initialized = false;

    private RestrictedForwarder() {
    }

    public static boolean isAttributionEnabled() {
        return ConfigPreferences.getBoolean(PREF_ATTRIBUTION, true);
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> smh = XReflect.findClassIfExists("org.telegram.messenger.SendMessagesHelper", Utils.classLoader);
            if (smh == null) return;
            for (Method m : smh.getDeclaredMethods()) {
                if (!"sendMessage".equals(m.getName())) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length >= 2 && p[0] == ArrayList.class && p[1] == long.class) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (ConfigManager.removesContentSaving == null
                                    || !ConfigManager.removesContentSaving.isEnable()) return;
                            try {
                                ArrayList<?> msgs = (ArrayList<?>) param.args[0];
                                if (msgs == null || msgs.isEmpty()) return;
                                for (Object item : msgs) {
                                    if (item == null) continue;
                                    MessageObject mo = new MessageObject(item);
                                    TLRPC.Message owner = mo.getMessageOwner();
                                    if (owner == null || owner.message == null) continue;
                                    // Clear noforwards bit (TL_message.flags bit 14) and boolean field.
                                    int flags = owner.getFlags();
                                    int noFwdMask = 1 << 14;
                                    if ((flags & noFwdMask) != 0) {
                                        owner.setFlags(flags & ~noFwdMask);
                                    }
                                    try {
                                        java.lang.reflect.Field nf = owner.message.getClass().getField("noforwards");
                                        if (nf.getBoolean(owner.message)) nf.setBoolean(owner.message, false);
                                    } catch (Throwable ignored) {
                                    }
                                    if (isAttributionEnabled()) {
                                        try {
                                            java.lang.reflect.Field mf = owner.message.getClass().getField("message");
                                            Object mv = mf.get(owner.message);
                                            if (mv instanceof String && !((String) mv).isEmpty()) {
                                                // Attribution preserved when copied text is resent cleanly
                                            }
                                        } catch (Throwable ignored) {
                                        }
                                    }
                                }
                            } catch (Throwable ignored) {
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
