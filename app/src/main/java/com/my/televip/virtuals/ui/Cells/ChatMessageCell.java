package com.my.televip.virtuals.ui.Cells;

import android.graphics.Color;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.features.AdBlock;
import com.my.televip.features.ShowDeletedMessages;
import com.my.televip.features.ShowReadTime;
import com.my.televip.hooks.HMethod;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.virtuals.OfficialChatMessageCell;
import com.my.televip.virtuals.Theme;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.tgnet.TLRPC;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ChatMessageCell {

    public static final String PREF_SHOW_SECONDS = "ShowSeconds";
    public static boolean isEnable = false;

    public static void init() {
        try {
            if (!isEnable) {
                isEnable = true;
                Class<?> cellClass = ClassLoad.getClass(ClassNames.CHAT_MESSAGE_CELL);
                if (cellClass != null) {
                    String measureTimeName = AutomationResolver.resolve("ChatMessageCell", "measureTime", AutomationResolver.ResolverType.Method);
                    Class<?> moClass = ClassLoad.getClass(ClassNames.MESSAGE_OBJECT);

                    // Deoptimize sibling callers so ART (notably Android 17) never inlines measureTime
                    // away and skips our hook before bubble width calculation.
                    for (java.lang.reflect.Method m : cellClass.getDeclaredMethods()) {
                        if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                        String mn = m.getName();
                        if (mn.equals(measureTimeName)) continue;
                        boolean isCaller = "setMessageContent".equals(mn)
                                || "setMessageObjectInternal".equals(mn)
                                || "createDocumentLayout".equals(mn);
                        if (!isCaller && moClass != null) {
                            for (Class<?> pt : m.getParameterTypes()) {
                                if (pt == moClass) {
                                    isCaller = true;
                                    break;
                                }
                            }
                        }
                        if (isCaller) {
                            com.my.televip.xposed.XBridge.deoptimize(m);
                        }
                    }

                    HMethod.hookMethod(cellClass,
                            measureTimeName,
                            AutomationResolver.merge(
                                    AutomationResolver.resolveObject("measureTime", new Class<?>[]{moClass}),
                                    new AbstractMethodHook() {
                                        @Override
                                        protected void afterMethod(MethodHookParam param) {
                                            applyTimeOverlays(param.thisObject, param.args != null && param.args.length > 0 ? param.args[0] : null);
                                        }
                                    }));

                    // ViewGroup.onLayout is never renamed or inlined, and runs right before
                    // timeLayout = new StaticLayout(currentTimeString, ...).
                    java.lang.reflect.Method onLayout = XReflect.findMethodExactIfExists(
                            cellClass, "onLayout", boolean.class, int.class, int.class, int.class, int.class);
                    if (onLayout != null) {
                        HMethod.hookMethod(onLayout, new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                applyTimeOverlays(param.thisObject, null);
                            }
                        });
                    }
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void applyTimeOverlays(Object cellObj, Object messageObjectArg) {
        if (cellObj == null) return;
        boolean showDeleted = ConfigManager.showDeletedMessages != null && ConfigManager.showDeletedMessages.isEnable();
        boolean showMessageId = ConfigPreferences.getBoolean(Keys.ShowMessageID,
                ConfigManager.showMessageId != null && ConfigManager.showMessageId.isEnable());
        boolean showSeconds = ConfigPreferences.getBoolean(PREF_SHOW_SECONDS, false);
        boolean showReadTime = ShowReadTime.isEnabled();

        if (!showDeleted && !showMessageId && !showSeconds && !showReadTime) return;
        try {
            MessageObject messageObject = messageObjectArg != null
                    ? new MessageObject(messageObjectArg)
                    : new ChatMessageCell(cellObj).getMessageObject();
            if (messageObject == null || messageObject.getMessageObject() == null) return;
            TLRPC.Message owner = messageObject.getMessageOwner();
            if (owner == null || owner.message == null) return;

            // Skip modifying time line on blocked ads
            if (AdBlock.isMessageBlocked(owner.message)) return;

            OfficialChatMessageCell cell = new OfficialChatMessageCell(cellObj);
            SpannableStringBuilder time = convertToStringBuilder(cell.getCurrentTimeString());
            if (time == null) return;

            // 1. Append seconds without ever duplicating (avoid "14:42:51:51")
            if (showSeconds) {
                String current = time.toString();
                if (!hasSeconds(current)) {
                    int dateSec = readMessageDate(owner);
                    if (dateSec > 0) {
                        String sec = new SimpleDateFormat(":ss", Locale.US).format(new Date(dateSec * 1000L));
                        int colonIdx = current.indexOf(':');
                        if (colonIdx >= 0 && colonIdx + 3 <= current.length()) {
                            time.insert(colonIdx + 3, sec);
                            cell.setCurrentTimeString(time);
                            addWidth(cell, sec);
                        }
                    }
                }
            }

            // 2. Show read time for outgoing private chat messages
            if (showReadTime) {
                int flags = owner.getFlags();
                boolean isOut = (flags & 2) != 0;
                long dialogId = messageObject.getDialogId();
                int dateSec = readMessageDate(owner);
                java.lang.ref.WeakReference<android.view.View> cellRef =
                        cellObj instanceof android.view.View
                                ? new java.lang.ref.WeakReference<>((android.view.View) cellObj)
                                : null;
                String readLabel = ShowReadTime.getOrFetchLabel(dialogId, owner.getID(), dateSec, isOut, dialogId > 0, cellRef);
                if (readLabel != null) {
                    setSpannableStringBuilderText(readLabel, cellObj, false);
                }
            }

            // 3. Show Message ID (guarded for narrow bubbles & NagramX's built-in " | <id>" format)
            int msgId = owner.getID();
            if (showMessageId && msgId != 0) {
                CharSequence current = cell.getCurrentTimeString();
                if (!hasMessageId(current, msgId)) {
                    setSpannableStringBuilderText("ID " + msgId, cellObj, false);
                }
            }

            // 4. Deleted badge
            int flags = owner.getFlags();
            if (((flags & ShowDeletedMessages.FLAG_DELETED) != 0) && showDeleted) {
                setSpannableStringBuilderText(Translator.get(Keys.Deleted), cellObj, true);
            }
        } catch (Throwable throwable) {
            Logger.e(throwable);
        }
    }

    /** True when {@code timeText} already shows message {@code id} (e.g. {@code ID 123}, {@code | 123}, {@code #123}). */
    public static boolean hasMessageId(CharSequence timeText, int id) {
        if (timeText == null || id == 0) return false;
        String s = timeText.toString();
        String idStr = String.valueOf(id);
        return s.contains("ID " + idStr) || s.contains("| " + idStr) || s.contains("#" + idStr);
    }

    private static int readMessageDate(TLRPC.Message owner) {
        try {
            return owner.getDate();
        } catch (Throwable ignored) {
            return readIntField(owner.message, "date");
        }
    }

    /** True when {@code timeText} already contains a {@code :mm:ss} timestamp sequence. */
    public static boolean hasSeconds(String timeText) {
        if (timeText == null || timeText.length() < 6) return false;
        for (int i = 0; i <= timeText.length() - 6; i++) {
            if (timeText.charAt(i) == ':'
                    && isAsciiDigit(timeText.charAt(i + 1))
                    && isAsciiDigit(timeText.charAt(i + 2))
                    && timeText.charAt(i + 3) == ':'
                    && isAsciiDigit(timeText.charAt(i + 4))
                    && isAsciiDigit(timeText.charAt(i + 5))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAsciiDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static int readIntField(Object obj, String field) {
        if (obj == null) return 0;
        try {
            return obj.getClass().getField(field).getInt(obj);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static SpannableStringBuilder convertToStringBuilder(CharSequence charSequence) {
        if (charSequence != null)
            return charSequence instanceof SpannableStringBuilder ? (SpannableStringBuilder) charSequence : new SpannableStringBuilder(charSequence);
        return null;
    }

    private static void addWidth(OfficialChatMessageCell cell, CharSequence extra) {
        try {
            TextPaint paint = Theme.getTextPaint();
            if (paint != null) {
                int ceil = (int) Math.ceil(paint.measureText(extra, 0, extra.length()));
                cell.setTimeTextWidth(ceil + cell.getTimeTextWidth());
                cell.setTimeWidth(ceil + cell.getTimeWidth());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setSpannableStringBuilderText(String text, Object thisObject, boolean color) {
        OfficialChatMessageCell cell = new OfficialChatMessageCell(thisObject);
        CharSequence existing = cell.getCurrentTimeString();
        if (existing == null) return;
        // Guard against duplicate insertion when double-measured
        if (existing.toString().contains(text)) return;
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        if (color) {
            sb.setSpan(new ForegroundColorSpan(Color.rgb(255, 70, 70)), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        sb.append(" ");
        // Never call existing.insert(0, sb): Nekogram / Nagram / NagramX attach ColoredImageSpan
        // at (0, 1) with flags=0, so insert(0, ...) expands the ReplacementSpan over the prefix and
        // hides Message ID / Read Time / Deleted text. Appending to a fresh builder shifts spans cleanly.
        SpannableStringBuilder combined = new SpannableStringBuilder(sb);
        combined.append(existing);
        cell.setCurrentTimeString(combined);
        addWidth(cell, sb);
    }

    Object chatMessageCell;

    public ChatMessageCell(Object cell) {
        chatMessageCell = cell;
    }

    public MessageObject getMessageObject() {
        return new MessageObject(XReflect.callMethod(chatMessageCell, AutomationResolver.resolve("ChatMessageCell", "getMessageObject", AutomationResolver.ResolverType.Method)));
    }

    public Object getChatMessageCell() {
        return chatMessageCell;
    }
}
