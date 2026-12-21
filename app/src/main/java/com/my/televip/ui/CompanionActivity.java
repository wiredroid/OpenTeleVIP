package com.my.televip.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.my.televip.BuildConfig;
import com.my.televip.Drawable.AppIconDrawable;
import com.my.televip.features.LspatchCompat;
import com.my.televip.logging.LogStore;

/**
 * Companion activity shown when LSPatch is installed (auto-hidden under Vector/LSPosed).
 * Displays module status, 16 KB page-size guidance, and a Send logs action.
 */
public class CompanionActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LogStore.init(this);
        LspatchCompat.syncLauncherIcon(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1020);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(24);
        root.setPadding(pad, dp(48), pad, pad);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(root);

        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageDrawable(new AppIconDrawable());
        root.addView(icon, new LinearLayout.LayoutParams(dp(76), dp(76)));

        TextView title = makeText("OpenTeleVIP", 26, 0xFFEEF2FB, true);
        title.setPadding(0, dp(16), 0, dp(4));
        root.addView(title);

        TextView subtitle = makeText("v" + BuildConfig.VERSION_NAME + " · GPL-3.0 Open Source", 14, 0xFF97A1B9, false);
        root.addView(subtitle);

        String status = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "Module ID: " + BuildConfig.APPLICATION_ID + "\n\n"
                + "Open Telegram → Settings → OpenTeleVIP Settings to configure all features.\n";
        if (LspatchCompat.is16KbPageRisk()) {
            status += "\n16 KB Page-Size Note (Android 15+):\n"
                    + "If a patched Telegram app closes immediately on launch, re-patch it using "
                    + "LSPatch 1.2+ in Local mode and enable OpenTeleVIP inside Manage → Modules.";
        }
        TextView card = makeText(status, 14, 0xFFC7CEE0, false);
        card.setBackgroundColor(0xFF141B30);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = dp(24);
        root.addView(card, cardParams);

        Button logsBtn = makeButton("Send Diagnostic Logs", 0xFF0EA5E9);
        logsBtn.setOnClickListener(v -> LogStore.shareLogs(this));
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnParams.topMargin = dp(18);
        root.addView(logsBtn, btnParams);

        Button lspatchBtn = makeButton("Open LSPatch Info", 0xFF334155);
        lspatchBtn.setOnClickListener(v -> {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/JingMatrix/LSPatch/releases"));
                startActivity(i);
            } catch (Throwable ignored) {
            }
        });
        root.addView(lspatchBtn, btnParams);

        setContentView(scroll);
    }

    private TextView makeText(String text, float sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        return tv;
    }

    private Button makeButton(String label, int bg) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundColor(bg);
        b.setAllCaps(false);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
