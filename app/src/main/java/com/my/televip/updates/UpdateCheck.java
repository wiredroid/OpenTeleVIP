package com.my.televip.updates;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.my.televip.BuildConfig;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.settings.controller.SettingsController;
import com.my.televip.virtuals.ActionBar.AlertDialog;
import com.my.televip.virtuals.messenger.browser.Browser;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

/**
 * Tells the user when a newer Re: TeleVIP is out on GitHub. The only network call TeleVip makes
 * of its own: one HTTPS GET of the latest release from api.github.com, at most once a day, off the
 * main thread, with nothing about the user or the phone in it. Any failure is dropped silently.
 * The check reads the GitHub release, the source of truth; the Xposed Modules repo mirrors it.
 */
public final class UpdateCheck {

    public static final String PREF_ENDPOINT = "UpdateCheckEndpoint";
    public static final String PREF_FREQ = "UpdateCheckFreq";
    public static final String PREF_LAST = "UpdateCheckLast";
    private static final String DEFAULT_LATEST = "https://api.github.com/repos/wiredroid/OpenTeleVIP/releases/latest";

    public static final int FREQ_EVERY_START = 0;
    public static final int FREQ_HOURLY = 1;
    public static final int FREQ_12H = 2;
    public static final int FREQ_DAILY = 3;
    public static final int FREQ_WEEKLY = 4;
    public static final int FREQ_MANUAL = 5;

    private static final long HOUR = 60L * 60 * 1000;
    private static final long DAY = 24L * HOUR;
    /** Wait for the client to settle, and come after the Ghost Mode warning. */
    private static final long START_DELAY = 30_000;
    private static final int TIMEOUT = 15_000;
    /** A release's JSON is a few KB; anything far past that is not what we asked for. */
    private static final int MAX_BYTES = 512 * 1024;

    private static final String LAST_CHECK = "UpdateCheckLast";
    private static final String SKIPPED = "UpdateCheckSkipped";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "TeleVip-UpdateCheck");
        thread.setDaemon(true);
        return thread;
    });

    private UpdateCheck() {
    }

    public static String installedVersion() {
        return BuildConfig.VERSION_NAME;
    }

    public static long lastCheckedMs() {
        return ConfigPreferences.getLong(PREF_LAST);
    }

    public static int frequency() {
        return ConfigPreferences.getInt(PREF_FREQ, FREQ_DAILY);
    }

    public static void setFrequency(int freq) {
        ConfigPreferences.putInt(PREF_FREQ, freq);
    }

    public static long intervalFor(int freq) {
        switch (freq) {
            case FREQ_EVERY_START: return 0L;
            case FREQ_HOURLY: return HOUR;
            case FREQ_12H: return 12L * HOUR;
            case FREQ_WEEKLY: return 7L * DAY;
            case FREQ_MANUAL: return Long.MAX_VALUE;
            case FREQ_DAILY:
            default: return DAY;
        }
    }

    public static String endpoint() {
        String custom = ConfigPreferences.getString(PREF_ENDPOINT);
        return (custom != null && !custom.trim().isEmpty()) ? custom.trim() : DEFAULT_LATEST;
    }

    /** At start: checks when the configured frequency allows and an endpoint is configured. */
    public static void init(SettingsController settingsController) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                if (checkRestartNeeded(settingsController.getContext())) return;
                if (!ConfigPreferences.getBoolean(Keys.CheckForUpdates, true)) return;
                if (endpoint().isEmpty()) return;
                int freq = frequency();
                if (freq == FREQ_MANUAL) return;
                long last = ConfigPreferences.getLong(LAST_CHECK);
                long now = System.currentTimeMillis();
                long wait = intervalFor(freq);
                // A clock set back would otherwise hold the next check off for good.
                if (wait > 0 && now - last < wait && now >= last) return;
                ConfigPreferences.putLong(LAST_CHECK, now);
                fetch(release -> {
                    if (release == null) return;
                    if (!Release.isNewer(release.version, installedVersion())) return;
                    if (release.tag.equals(ConfigPreferences.getString(SKIPPED))) return;
                    show(settingsController.getContext(), release, true);
                });
            } catch (Throwable t) {
                Logger.e(t);
            }
        }, START_DELAY);
    }

    /** "Check for updates" in the settings: checks now, and says so when there is nothing new. */
    public static void checkNow(SettingsController settingsController) {
        try {
            Context ctx = settingsController.getContext();
            if (endpoint().isEmpty()) {
                Toast.makeText(ctx, "No update endpoint configured (zero-telemetry mode)", Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(ctx, Translator.get(Keys.UpdateChecking), Toast.LENGTH_SHORT).show();
            fetch(release -> {
                Context context = settingsController.getContext();
                if (release == null) {
                    Toast.makeText(context, Translator.get(Keys.UpdateCheckFailed), Toast.LENGTH_SHORT).show();
                } else if (Release.isNewer(release.version, installedVersion())) {
                    ConfigPreferences.remove(SKIPPED);
                    show(context, release, false);
                } else {
                    Toast.makeText(context, Translator.get(Keys.UpdateUpToDate, installedVersion()), Toast.LENGTH_SHORT).show();
                }
            });
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private interface Result {
        void onResult(Release release);
    }

    /** Reads the latest release off the main thread and hands it over on it; null on failure. */
    private static void fetch(Result result) {
        EXECUTOR.execute(() -> {
            Release release = null;
            try {
                release = latest();
            } catch (Throwable t) {
                Logger.w("Update check failed: " + t);
            }
            Release found = release;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    result.onResult(found);
                } catch (Throwable t) {
                    Logger.e(t);
                }
            });
        });
    }

    /** Detects when a newer OpenTeleVIP APK is installed on disk while an older one is loaded. */
    private static boolean checkRestartNeeded(Context context) {
        if (!(context instanceof Activity)) return false;
        Activity activity = (Activity) context;
        if (activity.isFinishing() || activity.isDestroyed()) return false;
        try {
            android.content.pm.PackageInfo pi = context.getPackageManager()
                    .getPackageInfo(BuildConfig.APPLICATION_ID, 0);
            long installedCode = com.my.televip.utils.Utils.versionCode(pi);
            if (installedCode > BuildConfig.VERSION_CODE) {
                AlertDialog d = new AlertDialog(activity);
                d.setTitle("OpenTeleVIP updated");
                d.setMessage("Version " + pi.versionName + " is installed, but " + installedVersion()
                        + " is still running. Restart Telegram to load the update.");
                d.setPositiveButton(Translator.get(Keys.RestartApp), AlertDialog.click(() -> {
                    Intent intent = activity.getPackageManager().getLaunchIntentForPackage(com.my.televip.utils.Utils.pkgName);
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        activity.startActivity(intent);
                    }
                    activity.finishAffinity();
                    android.os.Process.killProcess(android.os.Process.myPid());
                }));
                d.setNegativeButton(Translator.get(Keys.UpdateLater), null);
                Translator.withTextDirection(d::show);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Pure helper: extracts the latest version string from the first `## X.Y.Z` heading in CHANGELOG.md. */
    public static String parseVersionFromChangelog(String markdown) {
        if (markdown == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^##\\s+v?(\\d+\\.\\d+(?:\\.\\d+)?)", java.util.regex.Pattern.MULTILINE)
                .matcher(markdown);
        return m.find() ? m.group(1) : null;
    }

    private static Release latest() throws Exception {
        String urlStr = endpoint();
        if (urlStr.isEmpty() || !urlStr.startsWith("https://")) return null;
        try {
            HttpsURLConnection connection = (HttpsURLConnection) new URL(urlStr)
                    .openConnection(com.my.televip.utils.ProxyHelper.telegramProxy());
            try {
                connection.setConnectTimeout(TIMEOUT);
                connection.setReadTimeout(TIMEOUT);
                connection.setUseCaches(false);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "OpenTeleVIP");
                if (connection.getResponseCode() == 200) {
                    JSONObject json = new JSONObject(read(connection.getInputStream()));
                    if (!json.optBoolean("draft") && !json.optBoolean("prerelease")) {
                        String tag = json.optString("tag_name", "");
                        String url = json.optString("html_url", "");
                        if (!tag.isEmpty() && !url.isEmpty() && url.startsWith("https://")) {
                            return new Release(tag, url, json.optString("body", ""));
                        }
                    }
                }
            } finally {
                connection.disconnect();
            }
        } catch (Throwable primaryFailed) {
            Logger.w("Primary update check failed, trying jsDelivr mirror: " + primaryFailed);
        }
        // Fallback mirror via jsDelivr for regions where api.github.com is blocked.
        HttpsURLConnection fallback = (HttpsURLConnection) new URL(
                "https://cdn.jsdelivr.net/gh/wiredroid/OpenTeleVIP@main/CHANGELOG.md")
                .openConnection(com.my.televip.utils.ProxyHelper.telegramProxy());
        try {
            fallback.setConnectTimeout(TIMEOUT);
            fallback.setReadTimeout(TIMEOUT);
            fallback.setUseCaches(false);
            fallback.setRequestProperty("User-Agent", "OpenTeleVIP");
            if (fallback.getResponseCode() != 200) return null;
            String ver = parseVersionFromChangelog(read(fallback.getInputStream()));
            if (ver == null || ver.isEmpty()) return null;
            return new Release("v" + ver, "https://github.com/wiredroid/OpenTeleVIP/releases/latest", "");
        } finally {
            fallback.disconnect();
        }
    }

    private static String read(InputStream in) throws Exception {
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = stream.read(buffer)) != -1) {
                out.write(buffer, 0, n);
                if (out.size() > MAX_BYTES) throw new IllegalStateException("response too large");
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** The update prompt: what's new, Download (the release page), Later and Skip this version. */
    private static void show(Context context, Release release, boolean offerSkip) {
        if (!(context instanceof Activity)) return;
        Activity activity = (Activity) context;
        if (activity.isFinishing() || activity.isDestroyed()) return;

        AlertDialog dialog = new AlertDialog(activity);
        dialog.setTitle(Translator.get(Keys.UpdateAvailable, release.version));
        String installed = Translator.get(Keys.UpdateInstalled, installedVersion());
        dialog.setMessage(release.notes.isEmpty() ? installed : installed + "\n\n" + release.notes);
        dialog.setPositiveButton(Translator.get(Keys.UpdateDownload), AlertDialog.click(() -> open(activity, release.url)));
        dialog.setNegativeButton(Translator.get(Keys.UpdateLater), null);
        if (offerSkip) {
            dialog.setNeutralButton(Translator.get(Keys.UpdateSkip), AlertDialog.click(() -> ConfigPreferences.putString(SKIPPED, release.tag)));
        }
        Translator.withTextDirection(dialog::show);
    }

    /** In the phone's browser, where the APK downloads and installs; the client's otherwise. */
    private static void open(Activity activity, String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Throwable t) {
            try {
                Browser.openUrl(activity, url);
            } catch (Throwable t2) {
                Logger.e(t2);
            }
        }
    }
}
