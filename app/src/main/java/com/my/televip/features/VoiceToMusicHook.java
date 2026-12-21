package com.my.televip.features;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.settings.controller.SettingsController;
import com.my.televip.virtuals.SettingsIconResolver;
import com.my.televip.virtuals.messenger.FileLoader;
import com.my.televip.virtuals.messenger.MessageObject;
import com.my.televip.virtuals.messenger.UserConfig;
import com.my.televip.virtuals.ui.ChatActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;

/**
 * Adds "Save to Music" to the long-press menu of voice messages without spoofing {@code isVoice}
 * or {@code isMusic}, so voice waveforms and native playback always work normally.
 */
public class VoiceToMusicHook {

    private static final int OPTION_SAVE_VOICE = 8353911;
    public static boolean isEnable = false;

    private static boolean enabled() {
        return ConfigManager.enableVoiceMessageSaving != null && ConfigManager.enableVoiceMessageSaving.isEnable();
    }

    public static void init() {
        try {
            if (isEnable) return;
            isEnable = true;

            Class<?> chatClass = ClassLoad.getClass(ClassNames.CHAT_ACTIVITY);
            if (chatClass == null) return;

            SaveEditsHistory.hookTolerant(false,
                    chatClass,
                    AutomationResolver.resolve("ChatActivity", "fillMessageMenu", AutomationResolver.ResolverType.Method),
                    AutomationResolver.resolveObject("fillMessageMenu", new Class<?>[]{
                            ClassLoad.getClass(ClassNames.MESSAGE_OBJECT), ArrayList.class, ArrayList.class, ArrayList.class}),
                    new AbstractMethodHook() {
                        @Override
                        @SuppressWarnings("unchecked")
                        protected void afterMethod(MethodHookParam param) {
                            if (!enabled()) return;
                            try {
                                ChatActivity chat = new ChatActivity(param.thisObject);
                                MessageObject mo = chat.getSelectedObject();
                                if (mo == null || !mo.isVoice()) return;
                                SaveEditsHistory.MenuLists lists = SaveEditsHistory.extractMenuLists(param.args);
                                if (lists != null && !lists.options.contains(OPTION_SAVE_VOICE)) {
                                    lists.items.add("Save to Music");
                                    lists.options.add(OPTION_SAVE_VOICE);
                                    Context ctx = SettingsController.currentContext();
                                    if (lists.addIcon && ctx != null) {
                                        lists.icons.add(SettingsIconResolver.getIconSettings(ctx));
                                    }
                                }
                            } catch (Throwable t) {
                                Logger.e(t);
                            }
                        }
                    });

            HMethod.hookMethod(chatClass,
                    AutomationResolver.resolve("ChatActivity", "processSelectedOption", AutomationResolver.ResolverType.Method),
                    AutomationResolver.merge(AutomationResolver.resolveObject("processSelectedOption", new Class<?>[]{int.class}),
                            new AbstractMethodHook() {
                                @Override
                                protected void beforeMethod(MethodHookParam param) {
                                    if (!enabled()) return;
                                    int option = (int) param.args[0];
                                    if (option != OPTION_SAVE_VOICE) return;
                                    param.setResult(null);
                                    ChatActivity chat = new ChatActivity(param.thisObject);
                                    MessageObject mo = chat.getSelectedObject();
                                    Context ctx = SettingsController.currentContext();
                                    if (mo != null && mo.getMessageOwner() != null && ctx != null) {
                                        saveVoiceToMusic(ctx, mo.getMessageOwner().message);
                                    }
                                }
                            }));
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static void saveVoiceToMusic(Context context, Object message) {
        new Thread(() -> {
            try {
                File file = FileLoader.getInstance(UserConfig.getSelectedAccount()).getPathToMessage(message);
                if (file == null || !file.isFile() || file.length() == 0) {
                    AndroidUtilities.runOnUIThread(() ->
                            Toast.makeText(context, "Let the voice message finish downloading first", Toast.LENGTH_SHORT).show());
                    return;
                }
                String name = file.getName();
                if (!name.contains(".")) name += ".ogg";
                String rel = Environment.DIRECTORY_MUSIC + "/Telegram";
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, "audio/ogg");
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
                    cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    ContentResolver cr = context.getContentResolver();
                    Uri uri = cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv);
                    if (uri == null) throw new IllegalStateException("MediaStore insert returned null");
                    try (InputStream in = new FileInputStream(file); OutputStream out = cr.openOutputStream(uri)) {
                        if (out == null) throw new IllegalStateException("no output stream");
                        copy(in, out);
                    }
                    cv.clear();
                    cv.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    cr.update(uri, cv, null, null);
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Telegram");
                    if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("cannot create dir");
                    try (InputStream in = new FileInputStream(file); OutputStream out = new FileOutputStream(new File(dir, name))) {
                        copy(in, out);
                    }
                }
                AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(context, "Saved voice to " + rel, Toast.LENGTH_SHORT).show());
            } catch (Throwable t) {
                Logger.e(t);
                AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(context, "Failed to save voice message", Toast.LENGTH_SHORT).show());
            }
        }, "OpenTeleVIP-SaveVoice").start();
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[32 * 1024];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
    }
}
