package com.my.televip.features;

import android.os.Build;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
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
            Class<?> liteMode = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.messenger.LiteMode"),
                    Utils.classLoader);
            if (liteMode != null) {
                AbstractMethodHook flagHook = new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        int flag = (int) param.args[0];
                        if ((flag & FLAG_LIQUID_GLASS) != 0) {
                            param.setResult(isEnabled());
                        } else if ((flag & FLAG_CHAT_BLUR) != 0 && isEnabled()) {
                            param.setResult(true);
                        }
                    }
                };
                int hookedFlagMethods = 0;
                for (String methodName : new String[]{"isEnabled", "isEnabledSetting"}) {
                    Method m = XReflect.findMethodExactIfExists(liteMode, methodName, int.class);
                    if (m != null) {
                        HMethod.hookMethod(m, flagHook);
                        hookedFlagMethods++;
                    }
                }
                if (hookedFlagMethods == 0) {
                    Method uniqueFlagMethod = null;
                    for (Method m : liteMode.getDeclaredMethods()) {
                        if (java.lang.reflect.Modifier.isStatic(m.getModifiers())
                                && m.getReturnType() == boolean.class
                                && m.getParameterCount() == 1
                                && m.getParameterTypes()[0] == int.class) {
                            if (uniqueFlagMethod != null) {
                                uniqueFlagMethod = null;
                                break;
                            }
                            uniqueFlagMethod = m;
                        }
                    }
                    if (uniqueFlagMethod != null) HMethod.hookMethod(uniqueFlagMethod, flagHook);
                }

                AbstractMethodHook powerHook = new AbstractMethodHook() {
                    @Override
                    protected void beforeMethod(MethodHookParam param) {
                        if (isEnabled()) param.setResult(false);
                    }
                };
                Method isPowerSaver = XReflect.findMethodExactIfExists(liteMode, "isPowerSaverApplied");
                if (isPowerSaver == null) {
                    Method uniquePowerMethod = null;
                    for (Method m : liteMode.getDeclaredMethods()) {
                        if (java.lang.reflect.Modifier.isStatic(m.getModifiers())
                                && m.getReturnType() == boolean.class
                                && m.getParameterCount() == 0) {
                            if (uniquePowerMethod != null) {
                                uniquePowerMethod = null;
                                break;
                            }
                            uniquePowerMethod = m;
                        }
                    }
                    isPowerSaver = uniquePowerMethod;
                }
                if (isPowerSaver != null) {
                    HMethod.hookMethod(isPowerSaver, powerHook);
                }
            }

            Class<?> sharedConfig = com.my.televip.Class.ClassLoad.getClass(com.my.televip.Class.ClassNames.SHARED_CONFIG);
            if (sharedConfig != null) {
                String perfName = AutomationResolver.resolve(
                        "SharedConfig", "getDevicePerformanceClass", AutomationResolver.ResolverType.Method);
                Method perf = XReflect.findMethodExactIfExists(sharedConfig, perfName);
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
            Class<?> dialogs = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.ui.DialogsActivity"),
                    Utils.classLoader);
            if (dialogs != null) {
                String cvName = AutomationResolver.resolve("BaseFragment", "createView", AutomationResolver.ResolverType.Method);
                Method createView = XReflect.findMethodExactIfExists(dialogs, cvName, android.content.Context.class);
                if (createView == null) {
                    createView = XReflect.findMethodExactIfExists(dialogs, "createView", android.content.Context.class);
                }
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

            // Glass Message Bubbles: translucent bubble fill while keeping text/media opaque.
            String resolvedMd = com.my.televip.obfuscate.AutomationResolver.resolve(
                    "org.telegram.ui.ActionBar.Theme$MessageDrawable");
            java.util.LinkedHashSet<String> mdCandidates = new java.util.LinkedHashSet<>();
            mdCandidates.add("org.telegram.ui.ActionBar.MessageDrawable");
            mdCandidates.add(resolvedMd);
            for (String clsName : mdCandidates) {
                Class<?> md = XReflect.findClassIfExists(clsName, Utils.classLoader);
                if (md == null) continue;
                Method getPaint = XReflect.findMethodExactIfExists(md, "getPaint");
                Method draw = XReflect.findMethodExactIfExists(md, "draw", android.graphics.Canvas.class);
                if (getPaint != null && draw != null) {
                    HMethod.hookMethod(draw, new AbstractMethodHook() {
                        private final ThreadLocal<Integer> savedAlpha = new ThreadLocal<>();

                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (!isEnabled() || !ConfigPreferences.getBoolean(PREF_GLASS_BUBBLES, false)) return;
                            try {
                                Object paintObj = getPaint.invoke(param.thisObject);
                                if (paintObj instanceof android.graphics.Paint) {
                                    android.graphics.Paint p = (android.graphics.Paint) paintObj;
                                    savedAlpha.set(p.getAlpha());
                                    int target = 135 + Math.round((glassLook() / 100f) * 85f);
                                    p.setAlpha(Math.min(p.getAlpha(), target));
                                }
                            } catch (Throwable ignored) {
                            }
                        }

                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            Integer prev = savedAlpha.get();
                            if (prev == null) return;
                            savedAlpha.remove();
                            try {
                                Object paintObj = getPaint.invoke(param.thisObject);
                                if (paintObj instanceof android.graphics.Paint) {
                                    ((android.graphics.Paint) paintObj).setAlpha(prev);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                } else {
                    for (Method m : md.getDeclaredMethods()) {
                        Class<?>[] pTypes = m.getParameterTypes();
                        if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())
                                && m.getReturnType() == void.class
                                && pTypes.length == 2
                                && pTypes[0] == android.graphics.Canvas.class
                                && pTypes[1] == android.graphics.Paint.class) {
                            HMethod.hookMethod(m, new AbstractMethodHook() {
                                private final ThreadLocal<Integer> savedAlpha = new ThreadLocal<>();

                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (!isEnabled() || !ConfigPreferences.getBoolean(PREF_GLASS_BUBBLES, false)) return;
                                    if (!(param.args[1] instanceof android.graphics.Paint)) return;
                                    android.graphics.Paint p = (android.graphics.Paint) param.args[1];
                                    savedAlpha.set(p.getAlpha());
                                    int target = 135 + Math.round((glassLook() / 100f) * 85f);
                                    p.setAlpha(Math.min(p.getAlpha(), target));
                                }

                                @Override
                                protected void afterMethod(MethodHookParam param) {
                                    Integer prev = savedAlpha.get();
                                    if (prev == null) return;
                                    savedAlpha.remove();
                                    if (param.args[1] instanceof android.graphics.Paint) {
                                        ((android.graphics.Paint) param.args[1]).setAlpha(prev);
                                    }
                                }
                            });
                            break;
                        }
                    }
                }
            }

            // Telegram 13.4+: GlassSettings constructor controls blur & liquid glass flags.
            Class<?> glassSettings = XReflect.findClassIfExists("org.telegram.utils.glass.GlassSettings", Utils.classLoader);
            if (glassSettings != null) {
                for (java.lang.reflect.Constructor<?> c : glassSettings.getDeclaredConstructors()) {
                    Class<?>[] p = c.getParameterTypes();
                    if (p.length == 2 && p[0] == boolean.class && p[1] == boolean.class) {
                        HMethod.hookMember(c, new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                if (isEnabled()) {
                                    param.args[0] = true;
                                    param.args[1] = true;
                                }
                            }
                        });
                    }
                }
            }

            // Sharp Wallpaper in glass: reduce blur wash when SharpWallpaperGlass is ON.
            Class<?> srcNode = XReflect.findClassIfExists(
                    AutomationResolver.resolve(
                            "org.telegram.ui.Components.blur3.source.BlurredBackgroundSourceRenderNode"),
                    Utils.classLoader);
            if (srcNode != null) {
                String setBlurName = AutomationResolver.resolve(
                        "BlurredBackgroundSourceRenderNode", "setBlurRadius", AutomationResolver.ResolverType.Method);
                Method setBlur = XReflect.findMethodExactIfExists(srcNode, setBlurName, float.class);
                if (setBlur != null) {
                    HMethod.hookMethod(setBlur, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (!isEnabled()) return;
                            if (ConfigPreferences.getBoolean(PREF_SHARP_WALLPAPER, false)) {
                                param.args[0] = ((float) param.args[0]) * (0.25f + (glassLook() / 100f) * 0.75f);
                            }
                        }
                    });
                }
            }

            // Preload Profile tab while idle on MainTabsActivity (if supported on this client build).
            Class<?> mainTabs = XReflect.findClassIfExists(
                    com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.ui.MainTabsActivity"),
                    Utils.classLoader);
            if (mainTabs != null) {
                String cvName = AutomationResolver.resolve("BaseFragment", "createView", AutomationResolver.ResolverType.Method);
                Method cv = XReflect.findMethodExactIfExists(mainTabs, cvName, android.content.Context.class);
                if (cv == null) {
                    cv = XReflect.findMethodExactIfExists(mainTabs, "createView", android.content.Context.class);
                }
                if (cv != null) {
                    HMethod.hookMethod(cv, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (!ConfigPreferences.getBoolean(PREF_PRELOAD_PROFILE, false)) return;
                            try {
                                android.os.Looper.myQueue().addIdleHandler(() -> {
                                    try {
                                        java.lang.reflect.Field tabsF = XReflect.findFieldIfExists(mainTabs, "tabs");
                                        if (tabsF == null) {
                                            java.lang.reflect.Field unique = null;
                                            for (java.lang.reflect.Field f : mainTabs.getDeclaredFields()) {
                                                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())
                                                        && f.getType().isArray()
                                                        && android.view.View.class.isAssignableFrom(f.getType().getComponentType())) {
                                                    if (unique != null) {
                                                        unique = null;
                                                        break;
                                                    }
                                                    unique = f;
                                                }
                                            }
                                            if (unique != null) {
                                                unique.setAccessible(true);
                                                tabsF = unique;
                                            }
                                        }
                                        if (tabsF != null) {
                                            Object arr = tabsF.get(param.thisObject);
                                            if (arr instanceof android.view.View[]) {
                                                android.view.View[] tabs = (android.view.View[]) arr;
                                                if (tabs.length > 5 && tabs[5] != null) {
                                                    tabs[5].invalidate();
                                                }
                                            }
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                    return false;
                                });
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
