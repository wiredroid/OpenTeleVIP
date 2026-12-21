package com.my.televip.features;

import android.content.Context;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.application.ApplicationLoaderHook;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.compat.ClientCompatRegistry;
import com.my.televip.hooks.HMethod;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.settings.controller.SettingsController;
import com.my.televip.utils.Utils;
import com.my.televip.virtuals.ActionBar.AlertDialog;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Checks a proposed Telegram client update version against {@link ClientCompatRegistry} and
 * informs the user whether it is Tested OK, Broken, or Unknown before proceeding.
 */
public final class ClientUpdateCompatCheck {

    private static volatile boolean initialized = false;
    private static final Set<Object> BYPASS_UPDATES =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private ClientUpdateCompatCheck() {
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> appUpdate = ClassLoad.getClass(ClassNames.TL_HELP_APP_UPDATE);
            if (appUpdate == null) return;
            hookUpdateMethods(ClassLoad.getClass(ClassNames.LAUNCH_ACTIVITY), appUpdate);
            Context app = ApplicationLoaderHook.getApplicationContext();
            for (Class<?> c = app == null ? null : app.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                hookUpdateMethods(c, appUpdate);
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void hookUpdateMethods(Class<?> owner, Class<?> appUpdateClass) {
        if (owner == null) return;
        for (Method method : owner.getDeclaredMethods()) {
            Class<?>[] params = method.getParameterTypes();
            int updateIdx = -1;
            for (int i = 0; i < params.length; i++) {
                if (params[i] == appUpdateClass) {
                    updateIdx = i;
                    break;
                }
            }
            if (updateIdx < 0) continue;
            // Only hook dialog/prompt launchers taking 2-3 arguments (matches LaunchActivity & ApplicationLoader)
            if (params.length < 2 || params.length > 3) continue;
            final int idx = updateIdx;
            HMethod.hookMethod(method, new AbstractMethodHook() {
                @Override
                protected void beforeMethod(MethodHookParam param) {
                    if (ConfigManagerOrHideActive()) return;
                    Object update = param.args[idx];
                    if (update == null) return;
                    if (!BYPASS_UPDATES.isEmpty() && BYPASS_UPDATES.remove(update)) return;
                    String version = readVersion(update);
                    if (version == null || version.isEmpty()) return;
                    Context ctx = SettingsController.currentContext();
                    if (ctx == null) return;
                    Object target = param.thisObject;
                    Object[] savedArgs = param.args.clone();
                    param.setResult(method.getReturnType() == boolean.class ? false : null);
                    showDialog(ctx, Utils.pkgName, version, () -> {
                        BYPASS_UPDATES.add(update);
                        try {
                            method.setAccessible(true);
                            method.invoke(target, savedArgs);
                        } catch (Throwable t) {
                            BYPASS_UPDATES.remove(update);
                            Logger.e(t);
                        }
                    });
                }
            });
        }
    }

    private static boolean ConfigManagerOrHideActive() {
        return com.my.televip.Configs.ConfigManager.hideUpdateApp != null
                && com.my.televip.Configs.ConfigManager.hideUpdateApp.isEnable();
    }

    private static String readVersion(Object appUpdate) {
        try {
            Object v = appUpdate.getClass().getField("version").get(appUpdate);
            return v instanceof String ? (String) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void showDialog(Context context, String pkg, String newVersion, Runnable onProceed) {
        if (context == null) return;
        ClientCompatRegistry.Status status = ClientCompatRegistry.checkVersion(pkg, newVersion);
        String title;
        String msg;
        switch (status) {
            case TESTED_OK:
                title = "Success! Compatibility Verified";
                msg = "Version " + newVersion + " has been tested and verified with OpenTeleVIP.";
                break;
            case BROKEN:
                title = "Compatibility is Broken";
                msg = "Version " + newVersion + " is known to have compatibility issues with OpenTeleVIP. Consider waiting for an update.";
                break;
            case UNKNOWN:
            default:
                title = "Compatibility Unknown";
                msg = "Version " + newVersion + " has not been checked yet. Features may need updated mappings.";
                break;
        }
        AlertDialog d = new AlertDialog(context);
        d.setTitle(title);
        d.setMessage(msg);
        if (onProceed != null) {
            d.setPositiveButton("Update anyway", AlertDialog.click(onProceed::run));
        }
        d.setNegativeButton(Translator.get(Keys.Cancel), null);
        d.show();
    }
}
