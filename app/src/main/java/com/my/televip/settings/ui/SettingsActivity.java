package com.my.televip.settings.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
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
        backBtn.setContentDescription("Back");
        LiquidGlassLens.attachSpring(backBtn);
        backBtn.setOnClickListener(v -> controller.hide());
        header.addView(backBtn);

        TextView titleView = makeText(clean(Translator.get(Keys.SettingsName)), 19, palette.textPrimary, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(titleView, tp);

        TextView themeBtn = makeText(palette.dark ? "☀" : "☾", 18, palette.primary, true);
        themeBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        themeBtn.setContentDescription("Toggle theme");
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
            tv.setContentDescription(labels[i] + (selected ? ", selected" : ""));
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
                    if (matches(q, t.title, t.englishTitle, t.subtitle)) visibleToggles.add(t);
                }
                for (ActionItem a : g.actions) {
                    if (matches(q, a.title, a.englishTitle, a.subtitle)) visibleActions.add(a);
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
        String sub = item.subtitle;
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
                .addAction("Edit Custom Ad Rules", "Custom keywords links", "Add your own keywords, @handles or t.me/ links", () -> showCustomRulesDialog())
                .addAction("Set Remote Ad List URL", "Remote ad list url", "Cached: " + AdListUpdater.cachedCount() + " rules" + lastAdTime, () -> showRemoteUrlDialog())
                .addAction("Refresh Live Ad List Now", "Refresh live ad list", "Fetch latest rules using Telegram proxy if enabled", () ->
                        AdListUpdater.refreshAsync(true, () -> AndroidUtilities.runOnUIThread(() -> {
                            Toast.makeText(context, "Live list: " + AdListUpdater.cachedCount() + " rules", Toast.LENGTH_SHORT).show();
                            renderCards(controller);
                        })));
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
                                    Toast.makeText(context, Translator.get(Keys.SavedDataCleared), Toast.LENGTH_SHORT).show();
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

    private AlertDialog.Builder dialogBuilder() {
        int theme = palette != null && palette.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
        return new AlertDialog.Builder(context, theme);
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
                        Toast.makeText(context, "Invalid hex color", Toast.LENGTH_SHORT).show();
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
                    Toast.makeText(context, "Saved local appearance", Toast.LENGTH_SHORT).show();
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
            Toast.makeText(context, "Exporting chats in background…", Toast.LENGTH_SHORT).show();
            ChatExporter.exportAllAccountsToUri(context, uri, () ->
                    Toast.makeText(context, "Chat export complete!", Toast.LENGTH_SHORT).show());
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
                        Toast.makeText(context, "At least one tab must remain visible", Toast.LENGTH_SHORT).show();
                    }
                })
                .setPositiveButton(Translator.get(Keys.Done), (d, w) -> promptRestart())
                .show();
    }

    private void showCustomRulesDialog() {
        EditText input = makeEditText("One rule per line (# for comments)",
                ConfigPreferences.getString(AdBlock.PREF_CUSTOM_RULES));
        input.setMinLines(6);
        dialogBuilder()
                .setTitle("Custom Ad & Scam Rules")
                .setView(input)
                .setPositiveButton(Translator.get(Keys.Save), (d, w) -> {
                    ConfigPreferences.putString(AdBlock.PREF_CUSTOM_RULES, input.getText().toString());
                    AdBlock.reloadRules();
                    Toast.makeText(context, "Saved " + AdBlock.engine().ruleCount() + " active rules", Toast.LENGTH_SHORT).show();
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
                        Toast.makeText(context, "Remote ad list cleared", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!AdListUpdater.isValidRemoteUrl(url)) {
                        Toast.makeText(context, "Remote ad list URL must start with https://", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    ConfigPreferences.putString(AdListUpdater.PREF_REMOTE_URL, url);
                    AdListUpdater.refreshAsync(true, () -> AndroidUtilities.runOnUIThread(() ->
                            Toast.makeText(context, "Live list: " + AdListUpdater.cachedCount() + " rules", Toast.LENGTH_SHORT).show()));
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
            Toast.makeText(context, "Exporting backup…", Toast.LENGTH_SHORT).show();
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
                            Toast.makeText(context, "Backup exported", Toast.LENGTH_SHORT).show());
                } catch (Throwable t) {
                    Logger.e(t);
                    AndroidUtilities.runOnUIThread(() ->
                            Toast.makeText(context, "Export failed: " + t.getMessage(), Toast.LENGTH_SHORT).show());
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
                            Toast.makeText(context, "This file is not a valid backup", Toast.LENGTH_LONG).show());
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
                        Toast.makeText(context, "Could not open backup (wrong passphrase or invalid file)", Toast.LENGTH_LONG).show());
            }
        }, "OpenTeleVIP-Backup").start();
    }

    private void applyImport(List<DeletedMessageDatabase.Record> records, boolean overwrite) {
        new Thread(() -> {
            try {
                int added = DeletedMessageDatabase.get(context).importRecords(records, overwrite);
                MessageStorage.reinjectDeletedMessages(records);
                AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(context, "Imported " + added + " new deleted messages", Toast.LENGTH_SHORT).show());
            } catch (Throwable t) {
                Logger.e(t);
                AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(context, "Import failed: " + t.getMessage(), Toast.LENGTH_SHORT).show());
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
                        Toast.makeText(context, "Passphrase cannot be empty", Toast.LENGTH_SHORT).show();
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
                            Toast.makeText(context, "Settings exported", Toast.LENGTH_SHORT).show());
                } catch (Throwable t) {
                    Logger.e(t);
                    AndroidUtilities.runOnUIThread(() ->
                            Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show());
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
                        Toast.makeText(context, "Imported " + count + " settings. Restart app to apply all.", Toast.LENGTH_LONG).show();
                    });
                } catch (Throwable t) {
                    Logger.e(t);
                    AndroidUtilities.runOnUIThread(() ->
                            Toast.makeText(context, "Invalid settings file", Toast.LENGTH_SHORT).show());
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
        tv.setText(text);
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
        et.setHint(hint);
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
