package com.my.televip.features;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import com.my.televip.Class.ClassNames;
import com.my.televip.Class.ClassLoad;
import com.my.televip.application.ApplicationLoaderHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;

import java.lang.reflect.Method;
import java.util.Arrays;

import com.my.televip.Configs.ConfigManager;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.compat.ClientCompatRegistry;
import com.my.televip.utils.Utils;

public class HideUpdateApp {

    public static boolean isEnable = false;

    private static boolean enabled() {
        return ConfigManager.hideUpdateApp != null && ConfigManager.hideUpdateApp.isEnable();
    }

    public static void init() {
        try {
            if (!isEnable) {
                isEnable = true;

                SharedPreferences preferences = ApplicationLoaderHook.getApplicationContext().getSharedPreferences("mainconfig", Activity.MODE_PRIVATE);
                preferences.edit().remove("appUpdate").apply();
                preferences.edit().remove("appUpdateCheckTime").apply();
                preferences.edit().remove("appUpdateBuild").apply();

                if (ClassLoad.getClass(ClassNames.SHARED_CONFIG) != null) {

                    HMethod.hookMethod(
                            ClassLoad.getClass(ClassNames.SHARED_CONFIG),
                            AutomationResolver.resolve("SharedConfig", "setNewAppVersionAvailable", AutomationResolver.ResolverType.Method),
                            AutomationResolver.merge(AutomationResolver.resolveObject("setNewAppVersionAvailable", new Class<?>[]{ClassLoad.getClass(ClassNames.TL_HELP_APP_UPDATE)}), new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (!enabled()) return;
                                    Object update = param.args.length > 0 ? param.args[0] : null;
                                    String version = readVersion(update);
                                    boolean testedOk = version != null
                                            && ClientCompatRegistry.checkVersion(Utils.pkgName, version)
                                            == ClientCompatRegistry.Status.TESTED_OK;
                                    // Simply return to let the original run without re-entering the hook.
                                    if (testedOk) return;
                                    // void in builds where it always answered true.
                                    param.setResult(((Method) param.method).getReturnType() == void.class ? null : false);
                                }
                            }));

                    HMethod.hookMethod(
                            ClassLoad.getClass(ClassNames.SHARED_CONFIG),
                            AutomationResolver.resolve("SharedConfig", "isAppUpdateAvailable", AutomationResolver.ResolverType.Method), new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (enabled()) param.setResult(false);
                                }
                            });
                }

                // Nekogram shows the update pop-up (and the full-screen "update now" page) straight
                // from its own update check, without asking SharedConfig, so both are switched off
                // too. They are found by their parameters: the pop-up is on the client's own
                // ApplicationLoader subclass, which a hook on ApplicationLoader's would miss.
                Class<?> appUpdate = ClassLoad.getClass(ClassNames.TL_HELP_APP_UPDATE);
                if (appUpdate != null) {
                    Context application = ApplicationLoaderHook.getApplicationContext();
                    for (Class<?> c = application == null ? null : application.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                        hookAll(c, appUpdate, Context.class, appUpdate, int.class);
                    }
                    hookAll(ClassLoad.getClass(ClassNames.LAUNCH_ACTIVITY), appUpdate, int.class, appUpdate, boolean.class);
                }
            }
        } catch (Throwable t){
            Logger.e(t);
        }
    }

    private static String readVersion(Object appUpdate) {
        if (appUpdate == null) return null;
        try {
            Object v = appUpdate.getClass().getField("version").get(appUpdate);
            return v instanceof String ? (String) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Suppresses every method of {@code owner} declared with exactly {@code params} unless update is TESTED_OK. */
    private static void hookAll(Class<?> owner, final Class<?> appUpdateClass, Class<?>... params) {
        if (owner == null) return;
        for (Method method : owner.getDeclaredMethods()) {
            if (!Arrays.equals(method.getParameterTypes(), params)) continue;
            HMethod.hookMethod(method, new AbstractMethodHook() {
                @Override
                protected void beforeMethod(MethodHookParam param) {
                    if (!enabled()) return;
                    if (appUpdateClass != null && param.args != null) {
                        for (Object arg : param.args) {
                            if (appUpdateClass.isInstance(arg)) {
                                String v = readVersion(arg);
                                if (v != null && ClientCompatRegistry.checkVersion(Utils.pkgName, v)
                                        == ClientCompatRegistry.Status.TESTED_OK) {
                                    return;
                                }
                            }
                        }
                    }
                    param.setResult(method.getReturnType() == boolean.class ? false : null);
                }
            });
        }
    }
}
