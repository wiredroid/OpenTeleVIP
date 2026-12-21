package com.my.televip.features;

import android.content.SharedPreferences;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.virtuals.messenger.MessagesController;

/**
 * Suppresses Telegram's "Choose your language" suggestion dialog that can reappear when
 * switching accounts. Enabled by default.
 */
public final class HideLanguageSuggestion {

    public static final String PREF_KEY = "HideLanguageSuggestion";

    private HideLanguageSuggestion() {
    }

    public static boolean isEnabled() {
        return ConfigPreferences.getBoolean(PREF_KEY, true);
    }

    public static void apply() {
        if (!isEnabled()) return;
        try {
            SharedPreferences prefs = MessagesController.getGlobalMainSettings();
            if (prefs != null && !prefs.getBoolean("language_showed2", false)) {
                prefs.edit().putBoolean("language_showed2", true).apply();
            }
        } catch (Throwable ignored) {
        }
    }
}
