package com.my.televip.updates;

import android.app.Activity;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.widget.Toast;

import com.my.televip.BuildConfig;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.application.ApplicationLoaderHook;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.reflect.XReflect;
import com.my.televip.settings.controller.SettingsController;
import com.my.televip.utils.Utils;
import com.my.televip.virtuals.ActionBar.AlertDialog;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Detects when the user updates the OpenTeleVIP APK while a hooked Telegram client process is
 * still running the older version in memory.
 * <ul>
 *   <li>If the client is in the background (and not on a VoIP call), stops the stale process so
 *       LSPosed/Vector loads the new version automatically on next open.</li>
 *   <li>If the client is in the foreground (or resumed after an update), prompts the user to
 *       restart immediately and exposes {@link #getPendingUpdateVersion(Context)} for the sticky
 *       update banner inside OpenTeleVIP Settings.</li>
 * </ul>
 */
public final class ModuleUpdateWatcher {

    public static final String EXTRA_OPEN_SETTINGS = "opentelevip_open_settings";
    public static final String EXTRA_EXPECTED_VERSION = "opentelevip_expected_version_code";

    private static volatile boolean initialized = false;
    private static final AtomicBoolean IN_FOREGROUND = new AtomicBoolean(true);
    private static volatile long lastPromptedCode = -1L;
    private static volatile long lastResumeCheckMs = 0L;

    private ModuleUpdateWatcher() {
    }

    /** Pure helper: true when the installed APK versionCode is newer than the loaded process. */
    public static boolean isUpdatePending(long installedVersionCode, long runningVersionCode) {
        return installedVersionCode > runningVersionCode;
    }

    public static void init(Context context) {
        if (initialized) return;
        initialized = true;
        try {
            Context appCtx = ApplicationLoaderHook.getApplicationContext();
            if (appCtx == null && context != null) appCtx = context.getApplicationContext();
            if (appCtx == null) return;

            if (appCtx instanceof Application) {
                ((Application) appCtx).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                    @Override public void onActivityCreated(Activity a, Bundle b) {}
                    @Override public void onActivityStarted(Activity a) {}
                    @Override public void onActivityResumed(Activity a) {
                        IN_FOREGROUND.set(true);
                        long now = System.currentTimeMillis();
                        if (now - lastResumeCheckMs > 10_000L) {
                            lastResumeCheckMs = now;
                            checkAndPromptIfNeeded(a);
                        }
                    }
                    @Override public void onActivityPaused(Activity a) {
                        IN_FOREGROUND.set(false);
                    }
                    @Override public void onActivityStopped(Activity a) {}
                    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
                    @Override public void onActivityDestroyed(Activity a) {}
                });
            }

            final Context receiverApp = appCtx;
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
            filter.addAction(Intent.ACTION_PACKAGE_ADDED);
            filter.addDataScheme("package");

            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    if (intent == null || intent.getData() == null) return;
                    if (!BuildConfig.APPLICATION_ID.equals(intent.getData().getSchemeSpecificPart())) return;
                    handlePackageUpdated(receiverApp);
                }
            };

            if (Build.VERSION.SDK_INT >= 33) {
                appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                appCtx.registerReceiver(receiver, filter);
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void handlePackageUpdated(Context appCtx) {
        try {
            PackageInfo pi = appCtx.getPackageManager().getPackageInfo(BuildConfig.APPLICATION_ID, 0);
            long installedCode = Utils.versionCode(pi);
            if (!isUpdatePending(installedCode, BuildConfig.VERSION_CODE)) return;
            Logger.l("OpenTeleVIP updated on disk to v" + pi.versionName + " (" + installedCode
                    + "), running v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");

            if (!IN_FOREGROUND.get() && !isVoipCallActive()) {
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        Toast.makeText(appCtx,
                                "OpenTeleVIP updated to v" + pi.versionName + " — reloading",
                                Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {
                    }
                });
                AndroidUtilities.runOnUIThread(() -> Process.killProcess(Process.myPid()), 400);
            } else {
                AndroidUtilities.runOnUIThread(() -> checkAndPromptIfNeeded(SettingsController.currentContext()));
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    /** Returns the newer installed versionName if a restart is needed, or {@code null}. */
    public static String getPendingUpdateVersion(Context context) {
        if (context == null) return null;
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(BuildConfig.APPLICATION_ID, 0);
            if (isUpdatePending(Utils.versionCode(pi), BuildConfig.VERSION_CODE)) {
                return pi.versionName;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Restarts the host Telegram client so LSPosed/Vector loads the updated module APK. */
    public static void restartClient(Context context, boolean reopenSettings) {
        try {
            if (context == null) return;
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(Utils.pkgName);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                if (reopenSettings) {
                    intent.putExtra(EXTRA_OPEN_SETTINGS, true);
                }
                context.startActivity(intent);
            }
            if (context instanceof Activity) {
                ((Activity) context).finishAffinity();
            }
            Process.killProcess(Process.myPid());
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static boolean isVoipCallActive() {
        try {
            Class<?> voip = XReflect.findClassIfExists("org.telegram.messenger.voip.VoIPService", Utils.classLoader);
            if (voip == null) return false;
            Method getInst = XReflect.findMethodExactIfExists(voip, "getSharedInstance");
            return getInst != null && getInst.invoke(null) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void checkAndPromptIfNeeded(Context ctx) {
        if (!(ctx instanceof Activity)) return;
        Activity activity = (Activity) ctx;
        if (activity.isFinishing() || activity.isDestroyed()) return;
        try {
            PackageInfo pi = activity.getPackageManager().getPackageInfo(BuildConfig.APPLICATION_ID, 0);
            long installedCode = Utils.versionCode(pi);
            if (!isUpdatePending(installedCode, BuildConfig.VERSION_CODE)) return;
            if (installedCode == lastPromptedCode) return;
            lastPromptedCode = installedCode;

            AlertDialog d = new AlertDialog(activity);
            d.setTitle("OpenTeleVIP v" + pi.versionName + " Installed");
            d.setMessage("Version " + pi.versionName + " is installed, but " + BuildConfig.VERSION_NAME
                    + " is still loaded in memory. Restart now to load the update.");
            d.setPositiveButton(Translator.get(Keys.RestartApp), AlertDialog.click(() -> restartClient(activity, false)));
            d.setNegativeButton(Translator.get(Keys.UpdateLater), null);
            Translator.withTextDirection(d::show);
        } catch (Throwable ignored) {
        }
    }
}
