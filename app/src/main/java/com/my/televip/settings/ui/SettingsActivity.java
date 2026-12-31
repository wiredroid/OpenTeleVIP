package com.my.televip.settings.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.my.televip.BuildConfig;
import com.my.televip.Class.ClassLoad;
import com.my.televip.Class.ClassNames;
import com.my.televip.Configs.ConfigManager;
import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.Database.DeletedMessageDatabase;
import com.my.televip.application.AndroidUtilities;
import com.my.televip.backup.ChatExporter;
import com.my.televip.backup.DeletedMessagesBackup;
import com.my.televip.backup.EncryptedBackupCrypto;
import com.my.televip.backup.SafFilePicker;
import com.my.televip.backup.SettingsBackup;
import com.my.televip.features.HijriDate;
import com.my.televip.features.LocalPeerAppearance;
import com.my.televip.messages.MessageStorage;
import com.my.televip.base.AbstractMethodHook;
import com.my.televip.compat.ClientCompatRegistry;
import com.my.televip.diagnostics.HookHealth;
import com.my.televip.features.AdBlock;
import com.my.televip.features.AdListUpdater;
import com.my.televip.features.AlbumFileSizes;
import com.my.televip.features.AlwaysShowToolbarButtons;
import com.my.televip.features.ChatTranslate;
import com.my.televip.features.ClearSavedData;
import com.my.televip.features.DisablePullUpNextChannel;
import com.my.televip.features.HideBottomBarTabs;
import com.my.televip.features.HideLanguageSuggestion;
import com.my.televip.features.LocalPinnedChats;
import com.my.televip.features.MessageDetails;
import com.my.televip.features.PhoneProtection;
import com.my.televip.features.PlayBlockedGroups;
import com.my.televip.features.ShowReadTime;
import com.my.televip.features.TelegramLiquidGlass;
import com.my.televip.hooks.HMethod;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.logging.LogStore;
import com.my.televip.logging.Logger;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.settings.controller.SettingsController;
import com.my.televip.updates.UpdateCheck;
import com.my.televip.utils.Utils;
import com.my.televip.virtuals.ui.Cells.ChatMessageCell;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OpenTeleVIP 4-tab collapsible settings UI (Privacy, Chats, Appearance, Tools) with live
 * cross-tab search, Liquid Glass &amp; Material You themes, 9 colour styles, AMOLED black,
 * and 22 languages. Zero RecyclerView dependency so it renders reliably on every fork.
 */
public class SettingsActivity {

    public static boolean isSettings;

    private static int activeTab = 0; // 0=Privacy, 1=Chats, 2=Appearance, 3=Tools
    private static String searchQuery = "";
    private static final Map<String, Boolean> EXPANDED = new HashMap<>();
    /** Same pref key as AdBlock.PREF_MESSAGE_BLOCKS (message blocks written by the long-press action). */
    private static final String MESSAGE_BLOCKS_PREF = "AdFilterMessageBlocks";

    private final Context context;
    private ThemeEngine.Palette palette;
    private LinearLayout cardsContainer;
    private LinearLayout tabBar;

    private static final class ToggleItem {
        final String title;
        final String englishTitle;
        final String subtitle;
        final String prefKey;
        final boolean defaultValue;
        final boolean restartRequired;
        final Runnable onChanged;

        ToggleItem(String title, String englishTitle, String subtitle, String prefKey,
                   boolean defaultValue, boolean restartRequired, Runnable onChanged) {
            this.title = title;
            this.englishTitle = englishTitle;
            this.subtitle = subtitle;
            this.prefKey = prefKey;
            this.defaultValue = defaultValue;
            this.restartRequired = restartRequired;
            this.onChanged = onChanged;
        }
    }

    private static final class ActionItem {
        final String title;
        final String englishTitle;
        final String subtitle;
        final Runnable onClick;

        ActionItem(String title, String englishTitle, String subtitle, Runnable onClick) {
            this.title = title;
            this.englishTitle = englishTitle;
            this.subtitle = subtitle;
            this.onClick = onClick;
        }
    }

    private static final class CardGroup {
        final int tab;
        final String id;
        final String title;
        final List<ToggleItem> toggles = new ArrayList<>();
        final List<ActionItem> actions = new ArrayList<>();

        CardGroup(int tab, String id, String title) {
            this.tab = tab;
            this.id = id;
            this.title = title;
        }

        CardGroup addToggle(String title, String en, String sub, String key, boolean def, boolean restart, Runnable onChange) {
            toggles.add(new ToggleItem(title, en, sub, key, def, restart, onChange));
            return this;
        }

        CardGroup addAction(String title, String en, String sub, Runnable onClick) {
            actions.add(new ActionItem(title, en, sub, onClick));
            return this;
        }

        int onCount() {
            int c = 0;
            for (ToggleItem t : toggles) if (ConfigPreferences.getBoolean(t.prefKey, t.defaultValue)) c++;
            return c;
        }
    }

    public SettingsActivity(Context context) {
        this.context = context;
        isSettings = true;
    }

    public View createView(SettingsController controller) {
        boolean sysDark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int mode = Math.max(0, Math.min(4, ConfigPreferences.getInt(ThemeEngine.PREF_THEME_MODE)));
        boolean tgDark = sysDark;
        if (mode == ThemeEngine.MODE_TELEGRAM) {
            try {
                tgDark = !com.my.televip.virtuals.Theme.isLight();
            } catch (Throwable ignored) {
                tgDark = sysDark;
            }
        }
        int accent = ConfigPreferences.getInt(ThemeEngine.PREF_ACCENT_COLOR);
        if (ConfigPreferences.getBoolean("UseWallpaperAccent", false) && android.os.Build.VERSION.SDK_INT >= 31) {
            try {
                accent = context.getColor(android.R.color.system_accent1_500);
            } catch (Throwable ignored) {
            }
        }
        int style = Math.max(0, Math.min(ThemeEngine.STYLE_NAMES.length - 1,
                ConfigPreferences.getInt(ThemeEngine.PREF_COLOR_STYLE)));
        palette = ThemeEngine.build(mode, accent, style, mode == ThemeEngine.MODE_TELEGRAM ? tgDark : sysDark);
        controller.applySystemBars(!palette.dark);

        int statusBar = systemDimenPx("status_bar_height");
        int navBar = systemDimenPx("navigation_bar_height");

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(palette.background);
        root.setPadding(0, 0, 0, navBar);
        root.setLayoutDirection(Translator.isRTL() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);

        // Header bar (respects status bar / display cutout inset)
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), statusBar + dp(10), dp(12), dp(10));
        header.setBackgroundColor(TelegramLiquidGlass.isEnabled()
                ? ThemeEngine.withAlpha(palette.card, 0xCC)
                : palette.card);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                top = sys.top;
                bottom = sys.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            header.setPadding(dp(12), top + dp(10), dp(12), dp(10));
            v.setPadding(0, 0, 0, bottom);
            return insets;
        });

        TextView backBtn = makeText("←", 22, palette.textPrimary, true);
        backBtn.setPadding(dp(12), dp(6), dp(14), dp(6));
        backBtn.setContentDescription(zh("Back"));
        LiquidGlassLens.attachSpring(backBtn);
        backBtn.setOnClickListener(v -> controller.hide());
        header.addView(backBtn);

        TextView titleView = makeText(clean(Translator.get(Keys.SettingsName)), 19, palette.textPrimary, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(titleView, tp);

        TextView themeBtn = makeText(palette.dark ? "☀" : "☾", 18, palette.primary, true);
        themeBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        themeBtn.setContentDescription(zh("Toggle theme"));
        LiquidGlassLens.attachSpring(themeBtn);
        themeBtn.setOnClickListener(v -> {
            int next = palette.dark ? ThemeEngine.MODE_LIGHT : ThemeEngine.MODE_DARK;
            ConfigPreferences.putInt(ThemeEngine.PREF_THEME_MODE, next);
            controller.refresh();
        });
        header.addView(themeBtn);
        root.addView(header);

        // Sticky update-pending banner when a newer OpenTeleVIP APK is installed on disk
        String pendingUpdateVer = com.my.televip.updates.ModuleUpdateWatcher.getPendingUpdateVersion(context);
        if (pendingUpdateVer != null) {
            TextView banner = makeText(
                    "OpenTeleVIP v" + pendingUpdateVer + " installed (running v" + BuildConfig.VERSION_NAME
                            + ") · Tap to restart & load update",
                    13f, palette.onPrimary, true);
            banner.setGravity(Gravity.CENTER);
            banner.setPadding(dp(14), dp(10), dp(14), dp(10));
            banner.setBackground(roundBox(palette.primary, Color.TRANSPARENT, dp(12)));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.setMargins(dp(12), dp(8), dp(12), 0);
            banner.setOnClickListener(v -> com.my.televip.updates.ModuleUpdateWatcher.restartClient(context, true));
            root.addView(banner, bp);
        }

        // Live cross-tab search bar
        EditText search = new EditText(context);
        search.setHint(Translator.get(Keys.SearchHint));
        search.setHintTextColor(palette.textSecondary);
        search.setTextColor(palette.textPrimary);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setSingleLine(true);
        search.setPadding(dp(14), dp(9), dp(14), dp(9));
        search.setText(searchQuery);
        if (!searchQuery.isEmpty()) search.setSelection(searchQuery.length());
        search.setBackground(roundBox(palette.card, palette.cardStroke, dp(14)));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(dp(12), dp(8), dp(12), dp(6));
        root.addView(search, sp);

        // Scrollable cards area
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        cardsContainer = new LinearLayout(context);
        cardsContainer.setOrientation(LinearLayout.VERTICAL);
        cardsContainer.setPadding(dp(12), dp(4), dp(12), dp(18));
        scroll.addView(cardsContainer);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Floating 4-tab bottom bar
        tabBar = new LinearLayout(context);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setGravity(Gravity.CENTER);
        int tabSize = ConfigPreferences.getInt(TelegramLiquidGlass.PREF_TAB_BAR_SIZE, 1);
        int tabPad = dp(tabSize == 0 ? 4 : tabSize == 2 ? 12 : 8);
        tabBar.setPadding(dp(8), tabPad, dp(8), tabPad);
        tabBar.setBackground(roundBox(
                TelegramLiquidGlass.isEnabled() ? ThemeEngine.withAlpha(palette.card, 0xD8) : palette.card,
                palette.cardStroke, dp(24)));
        LinearLayout.LayoutParams tbp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tbp.setMargins(dp(12), dp(6), dp(12), dp(10));
        root.addView(tabBar, tbp);

        renderTabs(controller);
        renderCards(controller);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim();
                renderCards(controller);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        return root;
    }

    private void renderTabs(SettingsController controller) {
        tabBar.removeAllViews();
        String[] labels = {
                Translator.get(Keys.TabPrivacy),
                Translator.get(Keys.TabChats),
                Translator.get(Keys.TabAppearance),
                Translator.get(Keys.TabTools)
        };
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean selected = (idx == activeTab);
            TextView tv = makeText(labels[i], 13, selected ? palette.onPrimary : palette.textSecondary, selected);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setMaxLines(1);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tv.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, TypedValue.COMPLEX_UNIT_SP);
            tv.setPadding(dp(4), dp(8), dp(4), dp(8));
            tv.setSelected(selected);
            tv.setContentDescription(zh(labels[i] + (selected ? ", selected" : "")));
            if (selected) {
                tv.setBackground(roundBox(palette.primary, Color.TRANSPARENT, dp(18)));
            }
            LiquidGlassLens.attachSpring(tv);
            tv.setOnClickListener(v -> {
                activeTab = idx;
                renderTabs(controller);
                renderCards(controller);
            });
            tabBar.addView(tv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private void renderCards(SettingsController controller) {
        cardsContainer.removeAllViews();
        List<CardGroup> groups = buildGroups(controller);
        String q = searchQuery.toLowerCase(Locale.ROOT);
        boolean filtering = !q.isEmpty();

        for (CardGroup g : groups) {
            if (!filtering && g.tab != activeTab) continue;

            List<ToggleItem> visibleToggles = new ArrayList<>();
            List<ActionItem> visibleActions = new ArrayList<>();
            if (filtering) {
                for (ToggleItem t : g.toggles) {
                    if (matches(q, zh(t.title), t.title, t.englishTitle, zh(t.subtitle), t.subtitle)) visibleToggles.add(t);
                }
                for (ActionItem a : g.actions) {
                    if (matches(q, zh(a.title), a.title, a.englishTitle, zh(a.subtitle), a.subtitle)) visibleActions.add(a);
                }
                if (visibleToggles.isEmpty() && visibleActions.isEmpty()) continue;
            } else {
                visibleToggles.addAll(g.toggles);
                visibleActions.addAll(g.actions);
            }

            boolean expanded = filtering || EXPANDED.getOrDefault(g.id, true);
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(roundBox(
                    TelegramLiquidGlass.isEnabled() ? ThemeEngine.withAlpha(palette.card, 0xD4) : palette.card,
                    palette.cardStroke, dp(18)));
            card.setPadding(dp(14), dp(12), dp(14), dp(10));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.bottomMargin = dp(10);

            // Collapsible card header
            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = makeText(clean(g.title), 15, palette.primary, true);
            header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView badge = null;
            if (!g.toggles.isEmpty()) {
                badge = makeText(g.onCount() + "/" + g.toggles.size(), 12, palette.textSecondary, false);
                badge.setPadding(dp(8), dp(2), dp(8), dp(2));
                badge.setBackground(roundBox(palette.divider, Color.TRANSPARENT, dp(10)));
                header.addView(badge);
            }
            TextView arrow = makeText(expanded ? "▾" : "▸", 15, palette.textSecondary, false);
            arrow.setPadding(dp(8), 0, 0, 0);
            header.addView(arrow);
            header.setOnClickListener(v -> {
                EXPANDED.put(g.id, !expanded);
                renderCards(controller);
            });
            card.addView(header);

            if (expanded) {
                final TextView badgeRef = badge;
                final Runnable updateBadge = () -> {
                    if (badgeRef != null) badgeRef.setText(g.onCount() + "/" + g.toggles.size());
                };
                for (ToggleItem t : visibleToggles) {
                    card.addView(divider());
                    card.addView(buildToggleRow(controller, t, updateBadge));
                }
                for (ActionItem a : visibleActions) {
                    card.addView(divider());
                    card.addView(buildActionRow(a));
                }
            }
            cardsContainer.addView(card, cp);
        }

        if (cardsContainer.getChildCount() == 0) {
            TextView empty = makeText("No matching settings", 14, palette.textSecondary, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(32), dp(16), dp(32));
            cardsContainer.addView(empty);
        }

        if (!filtering && activeTab == 3) {
            cardsContainer.addView(buildSupportedClientsCard());
        }

        TextView footer = makeText("OpenTeleVIP v" + BuildConfig.VERSION_NAME + " · GPL-3.0 Open Source", 12, palette.textSecondary, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(10), 0, dp(6));
        cardsContainer.addView(footer);
    }

    private View buildToggleRow(SettingsController controller, ToggleItem item, Runnable onBadgeUpdate) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(makeText(clean(item.title), 14.5f, palette.textPrimary, false));
        String sub = zh(item.subtitle);
        if (item.restartRequired) sub = (sub == null || sub.isEmpty() ? "" : sub + " · ") + Translator.get(Keys.RestartRequired);
        if (sub != null && !sub.isEmpty()) {
            TextView st = makeText(clean(sub), 12f, palette.textSecondary, false);
            st.setPadding(0, dp(2), 0, 0);
            textCol.addView(st);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(context);
        sw.setChecked(ConfigPreferences.getBoolean(item.prefKey, item.defaultValue));
        applySwitchTint(sw, palette.primary, palette.dark);
        sw.setOnCheckedChangeListener((btn, checked) -> {
            ConfigManager.syncToggle(item.prefKey, checked);
            if (onBadgeUpdate != null) onBadgeUpdate.run();
            if (item.onChanged != null) item.onChanged.run();
            if (item.restartRequired && ConfigManager.needsRestartFor(item.prefKey, checked)) {
                promptRestart();
            }
        });
        row.setOnClickListener(v -> sw.toggle());
        row.addView(sw);
        return row;
    }

    public static void applySwitchTint(Switch sw, int accentColor, boolean dark) {
        if (sw == null) return;
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        int offThumb = dark ? 0xFF94A3B8 : 0xFF64748B;
        int onTrack = ThemeEngine.withAlpha(accentColor, 0x77);
        int offTrack = dark ? 0x38FFFFFF : 0x2E0F172A;
        sw.setThumbTintList(new android.content.res.ColorStateList(states, new int[]{accentColor, offThumb}));
        sw.setTrackTintList(new android.content.res.ColorStateList(states, new int[]{onTrack, offTrack}));
    }

    private View buildActionRow(ActionItem item) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        row.addView(makeText(clean(item.title), 14.5f, palette.primary, true));
        if (item.subtitle != null && !item.subtitle.isEmpty()) {
            TextView st = makeText(clean(item.subtitle), 12f, palette.textSecondary, false);
            st.setPadding(0, dp(2), 0, 0);
            row.addView(st);
        }
        row.setOnClickListener(v -> {
            if (item.onClick != null) item.onClick.run();
        });
        return row;
    }

    private View buildSupportedClientsCard() {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundBox(palette.card, palette.cardStroke, dp(18)));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.bottomMargin = dp(10);
        card.setLayoutParams(cp);

        List<ClientCompatRegistry.ClientEntry> clients = ClientCompatRegistry.getAllClients();
        String checked = ClientCompatRegistry.getCheckedDate();
        String headerText = "Supported Clients (" + clients.size()
                + (checked != null && !checked.isEmpty() ? " · " + checked : "") + ")";
        card.addView(makeText(headerText, 15, palette.primary, true));
        for (ClientCompatRegistry.ClientEntry entry : clients) {
            card.addView(divider());
            LinearLayout r = new LinearLayout(context);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(7), 0, dp(7));
            r.addView(makeText(entry.displayName, 13.5f, palette.textPrimary, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(makeText(entry.latestVersion(), 12.5f, palette.primary, false));
            r.setOnClickListener(v -> {
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(entry.url));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                } catch (Throwable ignored) {
                }
            });
            card.addView(r);
        }
        return card;
    }

    private List<CardGroup> buildGroups(SettingsController controller) {
        List<CardGroup> list = new ArrayList<>();

        // TAB 0: PRIVACY
        CardGroup ghost = new CardGroup(0, "ghost", Translator.get(Keys.GhostModeSettings))
                .addToggle(Translator.get(Keys.HideSeenPrivateChat), "Hide seen private chats", "Block read receipts in private & secret chats", Keys.HideSeenPrivateChat, false, false, null)
                .addToggle(Translator.get(Keys.HideSeenChannel), "Hide seen channels groups", "Block read receipts in channels & groups", Keys.HideSeenChannel, false, false, null)
                .addToggle(Translator.get(Keys.MarkReadAfterSend), "Mark read after send", "Send read receipt when you reply or react", Keys.MarkReadAfterSend, false, false, null)
                .addToggle(Translator.get(Keys.HideTyping), "Hide typing", "Others won't see typing indicator", Keys.HideTyping, false, false, null)
                .addToggle(Translator.get(Keys.HideStoryView), "Hide story views", "Watch stories anonymously", Keys.HideStoryView, false, false, null)
                .addToggle(Translator.get(Keys.HideOnline), "Hide online", "Appear online much less often", Keys.HideOnline, false, true, null)
                .addToggle(Translator.get(Keys.ShowMyLastSeen), "Show my last seen", "Keep real last seen label on your profile", "ShowMyLastSeen", false, false, null);
        list.add(ghost);

        CardGroup phone = new CardGroup(0, "phone", "Phone Number Protection")
                .addToggle(Translator.get(Keys.HidePhone), "Hide phone number", "Mask your phone number across the app", Keys.HidePhone, false, true, null)
                .addToggle(Translator.get(Keys.AskBeforeNumberShare), "Ask before sharing number", "Confirm before sending or sharing your phone number", PhoneProtection.PREF_ASK_NUMBER, false, false, null)
                .addToggle(Translator.get(Keys.WarnBeforeApkInstall), "Warn before installing APKs", "Show package info before installing chat APKs", PhoneProtection.PREF_WARN_APK, false, false, null)
                .addToggle("Check Exposure on Startup", "Privacy check on start", "Alerts if phone visibility or find-by-number is Everyone", PhoneProtection.PREF_PRIVACY_CHECK_ON_START, false, false, null)
                .addAction(Translator.get(Keys.PrivacyCheck), "Privacy check", "Inspect phone visibility, find-by-number & call P2P", () -> PhoneProtection.showPrivacyCheckDialog(context))
                .addAction("About Hide Online", "Offline visibility info", "Tap to read how Hide Online works", () -> dialogBuilder()
                        .setTitle(Translator.get(Keys.HideOnline))
                        .setMessage(Translator.get(Keys.OfflineVisibilityInfo))
                        .setPositiveButton(Translator.get(Keys.Done), null).show());
        list.add(phone);

        String lastAdTime = AdListUpdater.lastUpdatedMs() > 0
                ? " · " + Translator.formatRelativeTime(AdListUpdater.lastUpdatedMs()) : "";
        CardGroup ads = new CardGroup(0, "ads", "Ads & Scam Blocking")
                .addToggle(Translator.get(Keys.BlockAds), "Block ads", "Master switch for sponsored posts, search ads & promo channel", Keys.BlockAds, true, false, AdBlock::reloadRules)
                .addToggle("Built-in 11-Language Ad List", "Builtin ad list", "Blocks spam & phishing across 11 languages (" + AdBlock.engine().ruleCount() + " active rules)", AdBlock.PREF_USE_BUILTIN, true, false, AdBlock::reloadRules)
                .addToggle("Enable Remote Ad List", "Remote ad list", "Optional user-configured remote rule list URL", AdBlock.PREF_USE_REMOTE, false, false, AdBlock::reloadRules)
                .addAction("Edit Custom Ad Rules", "Custom keywords links", "Keywords, @handles, t.me/ links or =exact message text (also long-press a message)", () -> showCustomRulesDialog())
                .addAction("Blocked From Messages", "Long-press blocked messages", messageBlockRuleCount() + " rules · tap to unblock & restore", () -> showMessageBlockRulesDialog(controller))
                .addAction("Set Remote Ad List URL", "Remote ad list url", "Cached: " + AdListUpdater.cachedCount() + " rules" + lastAdTime, () -> showRemoteUrlDialog())
                .addAction("Refresh Live Ad List Now", "Refresh live ad list", "Fetch latest rules using Telegram proxy if enabled", () -> {
                    String remoteUrl = ConfigPreferences.getString(AdListUpdater.PREF_REMOTE_URL);
                    if (remoteUrl == null || remoteUrl.trim().isEmpty()) {
                        toast("Set the remote rule list URL first", Toast.LENGTH_SHORT);
                        return;
                    }
                    AdListUpdater.refreshAsync(true, () -> AndroidUtilities.runOnUIThread(() -> {
                        toast("Live list: " + AdListUpdater.cachedCount() + " rules", Toast.LENGTH_SHORT);
                        renderCards(controller);
                    }));
                });
        list.add(ads);

        // TAB 1: CHATS
        CardGroup deleted = new CardGroup(1, "deleted", "Deleted Messages & Backups")
                .addToggle(Translator.get(Keys.ShowDeletedMessages), "Show deleted messages", "Keep deleted messages in chats & persistent archive", Keys.ShowDeletedMessages, false, false, AdBlock::refreshOpenChats)
                .addAction("Storage Limit", "Deleted messages storage limit", currentLimitLabel(), () -> showStorageLimitPicker(controller))
                .addAction(Translator.get(Keys.ExportDeletedMessages), "Export deleted messages", "Save kept deleted messages to JSON", () -> exportDeleted(false))
                .addAction(Translator.get(Keys.ImportDeletedMessages), "Import deleted messages", "Restore from JSON or encrypted .otvbak (Merge or Overwrite)", () -> importDeleted())
                .addAction(Translator.get(Keys.ExportEncryptedBackup), "Export encrypted backup", "AES-256-GCM passphrase-protected .otvbak via SAF", () -> exportDeleted(true))
                .addAction(Translator.get(Keys.ExportAllChats), "Export all chats zip", "Export local chats of all accounts to HTML + JSON ZIP", this::exportAllChats)
                .addAction(Translator.get(Keys.ExportSettings), "Export settings", "Save all OpenTeleVIP preferences to JSON", this::exportSettings)
                .addAction(Translator.get(Keys.ImportSettings), "Import settings", "Restore preferences from JSON", () -> importSettings(controller))
                .addAction(Translator.get(Keys.ClearSavedData), "Clear saved data", "Delete edit history, deleted archive, local read positions & flagged rows", () ->
                        dialogBuilder()
                                .setTitle(Translator.get(Keys.ClearSavedData))
                                .setMessage("Delete all saved deleted messages, edit history, and local read positions? This cannot be undone.")
                                .setPositiveButton("Clear", (d, w) -> {
                                    ClearSavedData.run();
                                    toast(Translator.get(Keys.SavedDataCleared), Toast.LENGTH_SHORT);
                                })
                                .setNegativeButton(Translator.get(Keys.Cancel), null)
                                .show());
        list.add(deleted);

        CardGroup messages = new CardGroup(1, "messages", Translator.get(Keys.MessagesSettings));
        if (ConfigManager.showMessageId != null) {
            messages.addToggle(Translator.get(Keys.ShowMessageID), "Show message ID", "Display message ID on bubbles", Keys.ShowMessageID, false, false, AdBlock::refreshOpenChats);
        }
        messages.addToggle(Translator.get(Keys.ShowSeconds), "Show seconds", "Append :ss to message timestamps", ChatMessageCell.PREF_SHOW_SECONDS, false, false, AdBlock::refreshOpenChats)
                .addToggle(Translator.get(Keys.ShowReadTime), "Show read time", "Exact read time in private chats (within 7 days)", ShowReadTime.PREF_KEY, false, false, AdBlock::refreshOpenChats)
                .addToggle(Translator.get(Keys.MessageDetails), "Message details", "Show detailed metadata option in message menu", MessageDetails.PREF_KEY, false, false, null)
                .addToggle(Translator.get(Keys.SaveEditsHistory), "Save edits history", "Keep previous versions of edited messages", Keys.SaveEditsHistory, false, false, null)
                .addToggle(Translator.get(Keys.OpenPlayBlockedGroups), "Open Play-blocked groups", "Bypass Google Play-only restriction notices", PlayBlockedGroups.PREF_KEY, false, true, null)
                .addToggle(Translator.get(Keys.HideLanguageSuggestion), "Hide language suggestion alert", "Hide 'Choose your language' prompt on account switch", HideLanguageSuggestion.PREF_KEY, true, false, HideLanguageSuggestion::apply);
        list.add(messages);

        CardGroup media = new CardGroup(1, "media", "Media & Stories")
                .addToggle(Translator.get(Keys.PreventMedia), "Prevent deletion secret media", "Keep view-once media after opening", Keys.PreventMedia, false, false, null);
        if (ConfigManager.secretMediaSave != null) {
            media.addToggle(Translator.get(Keys.SecretMediaSave), "Enable secret media save", "Save self-destructing photos & videos", Keys.SecretMediaSave, false, false, null);
        }
        media.addToggle(Translator.get(Keys.RemovesContentSaving), "Removes content saving", "Copy, save & screenshot in restricted chats", Keys.RemovesContentSaving, false, false, null)
                .addToggle(Translator.get(Keys.ForwardCopyAttribution), "Say where copy came from", "Append source chat when copying restricted messages", "ForwardCopyAttribution", true, false, null)
                .addToggle(Translator.get(Keys.EnableSavingStories), "Enable saving stories", "Allow saving & screenshots of protected stories", Keys.EnableSavingStories, false, false, null)
                .addToggle(Translator.get(Keys.DisableStories), "Disable stories", "Hide stories bar (also disables posting stories)", Keys.DisableStories, false, true, null)
                .addToggle(Translator.get(Keys.EnableVoiceMessageSaving), "Enable voice message saving", "Adds 'Save to Music' without breaking waveforms", Keys.EnableVoiceMessageSaving, false, false, null)
                .addToggle(Translator.get(Keys.AlbumFileSizes), "File sizes in albums", "Show real sizes on album photos & videos", AlbumFileSizes.PREF_KEY, false, false, AdBlock::refreshOpenChats)
                .addToggle(Translator.get(Keys.DownloadSpeed) + " (Beta)", "Download speed boost", "Parallel chunk boost (auto-backs off on rate limit)", Keys.DownloadSpeed, false, false, null);
        list.add(media);

        // TAB 2: APPEARANCE
        CardGroup glass = new CardGroup(2, "glass", Translator.get(Keys.LiquidGlass))
                .addToggle(Translator.get(Keys.LiquidGlass), "Liquid glass", "Translucent glass look in Telegram & settings", TelegramLiquidGlass.PREF_LIQUID_GLASS, TelegramLiquidGlass.defaultEnabled(), true, () -> controller.refresh())
                .addToggle(Translator.get(Keys.GlassMessageBubbles), "Glass message bubbles", "Translucent bubbles over chat wallpaper", TelegramLiquidGlass.PREF_GLASS_BUBBLES, false, false, null)
                .addToggle(Translator.get(Keys.SharpWallpaperGlass), "Sharp wallpaper in glass", "Clear wallpaper refraction instead of flat blur", TelegramLiquidGlass.PREF_SHARP_WALLPAPER, false, false, null)
                .addToggle(Translator.get(Keys.ForceGlassOnLowEnd), "Use glass on low end", "Enable glass on phones rated low performance", TelegramLiquidGlass.PREF_FORCE_LOW_END, false, true, null)
                .addToggle("Preload Profile Tab", "Preload profile tab", "Warm up Profile tab while idle", TelegramLiquidGlass.PREF_PRELOAD_PROFILE, false, false, null)
                .addToggle("Springy Glass Buttons", "Springy glass buttons", "Tactile spring animation on header buttons", TelegramLiquidGlass.PREF_SPRINGY_BUTTONS, true, false, null);
        list.add(glass);

        CardGroup look = new CardGroup(2, "look", "Settings Look")
                .addToggle(Translator.get(Keys.HideMenuEmojis), "Hide emojis in menus", "Plain text menus without decorative emojis", ThemeEngine.PREF_HIDE_EMOJIS, true, false, () -> controller.refresh())
                .addAction("Glass Look (Clear → Frosted)", "Glass look slider", "Current: " + TelegramLiquidGlass.glassLook() + "%", () -> showGlassLookDialog(controller))
                .addAction("Tab Bar Size", "Tab bar size compact standard large", tabBarSizeLabel(), () -> showTabBarSizePicker(controller))
                .addAction("Theme Mode", "Theme mode amoled dark light", "Current: " + themeModeLabel(), () -> showThemePicker(controller))
                .addAction("Accent Colour", "Accent color swatch hex", "Current: " + accentColorLabel(), () -> showAccentPicker(controller))
                .addAction("Colour Style", "Color style tonal vibrant monochrome", ThemeEngine.STYLE_NAMES[Math.max(0, Math.min(ThemeEngine.STYLE_NAMES.length - 1, ConfigPreferences.getInt(ThemeEngine.PREF_COLOR_STYLE)))], () -> showStylePicker(controller));
        list.add(look);

        CardGroup iface = new CardGroup(2, "iface", "Interface & Profiles")
                .addToggle(Translator.get(Keys.HidePinnedMessages), "Hide pinned messages", "Hide pinned bar at top of chats", Keys.HidePinnedMessages, false, false, null)
                .addToggle(Translator.get(Keys.DisableChannelSwipeBack), "Disable channel swipe back", "Disable swipe-back inside channels", Keys.DisableChannelSwipeBack, false, false, null)
                .addToggle(Translator.get(Keys.DisableProfileSwipeBack), "Disable profile swipe back", "Disable swipe-back on profiles", Keys.DisableProfileSwipeBack, false, false, null)
                .addToggle(Translator.get(Keys.DisablePullUpNextChannel), "Disable pull up next channel", "Stop jumping to next channel at bottom", DisablePullUpNextChannel.PREF_KEY, false, false, null)
                .addToggle(Translator.get(Keys.AlwaysShowDownloads), "Always show downloads", "Keep Downloads shortcut visible", AlwaysShowToolbarButtons.PREF_ALWAYS_DOWNLOADS, false, true, null)
                .addToggle(Translator.get(Keys.AlwaysShowProxy), "Always show proxy button", "Keep Proxy shortcut visible", AlwaysShowToolbarButtons.PREF_ALWAYS_PROXY, false, true, null);
        if (ConfigManager.disableNumberRounding != null) {
            iface.addToggle(Translator.get(Keys.DisableNumberRounding), "Disable number rounding", "5.3K -> 5300", Keys.DisableNumberRounding, false, false, null);
        }
        if (ConfigManager.showUserID != null) {
            boolean legacyIdDefault = ConfigManager.showUserID.isEnable();
            iface.addToggle("Show User ID (My Profile)", "Show user id self", "Display ID under your name", "ShowUserIdSelf", legacyIdDefault, false, null)
                    .addToggle("Show User ID (Other Profiles)", "Show user id other", "Display ID on others' profiles", "ShowUserIdOther", legacyIdDefault, false, null)
                    .addToggle("Creation Date (Profile Menu)", "Account creation date menu", "Show approximate creation date in profile menu", "ShowCreationDateMenu", true, false, null)
                    .addToggle("Creation Date (Under Name)", "Account creation date profile", "Show creation year under profile name", "ShowCreationDateProfile", false, false, null);
        }
        if (ConfigManager.customCalendar != null) {
            iface.addAction(Translator.get(Keys.Calendar), "Calendar hijri persian gregorian", "Gregorian / Hijri / Persian", () -> showCalendarPicker(controller));
        }
        iface.addAction("My Colours & Emoji", "My colours emoji local appearance", "Local accent color ID & profile emoji", () -> showLocalAppearanceDialog())
                .addAction(Translator.get(Keys.HideBottomTabs), "Hide bottom bar tabs", "Hide selected tabs (keeps at least one)", this::showHideTabsDialog);
        list.add(iface);

        // TAB 3: TOOLS
        CardGroup premium = new CardGroup(3, "premium", "Local Telegram Premium")
                .addToggle(Translator.get(Keys.TelegramPremium), "Enable local premium", "Device-local Premium UI & limits", Keys.TelegramPremium, false, false, null)
                .addToggle("More Than 5 Pinned Chats", "Unlimited pinned chats", "Keep extra pins locally per account", LocalPinnedChats.PREF_ENABLED, false, false, null);
        if (ChatTranslate.isSupported()) {
            premium.addToggle("Translate Bar in Chats", "Translate bar", "Show chat translation bar (OFF leaves client default)", ChatTranslate.PREF_TRANSLATE_BAR, false, false, null)
                    .addToggle("Translate in Message Menu", "Translate menu", "Show Translate in message context menu", ChatTranslate.PREF_TRANSLATE_MENU, false, false, null)
                    .addToggle("Auto-Translate Chats", "Auto translate", "Automatically translate foreign chats", ChatTranslate.PREF_AUTO_TRANSLATE, false, false, null)
                    .addAction("Auto-Translate Language", "Auto translate target language", autoTranslateLangLabel(), () -> showAutoTranslateLangPicker(controller));
        }
        list.add(premium);

        String lastUpdateCheck = UpdateCheck.lastCheckedMs() > 0
                ? " · " + Translator.formatRelativeTime(UpdateCheck.lastCheckedMs()) : "";
        CardGroup tools = new CardGroup(3, "tools", "Extras, Updates & Support");
        if (ConfigManager.fixTLError != null) {
            tools.addToggle(Translator.get(Keys.FixTLError), "Hide TL error", "Suppress client TL error pop-ups", Keys.FixTLError, false, false, null);
        }
        if (ConfigManager.hideUpdateApp != null) {
            tools.addToggle("Suspend Client Updates", "Hide update app", "Suppress update prompts until compat.json clears", Keys.HideUpdateApp, false, true, null);
        }
        tools.addAction(Translator.get(Keys.Language), "Language picker", "22 languages (Asia, Europe, Americas)", () -> showLanguagePicker(controller))
                .addAction("Update Check Frequency", "Update frequency", updateFreqLabel() + lastUpdateCheck, () -> showUpdateFreqPicker(controller))
                .addAction(Translator.get(Keys.CheckForUpdatesNow), "Check for updates", "Installed: v" + BuildConfig.VERSION_NAME, () -> UpdateCheck.checkNow(controller))
                .addAction(Translator.get(Keys.SendLogs), "Send logs", HookHealth.report().split("\n")[0], () -> LogStore.shareLogs(context))
                .addAction("About OpenTeleVIP", "About credits gpl license", "GPL-3.0 open-source · zero telemetry · zero paywalls", this::showAboutDialog)
                .addAction(Translator.get(Keys.RestartApp), "Restart app", "Applies changes marked Restart required", this::restartApp);
        list.add(tools);

        return list;
    }

    private LocalizedDialogBuilder dialogBuilder() {
        int theme = palette != null && palette.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
        return new LocalizedDialogBuilder(new AlertDialog.Builder(context, theme));
    }

    private void toast(CharSequence message, int duration) {
        android.widget.Toast.makeText(context, zh(message == null ? null : message.toString()), duration).show();
    }

    /** Inline English labels in this settings UI are translated when the active language is Chinese. */
    private static boolean isChineseUi() {
        String lang = Translator.getLanguage();
        return lang != null && lang.toLowerCase(Locale.ROOT).startsWith("zh");
    }

    private static String[] zhAll(CharSequence[] items) {
        if (items == null) return null;
        String[] out = new String[items.length];
        for (int i = 0; i < items.length; i++) out[i] = zh(items[i] == null ? null : items[i].toString());
        return out;
    }

    private static final Map<String, String> ZH = new HashMap<>();
    static {
        // Group titles
        ZH.put("Phone Number Protection", "手机号保护");
        ZH.put("Ads & Scam Blocking", "广告与诈骗拦截");
        ZH.put("Deleted Messages & Backups", "已删除消息与备份");
        ZH.put("Media & Stories", "媒体与动态");
        ZH.put("Settings Look", "设置外观");
        ZH.put("Interface & Profiles", "界面与个人资料");
        ZH.put("Local Telegram Premium", "本地 Telegram Premium");
        ZH.put("Extras, Updates & Support", "扩展、更新与支持");

        // Ghost mode
        ZH.put("Hide seen private chats", "隐藏私聊已读回执");
        ZH.put("Block read receipts in private & secret chats", "在私聊和秘密聊天中不发送已读回执");
        ZH.put("Hide seen channels groups", "隐藏频道和群组已读回执");
        ZH.put("Block read receipts in channels & groups", "在频道和群组中不发送已读回执");
        ZH.put("Mark read after send", "回复后仍标记已读");
        ZH.put("Send read receipt when you reply or react", "回复或点按表情回应时发送已读回执");
        ZH.put("Hide typing", "隐藏“正在输入”");
        ZH.put("Others won't see typing indicator", "他人不会看到你的“正在输入”状态");
        ZH.put("Hide story views", "隐藏动态浏览记录");
        ZH.put("Watch stories anonymously", "匿名浏览动态");
        ZH.put("Hide online", "隐藏“在线”状态");
        ZH.put("Appear online much less often", "大幅减少显示在线的时间");
        ZH.put("Show my last seen", "显示我的最后上线时间");
        ZH.put("Keep real last seen label on your profile", "在个人资料中显示真实最后上线时间");
        ZH.put("私人聊天", "隐藏私聊已读回执");
        ZH.put("频道和群组", "隐藏频道和群组已读回执");

        // Phone protection
        ZH.put("Hide phone number", "隐藏手机号");
        ZH.put("Mask your phone number across the app", "在应用内隐藏你的手机号");
        ZH.put("Ask before sharing number", "分享手机号前询问");
        ZH.put("Confirm before sending or sharing your phone number", "发送或分享手机号前先确认");
        ZH.put("Warn before installing APKs", "安装聊天中的 APK 前警告");
        ZH.put("Show package info before installing chat APKs", "安装聊天中 APK 前显示安装包信息");
        ZH.put("Check Exposure on Startup", "启动时检查隐私暴露");
        ZH.put("Privacy check on start", "启动时隐私检查");
        ZH.put("Alerts if phone visibility or find-by-number is Everyone", "手机号可见性或“通过号码找到我”为所有人时提醒");
        ZH.put("Privacy check", "隐私检查");
        ZH.put("Inspect phone visibility, find-by-number & call P2P", "检查手机号可见性、通过号码找到我及通话 P2P 设置");
        ZH.put("About Hide Online", "关于隐藏在线");
        ZH.put("Offline visibility info", "离线可见性说明");
        ZH.put("Tap to read how Hide Online works", "点按查看“隐藏在线”的工作原理");

        // Ads
        ZH.put("Block ads", "屏蔽广告");
        ZH.put("Master switch for sponsored posts, search ads & promo channel", "屏蔽赞助消息、搜索广告及推广频道的总开关");
        ZH.put("Built-in 11-Language Ad List", "内置 11 语言广告规则");
        ZH.put("Builtin ad list", "内置广告列表");
        ZH.put("Enable Remote Ad List", "启用远程广告规则");
        ZH.put("Remote ad list", "远程广告列表");
        ZH.put("Optional user-configured remote rule list URL", "可选：自定义远程规则列表地址");
        ZH.put("Edit Custom Ad Rules", "编辑自定义屏蔽规则");
        ZH.put("Custom keywords links", "自定义关键词/链接");
        ZH.put("Keywords, @handles, t.me/ links or =exact message text (also long-press a message)", "关键词、@用户名、t.me/ 链接或 =精确消息文本（也可长按消息屏蔽）");
        ZH.put("Blocked From Messages", "通过消息屏蔽的记录");
        ZH.put("Long-press blocked messages", "长按屏蔽的消息");
        ZH.put("Set Remote Ad List URL", "设置远程规则地址");
        ZH.put("Remote ad list url", "远程规则地址");
        ZH.put("Refresh Live Ad List Now", "立即刷新在线规则");
        ZH.put("Refresh live ad list", "刷新在线广告列表");
        ZH.put("Fetch latest rules using Telegram proxy if enabled", "启用代理时通过 Telegram 代理获取最新规则");
        ZH.put("Remote Ad List URL", "远程广告规则地址");
        ZH.put("Save & Refresh", "保存并刷新");
        ZH.put("Remote ad list cleared", "远程规则已清空");
        ZH.put("Remote ad list URL must start with https://", "远程规则地址必须以 https:// 开头");
        ZH.put("Set the remote rule list URL first", "请先设置远程规则地址");
        ZH.put("Custom Ad & Scam Rules", "自定义广告与诈骗规则");
        ZH.put("One rule per line: keyword, @handle, t.me/link or =exact text (# comments)", "每行一条规则：关键词、@用户名、t.me/ 链接或 =精确文本（# 为注释）");
        ZH.put("No messages blocked by long-press", "没有通过长按屏蔽的消息");
        ZH.put("Rule removed — blocked messages restored", "已删除规则 — 被屏蔽消息已恢复");

        // Deleted messages & backups
        ZH.put("Show deleted messages", "显示已删除的消息");
        ZH.put("Keep deleted messages in chats & persistent archive", "在聊天中保留已删除消息并持久归档");
        ZH.put("Storage Limit", "存储上限");
        ZH.put("Deleted messages storage limit", "已删除消息存储上限");
        ZH.put("Deleted Messages Storage Limit", "已删除消息存储上限");
        ZH.put("Export deleted messages", "导出已删除消息");
        ZH.put("Save kept deleted messages to JSON", "将保留的已删除消息导出为 JSON");
        ZH.put("Import deleted messages", "导入已删除消息");
        ZH.put("Restore from JSON or encrypted .otvbak (Merge or Overwrite)", "从 JSON 或加密 .otvbak 恢复（可合并或覆盖）");
        ZH.put("Export encrypted backup", "导出加密备份");
        ZH.put("AES-256-GCM passphrase-protected .otvbak via SAF", "通过 SAF 导出 AES-256-GCM 密码保护的 .otvbak");
        ZH.put("Export all chats zip", "导出全部聊天 ZIP");
        ZH.put("Export local chats of all accounts to HTML + JSON ZIP", "将所有账号的本地聊天导出为 HTML + JSON ZIP");
        ZH.put("Export settings", "导出设置");
        ZH.put("Save all OpenTeleVIP preferences to JSON", "将所有 OpenTeleVIP 偏好设置保存为 JSON");
        ZH.put("Import settings", "导入设置");
        ZH.put("Restore preferences from JSON", "从 JSON 恢复偏好设置");
        ZH.put("Clear saved data", "清除已保存的数据");
        ZH.put("Delete edit history, deleted archive, local read positions & flagged rows", "删除编辑历史、已删除消息归档、本地已读位置及标记记录");
        ZH.put("Delete all saved deleted messages, edit history, and local read positions? This cannot be undone.", "删除所有已保存的已删除消息、编辑历史和本地已读位置？此操作无法撤销。");
        ZH.put("Clear", "清除");
        ZH.put("Exporting backup…", "正在导出备份…");
        ZH.put("Backup exported", "备份已导出");
        ZH.put("Exporting chats in background…", "正在后台导出聊天…");
        ZH.put("Chat export complete!", "聊天导出完成！");
        ZH.put("Set Backup Passphrase", "设置备份密码");
        ZH.put("Enter Backup Passphrase", "输入备份密码");
        ZH.put("Passphrase", "密码");
        ZH.put("Passphrase cannot be empty", "密码不能为空");
        ZH.put("This file is not a valid backup", "此文件不是有效的备份");
        ZH.put("Import Mode", "导入模式");
        ZH.put("Merge", "合并");
        ZH.put("Overwrite", "覆盖");
        ZH.put("Could not open backup (wrong passphrase or invalid file)", "无法打开备份（密码错误或文件无效）");
        ZH.put("Settings exported", "设置已导出");
        ZH.put("Export failed", "导出失败");
        ZH.put("Invalid settings file", "设置文件无效");
        ZH.put("Later", "稍后");
        ZH.put("Cannot open destination file", "无法打开目标文件");
        ZH.put("Cannot read selected file", "无法读取所选文件");

        // Messages
        ZH.put("Show message ID", "显示消息 ID");
        ZH.put("Display message ID on bubbles", "在消息气泡上显示消息 ID");
        ZH.put("Show seconds", "显示秒数");
        ZH.put("Append :ss to message timestamps", "在消息时间后附加 :ss 秒数");
        ZH.put("Show read time", "显示已读时间");
        ZH.put("Exact read time in private chats (within 7 days)", "显示私聊消息的精确已读时间（7 天内）");
        ZH.put("Message details", "消息详情");
        ZH.put("Show detailed metadata option in message menu", "在消息菜单中显示详细元数据选项");
        ZH.put("Save edits history", "保存编辑历史");
        ZH.put("Keep previous versions of edited messages", "保留已编辑消息的历史版本");
        ZH.put("Open Play-blocked groups", "打开 Play 屏蔽群组");
        ZH.put("Bypass Google Play-only restriction notices", "绕过仅限 Google Play 版本的限制提示");
        ZH.put("Hide language suggestion alert", "隐藏语言建议提示");
        ZH.put("Hide 'Choose your language' prompt on account switch", "切换账号时隐藏“选择你的语言”提示");

        // Media & stories
        ZH.put("Prevent deletion secret media", "防止阅后即焚媒体被删除");
        ZH.put("Keep view-once media after opening", "打开阅后即焚媒体后仍保留");
        ZH.put("Enable secret media save", "允许保存阅后即焚媒体");
        ZH.put("Save self-destructing photos & videos", "保存阅后即焚的照片和视频");
        ZH.put("Removes content saving", "移除内容保护限制");
        ZH.put("Copy, save & screenshot in restricted chats", "在受限聊天中可复制、保存和截图");
        ZH.put("Say where copy came from", "复制时保留来源说明");
        ZH.put("Append source chat when copying restricted messages", "复制受限消息时附加来源聊天");
        ZH.put("Enable saving stories", "允许保存动态");
        ZH.put("Allow saving & screenshots of protected stories", "允许保存和截图受保护的动态");
        ZH.put("Disable stories", "禁用动态");
        ZH.put("Hide stories bar (also disables posting stories)", "隐藏动态栏（同时禁止发布动态）");
        ZH.put("Enable voice message saving", "允许保存语音消息");
        ZH.put("Adds 'Save to Music' without breaking waveforms", "添加“保存到音乐”且不破坏语音波形");
        ZH.put("File sizes in albums", "相册显示文件大小");
        ZH.put("Show real sizes on album photos & videos", "在相册照片和视频上显示实际大小");
        ZH.put("Download speed boost", "下载加速");
        ZH.put("Parallel chunk boost (auto-backs off on rate limit)", "并行分块加速（限流时自动回退）");

        // Appearance
        ZH.put("Liquid glass", "液态玻璃");
        ZH.put("Translucent glass look in Telegram & settings", "在 Telegram 和设置中使用半透明玻璃外观");
        ZH.put("Glass message bubbles", "玻璃消息气泡");
        ZH.put("Translucent bubbles over chat wallpaper", "在聊天壁纸上显示半透明气泡");
        ZH.put("Sharp wallpaper in glass", "玻璃清晰壁纸");
        ZH.put("Clear wallpaper refraction instead of flat blur", "使用清晰的壁纸折射效果而非平面模糊");
        ZH.put("Use glass on low end", "低端设备启用玻璃");
        ZH.put("Enable glass on phones rated low performance", "在低性能设备上强制启用玻璃效果");
        ZH.put("Preload Profile Tab", "预加载个人资料页");
        ZH.put("Preload profile tab", "预加载个人资料标签");
        ZH.put("Warm up Profile tab while idle", "空闲时预先加载个人资料标签");
        ZH.put("Springy Glass Buttons", "弹性玻璃按钮");
        ZH.put("Springy glass buttons", "弹性玻璃按钮");
        ZH.put("Tactile spring animation on header buttons", "标题栏按钮使用弹性触感动画");
        ZH.put("Hide emojis in menus", "隐藏菜单表情符号");
        ZH.put("Plain text menus without decorative emojis", "显示不含装饰表情的纯文本菜单");
        ZH.put("Glass Look (Clear → Frosted)", "玻璃通透度（通透 → 磨砂）");
        ZH.put("Glass look slider", "玻璃通透度滑块");
        ZH.put("Tab Bar Size", "底部标签栏大小");
        ZH.put("Tab bar size compact standard large", "标签栏大小");
        ZH.put("Theme Mode", "主题模式");
        ZH.put("Theme mode amoled dark light", "主题模式");
        ZH.put("Accent Colour", "强调色");
        ZH.put("Accent color swatch hex", "强调色");
        ZH.put("Colour Style", "配色风格");
        ZH.put("Color style tonal vibrant monochrome", "配色风格");
        ZH.put("Hide pinned messages", "隐藏置顶消息");
        ZH.put("Hide pinned bar at top of chats", "隐藏聊天顶部的置顶消息栏");
        ZH.put("Disable channel swipe back", "禁止频道滑动返回");
        ZH.put("Disable swipe-back inside channels", "在频道内禁止滑动返回");
        ZH.put("Disable profile swipe back", "禁止个人资料页滑动返回");
        ZH.put("Disable swipe-back on profiles", "在个人资料页禁止滑动返回");
        ZH.put("Disable pull up next channel", "禁止上拉切换下一频道");
        ZH.put("Stop jumping to next channel at bottom", "滑到底部时不再切换到下一频道");
        ZH.put("Always show downloads", "始终显示下载按钮");
        ZH.put("Keep Downloads shortcut visible", "保持下载快捷方式可见");
        ZH.put("Always show proxy button", "始终显示代理按钮");
        ZH.put("Keep Proxy shortcut visible", "保持代理快捷方式可见");
        ZH.put("Disable number rounding", "禁用数字四舍五入");
        ZH.put("Show User ID (My Profile)", "显示用户 ID（我的资料）");
        ZH.put("Show user id self", "我的资料显示 ID");
        ZH.put("Display ID under your name", "在你的名字下方显示 ID");
        ZH.put("Show User ID (Other Profiles)", "显示用户 ID（他人资料）");
        ZH.put("Show user id other", "他人资料显示 ID");
        ZH.put("Display ID on others' profiles", "在他人资料页显示 ID");
        ZH.put("Creation Date (Profile Menu)", "创建日期（资料菜单）");
        ZH.put("Account creation date menu", "资料菜单显示创建日期");
        ZH.put("Show approximate creation date in profile menu", "在资料菜单中显示大致创建日期");
        ZH.put("Creation Date (Under Name)", "创建日期（名字下方）");
        ZH.put("Account creation date profile", "名字下方显示创建日期");
        ZH.put("Show creation year under profile name", "在资料名字下方显示创建年份");
        ZH.put("Calendar hijri persian gregorian", "日历");
        ZH.put("Gregorian / Hijri / Persian", "公历 / 伊斯兰历 / 波斯历");
        ZH.put("My Colours & Emoji", "我的颜色与表情");
        ZH.put("My colours emoji local appearance", "我的颜色与表情");
        ZH.put("Local accent color ID & profile emoji", "本地强调色 ID 与个人资料表情");
        ZH.put("Hide bottom bar tabs", "隐藏底部标签栏");
        ZH.put("Hide selected tabs (keeps at least one)", "选择要隐藏的标签（至少保留一个）");
        ZH.put("At least one tab must remain visible", "至少需要保留一个可见标签");

        // Themes / pickers
        ZH.put("Follow Telegram", "跟随 Telegram");
        ZH.put("System", "跟随系统");
        ZH.put("Light", "浅色");
        ZH.put("Dark", "深色");
        ZH.put("Black (AMOLED)", "纯黑 (AMOLED)");
        ZH.put("Wallpaper (Material You)", "壁纸取色 (Material You)");
        ZH.put("Cyan", "青色");
        ZH.put("Indigo", "靛蓝");
        ZH.put("Violet", "紫罗兰");
        ZH.put("Pink", "粉色");
        ZH.put("Red", "红色");
        ZH.put("Orange", "橙色");
        ZH.put("Amber", "琥珀色");
        ZH.put("Yellow", "黄色");
        ZH.put("Lime", "黄绿");
        ZH.put("Green", "绿色");
        ZH.put("Emerald", "翠绿");
        ZH.put("Teal", "蓝绿");
        ZH.put("Sky", "天蓝");
        ZH.put("Blue", "蓝色");
        ZH.put("Slate", "石板灰");
        ZH.put("Custom Color (HSB / Hex)…", "自定义颜色 (HSB / Hex)…");
        ZH.put("Custom Accent Color", "自定义强调色");
        ZH.put("Invalid hex color", "颜色代码无效");
        ZH.put("Glass Look", "玻璃通透度");
        ZH.put("Compact", "紧凑");
        ZH.put("Standard", "标准");
        ZH.put("Large", "大");
        ZH.put("Unlimited", "不限");
        ZH.put("Name color ID (-1 = default, 0-20)", "名字颜色 ID（-1 = 默认，0-20）");
        ZH.put("Local profile emoji (optional)", "本地资料表情（可选）");
        ZH.put("Saved local appearance", "已保存本地外观");
        ZH.put("Same as Telegram", "跟随 Telegram");
        ZH.put("Every start", "每次启动");
        ZH.put("Every hour", "每小时");
        ZH.put("Every 12 hours", "每 12 小时");
        ZH.put("Once a day", "每天一次");
        ZH.put("Once a week", "每周一次");
        ZH.put("Manual only", "仅手动");
        ZH.put("Tonal spot", "色调");
        ZH.put("Neutral", "中性");
        ZH.put("Vibrant", "鲜艳");
        ZH.put("Expressive", "表现力");
        ZH.put("Rainbow", "彩虹");
        ZH.put("Fruit salad", "缤纷");
        ZH.put("Monochrome", "单色");
        ZH.put("Fidelity", "保真");
        ZH.put("Content", "内容色");
        ZH.put("Chats", "聊天");
        ZH.put("News", "动态");
        ZH.put("Contacts", "联系人");
        ZH.put("Settings", "设置");
        ZH.put("Calls", "通话");
        ZH.put("Profile", "个人资料");

        // Premium / tools
        ZH.put("Enable local premium", "启用本地 Premium");
        ZH.put("Device-local Premium UI & limits", "仅本设备生效的 Premium 界面与限制");
        ZH.put("More Than 5 Pinned Chats", "置顶超过 5 个聊天");
        ZH.put("Unlimited pinned chats", "不限置顶聊天数量");
        ZH.put("Keep extra pins locally per account", "按账号在本地保留额外置顶");
        ZH.put("Translate Bar in Chats", "聊天翻译栏");
        ZH.put("Translate bar", "聊天翻译栏");
        ZH.put("Show chat translation bar (OFF leaves client default)", "显示聊天翻译栏（关闭则沿用客户端默认）");
        ZH.put("Translate in Message Menu", "消息菜单翻译");
        ZH.put("Translate menu", "消息菜单翻译");
        ZH.put("Show Translate in message context menu", "在消息菜单中显示“翻译”");
        ZH.put("Auto-Translate Chats", "自动翻译聊天");
        ZH.put("Auto translate", "自动翻译");
        ZH.put("Automatically translate foreign chats", "自动翻译外语聊天");
        ZH.put("Auto-Translate Language", "自动翻译目标语言");
        ZH.put("Auto translate target language", "自动翻译目标语言");
        ZH.put("Hide TL error", "隐藏 TL 错误");
        ZH.put("Suppress client TL error pop-ups", "屏蔽客户端 TL 错误弹窗");
        ZH.put("Suspend Client Updates", "暂停客户端更新");
        ZH.put("Hide update app", "隐藏应用更新");
        ZH.put("Suppress update prompts until compat.json clears", "在 compat.json 放行前屏蔽更新提示");
        ZH.put("Language picker", "语言");
        ZH.put("22 languages (Asia, Europe, Americas)", "支持 22 种语言（亚洲、欧洲、美洲）");
        ZH.put("Update Check Frequency", "检查更新频率");
        ZH.put("Update frequency", "更新频率");
        ZH.put("Check for updates", "检查更新");
        ZH.put("Send logs", "发送日志");
        ZH.put("About OpenTeleVIP", "关于 OpenTeleVIP");
        ZH.put("About credits gpl license", "关于与开源许可");
        ZH.put("GPL-3.0 open-source · zero telemetry · zero paywalls", "GPL-3.0 开源 · 零遥测 · 零付费墙");
        ZH.put("Restart app", "重新启动应用");
        ZH.put("Applies changes marked Restart required", "应用标记为“需要重启”的更改");
        ZH.put("Restart required", "需要重启");
        ZH.put("Back", "返回");
        ZH.put(", selected", "，已选中");
        ZH.put("Toggle theme", "切换主题");
        ZH.put("No matching settings", "没有匹配的设置");
        ZH.put("Open-source GPL-3.0 Xposed / Vector / LSPatch module for Telegram and its forks.\n\n"
                + "• Zero telemetry, zero ads, zero paywalls\n"
                + "• AES-256-GCM encrypted backups via SAF\n"
                + "• Credits: mustafa1dev/TeleVip-LSPosed, Re: TeleVIP v1.4 (GPL-3.0), TG-Liquid-Glass, AndroidLiquidGlass (Apache 2.0), TeleSpeed",
                "面向 Telegram 及其衍生客户端的开源 GPL-3.0 Xposed / Vector / LSPatch 模块。\n\n"
                + "• 零遥测、零广告、零付费墙\n"
                + "• 通过 SAF 导出 AES-256-GCM 加密备份\n"
                + "• 致谢：mustafa1dev/TeleVip-LSPosed、Re: TeleVIP v1.4（GPL-3.0）、TG-Liquid-Glass、AndroidLiquidGlass（Apache 2.0）、TeleSpeed");
    }

    private static String zh(String s) {
        if (s == null || s.isEmpty() || !isChineseUi()) return s;
        String exact = ZH.get(s);
        if (exact != null) return exact;
        Matcher m;
        if ((m = Pattern.compile("^OpenTeleVIP v(.+) installed \\(running v(.+)\\) · Tap to restart & load update$").matcher(s)).matches())
            return "OpenTeleVIP v" + m.group(1) + " 已安装（当前运行 v" + m.group(2) + "）· 点按重启并加载更新";
        if ((m = Pattern.compile("^OpenTeleVIP v(.+) · GPL-3\\.0 Open Source$").matcher(s)).matches())
            return "OpenTeleVIP v" + m.group(1) + " · GPL-3.0 开源";
        if ((m = Pattern.compile("^Supported Clients \\((.*)\\)$").matcher(s)).matches())
            return "支持的客户端（" + m.group(1) + "）";
        if ((m = Pattern.compile("^(\\d+) rules · tap to unblock & restore$").matcher(s)).matches())
            return m.group(1) + " 条规则 · 点按解除屏蔽并恢复";
        if ((m = Pattern.compile("^Blocks spam & phishing across 11 languages \\((\\d+) active rules\\)$").matcher(s)).matches())
            return "屏蔽 11 种语言的垃圾信息与钓鱼内容（" + m.group(1) + " 条生效规则）";
        if ((m = Pattern.compile("^Cached: (\\d+) rules(.*)$").matcher(s)).matches())
            return "已缓存：" + m.group(1) + " 条规则" + m.group(2);
        if ((m = Pattern.compile("^Live list: (\\d+) rules$").matcher(s)).matches())
            return "在线列表：" + m.group(1) + " 条规则";
        if ((m = Pattern.compile("^Current: (.*)$").matcher(s)).matches())
            return "当前：" + zh(m.group(1));
        if ((m = Pattern.compile("^Installed: v(.*)$").matcher(s)).matches())
            return "已安装：v" + m.group(1);
        if ((m = Pattern.compile("^Hue: (\\d+)$").matcher(s)).matches())
            return "色相：" + m.group(1);
        if ((m = Pattern.compile("^Saturation: (\\d+)%$").matcher(s)).matches())
            return "饱和度：" + m.group(1) + "%";
        if ((m = Pattern.compile("^Brightness: (\\d+)%$").matcher(s)).matches())
            return "明度：" + m.group(1) + "%";
        if ((m = Pattern.compile("^Clear ← (\\d+)% → Frosted$").matcher(s)).matches())
            return "通透 ← " + m.group(1) + "% → 磨砂";
        if ((m = Pattern.compile("^Message #(\\d+) · (User|Group|Channel) (\\d+)$").matcher(s)).matches()) {
            String kind = "User".equals(m.group(2)) ? "用户" : ("Group".equals(m.group(2)) ? "群组" : "频道");
            return "消息 #" + m.group(1) + " · " + kind + " " + m.group(3);
        }
        if ((m = Pattern.compile("^Saved (\\d+) active rules$").matcher(s)).matches())
            return "已保存 " + m.group(1) + " 条生效规则";
        if ((m = Pattern.compile("^Found (\\d+) deleted messages\\.\\n\\n• Merge: keeps existing messages and adds only new ones\\.\\n• Overwrite: replaces matching existing entries with the backup\\.$").matcher(s)).matches())
            return "找到 " + m.group(1) + " 条已删除消息。\n\n• 合并：保留现有消息，仅添加新消息。\n• 覆盖：用备份替换匹配的现有条目。";
        if ((m = Pattern.compile("^Imported (\\d+) new deleted messages$").matcher(s)).matches())
            return "已导入 " + m.group(1) + " 条新的已删除消息";
        if ((m = Pattern.compile("^Imported (\\d+) settings\\. Restart app to apply all\\.$").matcher(s)).matches())
            return "已导入 " + m.group(1) + " 项设置。重启应用后全部生效。";
        if ((m = Pattern.compile("^Export failed: (.*)$").matcher(s)).matches())
            return "导出失败：" + m.group(1);
        if ((m = Pattern.compile("^Import failed: (.*)$").matcher(s)).matches())
            return "导入失败：" + m.group(1);
        if ((m = Pattern.compile("^Restart (.+) to apply this change\\?$").matcher(s)).matches())
            return "重启 " + m.group(1) + " 以应用此更改？";
        if ((m = Pattern.compile("^Restart (.+)$").matcher(s)).matches())
            return "重启 " + m.group(1);
        if (s.endsWith(" (Beta)")) return zh(s.substring(0, s.length() - 7)) + "（测试版）";
        return s;
    }

    /** AlertDialog.Builder wrapper that runs every dialog label through {@link #zh(String)}. */
    private static final class LocalizedDialogBuilder {
        private final AlertDialog.Builder b;

        LocalizedDialogBuilder(AlertDialog.Builder b) {
            this.b = b;
        }

        LocalizedDialogBuilder setTitle(CharSequence t) {
            b.setTitle(zh(t == null ? null : t.toString()));
            return this;
        }

        LocalizedDialogBuilder setMessage(CharSequence t) {
            b.setMessage(zh(t == null ? null : t.toString()));
            return this;
        }

        LocalizedDialogBuilder setView(View v) {
            b.setView(v);
            return this;
        }

        LocalizedDialogBuilder setPositiveButton(CharSequence t, DialogInterface.OnClickListener l) {
            b.setPositiveButton(zh(t == null ? null : t.toString()), l);
            return this;
        }

        LocalizedDialogBuilder setNegativeButton(CharSequence t, DialogInterface.OnClickListener l) {
            b.setNegativeButton(zh(t == null ? null : t.toString()), l);
            return this;
        }

        LocalizedDialogBuilder setNeutralButton(CharSequence t, DialogInterface.OnClickListener l) {
            b.setNeutralButton(zh(t == null ? null : t.toString()), l);
            return this;
        }

        LocalizedDialogBuilder setItems(CharSequence[] items, DialogInterface.OnClickListener l) {
            b.setItems(zhAll(items), l);
            return this;
        }

        LocalizedDialogBuilder setSingleChoiceItems(CharSequence[] items, int checkedItem, DialogInterface.OnClickListener l) {
            b.setSingleChoiceItems(zhAll(items), checkedItem, l);
            return this;
        }

        LocalizedDialogBuilder setMultiChoiceItems(CharSequence[] items, boolean[] checked, DialogInterface.OnMultiChoiceClickListener l) {
            b.setMultiChoiceItems(zhAll(items), checked, l);
            return this;
        }

        AlertDialog show() {
            return b.show();
        }
    }

    private String themeModeLabel() {
        String[] labels = {"Follow Telegram", "System", "Light", "Dark", "Black (AMOLED)"};
        int cur = Math.max(0, Math.min(labels.length - 1, ConfigPreferences.getInt(ThemeEngine.PREF_THEME_MODE)));
        return labels[cur];
    }

    private String accentColorLabel() {
        if (ConfigPreferences.getBoolean("UseWallpaperAccent", false) && android.os.Build.VERSION.SDK_INT >= 31) {
            return "Wallpaper (Material You)";
        }
        int cur = ConfigPreferences.getInt(ThemeEngine.PREF_ACCENT_COLOR);
        if (cur == 0) cur = ThemeEngine.ACCENT_SWATCHES[0];
        String[] swatchNames = {
                "Cyan", "Indigo", "Violet", "Pink", "Red", "Orange", "Amber",
                "Yellow", "Lime", "Green", "Emerald", "Teal", "Sky", "Blue", "Slate"
        };
        for (int i = 0; i < ThemeEngine.ACCENT_SWATCHES.length; i++) {
            if ((ThemeEngine.ACCENT_SWATCHES[i] & 0xFFFFFF) == (cur & 0xFFFFFF)) {
                return swatchNames[i];
            }
        }
        return String.format(Locale.US, "#%06X", (0xFFFFFF & cur));
    }

    private void showThemePicker(SettingsController controller) {
        String[] labels = {"Follow Telegram", "System", "Light", "Dark", "Black (AMOLED)"};
        int cur = Math.max(0, Math.min(labels.length - 1, ConfigPreferences.getInt(ThemeEngine.PREF_THEME_MODE)));
        dialogBuilder()
                .setTitle("Theme Mode")
                .setSingleChoiceItems(labels, cur, (d, which) -> {
                    ConfigPreferences.putInt(ThemeEngine.PREF_THEME_MODE, which);
                    d.dismiss();
                    controller.refresh();
                }).show();
    }

    private void showAccentPicker(SettingsController controller) {
        String[] names = {
                "Wallpaper (Material You)",
                "Cyan", "Indigo", "Violet", "Pink", "Red", "Orange", "Amber",
                "Yellow", "Lime", "Green", "Emerald", "Teal", "Sky", "Blue", "Slate",
                "Custom Color (HSB / Hex)…"
        };
        dialogBuilder()
                .setTitle("Accent Colour")
                .setItems(names, (d, which) -> {
                    if (which == 0) {
                        ConfigPreferences.putBoolean("UseWallpaperAccent", true);
                        controller.refresh();
                        return;
                    }
                    int swatchIdx = which - 1;
                    if (swatchIdx == ThemeEngine.ACCENT_SWATCHES.length) {
                        showCustomColorDialog(controller);
                        return;
                    }
                    ConfigPreferences.putBoolean("UseWallpaperAccent", false);
                    ConfigPreferences.putInt(ThemeEngine.PREF_ACCENT_COLOR, ThemeEngine.ACCENT_SWATCHES[swatchIdx]);
                    controller.refresh();
                }).show();
    }

    private void showCustomColorDialog(SettingsController controller) {
        int initial = ConfigPreferences.getInt(ThemeEngine.PREF_ACCENT_COLOR);
        if (initial == 0) initial = ThemeEngine.ACCENT_SWATCHES[0];
        final float[] hsv = new float[3];
        Color.colorToHSV(initial, hsv);

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(8));

        View preview = new View(context);
        preview.setBackgroundColor(initial);
        box.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)));

        EditText hex = makeEditText("#0EA5E9", String.format(Locale.US, "#%06X", (0xFFFFFF & initial)));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(10);
        box.addView(hex, hlp);

        TextView hLabel = makeText("Hue: " + Math.round(hsv[0]), 12, palette.textSecondary, false);
        SeekBar hBar = new SeekBar(context);
        hBar.setMax(360);
        hBar.setProgress(Math.round(hsv[0]));
        box.addView(hLabel);
        box.addView(hBar);

        TextView sLabel = makeText("Saturation: " + Math.round(hsv[1] * 100) + "%", 12, palette.textSecondary, false);
        SeekBar sBar = new SeekBar(context);
        sBar.setMax(100);
        sBar.setProgress(Math.round(hsv[1] * 100));
        box.addView(sLabel);
        box.addView(sBar);

        TextView vLabel = makeText("Brightness: " + Math.round(hsv[2] * 100) + "%", 12, palette.textSecondary, false);
        SeekBar vBar = new SeekBar(context);
        vBar.setMax(100);
        vBar.setProgress(Math.round(hsv[2] * 100));
        box.addView(vLabel);
        box.addView(vBar);

        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                hsv[0] = hBar.getProgress();
                hsv[1] = sBar.getProgress() / 100f;
                hsv[2] = vBar.getProgress() / 100f;
                int c = Color.HSVToColor(hsv);
                preview.setBackgroundColor(c);
                hex.setText(String.format(Locale.US, "#%06X", (0xFFFFFF & c)));
                hLabel.setText("Hue: " + Math.round(hsv[0]));
                sLabel.setText("Saturation: " + Math.round(hsv[1] * 100) + "%");
                vLabel.setText("Brightness: " + Math.round(hsv[2] * 100) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        };
        hBar.setOnSeekBarChangeListener(listener);
        sBar.setOnSeekBarChangeListener(listener);
        vBar.setOnSeekBarChangeListener(listener);

        dialogBuilder()
                .setTitle("Custom Accent Color")
                .setView(box)
                .setPositiveButton(Translator.get(Keys.Save), (dd, w) -> {
                    try {
                        int parsed = Color.parseColor(hex.getText().toString().trim());
                        ConfigPreferences.putBoolean("UseWallpaperAccent", false);
                        ConfigPreferences.putInt(ThemeEngine.PREF_ACCENT_COLOR, parsed);
                        controller.refresh();
                    } catch (Throwable ignored) {
                        toast("Invalid hex color", Toast.LENGTH_SHORT);
                    }
                })
                .setNegativeButton(Translator.get(Keys.Cancel), null).show();
    }

    private void showGlassLookDialog(SettingsController controller) {
        SeekBar bar = new SeekBar(context);
        bar.setMax(100);
        bar.setProgress(TelegramLiquidGlass.glassLook());
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(8));
        TextView label = makeText("Clear ← " + bar.getProgress() + "% → Frosted", 13, palette.textSecondary, false);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                label.setText("Clear ← " + progress + "% → Frosted");
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(label);
        box.addView(bar);
        dialogBuilder()
                .setTitle("Glass Look")
                .setView(box)
                .setPositiveButton(Translator.get(Keys.Save), (d, w) -> {
                    ConfigPreferences.putInt(TelegramLiquidGlass.PREF_GLASS_LOOK, bar.getProgress());
                    controller.refresh();
                })
                .setNegativeButton(Translator.get(Keys.Cancel), null).show();
    }

    private String tabBarSizeLabel() {
        int s = ConfigPreferences.getInt(TelegramLiquidGlass.PREF_TAB_BAR_SIZE, 1);
        return s == 0 ? "Compact" : s == 2 ? "Large" : "Standard";
    }

    private void showTabBarSizePicker(SettingsController controller) {
        String[] labels = {"Compact", "Standard", "Large"};
        int cur = Math.max(0, Math.min(2, ConfigPreferences.getInt(TelegramLiquidGlass.PREF_TAB_BAR_SIZE, 1)));
        dialogBuilder()
                .setTitle("Tab Bar Size")
                .setSingleChoiceItems(labels, cur, (d, which) -> {
                    ConfigPreferences.putInt(TelegramLiquidGlass.PREF_TAB_BAR_SIZE, which);
                    d.dismiss();
                    controller.refresh();
                }).show();
    }

    private String currentLimitLabel() {
        long cur = DeletedMessageDatabase.getLimitBytes();
        for (int i = 0; i < DeletedMessageDatabase.LIMIT_OPTIONS.length; i++) {
            if (DeletedMessageDatabase.LIMIT_OPTIONS[i] == cur) return DeletedMessageDatabase.LIMIT_LABELS[i];
        }
        return "50 MB";
    }

    private void showStorageLimitPicker(SettingsController controller) {
        long cur = DeletedMessageDatabase.getLimitBytes();
        int idx = 4;
        for (int i = 0; i < DeletedMessageDatabase.LIMIT_OPTIONS.length; i++) {
            if (DeletedMessageDatabase.LIMIT_OPTIONS[i] == cur) idx = i;
        }
        dialogBuilder()
                .setTitle("Deleted Messages Storage Limit")
                .setSingleChoiceItems(DeletedMessageDatabase.LIMIT_LABELS, idx, (d, which) -> {
                    ConfigPreferences.putLong(DeletedMessageDatabase.PREF_LIMIT_BYTES, DeletedMessageDatabase.LIMIT_OPTIONS[which]);
                    d.dismiss();
                    renderCards(controller);
                }).show();
    }

    private void showCalendarPicker(SettingsController controller) {
        String[] labels = {Translator.get(Keys.Gregorian), Translator.get(Keys.Hijri), Translator.get(Keys.Persian)};
        int cur = ConfigManager.customCalendar != null ? ConfigManager.customCalendar.getCustomCalendar() : 0;
        dialogBuilder()
                .setTitle(Translator.get(Keys.Calendar))
                .setSingleChoiceItems(labels, cur, (d, which) -> {
                    if (ConfigManager.customCalendar != null) {
                        ConfigManager.customCalendar.setCustomCalendar(which);
                    }
                    HijriDate.init();
                    d.dismiss();
                    renderCards(controller);
                }).show();
    }

    private void showLocalAppearanceDialog() {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(10));
        EditText colorInput = makeEditText("Name color ID (-1 = default, 0-20)",
                String.valueOf(LocalPeerAppearance.getColorId()));
        colorInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        EditText emojiInput = makeEditText("Local profile emoji (optional)", LocalPeerAppearance.getEmoji());
        box.addView(colorInput);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(10);
        box.addView(emojiInput, elp);
        dialogBuilder()
                .setTitle("My Colours & Emoji")
                .setView(box)
                .setPositiveButton(Translator.get(Keys.Save), (d, w) -> {
                    try {
                        LocalPeerAppearance.setColorId(Integer.parseInt(colorInput.getText().toString().trim()));
                    } catch (Throwable ignored) {
                    }
                    LocalPeerAppearance.setEmoji(emojiInput.getText().toString());
                    toast("Saved local appearance", Toast.LENGTH_SHORT);
                })
                .setNegativeButton(Translator.get(Keys.Cancel), null).show();
    }

    private String autoTranslateLangLabel() {
        String lang = ConfigPreferences.getString(ChatTranslate.PREF_AUTO_TRANSLATE_LANG);
        return (lang == null || lang.isEmpty()) ? "Same as Telegram" : lang;
    }

    private void showAutoTranslateLangPicker(SettingsController controller) {
        String[] codes = {"", "en", "ar", "fa", "zh", "ru", "uk", "es", "fr", "de", "pt", "tr", "id", "ja", "ko"};
        String[] labels = new String[codes.length];
        labels[0] = "Same as Telegram";
        for (int i = 1; i < codes.length; i++) labels[i] = Translator.nativeName(codes[i]);
        dialogBuilder()
                .setTitle("Auto-Translate Language")
                .setItems(labels, (d, which) -> {
                    ConfigPreferences.putString(ChatTranslate.PREF_AUTO_TRANSLATE_LANG, codes[which]);
                    renderCards(controller);
                }).show();
    }

    private String updateFreqLabel() {
        String[] labels = {"Every start", "Every hour", "Every 12 hours", "Once a day", "Once a week", "Manual only"};
        int f = UpdateCheck.frequency();
        return f >= 0 && f < labels.length ? labels[f] : labels[3];
    }

    private void showUpdateFreqPicker(SettingsController controller) {
        String[] labels = {"Every start", "Every hour", "Every 12 hours", "Once a day", "Once a week", "Manual only"};
        dialogBuilder()
                .setTitle("Update Check Frequency")
                .setSingleChoiceItems(labels, UpdateCheck.frequency(), (d, which) -> {
                    UpdateCheck.setFrequency(which);
                    d.dismiss();
                    renderCards(controller);
                }).show();
    }

    private void showAboutDialog() {
        dialogBuilder()
                .setTitle("OpenTeleVIP v" + BuildConfig.VERSION_NAME)
                .setMessage("Open-source GPL-3.0 Xposed / Vector / LSPatch module for Telegram and its forks.\n\n"
                        + "• Zero telemetry, zero ads, zero paywalls\n"
                        + "• AES-256-GCM encrypted backups via SAF\n"
                        + "• Credits: mustafa1dev/TeleVip-LSPosed, Re: TeleVIP v1.4 (GPL-3.0), TG-Liquid-Glass, AndroidLiquidGlass (Apache 2.0), TeleSpeed")
                .setPositiveButton(Translator.get(Keys.Done), null).show();
    }

    private void exportAllChats() {
        if (!(context instanceof Activity)) return;
        SafFilePicker.createDocument((Activity) context, "application/zip", "opentelevip-chats.zip", uri -> {
            if (uri == null) return;
            toast("Exporting chats in background…", Toast.LENGTH_SHORT);
            ChatExporter.exportAllAccountsToUri(context, uri, () ->
                    toast("Chat export complete!", Toast.LENGTH_SHORT));
        });
    }

    private void showStylePicker(SettingsController controller) {
        int cur = Math.max(0, Math.min(ThemeEngine.STYLE_NAMES.length - 1,
                ConfigPreferences.getInt(ThemeEngine.PREF_COLOR_STYLE)));
        dialogBuilder()
                .setTitle("Colour Style")
                .setSingleChoiceItems(ThemeEngine.STYLE_NAMES, cur, (d, which) -> {
                    ConfigPreferences.putInt(ThemeEngine.PREF_COLOR_STYLE, which);
                    d.dismiss();
                    controller.refresh();
                }).show();
    }

    private void showLanguagePicker(SettingsController controller) {
        String[] codes = Translator.PICKER_LANGUAGES;
        String[] names = new String[codes.length + 1];
        names[0] = Translator.get(Keys.LanguageSameAsApp);
        String picked = Translator.getPickedLanguage();
        int cur = 0;
        for (int i = 0; i < codes.length; i++) {
            names[i + 1] = Translator.nativeName(codes[i]);
            if (codes[i].equals(picked)) cur = i + 1;
        }
        dialogBuilder()
                .setTitle(Translator.get(Keys.Language))
                .setSingleChoiceItems(names, cur, (d, which) -> {
                    Translator.setPickedLanguage(which == 0 ? "" : codes[which - 1]);
                    d.dismiss();
                    controller.refresh();
                }).show();
    }

    private void showHideTabsDialog() {
        String[] tabs = HideBottomBarTabs.KNOWN_TAB_NAMES;
        boolean[] checked = new boolean[tabs.length];
        java.util.Set<String> hidden = HideBottomBarTabs.getHiddenTabs();
        for (int i = 0; i < tabs.length; i++) checked[i] = hidden.contains(tabs[i]);
        dialogBuilder()
                .setTitle(Translator.get(Keys.HideBottomTabs))
                .setMultiChoiceItems(tabs, checked, (d, which, isChecked) -> {
                    if (!HideBottomBarTabs.toggleTab(tabs[which], isChecked)) {
                        checked[which] = false;
                        if (d instanceof AlertDialog) {
                            ((AlertDialog) d).getListView().setItemChecked(which, false);
                        }
                        toast("At least one tab must remain visible", Toast.LENGTH_SHORT);
                    }
                })
                .setPositiveButton(Translator.get(Keys.Done), (d, w) -> promptRestart())
                .show();
    }

    private int messageBlockRuleCount() {
        String stored = ConfigPreferences.getString(MESSAGE_BLOCKS_PREF);
        if (stored == null || stored.isEmpty()) return 0;
        int count = 0;
        for (String line : stored.split("\\r?\\n")) {
            String t = line.trim();
            if (!t.isEmpty() && !t.startsWith("#")) count++;
        }
        return count;
    }

    private void showMessageBlockRulesDialog(SettingsController controller) {
        String stored = ConfigPreferences.getString(MESSAGE_BLOCKS_PREF);
        final List<String> lines = new ArrayList<>();
        if (stored != null) {
            for (String line : stored.split("\\r?\\n")) {
                String t = line.trim();
                if (!t.isEmpty() && !t.startsWith("#")) lines.add(t);
            }
        }
        if (lines.isEmpty()) {
            toast("No messages blocked by long-press", Toast.LENGTH_SHORT);
            return;
        }
        String[] labels = new String[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            if (l.startsWith("msg:")) {
                String[] p = l.split(":");
                if (p.length >= 4) {
                    String kind = "u".equals(p[1]) ? "User" : ("c".equals(p[1]) ? "Group" : "Channel");
                    l = "Message #" + p[3] + " · " + kind + " " + p[2];
                }
            }
            labels[i] = l.length() > 80 ? l.substring(0, 80) + "…" : l;
        }
        dialogBuilder()
                .setTitle("Blocked From Messages")
                .setItems(labels, (d, which) -> {
                    lines.remove(which);
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < lines.size(); i++) {
                        if (i > 0) sb.append('\n');
                        sb.append(lines.get(i));
                    }
                    ConfigPreferences.putString(MESSAGE_BLOCKS_PREF, sb.toString());
                    AdBlock.reloadRules();
                    renderCards(controller);
                    toast("Rule removed — blocked messages restored", Toast.LENGTH_SHORT);
                })
                .setNegativeButton(Translator.get(Keys.Cancel), null)
                .show();
    }

    private void showCustomRulesDialog() {
        EditText input = makeEditText("One rule per line: keyword, @handle, t.me/link or =exact text (# comments)",
                ConfigPreferences.getString(AdBlock.PREF_CUSTOM_RULES));
        input.setMinLines(6);
        dialogBuilder()
                .setTitle("Custom Ad & Scam Rules")
                .setView(input)
                .setPositiveButton(Translator.get(Keys.Save), (d, w) -> {
                    ConfigPreferences.putString(AdBlock.PREF_CUSTOM_RULES, input.getText().toString());
                    AdBlock.reloadRules();
                    toast("Saved " + AdBlock.engine().ruleCount() + " active rules", Toast.LENGTH_SHORT);
                })
                .setNegativeButton(Translator.get(Keys.Cancel), null)
                .show();
    }

    private void showRemoteUrlDialog() {
        EditText input = makeEditText("https://example.com/adblock-rules.txt",
                ConfigPreferences.getString(AdListUpdater.PREF_REMOTE_URL));
        dialogBuilder()
                .setTitle("Remote Ad List URL")
                .setView(input)
                .setPositiveButton("Save & Refresh", (d, w) -> {
                    String url = input.getText().toString().trim();
                    if (url.isEmpty()) {
                        ConfigPreferences.remove(AdListUpdater.PREF_REMOTE_URL);
                        ConfigPreferences.remove(AdListUpdater.PREF_REMOTE_CACHE);
                        ConfigPreferences.putInt(AdListUpdater.PREF_REMOTE_COUNT, 0);
                        AdBlock.reloadRules();
                        toast("Remote ad list cleared", Toast.LENGTH_SHORT);
                        return;
                    }
                    if (!AdListUpdater.isValidRemoteUrl(url)) {
                        toast("Remote ad list URL must start with https://", Toast.LENGTH_SHORT);
                        return;
                    }
                    ConfigPreferences.putString(AdListUpdater.PREF_REMOTE_URL, url);
                    AdListUpdater.refreshAsync(true, () -> AndroidUtilities.runOnUIThread(() ->
                            toast("Live list: " + AdListUpdater.cachedCount() + " rules", Toast.LENGTH_SHORT)));
                })
                .setNegativeButton(Translator.get(Keys.Cancel), null)
                .show();
    }

    private void exportDeleted(boolean encrypted) {
        if (!(context instanceof Activity)) return;
        if (encrypted) {
            promptPassphrase("Set Backup Passphrase", pass -> doExportDeleted(true, pass));
        } else {
            doExportDeleted(false, null);
        }
    }

    private void doExportDeleted(boolean encrypted, String passphrase) {
        String fileName = encrypted ? "opentelevip-deleted.otvbak" : "opentelevip-deleted.json";
        SafFilePicker.createDocument((Activity) context, encrypted ? "application/octet-stream" : "application/json", fileName, uri -> {
            if (uri == null) return;
            toast("Exporting backup…", Toast.LENGTH_SHORT);
            new Thread(() -> {
                try {
                    String json = DeletedMessagesBackup.serialize(DeletedMessageDatabase.get(context).getAllRecords());
                    byte[] outBytes = encrypted
                            ? EncryptedBackupCrypto.encrypt(json, passphrase)
                            : json.getBytes(StandardCharsets.UTF_8);
                    try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                        if (out == null) throw new IllegalStateException("Cannot open destination file");
                        out.write(outBytes);
                    }
                    AndroidUtilities.runOnUIThread(() ->
                            toast("Backup exported", Toast.LENGTH_SHORT));
                } catch (Throwable t) {
                    Logger.e(t);
                    AndroidUtilities.runOnUIThread(() ->
                            toast("Export failed: " + t.getMessage(), Toast.LENGTH_SHORT));
                }
            }, "OpenTeleVIP-Backup").start();
        });
    }

    private void importDeleted() {
        if (!(context instanceof Activity)) return;
        SafFilePicker.openDocument((Activity) context, "*/*", uri -> {
            if (uri == null) return;
            new Thread(() -> {
                try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IllegalStateException("Cannot read selected file");
                    byte[] raw = readAll(in);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (EncryptedBackupCrypto.looksLikeEncryptedBackup(raw)) {
                            promptPassphrase("Enter Backup Passphrase", pass -> finishImportDeleted(raw, pass));
                        } else {
                            finishImportDeleted(raw, null);
                        }
                    });
                } catch (Throwable t) {
                    Logger.e(t);
                    AndroidUtilities.runOnUIThread(() ->
                            toast("This file is not a valid backup", Toast.LENGTH_LONG));
                }
            }, "OpenTeleVIP-Backup").start();
        });
    }

    private void finishImportDeleted(byte[] raw, String passphrase) {
        new Thread(() -> {
            try {
                String json = passphrase != null
                        ? EncryptedBackupCrypto.decrypt(raw, passphrase)
                        : new String(raw, StandardCharsets.UTF_8);
                List<DeletedMessageDatabase.Record> records = DeletedMessagesBackup.parseAndValidate(json);
                AndroidUtilities.runOnUIThread(() -> dialogBuilder()
                        .setTitle("Import Mode")
                        .setMessage("Found " + records.size() + " deleted messages.\n\n"
                                + "• Merge: keeps existing messages and adds only new ones.\n"
                                + "• Overwrite: replaces matching existing entries with the backup.")
                        .setPositiveButton("Merge", (d, w) -> applyImport(records, false))
                        .setNeutralButton("Overwrite", (d, w) -> applyImport(records, true))
                        .setNegativeButton(Translator.get(Keys.Cancel), null)
                        .show());
            } catch (Throwable t) {
                Logger.e(t);
                AndroidUtilities.runOnUIThread(() ->
                        toast("Could not open backup (wrong passphrase or invalid file)", Toast.LENGTH_LONG));
            }
        }, "OpenTeleVIP-Backup").start();
    }

    private void applyImport(List<DeletedMessageDatabase.Record> records, boolean overwrite) {
        new Thread(() -> {
            try {
                int added = DeletedMessageDatabase.get(context).importRecords(records, overwrite);
                MessageStorage.reinjectDeletedMessages(records);
                AndroidUtilities.runOnUIThread(() ->
                        toast("Imported " + added + " new deleted messages", Toast.LENGTH_SHORT));
            } catch (Throwable t) {
                Logger.e(t);
                AndroidUtilities.runOnUIThread(() ->
                        toast("Import failed: " + t.getMessage(), Toast.LENGTH_SHORT));
            }
        }, "OpenTeleVIP-Backup").start();
    }

    private interface PassphraseCb {
        void onPassphrase(String pass);
    }

    private void promptPassphrase(String title, PassphraseCb cb) {
        EditText input = makeEditText("Passphrase", "");
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        dialogBuilder()
                .setTitle(title)
                .setView(input)
                .setPositiveButton(Translator.get(Keys.Done), (d, w) -> {
                    String pass = input.getText().toString();
                    if (pass.isEmpty()) {
                        toast("Passphrase cannot be empty", Toast.LENGTH_SHORT);
                        return;
                    }
                    cb.onPassphrase(pass);
                })
                .setNegativeButton(Translator.get(Keys.Cancel), null)
                .show();
    }

    private void exportSettings() {
        if (!(context instanceof Activity)) return;
        SafFilePicker.createDocument((Activity) context, "application/json", "opentelevip-settings.json", uri -> {
            if (uri == null) return;
            new Thread(() -> {
                try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IllegalStateException("Cannot open destination file");
                    out.write(SettingsBackup.exportJson(context).getBytes(StandardCharsets.UTF_8));
                    AndroidUtilities.runOnUIThread(() ->
                            toast("Settings exported", Toast.LENGTH_SHORT));
                } catch (Throwable t) {
                    Logger.e(t);
                    AndroidUtilities.runOnUIThread(() ->
                            toast("Export failed", Toast.LENGTH_SHORT));
                }
            }, "OpenTeleVIP-Backup").start();
        });
    }

    private void importSettings(SettingsController controller) {
        if (!(context instanceof Activity)) return;
        SafFilePicker.openDocument((Activity) context, "*/*", uri -> {
            if (uri == null) return;
            new Thread(() -> {
                try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IllegalStateException("Cannot read selected file");
                    int count = SettingsBackup.importJson(context, new String(readAll(in), StandardCharsets.UTF_8));
                    AndroidUtilities.runOnUIThread(() -> {
                        ConfigManager.load(context);
                        AdBlock.reloadRules();
                        controller.refresh();
                        toast("Imported " + count + " settings. Restart app to apply all.", Toast.LENGTH_LONG);
                    });
                } catch (Throwable t) {
                    Logger.e(t);
                    AndroidUtilities.runOnUIThread(() ->
                            toast("Invalid settings file", Toast.LENGTH_SHORT));
                }
            }, "OpenTeleVIP-Backup").start();
        });
    }

    private void promptRestart() {
        String appName = context.getApplicationInfo().loadLabel(context.getPackageManager()).toString();
        dialogBuilder()
                .setTitle(Translator.get(Keys.RestartRequired))
                .setMessage("Restart " + appName + " to apply this change?")
                .setPositiveButton("Restart " + appName, (d, w) -> restartApp())
                .setNegativeButton("Later", null)
                .show();
    }

    private void restartApp() {
        try {
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(Utils.pkgName);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                context.startActivity(intent);
            }
            if (context instanceof Activity) ((Activity) context).finishAffinity();
            android.os.Process.killProcess(android.os.Process.myPid());
        } catch (Throwable t) {
            Logger.e(t);
        }
    }

    private static boolean matches(String q, String... fields) {
        for (String f : fields) {
            if (f != null && f.toLowerCase(Locale.ROOT).contains(q)) return true;
        }
        return false;
    }

    private static String clean(String s) {
        if (s == null) return "";
        return ConfigPreferences.getBoolean(ThemeEngine.PREF_HIDE_EMOJIS, true) ? Translator.stripEmoji(s) : s;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }

    private View divider() {
        View v = new View(context);
        v.setBackgroundColor(palette.divider);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    private TextView makeText(String text, float sp, int color, boolean bold) {
        TextView tv = new TextView(context);
        tv.setText(clean(zh(text)));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        return tv;
    }

    private GradientDrawable roundBox(int fill, int stroke, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(radiusPx);
        if (stroke != Color.TRANSPARENT) gd.setStroke(1, stroke);
        return gd;
    }

    private EditText makeEditText(String hint, String initialText) {
        EditText et = new EditText(context);
        et.setHint(zh(hint));
        if (initialText != null) et.setText(initialText);
        et.setTextColor(palette.textPrimary);
        et.setHintTextColor(palette.textSecondary);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        et.setBackground(roundBox(palette.card, palette.cardStroke, dp(10)));
        return et;
    }

    private int systemDimenPx(String name) {
        try {
            int id = context.getResources().getIdentifier(name, "dimen", "android");
            return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int dp(int v) {
        return AndroidUtilities.dp(v);
    }

    public static void init(SettingsController settingsController) {
        try {
            HMethod.hookMethod(ClassLoad.getClass(ClassNames.LAUNCH_ACTIVITY), "onBackPressed", new AbstractMethodHook() {
                @Override
                protected void beforeMethod(MethodHookParam param) {
                    if (isSettings) {
                        settingsController.hide();
                        settingsController.settingsView = null;
                        param.setResult(null);
                    }
                }
            });

            HMethod.hookMethod(ClassLoad.getClass(ClassNames.ANDROID_UTILITIES),
                    AutomationResolver.resolve("AndroidUtilities", "isTabletInternal", AutomationResolver.ResolverType.Method),
                    new AbstractMethodHook() {
                        @Override
                        protected void beforeMethod(MethodHookParam param) {
                            if (isSettings) {
                                param.setResult(true);
                            }
                        }
                    });

            // External launcher deep-link: open OpenTeleVIP Settings directly when launched from CompanionActivity
            Class<?> launchCls = ClassLoad.getClass(ClassNames.LAUNCH_ACTIVITY);
            Class<?> targetCls = launchCls != null ? launchCls : Activity.class;
            HMethod.hookMethod(targetCls, "onNewIntent", Intent.class, new AbstractMethodHook() {
                @Override
                protected void afterMethod(MethodHookParam param) {
                    if (param.thisObject instanceof Activity && param.args.length > 0 && param.args[0] instanceof Intent) {
                        handleExternalOpenIntent((Activity) param.thisObject, (Intent) param.args[0], settingsController);
                    }
                }
            });
            HMethod.hookMethod(targetCls, "onResume", new AbstractMethodHook() {
                @Override
                protected void afterMethod(MethodHookParam param) {
                    if (param.thisObject instanceof Activity) {
                        Activity act = (Activity) param.thisObject;
                        handleExternalOpenIntent(act, act.getIntent(), settingsController);
                    }
                }
            });
        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    private static void handleExternalOpenIntent(Activity activity, Intent intent, SettingsController controller) {
        if (activity == null || intent == null) return;
        if (!intent.getBooleanExtra(com.my.televip.updates.ModuleUpdateWatcher.EXTRA_OPEN_SETTINGS, false)) return;
        intent.removeExtra(com.my.televip.updates.ModuleUpdateWatcher.EXTRA_OPEN_SETTINGS);
        long expected = intent.getLongExtra(com.my.televip.updates.ModuleUpdateWatcher.EXTRA_EXPECTED_VERSION, 0L);
        if (com.my.televip.updates.ModuleUpdateWatcher.isUpdatePending(expected, BuildConfig.VERSION_CODE)) {
            com.my.televip.updates.ModuleUpdateWatcher.restartClient(activity, true);
            return;
        }
        AndroidUtilities.runOnUIThread(controller::openView, 250);
    }
}
