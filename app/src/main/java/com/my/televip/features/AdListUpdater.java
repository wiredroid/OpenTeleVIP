package com.my.televip.features;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.logging.Logger;
import com.my.televip.utils.ProxyHelper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches an optional user-configured remote ad/scam rule list using Telegram's SOCKS5 proxy
 * when configured, with a 30-minute backoff after failures.
 */
public final class AdListUpdater {

    public static final String PREF_REMOTE_URL = "AdFilterRemoteUrl";
    public static final String PREF_REMOTE_CACHE = "AdFilterRemoteCache";
    public static final String PREF_REMOTE_LAST_OK = "AdFilterRemoteLastOk";
    public static final String PREF_REMOTE_LAST_FAIL = "AdFilterRemoteLastFail";
    public static final String PREF_REMOTE_COUNT = "AdFilterRemoteCount";

    private static final long FAIL_BACKOFF_MS = 30L * 60 * 1000;
    private static final int TIMEOUT_MS = 12_000;
    private static final int MAX_BYTES = 512 * 1024;

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OpenTeleVIP-AdList");
        t.setDaemon(true);
        return t;
    });

    private AdListUpdater() {
    }

    public static boolean isValidRemoteUrl(String url) {
        if (url == null) return false;
        String trimmed = url.trim();
        if (!trimmed.startsWith("https://")) return false;
        return trimmed.length() > "https://".length() && !trimmed.substring("https://".length()).trim().isEmpty();
    }

    public static void refreshAsync(boolean force, Runnable onComplete) {
        String url = ConfigPreferences.getString(PREF_REMOTE_URL);
        if (url == null || url.trim().isEmpty()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        final String target = url.trim();
        if (!isValidRemoteUrl(target)) {
            if (onComplete != null) onComplete.run();
            return;
        }
        long now = System.currentTimeMillis();
        long lastFail = ConfigPreferences.getLong(PREF_REMOTE_LAST_FAIL);
        if (!force && lastFail > 0 && now - lastFail < FAIL_BACKOFF_MS && now >= lastFail) {
            if (onComplete != null) onComplete.run();
            return;
        }
        EXEC.execute(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(target).openConnection(ProxyHelper.telegramProxy());
                conn.setConnectTimeout(TIMEOUT_MS);
                conn.setReadTimeout(TIMEOUT_MS);
                conn.setRequestProperty("User-Agent", "OpenTeleVIP");
                try {
                    if (conn.getResponseCode() != 200) throw new IllegalStateException("HTTP " + conn.getResponseCode());
                    String body = readLimited(conn.getInputStream());
                    List<String> lines = AdFilterEngine.parseLines(body);
                    ConfigPreferences.putString(PREF_REMOTE_CACHE, body);
                    ConfigPreferences.putInt(PREF_REMOTE_COUNT, lines.size());
                    ConfigPreferences.putLong(PREF_REMOTE_LAST_OK, System.currentTimeMillis());
                    ConfigPreferences.putLong(PREF_REMOTE_LAST_FAIL, 0);
                    AdBlock.reloadRules();
                } finally {
                    conn.disconnect();
                }
            } catch (Throwable t) {
                ConfigPreferences.putLong(PREF_REMOTE_LAST_FAIL, System.currentTimeMillis());
                Logger.w("Remote ad list refresh failed: " + t);
            } finally {
                if (onComplete != null) onComplete.run();
            }
        });
    }

    public static int cachedCount() {
        return ConfigPreferences.getInt(PREF_REMOTE_COUNT);
    }

    public static long lastUpdatedMs() {
        return ConfigPreferences.getLong(PREF_REMOTE_LAST_OK);
    }

    private static String readLimited(InputStream in) throws Exception {
        try (InputStream s = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = s.read(buf)) != -1) {
                out.write(buf, 0, n);
                if (out.size() > MAX_BYTES) throw new IllegalStateException("ad list too large");
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
