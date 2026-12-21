package com.my.televip.utils;

import android.content.Context;
import android.content.pm.ApplicationInfo;

import com.my.televip.BuildConfig;
import com.my.televip.application.ApplicationLoaderHook;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads non-DEX text resources bundled inside the module APK reliably under LSPosed, Vector,
 * and LSPatch. {@code ClassLoader#getResourceAsStream} returns {@code null} under
 * {@code InMemoryDexClassLoader}, so this falls back to reading directly from the module APK zip.
 */
public final class ModuleResources {

    private ModuleResources() {
    }

    /** Reads a UTF-8 resource from the classloader, {@code Utils.modulePath}, or installed module APK. */
    public static String readText(String path) {
        if (path == null || path.isEmpty()) return null;
        String clean = path.startsWith("/") ? path.substring(1) : path;

        // 1. ClassLoader lookup (works on JVM tests and some Xposed loaders)
        try {
            ClassLoader cl = ModuleResources.class.getClassLoader();
            if (cl != null) {
                try (InputStream is = cl.getResourceAsStream(clean)) {
                    if (is != null) return readStream(is);
                }
                try (InputStream is = cl.getResourceAsStream("/" + clean)) {
                    if (is != null) return readStream(is);
                }
            }
        } catch (Throwable ignored) {
        }

        // 2. Direct ZipFile read from XBridge/TeleVipModule modulePath
        String text = readTextFromZip(Utils.modulePath, clean);
        if (text != null) return text;

        // 3. Fallback: resolve installed module APK path via PackageManager
        try {
            Context ctx = ApplicationLoaderHook.getApplicationContext();
            if (ctx != null && ctx.getPackageManager() != null) {
                ApplicationInfo ai = ctx.getPackageManager().getApplicationInfo(BuildConfig.APPLICATION_ID, 0);
                if (ai != null && ai.sourceDir != null && !ai.sourceDir.equals(Utils.modulePath)) {
                    return readTextFromZip(ai.sourceDir, clean);
                }
            }
        } catch (Throwable ignored) {
        }

        return null;
    }

    /** Reads a UTF-8 entry (or {@code assets/<path>}) directly from an APK/ZIP file. */
    public static String readTextFromZip(String apkPath, String path) {
        if (apkPath == null || apkPath.isEmpty() || path == null || path.isEmpty()) return null;
        String clean = path.startsWith("/") ? path.substring(1) : path;
        try (ZipFile zip = new ZipFile(apkPath)) {
            ZipEntry entry = zip.getEntry(clean);
            if (entry == null) {
                entry = zip.getEntry("assets/" + clean);
            }
            if (entry == null) return null;
            try (InputStream is = zip.getInputStream(entry)) {
                return is == null ? null : readStream(is);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String readStream(InputStream is) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
