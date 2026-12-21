package com.my.televip.features;

import android.content.Context;

import com.my.televip.compat.ClientCompatRegistry;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.virtuals.ActionBar.AlertDialog;

/**
 * Checks a proposed Telegram client update version against {@link ClientCompatRegistry} and
 * informs the user whether it is Tested OK, Incompatible, or Unknown.
 */
public final class ClientUpdateCompatCheck {

    private ClientUpdateCompatCheck() {
    }

    public static void showDialog(Context context, String pkg, String newVersion, Runnable onProceed) {
        if (context == null) return;
        ClientCompatRegistry.Status status = ClientCompatRegistry.checkVersion(pkg, newVersion);
        String title;
        String msg;
        switch (status) {
            case TESTED_OK:
                title = "Compatibility: Tested OK";
                msg = "Version " + newVersion + " has been verified with OpenTeleVIP.";
                break;
            case BROKEN:
                title = "Compatibility: Broken";
                msg = "Version " + newVersion + " is known to have compatibility issues with OpenTeleVIP. Consider waiting for an update.";
                break;
            case UNKNOWN:
            default:
                title = "Compatibility: Unknown";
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
