package com.my.televip.features.otherFeatures;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Routes clicks on menu items OpenTeleVIP adds to a fragment's action bar.
 * Keeps a list of handlers per listener class so Chat and Profile never overwrite each other
 * when a build shares one listener class between them.
 */
final class MenuClicks {

    interface Handler {
        void onItemClick(Object fragment, int id);
    }

    private static final class Entry {
        final Class<?> fragmentClass;
        final Handler handler;

        Entry(Class<?> fragmentClass, Handler handler) {
            this.fragmentClass = fragmentClass;
            this.handler = handler;
        }
    }

    private static final Map<Class<?>, List<Entry>> HANDLERS = new ConcurrentHashMap<>();

    private MenuClicks() {
    }

    static void attach(final Object fragment, final Handler handler) {
        try {
            Object actionBar = fieldOfType(fragment, ClassLoad.getClass(ClassNames.ACTION_BAR), "actionBar");
            Class<?> listenerType = ClassLoad.getClass(ClassNames.ACTION_BAR_MENU_ON_ITEM_CLICK);
            if (actionBar == null || listenerType == null) return;
            Object listener = fieldOfType(actionBar, listenerType, null);
            if (listener == null) return;

            final Class<?> listenerClass = listener.getClass();
            final Class<?> fragmentClass = fragment.getClass();
            List<Entry> list = HANDLERS.computeIfAbsent(listenerClass, k -> {
                hookListenerClass(k, listenerType);
                return new CopyOnWriteArrayList<>();
            });
            for (Entry e : list) {
                if (e.fragmentClass == fragmentClass && e.handler == handler) return;
            }
            list.add(new Entry(fragmentClass, handler));
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void hookListenerClass(final Class<?> listenerClass, Class<?> listenerType) {
        Method click = overrideOf(listenerClass, clickMethod(listenerType));
        if (click == null) return;
        HMethod.hookMethod(click.getDeclaringClass(), click.getName(), int.class, new AbstractMethodHook() {
            @Override
            protected void afterMethod(MethodHookParam param) {
                try {
                    List<Entry> entries = HANDLERS.get(listenerClass);
                    if (entries == null) return;
                    int id = (int) param.args[0];
                    for (Entry e : entries) {
                        Object outer = outerOf(param.thisObject, e.fragmentClass);
                        if (outer != null) e.handler.onItemClick(outer, id);
                    }
                } catch (Throwable t) {
                    Logger.e(t);
                }
            }
        });
    }

    private static Method clickMethod(Class<?> listenerType) {
        for (Method m : listenerType.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getReturnType() == void.class && p.length == 1 && p[0] == int.class) return m;
        }
        return null;
    }

    private static Method overrideOf(Class<?> cls, Method abstractMethod) {
        if (abstractMethod == null) return null;
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(abstractMethod.getName(), int.class);
                if (!Modifier.isAbstract(m.getModifiers())) return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static Object outerOf(Object listener, Class<?> fragmentClass) throws IllegalAccessException {
        for (Class<?> c = listener.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                f.setAccessible(true);
                Object value = f.get(listener);
                if (fragmentClass.isInstance(value)) return value;
            }
        }
        return null;
    }

    private static Object fieldOfType(Object obj, Class<?> type, String name) throws IllegalAccessException {
        for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                boolean byName = name != null && f.getName().equals(name);
                boolean byType = type != null && type.isAssignableFrom(f.getType());
                if (!byName && !byType) continue;
                f.setAccessible(true);
                Object value = f.get(obj);
                if (value != null && (type == null || type.isInstance(value))) return value;
            }
        }
        return null;
    }
}
