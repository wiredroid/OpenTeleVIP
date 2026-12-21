package com.my.televip.features;

import android.os.Build;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;

import java.lang.reflect.Method;

/**
 * Unified controller for Telegram's native Liquid Glass look ({@code LiteMode.FLAG_LIQUID_GLASS}
 * and {@code FLAG_CHAT_BLUR}), keeping glass active under battery saver and optionally overriding
 * low-end performance checks ("Use glass on this phone anyway").
 */
public final class TelegramLiquidGlass {

    public static final String PREF_LIQUID_GLASS = "LiquidGlassEnabled";
    public static final String PREF_GLASS_LOOK = "LiquidGlassLook"; // 0..100 (0=clear, 50=std, 100=frosted)
    public static final String PREF_SHARP_WALLPAPER = "SharpWallpaperGlass";
    public static final String PREF_FORCE_LOW_END = "ForceGlassOnLowEnd";
    public static final String PREF_GLASS_BUBBLES = "GlassMessageBubbles";
    public static final String PREF_PRELOAD_PROFILE = "PreloadProfileTab";
    public static final String PREF_SPRINGY_BUTTONS = "SpringyGlassButtons";
    public static final String PREF_TAB_BAR_SIZE = "TabBarSize"; // 0=compact, 1=standard, 2=large

    private static final int FLAG_CHAT_BLUR = 256;          // 1 << 8
    private static final int FLAG_LIQUID_GLASS = 1 << 18;
    private static final int PERFORMANCE_CLASS_HIGH = 2;

    private static volatile boolean initialized = false;

    private TelegramLiquidGlass() {
    }

    public static boolean defaultEnabled() {
        return Build.VERSION.SDK_INT >= 33;
    }

    public static boolean isEnabled() {
        return ConfigPreferences.getBoolean(PREF_LIQUID_GLASS, defaultEnabled());
    }

    public static int glassLook() {
        return Math.max(0, Math.min(100, ConfigPreferences.getInt(PREF_GLASS_LOOK, 50)));
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> liteMode = XReflect.findClassIfExists("org.telegram.messenger.LiteMode", Utils.classLoader);
            if (liteMode != null) {
                for (String methodName : new String[]{"isEnabled", "isEnabledSetting"}) {
                    Method m = XReflect.findMethodExactIfExists(liteMode, methodName, int.class);
                    if (m != null) {
                        HMethod.hookMethod(m, new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                int flag = (int) param.args[0];
                                if ((flag & FLAG_LIQUID_GLASS) != 0) {
                                    param.setResult(isEnabled());
                                } else if ((flag & FLAG_CHAT_BLUR) != 0 && isEnabled()) {
                                    param.setResult(true);
                                }
                            }
                        });
                    }
                }

                Method isPowerSaver = XReflect.findMethodExactIfExists(liteMode, "isPowerSaverApplied");
                if (isPowerSaver != null) {
                    HMethod.hookMethod(isPowerSaver, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (isEnabled()) param.setResult(false);
                        }
                    });
                }
            }

            Class<?> sharedConfig = XReflect.findClassIfExists("org.telegram.messenger.SharedConfig", Utils.classLoader);
            if (sharedConfig != null) {
                Method perf = XReflect.findMethodExactIfExists(sharedConfig, "getDevicePerformanceClass");
                if (perf != null) {
                    HMethod.hookMethod(perf, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (ConfigPreferences.getBoolean(PREF_FORCE_LOW_END, false)) {
                                param.setResult(PERFORMANCE_CLASS_HIGH);
                            }
                        }
                    });
                }
            }

            // Trigger glass invalidation on cold start so translucent tab bars render immediately.
            Class<?> dialogs = XReflect.findClassIfExists("org.telegram.ui.DialogsActivity", Utils.classLoader);
            if (dialogs != null) {
                Method createView = XReflect.findMethodExactIfExists(dialogs, "createView", android.content.Context.class);
                if (createView != null) {
                    HMethod.hookMethod(createView, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (!isEnabled()) return;
                            Object res = param.getResult();
                            if (res instanceof android.view.View) {
                                ((android.view.View) res).post(() -> {
                                    try {
                                        Method inv = XReflect.findMethodExactIfExists(dialogs, "invalidateGlass");
                                        if (inv != null) {
                                            inv.setAccessible(true);
                                            inv.invoke(param.thisObject);
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                });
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
