package com.my.televip.virtuals.messenger;

import com.my.televip.Class.ClassNames;
import com.my.televip.Class.ClassLoad;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.virtuals.SQLite.SQLiteDatabase;

import com.my.televip.reflect.XReflect;

public class MessagesStorage {

    Object messagesStorage;

    public MessagesStorage(Object obj) {
        messagesStorage = obj;
    }

    public SQLiteDatabase getDatabase() {
        Object db = getterOrField(
                AutomationResolver.resolve("MessagesStorage", "getDatabase", AutomationResolver.ResolverType.Method),
                AutomationResolver.resolve("MessagesStorage", "database", AutomationResolver.ResolverType.Field),
                ClassLoad.getClass("org.telegram.SQLite.SQLiteDatabase"));
        return new SQLiteDatabase(db);
    }

    public DispatchQueue getStorageQueue() {
        String getter = AutomationResolver.resolve("MessagesStorage", "getStorageQueue", AutomationResolver.ResolverType.Method);
        String field = AutomationResolver.resolve("MessagesStorage", "storageQueue", AutomationResolver.ResolverType.Field);
        Object queue = getterOrField(getter, field, ClassLoad.getClass("org.telegram.messenger.DispatchQueue"));
        if (queue == null) {
            Class<?> dq2 = com.my.televip.reflect.XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.DispatchQueue2"),
                    com.my.televip.utils.Utils.classLoader);
            if (dq2 != null) {
                queue = getterOrField(getter, field, dq2);
            }
        }
        return new DispatchQueue(queue);
    }

    /**
     * A getter, the mapped field, or (when Telegram 13.4.1+ / Plus 13.4.3 / iMe 13.4.4 renames
     * both) the unique non-static field of {@code expectedType} on MessagesStorage.
     */
    private Object getterOrField(String getter, String field, Class<?> expectedType) {
        if (messagesStorage == null) return null;
        if (XReflect.findMethodExactIfExists(messagesStorage.getClass(), getter) != null) {
            return XReflect.callMethod(messagesStorage, getter);
        }
        try {
            Object val = XReflect.getObjectField(messagesStorage, field);
            if (val != null) return val;
        } catch (Throwable ignored) {
        }
        if (expectedType != null) {
            Object found = null;
            int matches = 0;
            for (Class<?> c = messagesStorage.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (expectedType.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        try {
                            Object v = f.get(messagesStorage);
                            if (v != null) {
                                found = v;
                                matches++;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            if (matches == 1) return found;
        }
        return null;
    }

    public static MessagesStorage getInstance(int num) {
        return new MessagesStorage(XReflect.callStaticMethod(ClassLoad.getClass(ClassNames.MESSAGES_STORAGE), AutomationResolver.resolve("MessagesStorage", "getInstance", AutomationResolver.ResolverType.Method), num));
    }

}
