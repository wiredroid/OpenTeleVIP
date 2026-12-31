package com.my.televip.features;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.reflect.XReflect;
import com.my.televip.settings.controller.SettingsController;
import com.my.televip.utils.Utils;
import com.my.televip.virtuals.Drawables;
import com.my.televip.virtuals.SettingsIconResolver;
import com.my.televip.virtuals.Theme;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.ui.ChatActivity;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Long-press a message to:
 * <ul>
 *   <li>float a Telegram-styled "block this message" pill above the selected message; tapping it
 *       records the message identity (peer + message id) in {@link AdBlock#PREF_MESSAGE_BLOCKS}
 *       and hides exactly that message, even if its caption is edited later. Deleting the entry
 *       in Settings restores the message.</li>
 *   <li>add a fixed "forward to Saved Messages" button in the top-right action bar; it forwards
 *       the selected message (even from noforwards channels) to Saved Messages.</li>
 * </ul>
 * Newer clients that use ChatActivity#fillMessageMenu get the same block option there.
 */
public final class AdRuleFromMessage {

    private static final int OPTION_BLOCK_MESSAGE = 8353913;
    private static final int OPTION_FORWARD_TO_SAVED = 8353915;
    private static final String FLOATING_TAG = "opentelevip_block_pill";
    private static final String FORWARD_ITEM_TAG = "opentelevip_forward_saved_item";
    private static volatile boolean initialized = false;
    private static volatile boolean fillMessageMenuHooked = false;
    private static volatile View pendingCell;
    private static volatile View floatingButton;

    private AdRuleFromMessage() {
    }

    public static void init(Context context) {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> chatClass = ClassLoad.getClass(ClassNames.CHAT_ACTIVITY);
            if (chatClass == null) return;
            try {
                hookFillMessageMenu(chatClass);
            } catch (Throwable t) {
                Logger.l("AdRuleFromMessage: fillMessageMenu hook not available: " + t);
            }
            try {
                hookProcessSelectedOption(chatClass);
            } catch (Throwable t) {
                Logger.l("AdRuleFromMessage: processSelectedOption hook not available: " + t);
            }
            try {
                hookLegacyActionMenu(chatClass);
            } catch (Throwable t) {
                Logger.l("AdRuleFromMessage: legacy action hooks not available: " + t);
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void hookFillMessageMenu(Class<?> chatClass) {
        SaveEditsHistory.hookTolerant(false,
                chatClass,
                AutomationResolver.resolve("ChatActivity", "fillMessageMenu", AutomationResolver.ResolverType.Method),
                AutomationResolver.resolveObject("fillMessageMenu", new Class<?>[]{
                        ClassLoad.getClass(ClassNames.MESSAGE_OBJECT), ArrayList.class, ArrayList.class, ArrayList.class}),
                new AbstractMethodHook() {
                    @Override
                    @SuppressWarnings("unchecked")
                    protected void afterMethod(MethodHookParam param) {
                        fillMessageMenuHooked = true;
                        try {
                            ChatActivity chat = new ChatActivity(param.thisObject);
                            MessageObject mo = chat.getSelectedObject();
                            if (mo == null || mo.getMessageOwner() == null) return;
                            SaveEditsHistory.MenuLists lists = SaveEditsHistory.extractMenuLists(param.args);
                            if (lists == null) return;
                            Context ctx = SettingsController.currentContext();
                            if (!lists.options.contains(OPTION_BLOCK_MESSAGE)) {
                                lists.items.add(Translator.get(Keys.BlockMessage));
                                lists.options.add(OPTION_BLOCK_MESSAGE);
                                if (lists.addIcon && ctx != null) {
                                    lists.icons.add(SettingsIconResolver.getIconSettings(ctx));
                                }
                            }
                            if (!lists.options.contains(OPTION_FORWARD_TO_SAVED)
                                    && (mo.getMessageOwner().getFlags() & ShowDeletedMessages.FLAG_DELETED) == 0) {
                                lists.items.add(Translator.get(Keys.ForwardToSaved));
                                lists.options.add(OPTION_FORWARD_TO_SAVED);
                                if (lists.addIcon && ctx != null) {
                                    int fwdIcon = Drawables.id(ctx, "msg_fave", "msg_forward", "msg_save");
                                    lists.icons.add(fwdIcon != 0 ? fwdIcon : SettingsIconResolver.getIconSettings(ctx));
                                }
                            }
                        } catch (Throwable t) {
                            Logger.e(t);
                        }
                    }
                });
    }

    private static void hookProcessSelectedOption(Class<?> chatClass) {
        HMethod.hookMethod(chatClass,
                AutomationResolver.resolve("ChatActivity", "processSelectedOption", AutomationResolver.ResolverType.Method),
                AutomationResolver.merge(AutomationResolver.resolveObject("processSelectedOption", new Class<?>[]{int.class}),
                        new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                int opt = (int) param.args[0];
                                if (opt != OPTION_BLOCK_MESSAGE && opt != OPTION_FORWARD_TO_SAVED) return;
                                param.setResult(null);
                                try {
                                    ChatActivity chat = new ChatActivity(param.thisObject);
                                    Context ctx = SettingsController.currentContext();
                                    if (ctx == null) ctx = contextOf(param.thisObject);
                                    if (opt == OPTION_BLOCK_MESSAGE) {
                                        blockMessage(ctx, chat.getSelectedObject());
                                    } else {
                                        forwardSingleMessageToSaved(ctx, param.thisObject, chat.getSelectedObject());
                                    }
                                } catch (Throwable t) {
                                    Logger.e(t);
                                }
                            }
                        }));
    }

    /**
     * Telegram 11.8.x long-press selects the message and builds the action mode in
     * {@code ChatActivity#createMenu}. We hook that to float a block pill above the message and
     * add a fixed forward-to-Saved-Messages icon in the top-right action bar.
     */
    private static void hookLegacyActionMenu(Class<?> chatClass) {
        Method createMenu = XReflect.findMethodExactIfExists(chatClass, "createMenu",
                View.class, boolean.class, boolean.class, float.class, float.class, boolean.class, boolean.class);
        if (createMenu != null) {
            HMethod.hookMethod(createMenu, new AbstractMethodHook() {
                @Override
                protected void beforeMethod(MethodHookParam param) {
                    pendingCell = param.args != null && param.args.length > 0 && param.args[0] instanceof View
                            ? (View) param.args[0] : null;
                }

                @Override
                protected void afterMethod(MethodHookParam param) {
                    try {
                        final View cell = pendingCell;
                        pendingCell = null;
                        if (cell == null) return;
                        if (!isChatMessageCell(cell)) return;
                        if (!actionModeShowed(param.thisObject)) {
                            removeFloatingButton();
                            return;
                        }
                        // When fillMessageMenu already provides Block Message on modern clients,
                        // only show the floating pill if the user entered multi-select action mode
                        // (without duplicating the popup menu).
                        if (fillMessageMenuHooked && hasPopupMenuOpen(param.thisObject)) {
                            removeFloatingButton();
                            return;
                        }
                        MessageObject mo = currentSelectedMessage(param.thisObject);
                        if (mo == null) {
                            try {
                                mo = new com.my.televip.virtuals.ui.Cells.ChatMessageCell(cell).getMessageObject();
                            } catch (Throwable ignored) {
                            }
                        }
                        if (mo == null || mo.getMessageObject() == null || mo.getMessageOwner() == null) {
                            removeFloatingButton();
                            return;
                        }
                        final MessageObject msg = mo;
                        final Object chat = param.thisObject;
                        cell.post(() -> {
                            try {
                                if (!actionModeShowed(chat)) {
                                    removeFloatingButton();
                                    return;
                                }
                                addFloatingButton(chat, cell, msg);
                            } catch (Throwable t) {
                                Logger.e(t);
                            }
                        });
                    } catch (Throwable t) {
                        Logger.e(t);
                    }
                }
            });
        }
        Method createActionMode = XReflect.findMethodExactIfExists(chatClass, "createActionMode");
        if (createActionMode != null) {
            HMethod.hookMethod(createActionMode, new AbstractMethodHook() {
                @Override
                protected void afterMethod(MethodHookParam param) {
                    try {
                        addForwardToSavedItem(param.thisObject);
                    } catch (Throwable t) {
                        Logger.e(t);
                    }
                }
            });
        }
        try {
            Method hideActionMode = XReflect.findMethodExactIfExists(chatClass, "hideActionMode");
            if (hideActionMode != null) {
                HMethod.hookMethod(hideActionMode, new AbstractMethodHook() {
                    @Override
                    protected void afterMethod(MethodHookParam param) {
                        removeFloatingButton();
                    }
                });
            }
        } catch (Throwable t) {
            Logger.l("AdRuleFromMessage: hideActionMode hook failed: " + t);
        }
        Logger.l("AdRuleFromMessage: legacy action hooks installed");
    }

    // ---------------------------------------------------------------- floating block pill

    private static boolean actionModeShowed(Object chatActivity) {
        try {
            Object actionBar = XReflect.getObjectField(chatActivity, "actionBar");
            if (actionBar == null) return false;
            Method m = actionBar.getClass().getMethod("isActionModeShowed");
            return Boolean.TRUE.equals(m.invoke(actionBar));
        } catch (Throwable t) {
            return false;
        }
    }

    private static void addFloatingButton(Object chatActivity, View cell, MessageObject mo) {
        Context ctx = contextOf(chatActivity);
        Activity activity = activityOf(ctx);
        if (activity == null) return;
        View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        removeFloatingButton();

        TextView btn = new TextView(ctx);
        btn.setText(Translator.get(Keys.BlockMessage));
        btn.setTextSize(13f);
        btn.setTextColor(0xFFFFFFFF);
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8),
                AndroidUtilities.dp(14), AndroidUtilities.dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.getTextBlueColor());
        bg.setCornerRadius(AndroidUtilities.dp(18));
        btn.setBackground(bg);
        btn.setElevation(AndroidUtilities.dp(6));
        btn.setTag(FLOATING_TAG);

        final Object activityObj = chatActivity;
        final MessageObject msg = mo;
        final Context dialogCtx = ctx;
        btn.setOnClickListener(v -> {
            removeFloatingButton();
            exitSelectionMode(activityObj);
            blockMessage(dialogCtx, msg);
        });

        btn.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int w = btn.getMeasuredWidth();
        int h = btn.getMeasuredHeight();
        int[] cellLoc = new int[2];
        cell.getLocationInWindow(cellLoc);
        int[] decorLoc = new int[2];
        decor.getLocationInWindow(decorLoc);
        int cellTop = cellLoc[1] - decorLoc[1];
        int cellLeft = cellLoc[0] - decorLoc[0];
        int cellCenter = cellLeft + cell.getWidth() / 2;
        int maxX = Math.max(AndroidUtilities.dp(8), decor.getWidth() - w - AndroidUtilities.dp(8));
        int maxY = Math.max(AndroidUtilities.dp(8), decor.getHeight() - h - AndroidUtilities.dp(8));
        int x = Math.min(Math.max(AndroidUtilities.dp(8), cellCenter - w / 2), maxX);
        // Float just above the message cell.
        int y = Math.min(Math.max(AndroidUtilities.dp(4), cellTop - h - AndroidUtilities.dp(2)), maxY);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        try {
            ViewGroup vg = (ViewGroup) decor;
            vg.addView(btn, lp);
            btn.setX(x);
            btn.setY(y);
            vg.bringChildToFront(btn);
            floatingButton = btn;
            Logger.l("AdRuleFromMessage: block pill shown at " + x + "," + y);
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void removeFloatingButton() {
        View b = floatingButton;
        floatingButton = null;
        if (b == null) return;
        try {
            android.view.ViewParent p = b.getParent();
            if (p instanceof ViewGroup) ((ViewGroup) p).removeView(b);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- forward to Saved Messages

    private static void addForwardToSavedItem(Object chatActivity) {
        try {
            Object actionBar = XReflect.getObjectField(chatActivity, "actionBar");
            if (actionBar == null) return;
            Method getActionMode = actionBar.getClass().getMethod("getActionMode");
            Object menu = getActionMode.invoke(actionBar);
            if (menu == null) return;
            if (menu instanceof ViewGroup && ((ViewGroup) menu).findViewWithTag(FORWARD_ITEM_TAG) != null) return;

            Context ctx = contextOf(chatActivity);
            if (ctx == null) return;
            int icon = Drawables.id(ctx, "msg_fave", "msg_forward", "msg_save");
            String label = Translator.get(Keys.ForwardToSaved);
            Method addItemWithWidth = menu.getClass().getMethod("addItemWithWidth",
                    int.class, int.class, int.class, CharSequence.class);
            Object item = addItemWithWidth.invoke(menu, 8353914, icon, AndroidUtilities.dp(48), label);
            if (!(item instanceof View)) return;
            View itemView = (View) item;
            itemView.setTag(FORWARD_ITEM_TAG);
            final Object activityObj = chatActivity;
            final Context toastCtx = ctx;
            itemView.setOnClickListener(v -> forwardToSavedMessages(toastCtx, activityObj));
            Logger.l("AdRuleFromMessage: forward-to-saved action item added");
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static boolean isChatMessageCell(View view) {
        if (view == null) return false;
        Class<?> cellCls = ClassLoad.getClass(ClassNames.CHAT_MESSAGE_CELL);
        return (cellCls != null && cellCls.isInstance(view))
                || view.getClass().getName().endsWith("ChatMessageCell");
    }

    private static boolean hasPopupMenuOpen(Object chatActivity) {
        try {
            Object scrim = XReflect.getObjectField(chatActivity, "scrimPopupWindow");
            if (scrim != null) {
                Method isShowing = XReflect.findMethodExactIfExists(scrim.getClass(), "isShowing");
                if (isShowing != null && Boolean.TRUE.equals(isShowing.invoke(scrim))) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void forwardSingleMessageToSaved(Context ctx, Object chatActivity, MessageObject mo) {
        if (ctx == null || mo == null || mo.getMessageObject() == null) {
            if (ctx != null) Toast.makeText(ctx, Translator.get(Keys.ForwardToSavedEmpty), Toast.LENGTH_SHORT).show();
            return;
        }
        ArrayList<MessageObject> list = new ArrayList<>(1);
        list.add(mo);
        forwardSelectedListToSaved(ctx, chatActivity, list, false);
    }

    private static void forwardToSavedMessages(Context ctx, Object chatActivity) {
        ArrayList<MessageObject> selected = collectSelectedMessages(chatActivity);
        forwardSelectedListToSaved(ctx, chatActivity, selected, true);
    }

    private static void forwardSelectedListToSaved(Context ctx, Object chatActivity,
                                                   ArrayList<MessageObject> selected, boolean exitSelection) {
        try {
            ArrayList<Object> raw = new ArrayList<>();
            if (selected != null) {
                for (MessageObject mo : selected) {
                    if (mo != null && mo.getMessageObject() != null) raw.add(mo.getMessageObject());
                }
            }
            if (raw.isEmpty()) {
                Toast.makeText(ctx, Translator.get(Keys.ForwardToSavedEmpty), Toast.LENGTH_SHORT).show();
                return;
            }
            if (exitSelection) {
                removeFloatingButton();
                exitSelectionMode(chatActivity);
            }

            boolean restricted = false;
            for (MessageObject mo : selected) {
                if (RestrictedForwarder.isMessageRestricted(mo)) {
                    restricted = true;
                    break;
                }
            }

            int account = resolveAccount(chatActivity);
            long self = AdBlock.selfUserId(account);
            if (self == 0L) self = AdBlock.selfUserId();
            if (self == 0L || !RestrictedForwarder.forwardMessages(account, raw, self, restricted)) {
                Toast.makeText(ctx, Translator.get(Keys.ForwardToSavedFailed), Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(ctx, Translator.get(Keys.ForwardToSavedDone), Toast.LENGTH_SHORT).show();
            Logger.l("AdRuleFromMessage: forwarded " + raw.size() + " message(s) to Saved Messages");
        } catch (Throwable t) {
            Logger.e(t);
            try {
                Toast.makeText(ctx, Translator.get(Keys.ForwardToSavedFailed), Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        }
    }

    private static int resolveAccount(Object chatActivity) {
        try {
            return XReflect.getIntField(chatActivity, "currentAccount");
        } catch (Throwable ignored) {
        }
        return com.my.televip.virtuals.messenger.UserConfig.getSelectedAccount();
    }

    /** Fully leaves selection mode: clears the selected messages and hides the action bar. */
    private static void exitSelectionMode(Object chatActivity) {
        if (chatActivity == null) return;
        try {
            Method clear = XReflect.findMethodExactIfExists(chatActivity.getClass(),
                    "clearSelectionMode", boolean.class);
            if (clear != null) {
                clear.setAccessible(true);
                clear.invoke(chatActivity, false);
                return;
            }
        } catch (Throwable t) {
            Logger.l("AdRuleFromMessage: clearSelectionMode failed: " + t);
        }
        try {
            XReflect.callMethod(chatActivity, "hideActionMode");
        } catch (Throwable ignored) {
        }
    }

    private static ArrayList<MessageObject> collectSelectedMessages(Object chatActivity) {
        ArrayList<MessageObject> out = new ArrayList<>();
        try {
            Class<?> moCls = ClassLoad.getClass(ClassNames.MESSAGE_OBJECT);
            Object idsObj = XReflect.getObjectField(chatActivity, "selectedMessagesIds");
            Object dictObj = XReflect.getObjectField(chatActivity, "messagesDict");
            if (idsObj instanceof android.util.SparseArray[]) {
                // In Telegram ChatActivity, selectedMessagesIds and messagesDict are 2-element arrays:
                // index 0 = main chat messages, index 1 = merged/migrated group messages (NOT indexed by account).
                android.util.SparseArray<?>[] allIds = (android.util.SparseArray<?>[]) idsObj;
                android.util.SparseArray<?>[] allDict = dictObj instanceof android.util.SparseArray[]
                        ? (android.util.SparseArray<?>[]) dictObj : null;
                for (int bucket = 0; bucket < allIds.length; bucket++) {
                    android.util.SparseArray<?> ids = allIds[bucket];
                    if (ids == null || ids.size() == 0) continue;
                    android.util.SparseArray<?> dict = allDict != null && bucket < allDict.length ? allDict[bucket] : null;
                    for (int i = 0; i < ids.size(); i++) {
                        Object v = ids.valueAt(i);
                        Object rawMo = null;
                        if (isMessageObject(v, moCls)) {
                            rawMo = v;
                        } else if (dict != null) {
                            Object m = dict.get(ids.keyAt(i));
                            if (isMessageObject(m, moCls)) rawMo = m;
                        }
                        if (rawMo != null) out.add(new MessageObject(rawMo));
                    }
                }
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
        if (out.isEmpty()) {
            MessageObject mo = currentSelectedMessage(chatActivity);
            if (mo != null && mo.getMessageObject() != null) out.add(mo);
        }
        return out;
    }

    private static boolean isMessageObject(Object obj, Class<?> moCls) {
        if (obj == null) return false;
        return (moCls != null && moCls.isInstance(obj))
                || obj.getClass().getName().endsWith(".MessageObject");
    }

    // ---------------------------------------------------------------- block this message

    private static void blockMessage(Context ctx, MessageObject mo) {
        if (ctx == null || mo == null || mo.getMessageOwner() == null) return;
        String key = AdBlock.messageKey(mo.getMessageOwner());
        if (key == null) {
            Toast.makeText(ctx, Translator.get(Keys.BlockMessageNoText), Toast.LENGTH_SHORT).show();
            return;
        }
        String stored = ConfigPreferences.getString(AdBlock.PREF_MESSAGE_BLOCKS);
        List<String> lines = new ArrayList<>();
        if (stored != null && !stored.isEmpty()) {
            for (String line : stored.split("\\r?\\n")) {
                String t = line.trim();
                if (!t.isEmpty()) lines.add(t);
            }
        }
        if (!lines.contains(key)) lines.add(key);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines.get(i));
        }
        ConfigPreferences.putString(AdBlock.PREF_MESSAGE_BLOCKS, sb.toString());

        boolean switchedOn = false;
        if (ConfigManager.blockAds != null && !ConfigManager.blockAds.isEnable()) {
            ConfigManager.syncToggle(Keys.BlockAds, true);
            switchedOn = true;
        }
        AdBlock.init();
        Toast.makeText(ctx, Translator.get(Keys.BlockMessageDone), Toast.LENGTH_LONG).show();
        if (switchedOn) {
            Toast.makeText(ctx, Translator.get(Keys.BlockMessageEnabled), Toast.LENGTH_SHORT).show();
        }
    }

    private static MessageObject currentSelectedMessage(Object chatActivity) {
        Object selected = null;
        try {
            selected = XReflect.getObjectField(chatActivity,
                    AutomationResolver.resolve("ChatActivity", "selectedObject", AutomationResolver.ResolverType.Field));
        } catch (Throwable ignored) {
        }
        if (selected == null) {
            try {
                selected = XReflect.getObjectField(chatActivity, "selectedObject");
            } catch (Throwable ignored) {
            }
        }
        return selected == null ? null : new MessageObject(selected);
    }

    private static Context contextOf(Object chatActivity) {
        try {
            Object c = XReflect.callMethod(chatActivity, "getContext");
            if (c instanceof Context) return (Context) c;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Activity activityOf(Context ctx) {
        Context c = ctx;
        for (int i = 0; i < 8 && c != null; i++) {
            if (c instanceof Activity) return (Activity) c;
            if (c instanceof ContextWrapper) c = ((ContextWrapper) c).getBaseContext();
            else break;
        }
        return null;
    }
}
