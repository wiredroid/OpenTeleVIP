package com.my.televip.backup;

import com.my.televip.Database.DeletedMessageDatabase;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * JSON serialization, strict validation, and Merge/Overwrite deduplication for deleted messages
 * backups. Pure Java core (using java.util.Base64) so it is unit-testable on the JVM.
 */
public final class DeletedMessagesBackup {

    public static final String FORMAT_ID = "opentelevip.deleted_messages";
    public static final int FORMAT_VERSION = 1;

    private DeletedMessagesBackup() {
    }

    public static String serialize(List<DeletedMessageDatabase.Record> records) throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT_ID);
        root.put("version", FORMAT_VERSION);
        root.put("exportedAt", System.currentTimeMillis());
        JSONArray arr = new JSONArray();
        if (records != null) {
            for (DeletedMessageDatabase.Record r : records) {
                JSONObject o = new JSONObject();
                o.put("account", r.account);
                o.put("dialogId", r.dialogId);
                o.put("msgId", r.msgId);
                o.put("topicId", r.topicId);
                o.put("msgDate", r.msgDate);
                o.put("textPreview", r.textPreview == null ? "" : r.textPreview);
                o.put("sizeBytes", r.sizeBytes);
                o.put("deletedAt", r.deletedAt);
                if (r.data != null) {
                    o.put("data", Base64.getEncoder().encodeToString(r.data));
                }
                arr.put(o);
            }
        }
        root.put("messages", arr);
        return root.toString();
    }

    public static List<DeletedMessageDatabase.Record> parseAndValidate(String json) throws Exception {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("This file is not a valid backup");
        }
        JSONObject root = new JSONObject(json);
        if (!FORMAT_ID.equals(root.optString("format"))) {
            throw new IllegalArgumentException("This file is not a valid OpenTeleVIP deleted messages backup");
        }
        JSONArray arr = root.optJSONArray("messages");
        if (arr == null) {
            throw new IllegalArgumentException("Backup file is missing messages array");
        }
        List<DeletedMessageDatabase.Record> out = new ArrayList<>(arr.length());
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String dataB64 = o.optString("data", "");
            byte[] data = dataB64.isEmpty() ? null : Base64.getDecoder().decode(dataB64);
            out.add(new DeletedMessageDatabase.Record(
                    o.getLong("account"),
                    o.getLong("dialogId"),
                    o.getInt("msgId"),
                    o.optLong("topicId", 0),
                    o.optInt("msgDate", 0),
                    data,
                    o.optString("textPreview", ""),
                    o.optInt("sizeBytes", data == null ? 0 : data.length),
                    o.optLong("deletedAt", System.currentTimeMillis())
            ));
        }
        return out;
    }

    /**
     * Pure merge helper: counts how many incoming records are strictly new relative to existing keys.
     * Re-importing the exact same backup with Merge reports 0.
     */
    public static int countNewRecords(List<DeletedMessageDatabase.Record> existing,
                                      List<DeletedMessageDatabase.Record> incoming) {
        Set<String> keys = new HashSet<>();
        if (existing != null) {
            for (DeletedMessageDatabase.Record r : existing) {
                keys.add(r.account + ":" + r.dialogId + ":" + r.msgId);
            }
        }
        int added = 0;
        if (incoming != null) {
            for (DeletedMessageDatabase.Record r : incoming) {
                if (keys.add(r.account + ":" + r.dialogId + ":" + r.msgId)) {
                    added++;
                }
            }
        }
        return added;
    }
}
