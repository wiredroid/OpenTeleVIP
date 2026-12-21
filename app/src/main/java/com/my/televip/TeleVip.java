package com.my.televip;

import static com.my.televip.obfuscate.AutomationResolver.resolverRegistry;

import android.content.Context;

import com.my.televip.Configs.ConfigManager;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.diagnostics.HookHealth;
import com.my.televip.features.CrashGuards;
import com.my.televip.features.GhostMode;
import com.my.televip.features.LspatchCompat;
import com.my.televip.language.Translator;
import com.my.televip.logging.LogStore;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.RuntimeMappings;
import com.my.televip.settings.SettingsManager;
import com.my.televip.settings.controller.SettingsController;
import com.my.televip.updates.UpdateCheck;
import com.my.televip.utils.Utils;

public class TeleVip {

    public static void startHook(Context context) {
        try {
            LogStore.init(context);
            // Before any feature looks a name up: the names this build really uses, from its APK.
            RuntimeMappings.activate(context, Utils.pkgName);
            resolverRegistry.loadParameter();
            Translator.init();
            AndroidUtilities.init(context);

            // LSPatch secondary-process widget crash-loop fix & RecyclerView layout crash guard.
            LspatchCompat.applyFixes(context);
            CrashGuards.init();

            SettingsController settingsController = new SettingsController(context);

            ConfigManager.loadAndRead(context);
            SettingsManager.init(settingsController);
            com.my.televip.updates.ModuleUpdateWatcher.init(context);
            GhostMode.warnIfNotWorking();
            UpdateCheck.init(settingsController);

        } catch (Throwable e) {
            Logger.e(e);
        } finally {
            // Reported even when setup threw part way through - that is when it matters most.
            HookHealth.logReport();
        }
    }
}
