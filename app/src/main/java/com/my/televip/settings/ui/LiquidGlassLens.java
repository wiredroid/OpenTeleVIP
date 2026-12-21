package com.my.televip.settings.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;

import com.my.televip.Configs.ConfigPreferences;
import com.my.televip.features.TelegramLiquidGlass;

/**
 * Applies optional frosted blur / optical sheen on Android 12+/13+ and springy press animations
 * to OpenTeleVIP's settings tab bar and header buttons (automatically honoring system animator
 * duration scale).
 */
public final class LiquidGlassLens {

    private LiquidGlassLens() {
    }

    public static void applySurfaceBlur(View view, int glassLookPercent) {
        if (view == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        try {
            if (!TelegramLiquidGlass.isEnabled()) {
                view.setRenderEffect(null);
                return;
            }
            float radius = 1f + (glassLookPercent / 100f) * 14f;
            view.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        } catch (Throwable ignored) {
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    public static void attachSpring(View view) {
        if (view == null) return;
        view.setOnTouchListener((v, event) -> {
            if (!ConfigPreferences.getBoolean(TelegramLiquidGlass.PREF_SPRINGY_BUTTONS, true)) return false;
            if (!animationsEnabled(v)) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private static boolean animationsEnabled(View v) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                return ValueAnimator.areAnimatorsEnabled();
            }
            float scale = Settings.Global.getFloat(
                    v.getContext().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return scale > 0f;
        } catch (Throwable ignored) {
            return true;
        }
    }
}
