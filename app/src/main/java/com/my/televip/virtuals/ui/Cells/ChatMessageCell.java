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
                    HMethod.hookMethod(cellClass,
                            AutomationResolver.resolve("ChatMessageCell", "measureTime", AutomationResolver.ResolverType.Method),
                            AutomationResolver.merge(
                                    AutomationResolver.resolveObject("measureTime", new Class<?>[]{ClassLoad.getClass(ClassNames.MESSAGE_OBJECT)}),
                                    new AbstractMethodHook() {
                                        @Override
                                        protected void afterMethod(MethodHookParam param) {
                                            boolean showDeleted = ConfigManager.showDeletedMessages != null && ConfigManager.showDeletedMessages.isEnable();
                                            boolean showMessageId = ConfigManager.showMessageId != null && ConfigManager.showMessageId.isEnable();
                                            boolean showSeconds = ConfigPreferences.getBoolean(PREF_SHOW_SECONDS, false);
                                            boolean showReadTime = ShowReadTime.isEnabled();

                                            if (!showDeleted && !showMessageId && !showSeconds && !showReadTime) return;
                                            try {
                                                MessageObject messageObject = new MessageObject(param.args[0]);
                                                if (messageObject.getMessageObject() == null) return;
                                                TLRPC.Message owner = messageObject.getMessageOwner();
                                                if (owner == null) return;

                                                // Skip modifying time line on blocked ads
                                                if (AdBlock.isMessageBlocked(owner.message)) return;

                                                OfficialChatMessageCell cell = new OfficialChatMessageCell(param.thisObject);
                                                SpannableStringBuilder time = convertToStringBuilder(cell.getCurrentTimeString());
                                                if (time == null) return;

                                                // 1. Append seconds without ever duplicating (avoid "14:42:51:51")
                                                if (showSeconds) {
                                                    String current = time.toString();
                                                    if (!hasSeconds(current)) {
                                                        int dateSec = readIntField(owner.message, "date");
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
                                                    int dateSec = readIntField(owner.message, "date");
                                                    java.lang.ref.WeakReference<android.view.View> cellRef =
                                                            param.thisObject instanceof android.view.View
                                                                    ? new java.lang.ref.WeakReference<>((android.view.View) param.thisObject)
                                                                    : null;
                                                    String readLabel = ShowReadTime.getOrFetchLabel(dialogId, owner.getID(), dateSec, isOut, dialogId > 0, cellRef);
                                                    if (readLabel != null) {
                                                        setSpannableStringBuilderText(readLabel, param.thisObject, false);
                                                    }
                                                }

                                                // 3. Show Message ID (guarded for narrow bubbles)
                                                if (showMessageId && owner.getID() != 0) {
                                                    setSpannableStringBuilderText("ID " + owner.getID(), param.thisObject, false);
                                                }

                                                // 4. Deleted badge
                                                int flags = owner.getFlags();
                                                if (((flags & ShowDeletedMessages.FLAG_DELETED) != 0) && showDeleted) {
                                                    setSpannableStringBuilderText(Translator.get(Keys.Deleted), param.thisObject, true);
                                                }
                                            } catch (Throwable throwable) {
                                                Logger.e(throwable);
                                            }
                                        }
                                    }));
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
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
        TextPaint paint = Theme.getTextPaint();
        if (paint != null) {
            int ceil = (int) Math.ceil(paint.measureText(extra, 0, extra.length()));
            cell.setTimeTextWidth(ceil + cell.getTimeTextWidth());
            cell.setTimeWidth(ceil + cell.getTimeWidth());
        }
    }

    private static void setSpannableStringBuilderText(String text, Object thisObject, boolean color) {
        OfficialChatMessageCell cell = new OfficialChatMessageCell(thisObject);
        SpannableStringBuilder time = convertToStringBuilder(cell.getCurrentTimeString());
        if (time == null) return;
        // Guard against duplicate insertion when double-measured
        if (time.toString().contains(text)) return;
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        if (color) {
            sb.setSpan(new ForegroundColorSpan(Color.rgb(255, 70, 70)), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        sb.append(" ");
        time.insert(0, sb);
        cell.setCurrentTimeString(time);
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
