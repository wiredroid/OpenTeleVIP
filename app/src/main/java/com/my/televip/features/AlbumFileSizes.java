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
import java.util.List;
import java.util.Locale;

/**
 * Formats and draws actual file sizes in a corner pill on photos and videos inside media albums.
 */
public final class AlbumFileSizes {

    public static final String PREF_KEY = "AlbumFileSizes";
    private static volatile boolean initialized = false;
    private static final Paint BG_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint TEXT_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF TEMP_RECT = new RectF();

    static {
        BG_PAINT.setColor(0x99000000);
        TEXT_PAINT.setColor(0xFFFFFFFF);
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
                        float imgX = 0f;
                        float imgY = 0f;
                        float imgW = view.getWidth();
                        float imgH = view.getHeight();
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
                                    imgX = ((Number) gx.invoke(ir)).floatValue();
                                    imgY = ((Number) gy.invoke(ir)).floatValue();
                                    imgW = ((Number) gw.invoke(ir)).floatValue();
                                    imgH = ((Number) gh.invoke(ir)).floatValue();
                                }
                            } else {
                                float viewW = view.getWidth();
                                float viewH = view.getHeight();
                                float bestArea = 0f;
                                String irName = com.my.televip.obfuscate.AutomationResolver.resolve("org.telegram.messenger.ImageReceiver");
                                for (Field f : param.thisObject.getClass().getDeclaredFields()) {
                                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                                    if (!irName.equals(f.getType().getName())) continue;
                                    f.setAccessible(true);
                                    Object cand = f.get(param.thisObject);
                                    if (cand == null) continue;
                                    for (Field rf : cand.getClass().getDeclaredFields()) {
                                        if (rf.getType() != RectF.class || java.lang.reflect.Modifier.isStatic(rf.getModifiers())) continue;
                                        rf.setAccessible(true);
                                        Object rObj = rf.get(cand);
                                        if (!(rObj instanceof RectF)) continue;
                                        RectF r = (RectF) rObj;
                                        float rw = r.width();
                                        float rh = r.height();
                                        if (rw > 0f && rh > 0f && r.left >= -2f && r.top >= -2f
                                                && r.right <= viewW + 2f && r.bottom <= viewH + 2f) {
                                            float area = rw * rh;
                                            if (area > bestArea) {
                                                bestArea = area;
                                                imgX = r.left;
                                                imgY = r.top;
                                                imgW = rw;
                                                imgH = rh;
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        if (imgW <= AndroidUtilities.dp(40) || imgH <= AndroidUtilities.dp(24)) return;

                        TEXT_PAINT.setTextSize(AndroidUtilities.dp(10));
                        float padX = AndroidUtilities.dp(6);
                        float padY = AndroidUtilities.dp(3);
                        float textW = TEXT_PAINT.measureText(label);
                        float left = imgX + AndroidUtilities.dp(6);
                        float top = imgY + AndroidUtilities.dp(6);
                        float right = left + textW + padX * 2;
                        float bottom = top + TEXT_PAINT.getTextSize() + padY * 2;
                        // Avoid overlapping Telegram's bottom time/ID line on narrow album photos.
                        if (bottom > imgY + imgH - AndroidUtilities.dp(22)) {
                            top = imgY + AndroidUtilities.dp(2);
                            bottom = top + TEXT_PAINT.getTextSize() + padY * 2;
                        }
                        if (right > imgX + imgW || bottom > imgY + imgH) return;
                        TEMP_RECT.set(left, top, right, bottom);
                        canvas.drawRoundRect(TEMP_RECT,
                                AndroidUtilities.dp(8), AndroidUtilities.dp(8), BG_PAINT);
                        canvas.drawText(label, left + padX, bottom - padY - 1, TEXT_PAINT);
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

    public static String formatBytes(long bytes) {
        if (bytes <= 0) return "";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
}
