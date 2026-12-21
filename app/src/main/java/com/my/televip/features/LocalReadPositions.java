package com.my.televip.features;

import android.content.Context;
import android.content.SharedPreferences;

import com.my.televip.obfuscate.AutomationResolver;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps per-(account, dialogId, topicId) local read positions so that when Hide Seen blocks
 * read receipts from reaching Telegram's servers, chats and forum topics still reopen where
 * the user actually stopped reading instead of jumping days or weeks backward.
 *
 * <p>Core monotonic map logic is pure Java so it can be unit-tested on the JVM.</p>
 */
public final class LocalReadPositions {

    private static final String PREF_NAME = "OpenTeleVIP_ReadPos";
    private static final Map<String, Integer> MEMORY = new ConcurrentHashMap<>();
    private static volatile SharedPreferences prefs;

    private LocalReadPositions() {
    }

    public static void init(Context context) {
        if (context == null) return;
        try {
            prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            MEMORY.clear();
            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                if (entry.getValue() instanceof Integer) {
                    MEMORY.put(entry.getKey(), (Integer) entry.getValue());
                }
            }
            hookDialogRestore();
        } catch (Throwable ignored) {
        }
    }

    private static volatile boolean hookedRestore = false;

    /** Restores locally recorded read_inbox_max_id when dialogs reload from Telegram servers. */
    private static void hookDialogRestore() {
        if (hookedRestore) return;
        hookedRestore = true;
        try {
            Class<?> mc = com.my.televip.Class.ClassLoad.getClass(com.my.televip.Class.ClassNames.MESSAGES_CONTROLLER);
            if (mc == null) return;
            String pldName = AutomationResolver.resolve(
                    "MessagesController", "processLoadedDialogs", AutomationResolver.ResolverType.Method);
            int hooked = 0;
            for (java.lang.reflect.Method m : mc.getDeclaredMethods()) {
                if (!pldName.equals(m.getName())) continue;
                hookProcessLoadedDialogs(m);
                hooked++;
            }
            if (hooked == 0) {
                for (java.lang.reflect.Method m : mc.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (m.getReturnType() == void.class && p.length >= 1
                            && p[0].getName().contains("messages_Dialogs")) {
                        hookProcessLoadedDialogs(m);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void hookProcessLoadedDialogs(java.lang.reflect.Method m) {
        com.my.televip.hooks.HMethod.hookMethod(m, new com.my.televip.base.AbstractMethodHook() {
            @Override
            protected void beforeMethod(MethodHookParam param) {
                if (com.my.televip.Configs.ConfigManager.hideSeen == null
                        || !com.my.televip.Configs.ConfigManager.hideSeen.isEnable()) return;
                int account = accountOfController(param.thisObject);
                for (Object arg : param.args) {
                    if (arg == null) continue;
                    try {
                        java.lang.reflect.Field dialogsField = arg.getClass().getField("dialogs");
                        Object listObj = dialogsField.get(arg);
                        if (!(listObj instanceof java.util.List)) continue;
                        for (Object d : (java.util.List<?>) listObj) {
                            if (d == null) continue;
                            long did = d.getClass().getField("id").getLong(d);
                            int serverMax = d.getClass().getField("read_inbox_max_id").getInt(d);
                            int topMsg = d.getClass().getField("top_message").getInt(d);
                            int merged = mergeWithServer(account, did, 0, serverMax);
                            if (merged > serverMax) {
                                d.getClass().getField("read_inbox_max_id").setInt(d, merged);
                                if (merged >= topMsg) {
                                    d.getClass().getField("unread_count").setInt(d, 0);
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    private static int accountOfController(Object controller) {
        if (controller != null) {
            try {
                java.lang.reflect.Field f = controller.getClass().getField("currentAccount");
                return f.getInt(controller);
            } catch (Throwable ignored) {
            }
        }
        return com.my.televip.virtuals.messenger.UserConfig.getSelectedAccount();
    }

    public static String key(int account, long dialogId, int topicId) {
        return account + ":" + dialogId + ":" + topicId;
    }

    /** Records a local read position monotonically (never moves backward). */
    public static void record(int account, long dialogId, int topicId, int maxId) {
        if (dialogId == 0 || maxId <= 0) return;
        String k = key(account, dialogId, topicId);
        Integer prev = MEMORY.get(k);
        if (prev != null && prev >= maxId) return;
        MEMORY.put(k, maxId);
        SharedPreferences p = prefs;
        if (p != null) {
            p.edit().putInt(k, maxId).apply();
        }
    }

    public static void record(int account, long dialogId, int maxId) {
        record(account, dialogId, 0, maxId);
    }

    public static int get(int account, long dialogId, int topicId) {
        Integer v = MEMORY.get(key(account, dialogId, topicId));
        return v == null ? 0 : v;
    }

    public static int get(int account, long dialogId) {
        return get(account, dialogId, 0);
    }

    /** Returns the effective read_inbox_max_id: max(serverValue, localValue). */
    public static int mergeWithServer(int account, long dialogId, int topicId, int serverMaxId) {
        int local = get(account, dialogId, topicId);
        return Math.max(serverMaxId, local);
    }

    public static void clearAll() {
        MEMORY.clear();
        SharedPreferences p = prefs;
        if (p != null) {
            p.edit().clear().apply();
        }
    }
}
