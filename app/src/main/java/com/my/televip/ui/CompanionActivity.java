package com.my.televip.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.my.televip.BuildConfig;
import com.my.televip.ClientChecker;
import com.my.televip.Drawable.AppIconDrawable;
import com.my.televip.compat.ClientCompatRegistry;
import com.my.televip.features.LspatchCompat;
import com.my.televip.logging.LogStore;
import com.my.televip.settings.ui.SettingsActivity;
import com.my.televip.updates.ModuleUpdateWatcher;
import com.my.televip.utils.Utils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * External OpenTeleVIP launcher &amp; control center (accessible from the Android app drawer and
 * from LSPosed/Vector's module settings button). Lists every installed Telegram client with a
 * 1-tap button that jumps straight into OpenTeleVIP Settings (and auto-reloads stale processes).
 */
public class CompanionActivity extends Activity {

    private static final int BG = 0xFF0A0F1E;
    private static final int CARD = 0xFF141B30;
    private static final int STROKE = 0x22FFFFFF;
    private static final int PRIMARY = 0xFF0EA5E9;
    private static final int TEXT_PRIMARY = 0xFFEEF2FB;
    private static final int TEXT_SECONDARY = 0xFF97A1B9;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LogStore.init(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int hPad = dp(18);
        int statusPad = systemDimenPx("status_bar_height");
        int navPad = systemDimenPx("navigation_bar_height");
        root.setPadding(hPad, statusPad + dp(24), hPad, navPad + dp(24));
        scroll.addView(root);

        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets sys = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = sys.top;
                bottom = sys.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            root.setPadding(hPad, top + dp(24), hPad, bottom + dp(24));
            return insets;
        });

        // Header
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new AppIconDrawable());
        root.addView(icon, new LinearLayout.LayoutParams(dp(72), dp(72)));

        TextView title = makeText("OpenTeleVIP", 25, TEXT_PRIMARY, true);
        title.setPadding(0, dp(12), 0, dp(2));
        root.addView(title);

        TextView subtitle = makeText(
                "v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ") · GPL-3.0 Open Source",
                13, TEXT_SECONDARY, false);
        subtitle.setPadding(0, 0, 0, dp(18));
        root.addView(subtitle);

        // Installed Telegram Clients card
        root.addView(buildInstalledClientsCard(), cardParams());

        // Quick Actions card
        root.addView(buildActionsCard(), cardParams());

        // Supported Clients card
        root.addView(buildSupportedClientsCard(), cardParams());

        // LSPatch 16 KB note (Android 15+)
        if (LspatchCompat.is16KbPageRisk()) {
            LinearLayout noteCard = makeCard();
            noteCard.addView(makeText("Android 15+ / 16 KB Page-Size Note", 14, PRIMARY, true));
            TextView note = makeText(
                    "If an LSPatch-patched client closes immediately on launch, re-patch with LSPatch 1.2+ in Local mode and enable OpenTeleVIP inside Manage → Modules.",
                    12.5f, TEXT_SECONDARY, false);
            note.setPadding(0, dp(6), 0, 0);
            noteCard.addView(note);
            root.addView(noteCard, cardParams());
        }

        setContentView(scroll);
    }

    private View buildInstalledClientsCard() {
        LinearLayout card = makeCard();
        card.addView(makeText("Installed Telegram Clients", 15, PRIMARY, true));

        List<String> installed = findInstalledClients();
        if (installed.isEmpty()) {
            TextView empty = makeText(
                    "No supported Telegram client detected yet. Install a supported client below, enable OpenTeleVIP in LSPosed/Vector, and reopen here.",
                    13, TEXT_SECONDARY, false);
            empty.setPadding(0, dp(8), 0, 0);
            card.addView(empty);
            return card;
        }

        PackageManager pm = getPackageManager();
        for (String pkg : installed) {
            card.addView(divider());
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, dp(10), 0, dp(6));

            String label = pkg;
            String ver = "";
            try {
                PackageInfo pi = pm.getPackageInfo(pkg, 0);
                label = String.valueOf(pm.getApplicationLabel(pi.applicationInfo));
                ver = pi.versionName != null ? pi.versionName : "";
            } catch (Throwable ignored) {
            }

            row.addView(makeText(label + (ver.isEmpty() ? "" : "  v" + ver), 14.5f, TEXT_PRIMARY, true));
            TextView pkgView = makeText(pkg, 12, TEXT_SECONDARY, false);
            pkgView.setPadding(0, dp(2), 0, dp(8));
            row.addView(pkgView);

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);

            TextView openBtn = makePillButton("Open Settings", PRIMARY, 0xFFFFFFFF);
            openBtn.setOnClickListener(v -> launchClientSettings(pkg));
            LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            op.rightMargin = dp(8);
            btns.addView(openBtn, op);

            TextView infoBtn = makePillButton("App Info", 0xFF26314D, TEXT_PRIMARY);
            infoBtn.setOnClickListener(v -> openAppInfo(pkg));
            btns.addView(infoBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            row.addView(btns);
            card.addView(row);
        }
        return card;
    }

    private View buildActionsCard() {
        LinearLayout card = makeCard();
        card.addView(makeText("Quick Actions", 15, PRIMARY, true));

        // App Drawer visibility toggle
        card.addView(divider());
        LinearLayout toggleRow = new LinearLayout(this);
        toggleRow.setOrientation(LinearLayout.HORIZONTAL);
        toggleRow.setGravity(Gravity.CENTER_VERTICAL);
        toggleRow.setPadding(0, dp(10), 0, dp(10));
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(makeText("Show Icon in App Drawer", 14, TEXT_PRIMARY, false));
        tc.addView(makeText("You can still open this screen from LSPosed/Vector", 12, TEXT_SECONDARY, false));
        toggleRow.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(LspatchCompat.isLauncherIconVisible(this));
        SettingsActivity.applySwitchTint(sw, PRIMARY, true);
        sw.setOnCheckedChangeListener((b, checked) -> {
            LspatchCompat.setLauncherIconVisible(this, checked);
            Toast.makeText(this, checked ? "Launcher icon enabled" : "Launcher icon hidden", Toast.LENGTH_SHORT).show();
        });
        toggleRow.addView(sw);
        card.addView(toggleRow);

        card.addView(divider());
        card.addView(makeActionRow("Send Diagnostic Logs", "Copy and share recent OpenTeleVIP diagnostics", () -> LogStore.shareLogs(this)));

        card.addView(divider());
        card.addView(makeActionRow("Check GitHub Releases", "Open latest signed APK releases", () -> openUrl("https://github.com/wiredroid/OpenTeleVIP/releases/latest")));

        card.addView(divider());
        card.addView(makeActionRow("LSPatch Releases", "Rootless patching guide (LSPatch 1.2+)", () -> openUrl("https://github.com/JingMatrix/LSPatch/releases")));

        return card;
    }

    private View buildSupportedClientsCard() {
        LinearLayout card = makeCard();
        List<ClientCompatRegistry.ClientEntry> clients = ClientCompatRegistry.getAllClients();
        String checked = ClientCompatRegistry.getCheckedDate();
        card.addView(makeText("Supported Clients (" + clients.size()
                + (checked != null && !checked.isEmpty() ? " · " + checked : "") + ")", 15, PRIMARY, true));
        for (ClientCompatRegistry.ClientEntry entry : clients) {
            card.addView(divider());
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(7), 0, dp(7));
            r.addView(makeText(entry.displayName, 13.5f, TEXT_PRIMARY, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(makeText(entry.latestVersion(), 12.5f, PRIMARY, false));
            r.setOnClickListener(v -> openUrl(entry.url));
            card.addView(r);
        }
        return card;
    }

    private List<String> findInstalledClients() {
        Set<String> seen = new LinkedHashSet<>();
        PackageManager pm = getPackageManager();
        for (ClientChecker.ClientType type : ClientChecker.ClientType.values()) {
            for (String pkg : type.getPackageNames()) {
                try {
                    pm.getPackageInfo(pkg, 0);
                    seen.add(pkg);
                } catch (Throwable ignored) {
                }
            }
        }
        return new ArrayList<>(seen);
    }

    private void launchClientSettings(String pkg) {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent == null) {
                Toast.makeText(this, "Could not launch " + pkg, Toast.LENGTH_SHORT).show();
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.putExtra(ModuleUpdateWatcher.EXTRA_OPEN_SETTINGS, true);
            intent.putExtra(ModuleUpdateWatcher.EXTRA_EXPECTED_VERSION, (long) BuildConfig.VERSION_CODE);
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "Launch failed: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void openAppInfo(String pkg) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundBox(CARD, STROKE, dp(16)));
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        return card;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        return lp;
    }

    private View makeActionRow(String label, String sub, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        row.addView(makeText(label, 14, PRIMARY, true));
        if (sub != null && !sub.isEmpty()) {
            TextView st = makeText(sub, 12, TEXT_SECONDARY, false);
            st.setPadding(0, dp(2), 0, 0);
            row.addView(st);
        }
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private TextView makePillButton(String label, int bg, int fg) {
        TextView tv = makeText(label, 13.5f, fg, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(9), dp(14), dp(9));
        tv.setBackground(roundBox(bg, Color.TRANSPARENT, dp(10)));
        return tv;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0x18FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = dp(6);
        v.setLayoutParams(lp);
        return v;
    }

    private TextView makeText(String text, float sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(tv.getTypeface(), Typeface.BOLD);
        return tv;
    }

    private GradientDrawable roundBox(int fill, int stroke, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(radiusPx);
        if (stroke != Color.TRANSPARENT) gd.setStroke(1, stroke);
        return gd;
    }

    private int systemDimenPx(String name) {
        try {
            int id = getResources().getIdentifier(name, "dimen", "android");
            return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
