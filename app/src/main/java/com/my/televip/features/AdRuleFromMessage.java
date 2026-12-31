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
    private static final String FLOATING_TAG = "opentelevip_block_pill";
    private static final String FORWARD_ITEM_TAG = "opentelevip_forward_saved_item";
    private static volatile boolean initialized = false;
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
                        try {
                            ChatActivity chat = new ChatActivity(param.thisObject);
                            MessageObject mo = chat.getSelectedObject();
                            if (mo == null || mo.getMessageOwner() == null) return;
                            SaveEditsHistory.MenuLists lists = SaveEditsHistory.extractMenuLists(param.args);
                            if (lists == null || lists.options.contains(OPTION_BLOCK_MESSAGE)) return;
                            lists.items.add(Translator.get(Keys.BlockMessage));
                            lists.options.add(OPTION_BLOCK_MESSAGE);
                            Context ctx = SettingsController.currentContext();
                            if (lists.addIcon && ctx != null) {
                                lists.icons.add(SettingsIconResolver.getIconSettings(ctx));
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
                                if (((int) param.args[0]) != OPTION_BLOCK_MESSAGE) return;
                                param.setResult(null);
                                try {
                                    ChatActivity chat = new ChatActivity(param.thisObject);
                                    Context ctx = SettingsController.currentContext();
                                    blockMessage(ctx, chat.getSelectedObject());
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
                        if (!cell.getClass().getName().endsWith("ChatMessageCell")) return;
                        if (!actionModeShowed(param.thisObject)) return;
                        MessageObject mo = currentSelectedMessage(param.thisObject);
                        if (mo == null) {
                            try {
                                Object m = XReflect.callMethod(cell, "getMessageObject");
                                if (m != null) mo = new MessageObject(m);
                            } catch (Throwable ignored) {
                            }
                        }
                        if (mo == null || mo.getMessageOwner() == null) {
                            removeFloatingButton();
                            return;
                        }
                        final MessageObject msg = mo;
                        final Object chat = param.thisObject;
                        cell.post(() -> {
                            try {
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

    private static void forwardToSavedMessages(Context ctx, Object chatActivity) {
        try {
            ArrayList<Object> raw = new ArrayList<>();
            ArrayList<MessageObject> selected = collectSelectedMessages(chatActivity);
            for (MessageObject mo : selected) {
                if (mo != null && mo.getMessageObject() != null) raw.add(mo.getMessageObject());
            }
            if (raw.isEmpty()) {
                Toast.makeText(ctx, Translator.get(Keys.ForwardToSavedEmpty), Toast.LENGTH_SHORT).show();
                return;
            }
            exitSelectionMode(chatActivity);

            boolean restricted = false;
            for (MessageObject mo : selected) {
                if (RestrictedForwarder.isMessageRestricted(mo)) {
                    restricted = true;
                    break;
                }
            }
            if (restricted && ConfigManager.removesContentSaving != null
                    && !ConfigManager.removesContentSaving.isEnable()) {
                ConfigManager.removesContentSaving.setEnable(true);
            }

            int account = 0;
            try {
                account = XReflect.getIntField(chatActivity, "currentAccount");
            } catch (Throwable ignored) {
            }
            long self = AdBlock.selfUserId();
            ClassLoader cl = Utils.classLoader != null ? Utils.classLoader : AdRuleFromMessage.class.getClassLoader();
            Class<?> smh = XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.SendMessagesHelper"), cl);
            Object helper = smh == null ? null : smh.getMethod("getInstance", int.class).invoke(null, account);
            Method send = smh == null ? null : findForwardMethod(smh);
            if (self == 0 || helper == null || send == null) {
                Toast.makeText(ctx, Translator.get(Keys.ForwardToSavedFailed), Toast.LENGTH_SHORT).show();
                return;
            }
            send.setAccessible(true);
            send.invoke(helper, raw, self, false, false, false, 0, 0L);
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

    private static Method findForwardMethod(Class<?> smh) {
        for (Method m : smh.getDeclaredMethods()) {
            if (!"sendMessage".equals(m.getName()) || m.getReturnType() != int.class) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 7 && p[0] == ArrayList.class && p[1] == long.class
                    && p[2] == boolean.class && p[3] == boolean.class && p[4] == boolean.class
                    && p[5] == int.class && p[6] == long.class) {
                return m;
            }
        }
        return null;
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
            int account = 0;
            try {
                account = XReflect.getIntField(chatActivity, "currentAccount");
            } catch (Throwable ignored) {
            }
            Object idsObj = XReflect.getObjectField(chatActivity, "selectedMessagesIds");
            Object dictObj = XReflect.getObjectField(chatActivity, "messagesDict");
            if (idsObj instanceof android.util.SparseArray[]) {
                android.util.SparseArray<?>[] allIds = (android.util.SparseArray<?>[]) idsObj;
                android.util.SparseArray<?>[] allDict = dictObj instanceof android.util.SparseArray[]
                        ? (android.util.SparseArray<?>[]) dictObj : null;
                if (account >= 0 && account < allIds.length && allIds[account] != null) {
                    android.util.SparseArray<?> ids = allIds[account];
                    android.util.SparseArray<?> dict = allDict != null && account < allDict.length ? allDict[account] : null;
                    for (int i = 0; i < ids.size(); i++) {
                        Object v = ids.valueAt(i);
                        Object rawMo = null;
                        if (v != null && v.getClass().getName().endsWith(".MessageObject")) {
                            rawMo = v;
                        } else if (dict != null) {
                            Object m = dict.get(ids.keyAt(i));
                            if (m != null && m.getClass().getName().endsWith(".MessageObject")) rawMo = m;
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
            ConfigManager.blockAds.setEnable(true);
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
