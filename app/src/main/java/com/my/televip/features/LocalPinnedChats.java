package com.my.televip.features;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.utils.Utils;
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
            String pinDialogName = AutomationResolver.resolve("MessagesController", "pinDialog", AutomationResolver.ResolverType.Method);
            String pldName = AutomationResolver.resolve("MessagesController", "processLoadedDialogs", AutomationResolver.ResolverType.Method);
            boolean hookedPld = false;
            AbstractMethodHook pldHook = new AbstractMethodHook() {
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
            };
            for (Method m : mc.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (pinDialogName.equals(m.getName()) && p.length == 4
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
                } else if (pldName.equals(m.getName())) {
                    HMethod.hookMethod(m, pldHook);
                    hookedPld = true;
                }
            }
            if (!hookedPld) {
                for (Method m : mc.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (m.getReturnType() == void.class && p.length >= 1
                            && p[0].getName().contains("messages_Dialogs")) {
                        HMethod.hookMethod(m, pldHook);
                    }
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
            String getDialogsName = AutomationResolver.resolve("MessagesController", "getDialogs", AutomationResolver.ResolverType.Method);
            Method getDialogs = mc.getClass().getMethod(getDialogsName, int.class);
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
            String dictField = AutomationResolver.resolve("MessagesController", "dialogs_dict", AutomationResolver.ResolverType.Field);
            Object dict = XReflect.getObjectField(mc, dictField);
            if (dict == null) return false;
            String getName = AutomationResolver.resolve("LongSparseArray", "get", AutomationResolver.ResolverType.Method);
            Method get = dict.getClass().getMethod(getName, long.class);
            Object dialog = get.invoke(dict, dialogId);
            if (dialog == null) return false;
            dialog.getClass().getField("pinned").setBoolean(dialog, pin);
            if (pin) {
                int maxNum = 10;
                try {
                    String getDialogsName = AutomationResolver.resolve("MessagesController", "getDialogs", AutomationResolver.ResolverType.Method);
                    Method getDialogs = mc.getClass().getMethod(getDialogsName, int.class);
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
            Method sort = null;
            Class<?> lsaCls = XReflect.findClassIfExists(
                    AutomationResolver.resolve("androidx.collection.LongSparseArray"), Utils.classLoader);
            if (lsaCls != null) {
                String sortL = AutomationResolver.resolveOverload("MessagesController", "sortDialogsL", "sortDialogs");
                sort = XReflect.findMethodExactIfExists(mc.getClass(), sortL, lsaCls);
            }
            if (sort == null) {
                String sortM = AutomationResolver.resolveOverload("MessagesController", "sortDialogsM", "sortDialogs");
                sort = XReflect.findMethodExactIfExists(mc.getClass(), sortM, java.util.HashMap.class);
            }
            if (sort != null) {
                sort.setAccessible(true);
                sort.invoke(mc, new Object[]{null});
            }
            notifyReload(mc);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void notifyReload(Object mc) {
        try {
            Class<?> ncCls = ClassLoad.getClass(ClassNames.NOTIFICATION_CENTER);
            Object nc = null;
            if (ncCls != null) {
                String getInstName = AutomationResolver.resolve("NotificationCenter", "getInstance", AutomationResolver.ResolverType.Method);
                Method getInst = XReflect.findMethodExactIfExists(ncCls, getInstName, int.class);
                if (getInst != null) {
                    nc = getInst.invoke(null, accountOf(mc));
                }
            }
            if (nc == null && mc != null) {
                try {
                    Method getNc = mc.getClass().getMethod("getNotificationCenter");
                    nc = getNc.invoke(mc);
                } catch (Throwable ignored) {
                }
            }
            if (nc != null && ncCls != null) {
                String eventField = AutomationResolver.resolve("NotificationCenter", "dialogsNeedReload", AutomationResolver.ResolverType.Field);
                int event = ncCls.getField(eventField).getInt(null);
                String postName = AutomationResolver.resolve("NotificationCenter", "postNotificationName", AutomationResolver.ResolverType.Method);
                Method post = XReflect.findMethodExactIfExists(nc.getClass(), postName, int.class, Object[].class);
                if (post != null) {
                    post.invoke(nc, event, new Object[0]);
                } else {
                    Method postSwapped = XReflect.findMethodExactIfExists(nc.getClass(), postName, Object[].class, int.class);
                    if (postSwapped != null) {
                        postSwapped.invoke(nc, new Object[0], event);
                    }
                }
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
