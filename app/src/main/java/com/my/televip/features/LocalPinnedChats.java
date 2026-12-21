package com.my.televip.features;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.virtuals.messenger.UserConfig;

import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Allows pinning more than 5 chats locally on accounts without server-side Telegram Premium.
 * Extra pins are stored per account in ConfigPreferences and hooked into MessagesController.pinDialog.
 */
public final class LocalPinnedChats {

    public static final String PREF_ENABLED = "LocalUnlimitedPins";
    private static final String PREF_LIST_PREFIX = "LocalExtraPins_";
    private static volatile boolean initialized = false;

    private LocalPinnedChats() {
    }

    public static boolean isEnabled() {
        return ConfigPreferences.getBoolean(PREF_ENABLED, false);
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> mc = ClassLoad.getClass(ClassNames.MESSAGES_CONTROLLER);
            if (mc == null) return;
            for (Method m : mc.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if ("pinDialog".equals(m.getName()) && p.length == 4
                        && p[0] == long.class && p[1] == boolean.class && p[3] == long.class) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (!isEnabled()) return;
                            long dialogId = (long) param.args[0];
                            boolean pinned = (boolean) param.args[1];
                            int account = accountOf(param.thisObject);
                            if (pinned && !com.my.televip.virtuals.messenger.UserConfig.hasRealPremium()
                                    && countPinnedDialogs(param.thisObject) >= 5) {
                                if (applyLocalPin(param.thisObject, dialogId, true)) {
                                    addExtraPin(account, dialogId);
                                    param.setResult(true);
                                }
                            } else if (!pinned) {
                                removeExtraPin(account, dialogId);
                            }
                        }

                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (!isEnabled()) return;
                            boolean pinned = (boolean) param.args[1];
                            long dialogId = (long) param.args[0];
                            int account = accountOf(param.thisObject);
                            Object res = param.getResult();
                            boolean succeeded = res instanceof Boolean && (Boolean) res;
                            if (!succeeded && pinned) {
                                if (applyLocalPin(param.thisObject, dialogId, true)) {
                                    addExtraPin(account, dialogId);
                                    param.setResult(true);
                                }
                            } else if (!pinned) {
                                removeExtraPin(account, dialogId);
                            }
                        }
                    });
                } else if ("processLoadedDialogs".equals(m.getName())) {
                    HMethod.hookMethod(m, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (!isEnabled()) return;
                            int account = accountOf(param.thisObject);
                            Set<Long> extras = getExtraPins(account);
                            if (extras.isEmpty()) return;
                            boolean changed = false;
                            for (Long id : extras) {
                                if (applyLocalPin(param.thisObject, id, true)) changed = true;
                            }
                            if (changed) notifyReload(param.thisObject);
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static int accountOf(Object mc) {
        if (mc != null) {
            try {
                return mc.getClass().getField("currentAccount").getInt(mc);
            } catch (Throwable ignored) {
            }
        }
        return UserConfig.getSelectedAccount();
    }

    private static int countPinnedDialogs(Object mc) {
        try {
            Method getDialogs = mc.getClass().getMethod("getDialogs", int.class);
            Object listObj = getDialogs.invoke(mc, 0);
            if (!(listObj instanceof java.util.List)) return 0;
            int count = 0;
            for (Object d : (java.util.List<?>) listObj) {
                if (d == null) continue;
                try {
                    if (d.getClass().getField("pinned").getBoolean(d)) count++;
                } catch (Throwable ignored) {
                }
            }
            return count;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static boolean applyLocalPin(Object mc, long dialogId, boolean pin) {
        try {
            Object dict = mc.getClass().getField("dialogs_dict").get(mc);
            if (dict == null) return false;
            Method get = dict.getClass().getMethod("get", long.class);
            Object dialog = get.invoke(dict, dialogId);
            if (dialog == null) return false;
            dialog.getClass().getField("pinned").setBoolean(dialog, pin);
            if (pin) {
                int maxNum = 10;
                try {
                    Method getDialogs = mc.getClass().getMethod("getDialogs", int.class);
                    Object listObj = getDialogs.invoke(mc, 0);
                    if (listObj instanceof java.util.List) {
                        for (Object d : (java.util.List<?>) listObj) {
                            if (d == null) continue;
                            try {
                                int pn = d.getClass().getField("pinnedNum").getInt(d);
                                if (pn > maxNum) maxNum = pn;
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
                dialog.getClass().getField("pinnedNum").setInt(dialog, maxNum + 1);
            } else {
                dialog.getClass().getField("pinnedNum").setInt(dialog, 0);
            }
            Method sort = mc.getClass().getMethod("sortDialogs", java.util.HashMap.class);
            sort.invoke(mc, new Object[]{null});
            notifyReload(mc);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void notifyReload(Object mc) {
        try {
            Method getNc = mc.getClass().getMethod("getNotificationCenter");
            Object nc = getNc.invoke(mc);
            if (nc != null) {
                int event = com.my.televip.Class.ClassLoad.getClass(ClassNames.NOTIFICATION_CENTER)
                        .getField("dialogsNeedReload").getInt(null);
                nc.getClass().getMethod("postNotificationName", int.class, Object[].class)
                        .invoke(nc, event, new Object[0]);
            }
        } catch (Throwable ignored) {
        }
    }

    public static Set<Long> getExtraPins(int account) {
        Set<Long> out = new LinkedHashSet<>();
        String raw = ConfigPreferences.getString(PREF_LIST_PREFIX + account);
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split(",")) {
            try {
                long id = Long.parseLong(part.trim());
                if (id != 0) out.add(id);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static void addExtraPin(int account, long dialogId) {
        if (dialogId == 0) return;
        Set<Long> pins = getExtraPins(account);
        if (pins.add(dialogId)) save(account, pins);
    }

    public static void removeExtraPin(int account, long dialogId) {
        Set<Long> pins = getExtraPins(account);
        if (pins.remove(dialogId)) save(account, pins);
    }

    private static void save(int account, Set<Long> pins) {
        StringBuilder sb = new StringBuilder();
        for (Long id : pins) {
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        ConfigPreferences.putString(PREF_LIST_PREFIX + account, sb.toString());
    }
}
