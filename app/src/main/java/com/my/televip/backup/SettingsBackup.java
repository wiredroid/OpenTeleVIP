package com.my.televip.backup;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;

/**
 * Exports and imports all OpenTeleVIP settings (switches, theme, glass, language, ad rules)
 * as JSON, excluding volatile runtime timestamps.
 */
public final class SettingsBackup {

    public static final String FORMAT_ID = "opentelevip.settings";

    private SettingsBackup() {
    }

    public static String exportJson(Context context) throws Exception {
        SharedPreferences prefs = context.getApplicationContext().getSharedPreferences("TeleVip", Context.MODE_PRIVATE);
        JSONObject root = new JSONObject();
        root.put("format", FORMAT_ID);
        root.put("version", 1);
        JSONObject values = new JSONObject();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            String key = entry.getKey();
            if (isVolatile(key)) continue;
            Object v = entry.getValue();
            if (v instanceof Boolean || v instanceof Integer || v instanceof Long || v instanceof String) {
                JSONObject typed = new JSONObject();
                typed.put("type", v.getClass().getSimpleName());
                typed.put("value", v);
                values.put(key, typed);
            }
        }
        root.put("settings", values);
        return root.toString(2);
    }

    public static int importJson(Context context, String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (!FORMAT_ID.equals(root.optString("format"))) {
            throw new IllegalArgumentException("Not a valid OpenTeleVIP settings file");
        }
        JSONObject values = root.getJSONObject("settings");
        SharedPreferences.Editor editor = context.getApplicationContext()
                .getSharedPreferences("TeleVip", Context.MODE_PRIVATE).edit();
        JSONArray names = values.names();
        int count = 0;
        if (names != null) {
            for (int i = 0; i < names.length(); i++) {
                String key = names.getString(i);
                JSONObject typed = values.getJSONObject(key);
                String type = typed.getString("type");
                switch (type) {
                    case "Boolean": editor.putBoolean(key, typed.getBoolean("value")); count++; break;
                    case "Integer": editor.putInt(key, typed.getInt("value")); count++; break;
                    case "Long": editor.putLong(key, typed.getLong("value")); count++; break;
                    case "String": editor.putString(key, typed.getString("value")); count++; break;
                }
            }
        }
        editor.apply();
        return count;
    }

    private static boolean isVolatile(String key) {
        return key.startsWith("UpdateCheckLast")
                || key.startsWith("AdFilterRemoteLast")
                || key.startsWith("AdFilterRemoteCache");
    }
}
