package com.my.televip.features.otherFeatures;


import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.widget.Toast;

import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.hooks.HMethod;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.virtuals.ActionBar.SimpleTextView;
import com.my.televip.virtuals.Theme;
import com.my.televip.virtuals.ui.ProfileActivity;

public class EditOnlineTextView {
    public static boolean isEnable = false;

    public static void init(Context context) {
        try {
            if (!isEnable) {
                isEnable = true;
                HMethod.hookMethod(ClassLoad.getClass(ClassNames.PROFILE_ACTIVITY),
                        AutomationResolver.resolve("ProfileActivity", "updateProfileData", AutomationResolver.ResolverType.Method),
                        AutomationResolver.merge(AutomationResolver.resolveObject("updateProfileData", new Class<?>[]{boolean.class}),
                                new AbstractMethodHook() {
                                    @Override
                                    protected void afterMethod(MethodHookParam param) {
                                        final ProfileActivity profileActivity = new ProfileActivity(param.thisObject);

                                        Object[] onlineTextViewArray = profileActivity.getOnlineTextView();

                                        if (onlineTextViewArray != null && onlineTextViewArray.length > 1) {
                                            boolean isSelf = profileActivity.getUserId() != 0
                                                    && profileActivity.getUserId() == profileActivity.getBaseFragment().getUserConfig().getClientUserId();
                                            boolean showMyLastSeen = com.my.televip.Configs.ConfigPreferences.getBoolean("ShowMyLastSeen", false);
                                            if (ConfigManager.hideOnline != null && ConfigManager.hideOnline.isEnable() && !showMyLastSeen) {
                                                SimpleTextView simpleTextView = new SimpleTextView(onlineTextViewArray[1]);

                                                if (simpleTextView.getSimpleTextView() != null && isSelf) {
                                                    simpleTextView.setText(Translator.get(Keys.UserOffline));
                                                }
                                            }

                                            boolean showSelfId = com.my.televip.Configs.ConfigPreferences.getBoolean("ShowUserIdSelf",
                                                    ConfigManager.showUserID != null && ConfigManager.showUserID.isEnable());
                                            boolean showOtherId = com.my.televip.Configs.ConfigPreferences.getBoolean("ShowUserIdOther",
                                                    ConfigManager.showUserID != null && ConfigManager.showUserID.isEnable());
                                            boolean showDateUnderName = com.my.televip.Configs.ConfigPreferences.getBoolean("ShowCreationDateProfile", false);
                                            boolean showId = isSelf ? showSelfId : showOtherId;
                                            String selfEmoji = isSelf ? com.my.televip.features.LocalPeerAppearance.getEmoji() : "";

                                            if (showId || showDateUnderName || !selfEmoji.isEmpty()) {
                                                // The status line: [3] in builds before Telegram 13.1, where it shows
                                                // the status; from 13.1 [3] is an empty overlay on top of [1].
                                                SimpleTextView overlay = onlineTextViewArray.length > 3 && onlineTextViewArray[3] != null
                                                        ? new SimpleTextView(onlineTextViewArray[3]) : null;
                                                CharSequence shown = overlay != null && overlay.getSimpleTextView() != null ? overlay.getText() : null;
                                                boolean statusInOverlay = shown != null && shown.length() > 0
                                                        && !shown.toString().trim().startsWith("ID: ");
                                                final SimpleTextView simpleTextView2 = (statusInOverlay || onlineTextViewArray[1] == null) && overlay != null
                                                        ? overlay : new SimpleTextView(onlineTextViewArray[1]);
                                                if (simpleTextView2.getSimpleTextView() != null) {

                                                    CharSequence oldText = simpleTextView2.getText();
                                                    String id = String.valueOf(getID(profileActivity));
                                                    StringBuilder extra = new StringBuilder();
                                                    if (showId && !"0".equals(id)) {
                                                        extra.append("ID: ").append(id);
                                                    }
                                                    if (showDateUnderName && profileActivity.getUserId() > 1) {
                                                        String created = com.my.televip.utils.IdDateEstimator.getYearAndMethod(profileActivity.getUserId());
                                                        if (created != null && !created.isEmpty()) {
                                                            if (extra.length() > 0) extra.append(" \u00B7 ");
                                                            extra.append(created);
                                                        }
                                                    }
                                                    if (!selfEmoji.isEmpty()) {
                                                        if (extra.length() > 0) extra.append(" \u00B7 ");
                                                        extra.append(selfEmoji);
                                                    }
                                                    if (extra.length() == 0) return;

                                                    String extraStr = extra.toString();
                                                    // Already added: the client does not always set the text again.
                                                    if (oldText != null && oldText.toString().contains(extraStr)) return;

                                                    SpannableStringBuilder sb = new SpannableStringBuilder();
                                                    sb.append("\u200E");
                                                    sb.append("\u200F");
                                                    if (oldText != null && oldText.length() > 0) {
                                                        sb.append(oldText);
                                                        sb.append("\n");
                                                    }

                                                    int start = sb.length();
                                                    sb.append(extraStr);

                                                    sb.setSpan(new RelativeSizeSpan(1.0f), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                                                    sb.setSpan(new ForegroundColorSpan(Theme.getTextColor()), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                                                    simpleTextView2.setMaxLines(2);
                                                    simpleTextView2.setText(sb, true);
                                                    if (showId && !"0".equals(id)) {
                                                        simpleTextView2.getSimpleTextView().setOnClickListener(v -> {
                                                            Context ctx = v.getContext();
                                                            String name = Translator.get(Keys.Copied, id);
                                                            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                                                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("clipboard", id));
                                                            Toast.makeText(ctx, name, Toast.LENGTH_LONG).show();
                                                        });
                                                    }
                                                }
                                            }
                                        }
                                    }
                                })
                );
            }
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static long getID(ProfileActivity profile) {
        if (profile.getUserId() > 1) {
            return profile.getUserId();
        } else {
            return profile.getChatId();
        }
    }

}
