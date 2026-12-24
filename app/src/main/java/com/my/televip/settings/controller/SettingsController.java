package com.my.televip.settings.controller;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.features.GhostMode;
import com.my.televip.language.Keys;
import com.my.televip.language.Translator;
import com.my.televip.settings.ui.SettingsActivity;
import com.my.televip.logging.Logger;
import com.my.televip.virtuals.ActionBar.AlertDialog;
import com.my.televip.virtuals.messenger.browser.Browser;
import com.my.televip.virtuals.ui.LaunchActivity;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

public class SettingsController {

    /** OpenTeleVIP repository and issue tracker links. */
    public static final String GROUP_LINK = "OpenTeleVIP (GPL-3.0)";
    public static final String GROUP_URL = "https://github.com/wiredroid/OpenTeleVIP";
    public static final String SUPPORT_URL = "https://github.com/wiredroid/OpenTeleVIP/issues";

    public FrameLayout settingsView;
    private final Context context;

    /**
     * The client's LaunchActivity that is showing now. Leaving the client with Back finishes it
     * and reopening makes a new one in the same process; the settings and their dialogs must go
     * there, since the first one's window is gone (dialogs fail with BadTokenException).
     */
    private static WeakReference<Activity> currentActivity = new WeakReference<>(null);

    public SettingsActivity settingsActivity;

    /**
     * The client's views that were showing when the settings opened, and that the settings hid.
     * Only these are shown again on close: the client keeps views of its own there that are meant
     * to stay hidden, such as the day/night switch's screenshot, which blocks every later theme
     * or colour change while it is showing.
     */
    private final List<View> hiddenViews = new ArrayList<>();
    private Integer savedSystemBarAppearance;
    private Integer savedSystemUiVisibility;

    public void applySystemBars(boolean lightBars) {
        try {
            Context ctx = getContext();
            if (!(ctx instanceof Activity)) return;
            android.view.Window window = ((Activity) ctx).getWindow();
            if (window == null) return;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController ic = window.getInsetsController();
                if (ic == null) return;
                if (savedSystemBarAppearance == null) {
                    savedSystemBarAppearance = ic.getSystemBarsAppearance();
                }
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ic.setSystemBarsAppearance(lightBars ? mask : 0, mask);
            } else {
                View decor = window.getDecorView();
                int flags = decor.getSystemUiVisibility();
                if (savedSystemUiVisibility == null) {
                    savedSystemUiVisibility = flags;
                }
                int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                decor.setSystemUiVisibility(lightBars ? (flags | mask) : (flags & ~mask));
            }
        } catch (Throwable ignored) {
        }
    }

    public void restoreSystemBars() {
        try {
            Context ctx = getContext();
            if (!(ctx instanceof Activity)) return;
            android.view.Window window = ((Activity) ctx).getWindow();
            if (window == null) return;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                if (savedSystemBarAppearance != null) {
                    android.view.WindowInsetsController ic = window.getInsetsController();
                    if (ic != null) {
                        int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                        ic.setSystemBarsAppearance(savedSystemBarAppearance, mask);
                    }
                    savedSystemBarAppearance = null;
                }
            } else if (savedSystemUiVisibility != null) {
                window.getDecorView().setSystemUiVisibility(savedSystemUiVisibility);
                savedSystemUiVisibility = null;
            }
        } catch (Throwable ignored) {
        }
    }

    public SettingsController(Context context) {
        this.context = context;
    }

    public void openView(){
        try {
            Context context = getContext();
            if (settingsView == null || settingsView.getContext() != context) {
                settingsView = new FrameLayout(context);
            }

            settingsView.removeAllViews();
            settingsActivity = new SettingsActivity(context);
            showGhostModeWarning();

            settingsView.addView(settingsActivity.createView(this));

            show(settingsView);
        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    /** Says so when a Ghost Mode option is on but cannot work on this build; true if shown. */
    private boolean showGhostModeWarning() {
        try {
            String warning = GhostMode.warning();
            if (warning == null) return false;
            AlertDialog alertDialog = new AlertDialog(getContext());
            alertDialog.setTitle(Translator.get(Keys.GhostModeSettings));
            alertDialog.setMessage(warning);
            alertDialog.setPositiveButton(Translator.get(Keys.Done), null);
            alertDialog.show();
            return true;
        } catch (Throwable e) {
            Logger.e(e);
            return false;
        }
    }

    /** "Don't show again" for the current group; a new key, so the move to a new group is shown once. */
    private static final String JOIN_DISMISSED = "JoinRevivedTeleVip";

    /** Builds the open settings again, in the language picked just now. */
    public void refresh() {
        try {
            if (settingsView == null) {
                openView();
                return;
            }
            settingsView.removeAllViews();
            settingsActivity = new SettingsActivity(getContext());
            settingsView.addView(settingsActivity.createView(this));
        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    private void showJoinTeleVip() {
        try {
            if (!ConfigPreferences.getBoolean(JOIN_DISMISSED)) {
                Context context = getContext();
                AlertDialog alertDialog = new AlertDialog(context);

                alertDialog.setTitle(Translator.get(Keys.SettingsName));
                alertDialog.setMessage(Translator.get(Keys.JoinTeleVip));

                alertDialog.setPositiveButton(Translator.get(Keys.Join), AlertDialog.click(() -> {
                    try {
                        Browser.openUrl(context, GROUP_URL);
                    } catch (Throwable t) {
                        Logger.e(t);
                    }
                    hide();
                }));

                alertDialog.setNegativeButton(Translator.get(Keys.Cancel), null);
                alertDialog.setNeutralButton(Translator.get(Keys.DontShowAgain), AlertDialog.click(() -> ConfigPreferences.putBoolean(JOIN_DISMISSED, true)));
                Translator.withTextDirection(alertDialog::show);
            }
        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    public void show(View target) {
        try {
            FrameLayout root = new LaunchActivity(getContext()).frameLayout;
            if (root == null) {
                Logger.e(new IllegalStateException("LaunchActivity content view not found"));
                return;
            }
            if (target.getParent() == null) {
                root.addView(target);
            }

            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                if (child == target) {
                    child.setVisibility(View.VISIBLE);
                } else if (child.getVisibility() != View.GONE) {
                    hiddenViews.add(child);
                    child.setVisibility(View.GONE);
                }
            }

            target.bringToFront();
        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    public void hide() {
        SettingsActivity.isSettings = false;
        restoreSystemBars();
        if (settingsView == null) return;
        try {
            // Where the view actually is beats where we think it went.
            ViewGroup parent = settingsView.getParent() instanceof ViewGroup ? (ViewGroup) settingsView.getParent() : null;
            if (parent == null) parent = new LaunchActivity(settingsView.getContext()).frameLayout;
            if (parent == null) return;

            settingsView.setVisibility(View.GONE);
            for (View child : hiddenViews) {
                if (child.getParent() == parent) child.setVisibility(View.VISIBLE);
            }
            hiddenViews.clear();
            if (settingsView.getParent() == parent) {
                parent.removeView(settingsView);
            }
        } catch (Throwable e) {
            Logger.e(e);
        }
    }

    /** Called from every LaunchActivity#onCreate, so the settings follow the client's current one. */
    public static void setActivity(Activity activity) {
        currentActivity = new WeakReference<>(activity);
    }

    public static Context currentContext() {
        Activity activity = currentActivity.get();
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) return activity;
        return com.my.televip.application.ApplicationLoaderHook.getApplicationContext();
    }

    public Context getContext() {
        Activity activity = currentActivity.get();
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) return activity;
        return context;
    }

}
