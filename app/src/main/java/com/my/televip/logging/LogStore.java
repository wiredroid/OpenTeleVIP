package com.my.televip.logging;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.widget.Toast;

import com.my.televip.BuildConfig;
import com.my.televip.ClientChecker;
import com.my.televip.diagnostics.HookHealth;
import com.my.televip.utils.Utils;
import com.my.televip.xposed.XBridge;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Thread-safe ring buffer storing recent OpenTeleVIP diagnostics and crashes so users can
 * share a real report via Tools -> Help & support -> Send logs.
 */
public final class LogStore {

    private static final int MAX_ENTRIES = 300;
    private static final int MAX_FILE_BYTES = 128 * 1024;
    private static final Deque<String> ENTRIES = new ArrayDeque<>(MAX_ENTRIES);
    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OpenTeleVIP-Logs");
        t.setDaemon(true);
        return t;
    });

    private static volatile File logFile;

    private LogStore() {
    }

    public static void init(Context context) {
        if (context == null) return;
        try {
            File dir = new File(context.getCacheDir(), "opentelevip");
            if (dir.isDirectory() || dir.mkdirs()) {
                logFile = new File(dir, "logs.txt");
            }
        } catch (Throwable ignored) {
        }
    }

    public static void record(String level, String message) {
        if (message == null) return;
        String line;
        synchronized (TIME_FMT) {
            line = TIME_FMT.format(new Date()) + " [" + level + "] " + message;
        }
        synchronized (ENTRIES) {
            while (ENTRIES.size() >= MAX_ENTRIES) ENTRIES.pollFirst();
            ENTRIES.addLast(line);
        }
        appendToFile(line);
    }

    private static void appendToFile(String line) {
        File file = logFile;
        if (file == null) return;
        IO_EXEC.execute(() -> {
            try {
                boolean append = !file.exists() || file.length() < MAX_FILE_BYTES;
                try (FileOutputStream out = new FileOutputStream(file, append)) {
                    out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
        });
    }

    public static String buildReport(Context context) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== OpenTeleVIP Diagnostic Report ===\n");
        sb.append("Module: ").append(BuildConfig.APPLICATION_ID)
                .append(" v").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append("Framework: ").append(XBridge.frameworkName())
                .append(" ").append(XBridge.frameworkVersion()).append("\n");
        sb.append("Backend: ").append(XBridge.backendId()).append("\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        sb.append("Client pkg: ").append(Utils.pkgName)
                .append(" (").append(ClientChecker.ClientType.fromPackage(Utils.pkgName)).append(")\n");
        if (context != null) {
            try {
                PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                sb.append("Client version: ").append(pi.versionName)
                        .append(" (").append(Utils.versionCode(pi)).append(")\n");
            } catch (Throwable ignored) {
            }
        }
        sb.append("\n").append(HookHealth.report()).append("\n");
        sb.append("\n--- Recent Logs ---\n");
        synchronized (ENTRIES) {
            if (ENTRIES.isEmpty()) {
                sb.append("(no log entries captured)\n");
            } else {
                for (String e : ENTRIES) {
                    sb.append(e).append('\n');
                }
            }
        }
        return sb.toString();
    }

    public static void clear() {
        synchronized (ENTRIES) {
            ENTRIES.clear();
        }
        File file = logFile;
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    public static void shareLogs(Context context) {
        if (context == null) return;
        try {
            String report = buildReport(context);
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("OpenTeleVIP logs", report));
            }
            Toast.makeText(context, "Diagnostic logs copied to clipboard", Toast.LENGTH_SHORT).show();

            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "OpenTeleVIP Logs");
            send.putExtra(Intent.EXTRA_TEXT, report);
            Intent chooser = Intent.createChooser(send, "Send OpenTeleVIP logs");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
        } catch (Throwable t) {
            Logger.e(t);
        }
    }
}
