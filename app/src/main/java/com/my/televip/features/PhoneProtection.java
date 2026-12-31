package com.my.televip.features;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.my.televip.BuildConfig;
import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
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
import com.my.televip.virtuals.ActionBar.AlertDialog;
import com.my.televip.virtuals.Theme;
import com.my.televip.virtuals.messenger.BaseController;
import com.my.televip.virtuals.messenger.MessagesController;
import com.my.televip.virtuals.messenger.UserConfig;
import com.my.televip.virtuals.tgnet.ConnectionsManager;
import com.my.televip.virtuals.tgnet.RequestDelegate;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Phone number protection (v1.5.93+):
 * <ul>
 *   <li><b>Privacy check</b>: inspects phone visibility, find-by-number and call P2P rules via
 *       both {@code ContactsController} cache and live {@code TL_account$getPrivacy} RPCs, with
 *       one-tap "Set all safe" (Nobody / My contacts / Nobody).</li>
 *   <li><b>Ask before number is shared</b>: guards outgoing messages containing your own phone
 *       number (≥ 7 digits), contact-share requests, and add-contact phone sharing.</li>
 *   <li><b>Warn before installing apps from chats</b>: shows package name, version and Xposed
 *       metadata before passing chat APKs to the system installer.</li>
 * </ul>
 */
public final class PhoneProtection {

    public static final String PREF_ASK_NUMBER = "AskBeforeNumberShare";
    public static final String PREF_WARN_APK = "WarnBeforeApkInstall";
    public static final String PREF_PRIVACY_CHECK_ON_START = "PrivacyCheckOnStart";

    private static final int PRIVACY_TYPE_P2P = 3;
    private static final int PRIVACY_TYPE_PHONE = 6;
    private static final int PRIVACY_TYPE_ADDED_BY_PHONE = 7;

    private static final String KEY_PHONE = "TL_inputPrivacyKeyPhoneNumber";
    private static final String KEY_ADDED_BY_PHONE = "TL_inputPrivacyKeyAddedByPhone";
    private static final String KEY_P2P = "TL_inputPrivacyKeyPhoneP2P";

    private static volatile boolean initialized = false;
    private static final Set<Object> BYPASS_REQUESTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
    private static final Set<Object> BYPASS_APK_INTENTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private PhoneProtection() {
    }

    private static String tr(String en, String zh) {
        String lang = Translator.getLanguage();
        return lang != null && lang.toLowerCase(Locale.ROOT).startsWith("zh") ? zh : en;
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            hookOutgoingShareGuard();
        } catch (Throwable t) {
            Logger.e(t);
        }
        try {
            hookApkInstallGuard();
        } catch (Throwable t) {
            Logger.e(t);
        }
        if (ConfigPreferences.getBoolean(PREF_PRIVACY_CHECK_ON_START, false)) {
            AndroidUtilities.runOnUIThread(PhoneProtection::runSilentExposureCheck, 12_000);
        }
    }

    /** Pure helper: returns digits only. */
    public static String digitsOnly(String input) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
        }
        return sb.toString();
    }

    /** True when {@code messageText} appears to contain the user's phone number (≥ 7 trailing digits). */
    public static boolean containsPhoneNumber(String messageText, String userPhone) {
        if (messageText == null || userPhone == null) return false;
        String phoneDigits = digitsOnly(userPhone);
        if (phoneDigits.length() < 7) return false;
        String msgDigits = digitsOnly(messageText);
        if (msgDigits.length() < 7) return false;
        String tail = phoneDigits.length() > 7 ? phoneDigits.substring(phoneDigits.length() - 7) : phoneDigits;
        return msgDigits.contains(tail);
    }

    /** Pure helper: formats Telegram privacy rule class simple names into readable status text. */
    public static String formatPrivacyRuleNames(List<String> ruleClassNames) {
        if (ruleClassNames == null || ruleClassNames.isEmpty()) return tr("Unknown", "未知");
        String base = null;
        boolean hasExceptions = false;
        for (String rn : ruleClassNames) {
            if (rn == null || rn.isEmpty()) continue;
            if (rn.contains("AllowUsers") || rn.contains("AllowChatParticipants")
                    || rn.contains("DisallowUsers") || rn.contains("DisallowChatParticipants")) {
                hasExceptions = true;
                continue;
            }
            if (base == null) {
                if (rn.contains("AllowAll")) base = tr("Everyone", "所有人");
                else if (rn.contains("AllowContacts")) base = tr("My contacts", "我的联系人");
                else if (rn.contains("DisallowAll")) base = tr("Nobody", "没有人");
                else if (rn.contains("AllowCloseFriends")) base = tr("Close friends", "密友");
                else if (rn.contains("AllowPremium")) base = tr("Premium users", "Premium 用户");
            }
        }
        if (base == null) return tr("Unknown", "未知");
        return hasExceptions ? base + tr(" (+exceptions)", "（含例外）") : base;
    }

    /** Pure helper: maps TL privacy-value constructor IDs back to canonical TL names for R8-obfuscated builds. */
    public static String privacyRuleNameForConstructor(int constructorId) {
        switch (constructorId) {
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_ALL:
                return "TL_privacyValueAllowAll";
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_CONTACTS:
                return "TL_privacyValueAllowContacts";
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_DISALLOW_ALL:
                return "TL_privacyValueDisallowAll";
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_USERS:
                return "TL_privacyValueAllowUsers";
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_DISALLOW_USERS:
                return "TL_privacyValueDisallowUsers";
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_CHAT_PARTICIPANTS:
                return "TL_privacyValueAllowChatParticipants";
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_DISALLOW_CHAT_PARTICIPANTS:
                return "TL_privacyValueDisallowChatParticipants";
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_CLOSE_FRIENDS:
                return "TL_privacyValueAllowCloseFriends";
            case com.my.televip.virtuals.tgnet.TLConstructor.PRIVACY_VALUE_ALLOW_PREMIUM:
                return "TL_privacyValueAllowPremium";
            default:
                return null;
        }
    }

    private static String formatPrivacyRules(ArrayList<?> rules) {
        if (rules == null || rules.isEmpty()) return tr("Unknown", "未知");
        List<String> names = new ArrayList<>(rules.size());
        for (Object rule : rules) {
            if (rule == null) continue;
            String name = rule.getClass().getSimpleName();
            if (!name.contains("Allow") && !name.contains("Disallow")) {
                Integer cid = com.my.televip.virtuals.tgnet.TLConstructor.of(rule);
                if (cid != null) {
                    String mapped = privacyRuleNameForConstructor(cid);
                    if (mapped != null) name = mapped;
                }
            }
            names.add(name);
        }
        return formatPrivacyRuleNames(names);
    }

    /**
     * Resolves {@code TL_account} classes across both Telegram 11–13.x
     * ({@code org.telegram.tgnet.tl.TL_account$<name>}) and legacy forks
     * ({@code org.telegram.tgnet.TLRPC$TL_account_<name>}).
     */
    private static Class<?> findTlAccountClass(String simpleName) {
        Class<?> modern = XReflect.findClassIfExists(
                "org.telegram.tgnet.tl.TL_account$" + simpleName, Utils.classLoader);
        if (modern != null) return modern;
        return XReflect.findClassIfExists(
                "org.telegram.tgnet.TLRPC$TL_account_" + simpleName, Utils.classLoader);
    }

    private static void hookOutgoingShareGuard() {
        Class<?> cm = ClassLoad.getClass(ClassNames.CONNECTIONS_MANAGER);
        if (cm == null) return;
        HMethod.hookMethod(cm,
                AutomationResolver.resolve("ConnectionsManager", "sendRequestInternal", AutomationResolver.ResolverType.Method),
                AutomationResolver.merge(AutomationResolver.resolveObject("sendRequestInternal",
                        new Class<?>[]{ClassLoad.getClass(ClassNames.TL_OBJECT), ClassLoad.getClass(ClassNames.REQUEST_DELEGATE),
                                ClassLoad.getClass(ClassNames.REQUEST_DELEGATE_TIMESTAMP), ClassLoad.getClass(ClassNames.QUICK_ACK_DELEGATE),
                                ClassLoad.getClass(ClassNames.WRITE_TO_SOCKET_DELEGATE), int.class, int.class, int.class, boolean.class, int.class}),
                        new AbstractMethodHook() {
                            @Override
                            protected void beforeMethod(MethodHookParam param) {
                                if (!ConfigPreferences.getBoolean(PREF_ASK_NUMBER, false)) return;
                                Object req = param.args[0];
                                if (req == null) return;
                                if (!BYPASS_REQUESTS.isEmpty() && BYPASS_REQUESTS.remove(req)) {
                                    return;
                                }
                                String name = req.getClass().getSimpleName();
                                if (name.contains("TL_messages_sendMessage")) {
                                    String text = readStringField(req, "message");
                                    String phone = currentPhone();
                                    if (phone != null && containsPhoneNumber(text, phone)) {
                                        param.setResult(null);
                                        promptSendConfirm(param.thisObject, param.args.clone(),
                                                tr("This message appears to contain your phone number. Send it anyway?", "这条消息似乎包含你的手机号。仍要发送吗？"),
                                                text);
                                    }
                                } else if (name.contains("TL_contacts_addContact")) {
                                    boolean sharePhone = readBooleanField(req, "add_phone_privacy_exception");
                                    if (sharePhone) {
                                        param.setResult(null);
                                        promptSendConfirm(param.thisObject, param.args.clone(),
                                                tr("Adding this contact will share your phone number with them. Continue?", "添加此联系人会把你的手机号分享给对方。继续吗？"),
                                                null);
                                    }
                                } else if (name.contains("TL_messages_sendMedia")) {
                                    try {
                                        Object media = req.getClass().getField("media").get(req);
                                        if (media != null && media.getClass().getSimpleName().contains("TL_inputMediaContact")) {
                                            String sharedPhone = readStringField(media, "phone_number");
                                            String myPhone = currentPhone();
                                            if (myPhone != null && containsPhoneNumber(sharedPhone, myPhone)) {
                                                param.setResult(null);
                                                promptSendConfirm(param.thisObject, param.args.clone(),
                                                        tr("This contact card shares your phone number. Send it anyway?", "此联系人名片会分享你的手机号。仍要发送吗？"),
                                                        null);
                                            }
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                } else if (name.contains("TL_contacts_acceptContact")
                                        || name.contains("TL_messages_sendBotRequestedPeer")) {
                                    param.setResult(null);
                                    promptSendConfirm(param.thisObject, param.args.clone(),
                                            tr("This action may share your phone number. Continue?", "此操作可能会分享你的手机号。继续吗？"),
                                            null);
                                }
                            }
                        }));
    }

    private static void promptSendConfirm(Object cmInstance, Object[] args, String msg, String cancelledText) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                Context ctx = SettingsController.currentContext();
                if (ctx == null) return;
                AlertDialog dialog = new AlertDialog(ctx);
                dialog.setTitle(tr("Phone Number Protection", "手机号保护"));
                dialog.setMessage(msg);
                dialog.setPositiveButton(tr("Send", "发送"), AlertDialog.click(() -> {
                    if (args == null || args.length == 0 || args[0] == null) return;
                    BYPASS_REQUESTS.add(args[0]);
                    try {
                        Object delegate = args.length > 1 && args[1] != null
                                ? args[1]
                                : RequestDelegate.run((r, e) -> {});
                        ConnectionsManager.getInstance(UserConfig.getSelectedAccount())
                                .sendRequest(args[0], delegate);
                    } catch (Throwable t) {
                        BYPASS_REQUESTS.remove(args[0]);
                        Logger.e(t);
                    }
                }));
                dialog.setNegativeButton(tr("Don't send", "不发送"), cancelledText != null && !cancelledText.isEmpty()
                        ? AlertDialog.click(() -> {
                            try {
                                android.content.ClipboardManager cm =
                                        (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                                if (cm != null) {
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("OpenTeleVIP", cancelledText));
                                }
                                Toast.makeText(ctx, tr("Message copied — paste into the typing box to edit", "消息已复制 — 粘贴到输入框即可编辑"), Toast.LENGTH_LONG).show();
                            } catch (Throwable ignored) {
                            }
                        })
                        : null);
                dialog.show();
            } catch (Throwable t) {
                Logger.e(t);
            }
        });
    }

    private static void hookApkInstallGuard() {
        HMethod.hookMethod(Activity.class, "startActivity", Intent.class, new AbstractMethodHook() {
            @Override
            protected void beforeMethod(MethodHookParam param) {
                if (!ConfigPreferences.getBoolean(PREF_WARN_APK, false)) return;
                Intent intent = (Intent) param.args[0];
                if (intent == null) return;
                if (!BYPASS_APK_INTENTS.isEmpty() && BYPASS_APK_INTENTS.remove(intent)) {
                    return;
                }
                String action = intent.getAction();
                String type = intent.getType();
                boolean isInstall = Intent.ACTION_INSTALL_PACKAGE.equals(action)
                        || "application/vnd.android.package-archive".equalsIgnoreCase(type);
                if (!isInstall) return;
                Uri data = intent.getData();
                if (data == null) return;

                Activity activity = (Activity) param.thisObject;
                String summary = describeApk(activity, data);
                if (summary != null && (summary.contains(Utils.pkgName) || summary.contains(BuildConfig.APPLICATION_ID))) {
                    return;
                }
                param.setResult(null);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        AlertDialog d = new AlertDialog(activity);
                        d.setTitle(tr("Install App from Chat?", "安装聊天中的应用？"));
                        d.setMessage(summary != null ? summary
                                : tr("This file is an Android app (APK) opened from a chat. Verify you trust the sender before installing.", "此文件是从聊天中打开的 Android 应用（APK）。安装前请确认你信任发送者。"));
                        d.setPositiveButton(tr("Continue to installer", "继续安装"), AlertDialog.click(() -> {
                            BYPASS_APK_INTENTS.add(intent);
                            try {
                                activity.startActivity(intent);
                            } catch (Throwable t) {
                                BYPASS_APK_INTENTS.remove(intent);
                                Logger.e(t);
                            }
                        }));
                        d.setNegativeButton(Translator.get(Keys.Cancel), null);
                        d.show();
                    } catch (Throwable t) {
                        Logger.e(t);
                    }
                });
            }
        });
    }

    private static String describeApk(Context context, Uri uri) {
        try {
            if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
                PackageManager pm = context.getPackageManager();
                PackageInfo pi = pm.getPackageArchiveInfo(uri.getPath(), PackageManager.GET_META_DATA);
                if (pi != null) {
                    boolean xposed = pi.applicationInfo != null && pi.applicationInfo.metaData != null
                            && pi.applicationInfo.metaData.containsKey("xposedmodule");
                    return tr("Package: ", "包名：") + pi.packageName + tr("\nVersion: ", "\n版本：") + pi.versionName
                            + (xposed ? tr("\nNote: Declares Xposed module metadata", "\n注意：声明了 Xposed 模块元数据") : "");
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String currentPhone() {
        try {
            MessagesController mc = MessagesController.getInstance(UserConfig.getSelectedAccount());
            if (mc == null || mc.getMessagesController() == null) return null;
            UserConfig uc = new BaseController(mc.getMessagesController()).getUserConfig();
            if (uc == null) return null;
            long uid = uc.getClientUserId();
            String cached = HidePhone.getCachedPhone(uid);
            if (cached != null && !cached.isEmpty()) return cached;
            com.my.televip.virtuals.tgnet.TLRPC.User user = uc.getCurrentUser();
            return user != null && user.getUser() != null ? user.getPhone() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Shows the Privacy Check dialog, fetching live rules from Telegram servers when needed. */
    public static void showPrivacyCheckDialog(Context context) {
        try {
            int account = UserConfig.getSelectedAccount();
            triggerLoadPrivacySettings(account, false);

            final String[] statuses = {
                    describePrivacyRule(account, PRIVACY_TYPE_PHONE),
                    describePrivacyRule(account, PRIVACY_TYPE_ADDED_BY_PHONE),
                    describePrivacyRule(account, PRIVACY_TYPE_P2P)
            };
            for (int i = 0; i < statuses.length; i++) {
                if (tr("Unknown", "未知").equals(statuses[i])) statuses[i] = tr("Checking…", "检查中…");
            }

            boolean light = true;
            try {
                light = Theme.isLight();
            } catch (Throwable ignored) {
            }
            int theme = light
                    ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                    : android.R.style.Theme_DeviceDefault_Dialog_Alert;

            TextView body = new TextView(context);
            body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            int padH = AndroidUtilities.dp(24);
            int padV = AndroidUtilities.dp(14);
            body.setPadding(padH, padV, padH, padV);
            try {
                body.setTextColor(Theme.getTextColor());
            } catch (Throwable ignored) {
            }
            body.setText(buildPrivacyMessage(statuses));

            android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(context, theme)
                    .setTitle(tr("Privacy Check", "隐私检查"))
                    .setView(body)
                    .setPositiveButton(tr("Set all safe", "全部设为安全"), (d, w) -> applySafePrivacy(context, account))
                    .setNegativeButton(Translator.get(Keys.Cancel), null)
                    .create();
            dialog.setOnShowListener(d -> stylePlatformDialog(dialog));
            dialog.show();

            // Fetch all three privacy rules live from Telegram's servers and update the dialog in place.
            fetchPrivacyRuleLive(account, PRIVACY_TYPE_PHONE, KEY_PHONE, status -> {
                statuses[0] = status;
                if (dialog.isShowing()) body.setText(buildPrivacyMessage(statuses));
            });
            fetchPrivacyRuleLive(account, PRIVACY_TYPE_ADDED_BY_PHONE, KEY_ADDED_BY_PHONE, status -> {
                statuses[1] = status;
                if (dialog.isShowing()) body.setText(buildPrivacyMessage(statuses));
            });
            fetchPrivacyRuleLive(account, PRIVACY_TYPE_P2P, KEY_P2P, status -> {
                statuses[2] = status;
                if (dialog.isShowing()) body.setText(buildPrivacyMessage(statuses));
            });
        } catch (Throwable t) {
            Logger.e(t);
            Toast.makeText(context, tr("Could not inspect privacy rules on this client", "无法在此客户端检查隐私规则"), Toast.LENGTH_SHORT).show();
        }
    }

    private static String buildPrivacyMessage(String[] statuses) {
        return tr("• Phone number visible to: " + statuses[0]
                        + "\n• Find me by phone number: " + statuses[1]
                        + "\n• Call peer-to-peer (IP): " + statuses[2]
                        + "\n\nRecommended safe settings: Nobody / My contacts / Nobody.",
                "• 手机号可见对象：" + statuses[0]
                        + "\n• 通过手机号找到我：" + statuses[1]
                        + "\n• 端到端直连通话 (P2P)：" + statuses[2]
                        + "\n\n建议的安全设置：没有人 / 我的联系人 / 没有人。");
    }

    private static void stylePlatformDialog(android.app.AlertDialog dialog) {
        try {
            Window window = dialog.getWindow();
            if (window != null) {
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(Theme.getBackgroundWhiteOrBlueColor());
                bg.setCornerRadius(AndroidUtilities.dp(14));
                window.setBackgroundDrawable(new InsetDrawable(bg, AndroidUtilities.dp(16)));
            }
            int accent = Theme.getTextBlueColor();
            for (int which : new int[]{
                    android.content.DialogInterface.BUTTON_POSITIVE,
                    android.content.DialogInterface.BUTTON_NEGATIVE,
                    android.content.DialogInterface.BUTTON_NEUTRAL}) {
                Button btn = dialog.getButton(which);
                if (btn != null) btn.setTextColor(accent);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void triggerLoadPrivacySettings(int account, boolean force) {
        try {
            Class<?> cc = XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.ContactsController"), Utils.classLoader);
            if (cc == null) return;
            String getInst = AutomationResolver.resolve("ContactsController", "getInstance", AutomationResolver.ResolverType.Method);
            Object instance = XReflect.callStaticMethod(cc, getInst, account);
            String loadName = AutomationResolver.resolveOverload("ContactsController", "loadPrivacySettingsZ", "loadPrivacySettings");
            Method load = XReflect.findMethodExactIfExists(cc, loadName, boolean.class);
            if (load != null) {
                load.invoke(instance, force);
                return;
            }
            Method load0 = XReflect.findMethodExactIfExists(cc, "loadPrivacySettings");
            if (load0 != null) load0.invoke(instance);
        } catch (Throwable ignored) {
        }
    }

    private static void fetchPrivacyRuleLive(int account, int type, String inputKeySimpleName, Consumer<String> onResult) {
        try {
            Class<?> reqCls = findTlAccountClass("getPrivacy");
            Class<?> keyCls = XReflect.findClassIfExists("org.telegram.tgnet.TLRPC$" + inputKeySimpleName, Utils.classLoader);
            if (reqCls == null || keyCls == null) {
                String fallback = describePrivacyRule(account, type);
                AndroidUtilities.runOnUIThread(() -> onResult.accept(tr("Unknown", "未知").equals(fallback) ? tr("Unavailable", "不可用") : fallback));
                return;
            }
            Object req = reqCls.getDeclaredConstructor().newInstance();
            XReflect.setObjectField(req, "key", keyCls.getDeclaredConstructor().newInstance());
            ConnectionsManager.getInstance(account).sendRequest(req, RequestDelegate.run((resp, err) -> {
                String resultText;
                if (err == null && resp != null) {
                    try {
                        @SuppressWarnings("unchecked")
                        ArrayList<?> rules = (ArrayList<?>) XReflect.getObjectField(resp, "rules");
                        cachePrivacyRules(account, type, rules);
                        resultText = formatPrivacyRules(rules);
                    } catch (Throwable t) {
                        Logger.e(t);
                        resultText = describePrivacyRule(account, type);
                    }
                } else {
                    resultText = describePrivacyRule(account, type);
                    if (tr("Unknown", "未知").equals(resultText)) resultText = tr("Unavailable", "不可用");
                }
                final String finalText = resultText;
                AndroidUtilities.runOnUIThread(() -> onResult.accept(finalText));
            }));
        } catch (Throwable t) {
            Logger.e(t);
            String fallback = describePrivacyRule(account, type);
            AndroidUtilities.runOnUIThread(() -> onResult.accept(tr("Unknown", "未知").equals(fallback) ? tr("Unavailable", "不可用") : fallback));
        }
    }

    private static void cachePrivacyRules(int account, int type, ArrayList<?> rules) {
        if (rules == null) return;
        try {
            Class<?> cc = XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.ContactsController"), Utils.classLoader);
            if (cc == null) return;
            String getInst = AutomationResolver.resolve("ContactsController", "getInstance", AutomationResolver.ResolverType.Method);
            Object instance = XReflect.callStaticMethod(cc, getInst, account);
            String setName = AutomationResolver.resolve("ContactsController", "setPrivacyRules", AutomationResolver.ResolverType.Method);
            Method setRules = XReflect.findMethodExactIfExists(cc, setName, ArrayList.class, int.class);
            boolean swapped = false;
            if (setRules == null) {
                setRules = XReflect.findMethodExactIfExists(cc, setName, int.class, ArrayList.class);
                swapped = setRules != null;
            }
            if (setRules != null) {
                final Method m = setRules;
                final boolean inv = swapped;
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        if (inv) m.invoke(instance, type, rules);
                        else m.invoke(instance, rules, type);
                    } catch (Throwable ignored) {
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private static void runSilentExposureCheck() {
        try {
            int account = UserConfig.getSelectedAccount();
            String phone = describePrivacyRule(account, PRIVACY_TYPE_PHONE);
            String find = describePrivacyRule(account, PRIVACY_TYPE_ADDED_BY_PHONE);
            if (tr("Unknown", "未知").equals(phone) || tr("Unknown", "未知").equals(find)) {
                fetchPrivacyRuleLive(account, PRIVACY_TYPE_PHONE, KEY_PHONE, p -> {
                    if (p != null && p.startsWith(tr("Everyone", "所有人"))) {
                        notifyExposure(p, null);
                    } else {
                        fetchPrivacyRuleLive(account, PRIVACY_TYPE_ADDED_BY_PHONE, KEY_ADDED_BY_PHONE, f -> {
                            if (f != null && f.startsWith(tr("Everyone", "所有人"))) {
                                notifyExposure(p, f);
                            }
                        });
                    }
                });
                return;
            }
            if (phone.startsWith(tr("Everyone", "所有人")) || find.startsWith(tr("Everyone", "所有人"))) {
                notifyExposure(phone, find);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void notifyExposure(String phone, String find) {
        Context ctx = SettingsController.currentContext();
        if (ctx != null) {
            String detail = find == null ? phone : (phone + " / " + find);
            Toast.makeText(ctx,
                    tr("OpenTeleVIP Privacy: Your phone number may be exposed (", "OpenTeleVIP 隐私提醒：你的手机号可能已暴露（") + detail + tr(")", "）"),
                    Toast.LENGTH_LONG).show();
        }
    }

    private static String describePrivacyRule(int account, int type) {
        try {
            Class<?> cc = XReflect.findClassIfExists(
                    AutomationResolver.resolve("org.telegram.messenger.ContactsController"), Utils.classLoader);
            if (cc == null) return tr("Unknown", "未知");
            String getInst = AutomationResolver.resolve("ContactsController", "getInstance", AutomationResolver.ResolverType.Method);
            Object instance = XReflect.callStaticMethod(cc, getInst, account);
            String getName = AutomationResolver.resolve("ContactsController", "getPrivacyRules", AutomationResolver.ResolverType.Method);
            Method getRules = XReflect.findMethodExactIfExists(cc, getName, int.class);
            if (getRules == null) return tr("Unknown", "未知");
            ArrayList<?> rules = (ArrayList<?>) getRules.invoke(instance, type);
            return formatPrivacyRules(rules);
        } catch (Throwable ignored) {
            return tr("Unknown", "未知");
        }
    }

    private static void applySafePrivacy(Context context, int account) {
        final AtomicInteger remaining = new AtomicInteger(3);
        final AtomicInteger succeeded = new AtomicInteger(0);
        final String[] lastError = new String[1];
        Runnable onEach = () -> {
            if (remaining.decrementAndGet() == 0) {
                triggerLoadPrivacySettings(account, true);
                AndroidUtilities.runOnUIThread(() -> {
                    int ok = succeeded.get();
                    if (ok == 3) {
                        Toast.makeText(context, tr("All 3 safe privacy rules applied", "已应用全部 3 项安全隐私规则"), Toast.LENGTH_SHORT).show();
                    } else if (ok > 0) {
                        Toast.makeText(context, tr("Applied " + ok + "/3 safe privacy rules", "已应用 " + ok + "/3 项安全隐私规则"), Toast.LENGTH_LONG).show();
                    } else {
                        String msg = lastError[0] != null ? lastError[0] : tr("Failed to update privacy rules", "更新隐私规则失败");
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show();
                    }
                });
            }
        };
        sendSetPrivacy(account, KEY_PHONE, "TL_inputPrivacyValueDisallowAll", succeeded, lastError, onEach);
        sendSetPrivacy(account, KEY_ADDED_BY_PHONE, "TL_inputPrivacyValueAllowContacts", succeeded, lastError, onEach);
        sendSetPrivacy(account, KEY_P2P, "TL_inputPrivacyValueDisallowAll", succeeded, lastError, onEach);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void sendSetPrivacy(int account, String keySimpleName, String ruleSimpleName,
                                       AtomicInteger succeeded, String[] lastError, Runnable onDone) {
        try {
            Class<?> reqCls = findTlAccountClass("setPrivacy");
            Class<?> keyCls = XReflect.findClassIfExists("org.telegram.tgnet.TLRPC$" + keySimpleName, Utils.classLoader);
            Class<?> ruleCls = XReflect.findClassIfExists("org.telegram.tgnet.TLRPC$" + ruleSimpleName, Utils.classLoader);
            if (reqCls == null || keyCls == null || ruleCls == null) {
                lastError[0] = tr("Privacy RPC classes not found on this client", "此客户端未找到隐私 RPC 类");
                onDone.run();
                return;
            }
            Object req = reqCls.getDeclaredConstructor().newInstance();
            XReflect.setObjectField(req, "key", keyCls.getDeclaredConstructor().newInstance());
            ArrayList rules = (ArrayList) XReflect.getObjectField(req, "rules");
            rules.add(ruleCls.getDeclaredConstructor().newInstance());
            ConnectionsManager.getInstance(account).sendRequest(req, RequestDelegate.run((r, e) -> {
                if (e == null) {
                    succeeded.incrementAndGet();
                } else {
                    String errText = readStringField(e, "text");
                    lastError[0] = errText != null ? (tr("Failed: ", "失败：") + errText) : tr("Failed to update privacy rules", "更新隐私规则失败");
                }
                onDone.run();
            }));
        } catch (Throwable t) {
            Logger.e(t);
            lastError[0] = tr("Failed to update privacy rules", "更新隐私规则失败");
            onDone.run();
        }
    }

    private static String readStringField(Object obj, String name) {
        try {
            Field f = obj.getClass().getField(name);
            Object v = f.get(obj);
            return v instanceof String ? (String) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean readBooleanField(Object obj, String name) {
        try {
            Field f = obj.getClass().getField(name);
            return f.getBoolean(obj);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
