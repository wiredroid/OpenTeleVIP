package com.my.televip.features;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.reflect.XReflect;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.ui.Cells.ChatMessageCell;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Formats and draws actual file sizes in a corner pill on photos and videos inside media albums.
 */
public final class AlbumFileSizes {

    public static final String PREF_KEY = "AlbumFileSizes";
    private static volatile boolean initialized = false;
    private static volatile Field[] cachedReceiverFields;
    private static final Map<Object, float[]> RECEIVER_COORDS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static Paint bgPaint;
    private static Paint textPaint;
    private static RectF tempRect;

    private static Paint bgPaint() {
        if (bgPaint == null) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x99000000);
            bgPaint = p;
        }
        return bgPaint;
    }

    private static Paint textPaint() {
        if (textPaint == null) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFFFFFFF);
            textPaint = p;
        }
        return textPaint;
    }

    private static RectF tempRect() {
        if (tempRect == null) tempRect = new RectF();
        return tempRect;
    }

    private AlbumFileSizes() {
    }

    public static boolean isEnabled() {
        return ConfigPreferences.getBoolean(PREF_KEY, false);
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            // Track exact ImageReceiver coordinates on R8-obfuscated builds (where photoImage & getters are renamed).
            String irName = com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.messenger.ImageReceiver");
            Class<?> irClass = XReflect.findClassIfExists(irName, com.my.televip.utils.Utils.classLoader);
            if (irClass != null) {
                Method setCoords = XReflect.findMethodExactIfExists(
                        irClass, "setImageCoords", float.class, float.class, float.class, float.class);
                if (setCoords == null) {
                    Method unique = null;
                    for (Method m : irClass.getDeclaredMethods()) {
                        if (Modifier.isStatic(m.getModifiers())) continue;
                        Class<?>[] p = m.getParameterTypes();
                        if (m.getReturnType() == void.class && p.length == 4
                                && p[0] == float.class && p[1] == float.class
                                && p[2] == float.class && p[3] == float.class) {
                            if (unique != null) {
                                unique = null;
                                break;
                            }
                            unique = m;
                        }
                    }
                    setCoords = unique;
                }
                if (setCoords != null) {
                    HMethod.hookMethod(setCoords, new AbstractMethodHook() {
                        @Override
                        protected void afterMethod(MethodHookParam param) {
                            if (param.thisObject == null) return;
                            float w = (float) param.args[2];
                            float h = (float) param.args[3];
                            if (w > 0f && h > 0f) {
                                RECEIVER_COORDS.put(param.thisObject, new float[]{
                                        (float) param.args[0], (float) param.args[1], w, h
                                });
                            }
                        }
                    });
                }
            }

            Class<?> cellClass = ClassLoad.getClass(ClassNames.CHAT_MESSAGE_CELL);
            if (cellClass == null) return;
            Method onDraw = XReflect.findMethodExactIfExists(cellClass, "onDraw", Canvas.class);
            if (onDraw == null) return;
            HMethod.hookMethod(onDraw, new AbstractMethodHook() {
                @Override
                protected void afterMethod(MethodHookParam param) {
                    if (!isEnabled()) return;
                    if (!(param.args[0] instanceof Canvas)) return;
                    try {
                        ChatMessageCell cell = new ChatMessageCell(param.thisObject);
                        MessageObject mo = cell.getMessageObject();
                        if (mo == null || mo.getMessageOwner() == null) return;
                        Object msg = mo.getMessageOwner().message;
                        if (msg == null) return;
                        long groupedId = readLong(msg, "grouped_id");
                        if (groupedId == 0) return;
                        long size = extractMediaSize(msg);
                        String label = formatBytes(size);
                        if (label.isEmpty()) return;

                        Canvas canvas = (Canvas) param.args[0];
                        View view = (View) param.thisObject;
                        float viewW = view.getWidth();
                        float viewH = view.getHeight();
                        float minW = AndroidUtilities.dp(40);
                        float minH = AndroidUtilities.dp(24);
                        float imgX = 0f;
                        float imgY = 0f;
                        float imgW = 0f;
                        float imgH = 0f;
                        boolean foundCoords = false;
                        try {
                            Object ir = null;
                            Field pf = XReflect.findFieldIfExists(param.thisObject.getClass(), "photoImage");
                            if (pf != null) {
                                ir = pf.get(param.thisObject);
                            }
                            if (ir != null) {
                                Method gx = XReflect.findMethodExactIfExists(ir.getClass(), "getImageX");
                                Method gy = XReflect.findMethodExactIfExists(ir.getClass(), "getImageY");
                                Method gw = XReflect.findMethodExactIfExists(ir.getClass(), "getImageWidth");
                                Method gh = XReflect.findMethodExactIfExists(ir.getClass(), "getImageHeight");
                                if (gx != null && gy != null && gw != null && gh != null) {
                                    float x = ((Number) gx.invoke(ir)).floatValue();
                                    float y = ((Number) gy.invoke(ir)).floatValue();
                                    float w = ((Number) gw.invoke(ir)).floatValue();
                                    float h = ((Number) gh.invoke(ir)).floatValue();
                                    if (w > 0f && h > 0f) {
                                        imgX = x;
                                        imgY = y;
                                        imgW = w;
                                        imgH = h;
                                        foundCoords = true;
                                    }
                                }
                            }
                            if (!foundCoords) {
                                Field[] irFields = receiverFieldsFor(param.thisObject.getClass(), irName);
                                float bestArea = 0f;
                                for (Field f : irFields) {
                                    Object cand = f.get(param.thisObject);
                                    if (cand == null) continue;
                                    float[] c = RECEIVER_COORDS.get(cand);
                                    if (c == null) continue;
                                    float rx = c[0], ry = c[1], rw = c[2], rh = c[3];
                                    if (rw > minW && rh > minH && rx >= -2f && ry >= -2f
                                            && rx + rw <= viewW + 2f && ry + rh <= viewH + 2f) {
                                        float area = rw * rh;
                                        if (area > bestArea) {
                                            bestArea = area;
                                            imgX = rx;
                                            imgY = ry;
                                            imgW = rw;
                                            imgH = rh;
                                            foundCoords = true;
                                        }
                                    }
                                }
                                if (!foundCoords) {
                                    for (Field f : irFields) {
                                        Object cand = f.get(param.thisObject);
                                        if (cand == null) continue;
                                        for (Field rf : cand.getClass().getDeclaredFields()) {
                                            if (rf.getType() != RectF.class || Modifier.isStatic(rf.getModifiers())) continue;
                                            rf.setAccessible(true);
                                            Object rObj = rf.get(cand);
                                            if (!(rObj instanceof RectF)) continue;
                                            RectF r = (RectF) rObj;
                                            float rw = r.width();
                                            float rh = r.height();
                                            if (rw > minW && rh > minH && r.left >= -2f && r.top >= -2f
                                                    && r.right <= viewW + 2f && r.bottom <= viewH + 2f) {
                                                float area = rw * rh;
                                                if (area > bestArea) {
                                                    bestArea = area;
                                                    imgX = r.left;
                                                    imgY = r.top;
                                                    imgW = rw;
                                                    imgH = rh;
                                                    foundCoords = true;
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        if (!foundCoords || imgW <= minW || imgH <= minH) return;

                        Paint tp = textPaint();
                        tp.setTextSize(AndroidUtilities.dp(10));
                        float padX = AndroidUtilities.dp(6);
                        float padY = AndroidUtilities.dp(3);
                        float textW = tp.measureText(label);
                        float left = imgX + AndroidUtilities.dp(6);
                        float top = imgY + AndroidUtilities.dp(6);
                        float right = left + textW + padX * 2;
                        float bottom = top + tp.getTextSize() + padY * 2;
                        // Avoid overlapping Telegram's bottom time/ID line on narrow album photos.
                        if (bottom > imgY + imgH - AndroidUtilities.dp(22)) {
                            top = imgY + AndroidUtilities.dp(2);
                            bottom = top + tp.getTextSize() + padY * 2;
                        }
                        if (right > imgX + imgW || bottom > imgY + imgH) return;
                        RectF rect = tempRect();
                        rect.set(left, top, right, bottom);
                        canvas.drawRoundRect(rect,
                                AndroidUtilities.dp(8), AndroidUtilities.dp(8), bgPaint());
                        canvas.drawText(label, left + padX, bottom - padY - 1, tp);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static long extractMediaSize(Object msg) {
        try {
            Object media = readObj(msg, "media");
            if (media == null) return 0;
            Object doc = readObj(media, "document");
            if (doc != null) {
                long docSize = readLong(doc, "size");
                if (docSize > 0) return docSize;
            }
            Object photo = readObj(media, "photo");
            if (photo != null) {
                Object sizes = readObj(photo, "sizes");
                if (sizes instanceof List) {
                    long max = 0;
                    for (Object s : (List<?>) sizes) {
                        if (s == null) continue;
                        long sz = readLong(s, "size");
                        if (sz > max) max = sz;
                    }
                    return max;
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static Object readObj(Object o, String name) {
        try {
            Field f = o.getClass().getField(name);
            return f.get(o);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static long readLong(Object o, String name) {
        try {
            Field f = o.getClass().getField(name);
            Object v = f.get(o);
            if (v instanceof Number) return ((Number) v).longValue();
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static Field[] receiverFieldsFor(Class<?> cellClass, String irName) {
        Field[] cached = cachedReceiverFields;
        if (cached != null) return cached;
        List<Field> found = new ArrayList<>();
        for (Field f : cellClass.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            if (!irName.equals(f.getType().getName())) continue;
            f.setAccessible(true);
            found.add(f);
        }
        Field[] result = found.toArray(new Field[0]);
        cachedReceiverFields = result;
        return result;
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0) return "";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
}
