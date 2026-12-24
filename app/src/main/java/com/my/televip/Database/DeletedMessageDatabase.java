package com.my.televip.Database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.logging.Logger;
import com.my.televip.messages.MessageStorage;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Persistent archive of deleted messages kept by OpenTeleVIP so they survive busy-group reloads,
 * auto-delete timers, topic removals, and client cache clears.
 */
public class DeletedMessageDatabase extends SQLiteOpenHelper {

    public static final String PREF_LIMIT_BYTES = "DeletedMessagesLimitBytes";
    public static final long DEFAULT_LIMIT_BYTES = 50L * 1024 * 1024; // 50 MB default
    public static final long UNLIMITED = -1L;

    public static final long[] LIMIT_OPTIONS = {
            512L * 1024,
            1024L * 1024,
            5L * 1024 * 1024,
            10L * 1024 * 1024,
            50L * 1024 * 1024,
            100L * 1024 * 1024,
            1024L * 1024 * 1024,
            UNLIMITED
    };

    public static final String[] LIMIT_LABELS = {
            "512 KB", "1 MB", "5 MB", "10 MB", "50 MB", "100 MB", "1 GB", "Unlimited"
    };

    private static final int VERSION = 1;
    private static final String TABLE = "deleted_messages";

    public static final class Record {
        public final long account;
        public final long dialogId;
        public final int msgId;
        public final long topicId;
        public final int msgDate;
        public final byte[] data;
        public final String textPreview;
        public final int sizeBytes;
        public final long deletedAt;

        public Record(long account, long dialogId, int msgId, long topicId, int msgDate,
                      byte[] data, String textPreview, int sizeBytes, long deletedAt) {
            this.account = account;
            this.dialogId = dialogId;
            this.msgId = msgId;
            this.topicId = topicId;
            this.msgDate = msgDate;
            this.data = data;
            this.textPreview = textPreview;
            this.sizeBytes = sizeBytes;
            this.deletedAt = deletedAt;
        }
    }

    private static volatile DeletedMessageDatabase instance;

    private DeletedMessageDatabase(Context context) {
        super(context, getDatabasePath(), null, VERSION);
    }

    public static String getDatabasePath() {
        return new File(MessageStorage.getStorageFile(), "opentelevip_deleted.db").getAbsolutePath();
    }

    public static synchronized DeletedMessageDatabase get(Context context) {
        if (instance == null) instance = new DeletedMessageDatabase(context);
        return instance;
    }

    public static long getLimitBytes() {
        long val = ConfigPreferences.getLong(PREF_LIMIT_BYTES);
        return val == 0L ? DEFAULT_LIMIT_BYTES : val;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "account LONG NOT NULL, "
                + "dialog_id LONG NOT NULL, "
                + "msg_id INTEGER NOT NULL, "
                + "topic_id LONG DEFAULT 0, "
                + "msg_date INTEGER DEFAULT 0, "
                + "data BLOB, "
                + "text_preview TEXT, "
                + "size_bytes INTEGER DEFAULT 0, "
                + "deleted_at LONG NOT NULL, "
                + "PRIMARY KEY (account, dialog_id, msg_id)"
                + ")");
        db.execSQL("CREATE INDEX idx_del_deleted_at ON " + TABLE + " (deleted_at)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    public void saveRecord(Record r) {
        if (r == null) return;
        MessageStorage.getStorage().post(() -> {
            try {
                SQLiteDatabase db = getWritableDatabase();
                ContentValues cv = new ContentValues();
                cv.put("account", r.account);
                cv.put("dialog_id", r.dialogId);
                cv.put("msg_id", r.msgId);
                cv.put("topic_id", r.topicId);
                cv.put("msg_date", r.msgDate);
                cv.put("data", r.data);
                cv.put("text_preview", r.textPreview);
                cv.put("size_bytes", r.sizeBytes);
                cv.put("deleted_at", r.deletedAt);
                db.insertWithOnConflict(TABLE, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                enforceLimit(db);
            } catch (Throwable t) {
                Logger.e(t);
            }
        });
    }

    /** Inserts records according to merge/overwrite semantics; returns count of newly added rows. */
    public int importRecords(List<Record> records, boolean overwrite) {
        int added = 0;
        if (records == null || records.isEmpty()) return 0;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Record r : records) {
                ContentValues cv = new ContentValues();
                cv.put("account", r.account);
                cv.put("dialog_id", r.dialogId);
                cv.put("msg_id", r.msgId);
                cv.put("topic_id", r.topicId);
                cv.put("msg_date", r.msgDate);
                cv.put("data", r.data);
                cv.put("text_preview", r.textPreview);
                cv.put("size_bytes", r.sizeBytes);
                cv.put("deleted_at", r.deletedAt);
                long rowId = db.insertWithOnConflict(TABLE, null, cv,
                        overwrite ? SQLiteDatabase.CONFLICT_REPLACE : SQLiteDatabase.CONFLICT_IGNORE);
                if (rowId != -1L) added++;
            }
            enforceLimit(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return added;
    }

    public List<Record> getAllRecords() {
        List<Record> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT account, dialog_id, msg_id, topic_id, msg_date, data, text_preview, size_bytes, deleted_at FROM " + TABLE, null)) {
            while (c.moveToNext()) {
                out.add(new Record(
                        c.getLong(0), c.getLong(1), c.getInt(2), c.getLong(3),
                        c.getInt(4), c.getBlob(5), c.getString(6), c.getInt(7), c.getLong(8)));
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
        return out;
    }

    public long totalBytes() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COALESCE(SUM(size_bytes), 0) FROM " + TABLE, null)) {
            if (c.moveToFirst()) return c.getLong(0);
        } catch (Throwable ignored) {
        }
        return 0L;
    }

    public int totalCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + TABLE, null)) {
            if (c.moveToFirst()) return c.getInt(0);
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private void enforceLimit(SQLiteDatabase db) {
        long limit = getLimitBytes();
        if (limit == UNLIMITED) return;
        try (Cursor c = db.rawQuery("SELECT COALESCE(SUM(size_bytes), 0) FROM " + TABLE, null)) {
            if (!c.moveToFirst()) return;
            long total = c.getLong(0);
            if (total <= limit) return;
            long toFree = total - limit;
            try (Cursor old = db.rawQuery(
                    "SELECT account, dialog_id, msg_id, size_bytes FROM " + TABLE + " ORDER BY deleted_at ASC", null)) {
                long freed = 0;
                while (old.moveToNext() && freed < toFree) {
                    db.execSQL("DELETE FROM " + TABLE + " WHERE account = ? AND dialog_id = ? AND msg_id = ?",
                            new Object[]{old.getLong(0), old.getLong(1), old.getInt(2)});
                    freed += Math.max(1, old.getInt(3));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void deleteAll() {
        MessageStorage.getStorage().post(() -> {
            try {
                DeletedMessageDatabase open = instance;
                if (open != null) {
                    SQLiteDatabase db = open.getWritableDatabase();
                    db.execSQL("DELETE FROM " + TABLE);
                    db.execSQL("VACUUM");
                } else {
                    deleteDatabaseFiles(new File(getDatabasePath()));
                }
            } catch (Throwable t) {
                Logger.e(t);
            }
        });
    }

    private static void deleteDatabaseFiles(File dbFile) {
        String base = dbFile.getPath();
        for (String suffix : new String[]{"", "-journal", "-wal", "-shm"}) {
            File part = suffix.isEmpty() ? dbFile : new File(base + suffix);
            if (part.exists()) part.delete();
        }
    }
}
