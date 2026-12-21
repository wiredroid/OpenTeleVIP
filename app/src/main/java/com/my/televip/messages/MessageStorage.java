package com.my.televip.messages;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.text.TextUtils;

import com.my.televip.Database.DeletedMessageDatabase;
import com.my.televip.application.ApplicationLoaderHook;
import com.my.televip.features.ShowDeletedMessages;
import com.my.televip.logging.Logger;
import com.my.televip.virtuals.SQLite.SQLiteCursor;
import com.my.televip.virtuals.SQLite.SQLiteDatabase;
import com.my.televip.virtuals.SQLite.SQLitePreparedStatement;
import com.my.televip.virtuals.messenger.MessagesStorage;
import com.my.televip.virtuals.messenger.UserConfig;
import com.my.televip.virtuals.tgnet.NativeByteBuffer;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

public class MessageStorage {

    private static final Handler storage = new Handler(makeLooper("Storage"));

    public static File getStorageFile() {
        File dir = new File(
                ApplicationLoaderHook.getApplicationContext()
                        .getFilesDir().getParentFile(),
                "TeleVip"
        );
        if (!dir.exists() && !dir.mkdir()) {
            Logger.w("Cannot create " + dir.getAbsolutePath());
        }
        return dir;
    }

    public static Looper makeLooper(String str) {
        HandlerThread handlerThread = new HandlerThread("OpenTeleVIP - " + str, Process.THREAD_PRIORITY_DISPLAY);
        handlerThread.start();
        return handlerThread.getLooper();
    }

    public static void markMessagesDeleted(MessagesStorage messagesStorage, final long dialogId, ArrayList<Integer> delMsg) {
        if (messagesStorage == null || delMsg == null || delMsg.isEmpty()) return;
        try {
            final int account = UserConfig.getSelectedAccount();
            messagesStorage.getStorageQueue().postRunnable(() -> {
                SQLiteDatabase db = messagesStorage.getDatabase();
                Context app = ApplicationLoaderHook.getApplicationContext();
                for (int i = 0; i < 2; ++i) {
                    final String table = i == 0 ? "messages_v2" : "messages_topics";
                    String query = "SELECT data,mid,uid,date FROM " + table
                            + " WHERE " + (dialogId == 0 ? "is_channel" : "uid") + " = " + dialogId
                            + " AND mid IN (" + TextUtils.join(",", delMsg) + ");";
                    String update = "UPDATE " + table + " SET data = ? WHERE uid = ? AND mid = ?";
                    SQLiteCursor cursor = null;
                    SQLitePreparedStatement state = null;
                    try {
                        cursor = db.queryFinalized(query, new Object[]{});
                        state = db.executeFast(update);

                        while (cursor.next()) {
                            NativeByteBuffer data = cursor.byteBufferValue(0);
                            if (data == null || data.nativeByteBuffer == null) continue;
                            int mid = cursor.intValue(1);
                            long lastDialogId = cursor.longValue(2);
                            int msgDate = 0;
                            try {
                                msgDate = cursor.intValue(3);
                            } catch (Throwable ignored) {
                            }

                            data.position(4);
                            int flags = data.readInt32(true);
                            flags |= ShowDeletedMessages.FLAG_DELETED;
                            data.position(4);
                            data.writeInt32(flags);
                            data.position(0);

                            // Snapshot into persistent OpenTeleVIP archive so reloads/auto-delete cannot wipe it.
                            if (app != null && data.nativeByteBuffer != null) {
                                try {
                                    byte[] raw = readBytes(data);
                                    if (raw != null && raw.length > 0) {
                                        DeletedMessageDatabase.get(app).saveRecord(
                                                new DeletedMessageDatabase.Record(
                                                        account, lastDialogId, mid, 0L, msgDate,
                                                        raw, "", raw.length, System.currentTimeMillis()));
                                    }
                                    data.position(0);
                                } catch (Throwable ignored) {
                                }
                            }

                            state.requery();
                            state.bindByteBuffer(1, data);
                            state.bindLong(2, lastDialogId);
                            state.bindInteger(3, mid);
                            state.step();

                            data.reuse();
                        }
                    } catch (Throwable e) {
                        Logger.e(e);
                    } finally {
                        if (cursor != null) cursor.dispose();
                        if (state != null) state.dispose();
                    }
                }
            });
        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    /** Re-inserts archived deleted messages into Telegram's messages_v2 on the storage queue. */
    public static void reinjectDeletedMessages(List<DeletedMessageDatabase.Record> records) {
        if (records == null || records.isEmpty()) return;
        try {
            int account = UserConfig.getSelectedAccount();
            MessagesStorage ms = MessagesStorage.getInstance(account);
            ms.getStorageQueue().postRunnable(() -> {
                SQLiteDatabase db = ms.getDatabase();
                SQLitePreparedStatement state = null;
                try {
                    state = db.executeFast(
                            "INSERT OR IGNORE INTO messages_v2 (mid, uid, read_state, send_state, date, data, out, ttl, media, is_channel) VALUES (?, ?, 0, 0, ?, ?, 0, 0, 0, ?)");
                    for (DeletedMessageDatabase.Record r : records) {
                        if (r.data == null || r.data.length == 0) continue;
                        if (r.account != account) continue;
                        ByteBuffer bb = ByteBuffer.allocateDirect(r.data.length);
                        bb.put(r.data);
                        bb.flip();
                        state.requery();
                        state.bindInteger(1, r.msgId);
                        state.bindLong(2, r.dialogId);
                        state.bindInteger(3, r.msgDate);
                        state.bindByteBuffer(4, bb);
                        state.bindInteger(5, r.dialogId < 0 ? 1 : 0);
                        state.step();
                    }
                } catch (Throwable t) {
                    Logger.e(t);
                } finally {
                    if (state != null) state.dispose();
                }
            });
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    /** Removes rows carrying FLAG_DELETED from Telegram's local database across accounts. */
    public static void purgeFlaggedDeletedRows() {
        for (int acc = 0; acc < 4; acc++) {
            final int account = acc;
            try {
                MessagesStorage ms = MessagesStorage.getInstance(account);
                if (ms == null) continue;
                ms.getStorageQueue().postRunnable(() -> {
                    SQLiteDatabase db = ms.getDatabase();
                    for (String table : new String[]{"messages_v2", "messages_topics"}) {
                        SQLiteCursor cursor = null;
                        SQLitePreparedStatement del = null;
                        try {
                            cursor = db.queryFinalized("SELECT mid, uid, data FROM " + table, new Object[]{});
                            del = db.executeFast("DELETE FROM " + table + " WHERE uid = ? AND mid = ?");
                            while (cursor.next()) {
                                int mid = cursor.intValue(0);
                                long uid = cursor.longValue(1);
                                NativeByteBuffer data = cursor.byteBufferValue(2);
                                if (data.nativeByteBuffer == null) continue;
                                data.position(4);
                                int flags = data.readInt32(true);
                                data.reuse();
                                if ((flags & ShowDeletedMessages.FLAG_DELETED) != 0) {
                                    del.requery();
                                    del.bindLong(1, uid);
                                    del.bindInteger(2, mid);
                                    del.step();
                                }
                            }
                        } catch (Throwable ignored) {
                        } finally {
                            if (cursor != null) cursor.dispose();
                            if (del != null) del.dispose();
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static byte[] readBytes(NativeByteBuffer nbb) {
        try {
            Object bufObj = nbb.nativeByteBuffer.getClass().getField("buffer").get(nbb.nativeByteBuffer);
            if (bufObj instanceof ByteBuffer) {
                ByteBuffer dup = ((ByteBuffer) bufObj).duplicate();
                dup.position(0);
                byte[] out = new byte[dup.remaining()];
                dup.get(out);
                return out;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static Handler getStorage() {
        return storage;
    }
}
