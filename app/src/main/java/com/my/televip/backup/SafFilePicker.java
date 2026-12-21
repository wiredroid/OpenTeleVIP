package com.my.televip.backup;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Coordinates Android Storage Access Framework (SAF) file pickers inside the hooked Telegram
 * Activity by intercepting {@code Activity#onActivityResult}.
 */
public final class SafFilePicker {

    public interface Callback {
        void onResult(Uri uri);
    }

    private static final int BASE_CODE = 0x5456;
    private static final AtomicInteger NEXT_CODE = new AtomicInteger(BASE_CODE);
    private static final Map<Integer, Callback> PENDING = new ConcurrentHashMap<>();
    private static volatile boolean hooked = false;

    private SafFilePicker() {
    }

    public static void ensureHooked() {
        if (hooked) return;
        hooked = true;
        try {
            AbstractMethodHook hook = new AbstractMethodHook() {
                @Override
                protected void beforeMethod(MethodHookParam param) {
                    int req = (int) param.args[0];
                    Callback cb = PENDING.remove(req);
                    if (cb == null) return;
                    int res = (int) param.args[1];
                    Intent data = (Intent) param.args[2];
                    Uri uri = (res == Activity.RESULT_OK && data != null) ? data.getData() : null;
                    try {
                        cb.onResult(uri);
                    } catch (Throwable t) {
                        Logger.e(t);
                    }
                    param.setResult(null);
                }
            };
            Class<?> launch = com.my.televip.Class.ClassLoad.getClass(com.my.televip.Class.ClassNames.LAUNCH_ACTIVITY);
            if (launch != null && com.my.televip.reflect.XReflect.findMethodExactIfExists(
                    launch, "onActivityResult", int.class, int.class, Intent.class) != null) {
                HMethod.hookMethod(launch, "onActivityResult", int.class, int.class, Intent.class, hook);
            } else {
                HMethod.hookMethod(Activity.class, "onActivityResult", int.class, int.class, Intent.class, hook);
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    public static void createDocument(Activity activity, String mime, String fileName, Callback cb) {
        if (activity == null || cb == null) return;
        ensureHooked();
        int code = nextCode();
        PENDING.put(code, cb);
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(mime);
            i.putExtra(Intent.EXTRA_TITLE, fileName);
            activity.startActivityForResult(i, code);
        } catch (Throwable t) {
            PENDING.remove(code);
            Logger.e(t);
            android.widget.Toast.makeText(activity, "No file picker available", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    public static void openDocument(Activity activity, String mime, Callback cb) {
        if (activity == null || cb == null) return;
        ensureHooked();
        int code = nextCode();
        PENDING.put(code, cb);
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(mime);
            activity.startActivityForResult(i, code);
        } catch (Throwable t) {
            PENDING.remove(code);
            Logger.e(t);
            android.widget.Toast.makeText(activity, "No file picker available", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private static int nextCode() {
        int c = NEXT_CODE.getAndIncrement();
        if (c > 0x54FF) {
            NEXT_CODE.set(BASE_CODE);
            return BASE_CODE;
        }
        return c;
    }
}
