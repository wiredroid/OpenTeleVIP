package com.my.televip.features;

import com.my.televip.Database.DeletedMessageDatabase;
import com.my.televip.Database.MessageDatabase;
import com.my.televip.logging.Logger;

/**
 * Deletes everything OpenTeleVIP keeps on this phone: edit history, persistent deleted-messages
 * archive, kept self-destructing media list, and local read positions.
 */
public final class ClearSavedData {

    private ClearSavedData() {
    }

    public static void run() {
        try {
            MessageDatabase.deleteAll();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            DeletedMessageDatabase.deleteAll();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            KeptSecretMedia.clear();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            LocalReadPositions.clearAll();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            com.my.televip.messages.MessageStorage.purgeFlaggedDeletedRows();
        } catch (Throwable t) {
            Logger.e(t);
        }
    }
}
