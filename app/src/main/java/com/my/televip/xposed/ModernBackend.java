package com.my.televip.xposed;

import android.util.Log;

import com.my.televip.base.AbstractMethodHook;

import java.lang.reflect.Executable;
import java.lang.reflect.Member;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterfaceWrapper;

/**
 * Backend for the modern libxposed API 102: Vector 2.2+ and the rootless LSPatch 1.2.
 *
 * <p>API 102 replaced the before/after callback pair with an OkHttp-style interceptor chain. The
 * adapter below rebuilds the classic semantics on top of it:</p>
 * <ul>
 *   <li>a result or throwable set in {@code beforeMethod} short-circuits the chain, so the original
 *       method is never invoked — the equivalent of the legacy {@code setResult} in "before";</li>
 *   <li>otherwise {@code chain.proceed(args)} runs with the (possibly mutated) argument array, and
 *       its outcome is handed to {@code afterMethod}, which may still override it.</li>
 * </ul>
 *
 * <p>Only ever loaded from {@link TeleVipModule}, so a legacy-only host never resolves
 * {@code io.github.libxposed.*}.</p>
 */
public final class ModernBackend implements XBridge.Backend {

    public static final String ID = "modern-102";

    private static final String TAG = "OpenTeleVIP";

    private final XposedInterfaceWrapper xposed;
    private final String modulePath;

    public ModernBackend(XposedInterfaceWrapper xposed, String modulePath) {
        this.xposed = xposed;
        this.modulePath = modulePath;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public void log(String message) {
        xposed.log(Log.INFO, TAG, message);
    }

    @Override
    public void log(Throwable throwable) {
        xposed.log(Log.ERROR, TAG, String.valueOf(throwable), throwable);
    }

    @Override
    public void hook(Member member, AbstractMethodHook callback) {
        if (!(member instanceof Executable)) {
            log("cannot hook non-executable member: " + member);
            return;
        }
        // A hook replaces any earlier one with the same id on the same method, so each call site
        // gets its own: Block ads and Ghost Mode both hook ConnectionsManager.sendRequestInternal,
        // and with one shared id only the last of them ran (Ghost Mode then sent read receipts,
        // typing and online status as usual).
        xposed.hook((Executable) member)
                .setPriority(callback.getPriority())
                .setId(TAG + ":" + callback.getClass().getName())
                .intercept(new Interceptor(callback));
    }

    @Override
    public boolean deoptimize(Member member) {
        try {
            return member instanceof Executable && xposed.deoptimize((Executable) member);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public String modulePath() {
        return modulePath;
    }

    @Override
    public String frameworkName() {
        try {
            return xposed.getFrameworkName();
        } catch (Throwable ignored) {
            return "libxposed";
        }
    }

    @Override
    public String frameworkVersion() {
        try {
            return xposed.getFrameworkVersion() + " (api " + xposed.getApiVersion() + ")";
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static final class Interceptor implements XposedInterface.Hooker {

        private final AbstractMethodHook callback;

        Interceptor(AbstractMethodHook callback) {
            this.callback = callback;
        }

        @Override
        public Object intercept(XposedInterface.Chain chain) throws Throwable {
            Executable executable = chain.getExecutable();
            Object thisObject = chain.getThisObject();

            // getArgs() is immutable; feature code mutates param.args in place, so hand it a copy
            // and pass that copy to proceed().
            List<Object> immutableArgs = chain.getArgs();
            Object[] args = immutableArgs.toArray(new Object[0]);

            AbstractMethodHook.MethodHookParam before =
                    new AbstractMethodHook.MethodHookParam(executable, thisObject, args);
            callback.dispatchBefore(before);

            if (before.isResultSet()) {
                // Short-circuit: validate return type so a reshaped Telegram method never crashes.
                if (before.hasThrowable()) throw before.getThrowable();
                if (isReturnCompatible(executable, before.getResult())) {
                    return before.getResult();
                }
                XBridge.log("ignored incompatible before-result for " + executable);
            }

            AbstractMethodHook.MethodHookParam after =
                    new AbstractMethodHook.MethodHookParam(executable, thisObject, args);
            Object originalResult = null;
            Throwable originalThrowable = null;
            try {
                originalResult = chain.proceed(args);
                after.initResult(originalResult);
            } catch (Throwable throwable) {
                originalThrowable = throwable;
                after.initThrowable(throwable);
            }

            callback.dispatchAfter(after);

            if (after.hasThrowable()) throw after.getThrowable();
            if (after.isResultSet() && !isReturnCompatible(executable, after.getResult())) {
                XBridge.log("ignored incompatible after-result for " + executable + ", keeping original");
                if (originalThrowable != null) throw originalThrowable;
                return originalResult;
            }
            return after.getResult();
        }

        private static boolean isReturnCompatible(Executable executable, Object value) {
            if (!(executable instanceof java.lang.reflect.Method)) return true;
            Class<?> rt = ((java.lang.reflect.Method) executable).getReturnType();
            if (rt == void.class) return true;
            if (value == null) return !rt.isPrimitive();
            if (rt.isPrimitive()) {
                if (rt == boolean.class) return value instanceof Boolean;
                if (rt == int.class) return value instanceof Integer;
                if (rt == long.class) return value instanceof Long;
                if (rt == float.class) return value instanceof Float;
                if (rt == double.class) return value instanceof Double;
                if (rt == byte.class) return value instanceof Byte;
                if (rt == short.class) return value instanceof Short;
                if (rt == char.class) return value instanceof Character;
            }
            return rt.isInstance(value);
        }
    }
}
