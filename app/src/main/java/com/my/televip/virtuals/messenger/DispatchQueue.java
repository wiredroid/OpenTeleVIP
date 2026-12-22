package com.my.televip.virtuals.messenger;

import com.my.televip.obfuscate.AutomationResolver;

import com.my.televip.reflect.XReflect;

public class DispatchQueue {

    Object dispatchQueue;

    public DispatchQueue(Object obj){
        dispatchQueue = obj;
    }

    public void postRunnable(Runnable runnable) {
        if (dispatchQueue == null || runnable == null) return;
        Class<?> dq2 = XReflect.findClassIfExists(
                AutomationResolver.resolve("org.telegram.messenger.DispatchQueue2"),
                com.my.televip.utils.Utils.classLoader);
        String methodName = (dq2 != null && dq2.isInstance(dispatchQueue))
                ? AutomationResolver.resolve("DispatchQueue2", "postRunnable", AutomationResolver.ResolverType.Method)
                : AutomationResolver.resolve("DispatchQueue", "postRunnable", AutomationResolver.ResolverType.Method);
        java.lang.reflect.Method m = XReflect.findMethodExactIfExists(dispatchQueue.getClass(), methodName, Runnable.class);
        if (m != null) {
            XReflect.callMethod(dispatchQueue, methodName, runnable);
            return;
        }
        java.lang.reflect.Method delayed = XReflect.findMethodExactIfExists(dispatchQueue.getClass(), methodName, Runnable.class, long.class);
        if (delayed != null) {
            XReflect.callMethod(dispatchQueue, methodName, runnable, 0L);
            return;
        }
        for (java.lang.reflect.Method cand : dispatchQueue.getClass().getDeclaredMethods()) {
            if (java.lang.reflect.Modifier.isStatic(cand.getModifiers())) continue;
            Class<?>[] p = cand.getParameterTypes();
            if (p.length == 2 && p[0] == Runnable.class && p[1] == long.class && cand.getReturnType() == boolean.class) {
                try {
                    cand.setAccessible(true);
                    cand.invoke(dispatchQueue, runnable, 0L);
                    return;
                } catch (Throwable ignored) {
                }
            }
        }
        XReflect.callMethod(dispatchQueue, methodName, runnable);
    }

}
