package com.my.televip.features;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;

import com.my.televip.logging.Logger;

/**
 * Runtime detection and compatibility fixes for LSPatch (rootless) environments.
 */
public final class LspatchCompat {

    private static volatile Boolean cachedIsLspatch;

    private LspatchCompat() {
    }

    public static boolean isLspatch(Context context) {
        Boolean cached = cachedIsLspatch;
        if (cached != null) return cached;
        boolean detected = false;
        try {
            ClassLoader cl = LspatchCompat.class.getClassLoader();
            if (cl != null && String.valueOf(cl).toLowerCase().contains("lspatch")) {
                detected = true;
            }
            if (!detected && context != null) {
                PackageInfo info = context.getPackageManager().getPackageInfo(
                        context.getPackageName(), PackageManager.GET_META_DATA);
                if (info.applicationInfo != null && info.applicationInfo.metaData != null
                        && info.applicationInfo.metaData.containsKey("lspatch")) {
                    detected = true;
                }
            }
        } catch (Throwable ignored) {
        }
        cachedIsLspatch = detected;
        return detected;
    }

    /**
     * Telegram 13.3+ starts secondary-process widget services that cannot execute inside an
     * LSPatch-patched APK, causing Android to crash-loop them in the background.
     */
    public static void applyFixes(Context context) {
        if (context == null || !isLspatch(context)) return;
        try {
            PackageManager pm = context.getPackageManager();
            String pkg = context.getPackageName();
            PackageInfo info = pm.getPackageInfo(pkg, PackageManager.GET_SERVICES);
            if (info.services == null) return;
            for (ServiceInfo si : info.services) {
                if (si.name == null) continue;
                boolean isWidgetService = si.name.toLowerCase().contains("widget");
                boolean isSecondaryProcess = si.processName != null && !si.processName.equals(pkg);
                if (isWidgetService && isSecondaryProcess) {
                    try {
                        pm.setComponentEnabledSetting(
                                new ComponentName(pkg, si.name),
                                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                                PackageManager.DONT_KILL_APP);
                        Logger.l("LSPatch: disabled widget service " + si.name);
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            Logger.w("LSPatch fixes skipped: " + t);
        }
    }

    /** True when the device may use 16 KB memory pages (Android 15+). */
    public static boolean is16KbPageRisk() {
        return Build.VERSION.SDK_INT >= 35;
    }

    /**
     * Shows or hides the companion launcher icon depending on whether LSPatch is detected on the
     * device (either its manager package or a patched client).
     */
    public static void syncLauncherIcon(Context moduleContext) {
        if (moduleContext == null) return;
        try {
            PackageManager pm = moduleContext.getPackageManager();
            boolean lspatchPresent = isPackageInstalled(pm, "org.lsposed.lspatch")
                    || isPackageInstalled(pm, "io.github.jingmatrix.lspatch")
                    || isLspatch(moduleContext);
            ComponentName alias = new ComponentName(
                    moduleContext.getPackageName(),
                    "com.my.televip.ui.LauncherAlias");
            int target = lspatchPresent
                    ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            if (pm.getComponentEnabledSetting(alias) != target) {
                pm.setComponentEnabledSetting(alias, target, PackageManager.DONT_KILL_APP);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isPackageInstalled(PackageManager pm, String pkg) {
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
