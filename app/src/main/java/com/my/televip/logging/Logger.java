package com.my.televip.logging;

import static com.my.televip.utils.Utils.pkgName;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import com.my.televip.ClientChecker;
import com.my.televip.application.ApplicationLoaderHook;
import com.my.televip.utils.Utils;
import com.my.televip.xposed.XBridge;

public class Logger {

    public static void w(String text) {
        String msg = "[OpenTeleVIP] [Warning] pkgName: " + pkgName + " " + text;
        XBridge.log(msg);
        LogStore.record("W", text);
    }

    public static void l(String text) {
        String msg = "[OpenTeleVIP] pkgName: " + pkgName + " " + text;
        XBridge.log(msg);
        LogStore.record("I", text);
    }

    public static void e(Throwable throwable) {
        try {
            StringBuilder log = new StringBuilder();
            log.append("[OpenTeleVIP] [Error] pkgName: ").append(pkgName).append(" ").append(throwable).append("\n");
            log.append("appName = ").append(ClientChecker.ClientType.fromPackage(pkgName)).append("\n");

            try {
                PackageManager pm = ApplicationLoaderHook.getApplicationContext().getPackageManager();
                PackageInfo info = pm.getPackageInfo(ApplicationLoaderHook.getApplicationContext().getPackageName(), 0);
                log.append("versionName: ").append(info.versionName).append("\n");
                log.append("versionCode: ").append(Utils.versionCode(info)).append("\n");
            } catch (Throwable ignored) {
                log.append("versionName/versionCode: error retrieving\n");
            }

            log.append("OS Version: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
            log.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");

            for (StackTraceElement element : throwable.getStackTrace()) {
                log.append("[OpenTeleVIP] at ").append(element).append("\n");
            }

            String full = log.toString();
            XBridge.log(full);
            LogStore.record("E", full);
        } catch (Throwable ignored) {
        }
    }
}
