package com.my.televip.features;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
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
import java.util.Set;

/**
 * Phone number protection (v1.5.93+):
 * <ul>
 *   <li><b>Privacy check</b>: inspects phone visibility, find-by-number and call P2P rules, with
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

    private static volatile boolean initialized = false;
    private static final Set<Object> BYPASS_REQUESTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
    private static final Set<Object> BYPASS_APK_INTENTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private PhoneProtection() {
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
                                                "This message appears to contain your phone number. Send it anyway?",
                                                text);
                                    }
                                } else if (name.contains("TL_contacts_addContact")) {
                                    boolean sharePhone = readBooleanField(req, "add_phone_privacy_exception");
                                    if (sharePhone) {
                                        param.setResult(null);
                                        promptSendConfirm(param.thisObject, param.args.clone(),
                                                "Adding this contact will share your phone number with them. Continue?",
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
                                                        "This contact card shares your phone number. Send it anyway?",
                                                        null);
                                            }
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                } else if (name.contains("TL_contacts_acceptContact")
                                        || name.contains("TL_messages_sendBotRequestedPeer")) {
                                    param.setResult(null);
                                    promptSendConfirm(param.thisObject, param.args.clone(),
                                            "This action may share your phone number. Continue?",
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
                dialog.setTitle("Phone Number Protection");
                dialog.setMessage(msg);
                dialog.setPositiveButton("Send", AlertDialog.click(() -> {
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
                dialog.setNegativeButton("Don't send", cancelledText != null && !cancelledText.isEmpty()
                        ? AlertDialog.click(() -> {
                            try {
                                android.content.ClipboardManager cm =
                                        (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                                if (cm != null) {
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("OpenTeleVIP", cancelledText));
                                }
                                Toast.makeText(ctx, "Message copied — paste into the typing box to edit", Toast.LENGTH_LONG).show();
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
                // Allow the running client's own updates and OpenTeleVIP itself without prompting.
                if (summary != null && (summary.contains(Utils.pkgName) || summary.contains(BuildConfig.APPLICATION_ID))) {
                    return;
                }
                param.setResult(null);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        AlertDialog d = new AlertDialog(activity);
                        d.setTitle("Install App from Chat?");
                        d.setMessage(summary != null ? summary
                                : "This file is an Android app (APK) opened from a chat. Verify you trust the sender before installing.");
                        d.setPositiveButton("Continue to installer", AlertDialog.click(() -> {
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
                    return "Package: " + pi.packageName + "\nVersion: " + pi.versionName
                            + (xposed ? "\nNote: Declares Xposed module metadata" : "");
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

    /** Shows the Privacy Check dialog with current exposure status and one-tap Safe Fix. */
    public static void showPrivacyCheckDialog(Context context) {
        try {
            int account = UserConfig.getSelectedAccount();
            String phoneStatus = describePrivacyRule(account, PRIVACY_TYPE_PHONE);
            String findStatus = describePrivacyRule(account, PRIVACY_TYPE_ADDED_BY_PHONE);
            String p2pStatus = describePrivacyRule(account, PRIVACY_TYPE_P2P);

            AlertDialog d = new AlertDialog(context);
            d.setTitle("Privacy Check");
            d.setMessage("• Phone number visible to: " + phoneStatus
                    + "\n• Find me by phone number: " + findStatus
                    + "\n• Call peer-to-peer (IP): " + p2pStatus
                    + "\n\nRecommended safe settings: Nobody / My contacts / Nobody.");
            d.setPositiveButton("Set all safe", AlertDialog.click(() -> applySafePrivacy(context, account)));
            d.setNegativeButton(Translator.get(Keys.Cancel), null);
            d.show();
        } catch (Throwable t) {
            Logger.e(t);
            Toast.makeText(context, "Could not inspect privacy rules on this client", Toast.LENGTH_SHORT).show();
        }
    }

    private static void runSilentExposureCheck() {
        try {
            int account = UserConfig.getSelectedAccount();
            String phone = describePrivacyRule(account, PRIVACY_TYPE_PHONE);
            String find = describePrivacyRule(account, PRIVACY_TYPE_ADDED_BY_PHONE);
            if ("Everyone".equals(phone) || "Everyone".equals(find)) {
                Context ctx = SettingsController.currentContext();
                if (ctx != null) {
                    Toast.makeText(ctx,
                            "OpenTeleVIP Privacy: Your phone number may be exposed (" + phone + " / " + find + ")",
                            Toast.LENGTH_LONG).show();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String describePrivacyRule(int account, int type) {
        try {
            Class<?> cc = XReflect.findClassIfExists("org.telegram.messenger.ContactsController", Utils.classLoader);
            if (cc == null) return "Unknown";
            Object instance = XReflect.callStaticMethod(cc, "getInstance", account);
            Method getRules = XReflect.findMethodExactIfExists(cc, "getPrivacyRules", int.class);
            if (getRules == null) return "Unknown";
            ArrayList<?> rules = (ArrayList<?>) getRules.invoke(instance, type);
            if (rules == null || rules.isEmpty()) return "Unknown";
            for (Object rule : rules) {
                if (rule == null) continue;
                String rn = rule.getClass().getSimpleName();
                if (rn.contains("AllowAll")) return "Everyone";
                if (rn.contains("AllowContacts")) return "My contacts";
                if (rn.contains("DisallowAll")) return "Nobody";
            }
        } catch (Throwable ignored) {
        }
        return "Unknown";
    }

    private static void applySafePrivacy(Context context, int account) {
        try {
            sendSetPrivacy(account, "TLRPC$TL_inputPrivacyKeyPhoneNumber", "TLRPC$TL_inputPrivacyValueDisallowAll");
            sendSetPrivacy(account, "TLRPC$TL_inputPrivacyKeyAddedByPhone", "TLRPC$TL_inputPrivacyValueAllowContacts");
            sendSetPrivacy(account, "TLRPC$TL_inputPrivacyKeyPhoneP2P", "TLRPC$TL_inputPrivacyValueDisallowAll");
            Toast.makeText(context, "Safe privacy rules sent to Telegram", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Logger.e(t);
            Toast.makeText(context, "Failed to update privacy rules", Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void sendSetPrivacy(int account, String keyClass, String ruleClass) throws Exception {
        Class<?> reqCls = XReflect.findClassIfExists("org.telegram.tgnet.TLRPC$TL_account_setPrivacy", Utils.classLoader);
        Class<?> keyCls = XReflect.findClassIfExists("org.telegram.tgnet." + keyClass, Utils.classLoader);
        Class<?> ruleCls = XReflect.findClassIfExists("org.telegram.tgnet." + ruleClass, Utils.classLoader);
        if (reqCls == null || keyCls == null || ruleCls == null) return;
        Object req = reqCls.getDeclaredConstructor().newInstance();
        XReflect.setObjectField(req, "key", keyCls.getDeclaredConstructor().newInstance());
        ArrayList rules = (ArrayList) XReflect.getObjectField(req, "rules");
        rules.add(ruleCls.getDeclaredConstructor().newInstance());
        ConnectionsManager.getInstance(account).sendRequest(req, RequestDelegate.run((r, e) -> {}));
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
