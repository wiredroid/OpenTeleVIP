package com.my.televip.settings.ui;

/**
 * Pure-Java Material You / Liquid Glass color palette engine supporting:
 * <ul>
 *   <li>Theme modes: Follow Telegram (0), System (1), Light (2), Dark (3), AMOLED Black (4)</li>
 *   <li>15 curated accent swatches + custom ARGB hex accent</li>
 *   <li>9 colour styles: Tonal spot, Neutral, Vibrant, Expressive, Rainbow, Fruit salad,
 *       Monochrome, Fidelity, Content</li>
 * </ul>
 */
public final class ThemeEngine {

    public static final String PREF_THEME_MODE = "SettingsThemeMode";
    public static final String PREF_ACCENT_COLOR = "SettingsAccentColor";
    public static final String PREF_COLOR_STYLE = "SettingsColorStyle";
    public static final String PREF_HIDE_EMOJIS = "HideMenuEmojis";

    public static final int MODE_TELEGRAM = 0;
    public static final int MODE_SYSTEM = 1;
    public static final int MODE_LIGHT = 2;
    public static final int MODE_DARK = 3;
    public static final int MODE_AMOLED = 4;

    public static final int STYLE_TONAL_SPOT = 0;
    public static final int STYLE_NEUTRAL = 1;
    public static final int STYLE_VIBRANT = 2;
    public static final int STYLE_EXPRESSIVE = 3;
    public static final int STYLE_RAINBOW = 4;
    public static final int STYLE_FRUIT_SALAD = 5;
    public static final int STYLE_MONOCHROME = 6;
    public static final int STYLE_FIDELITY = 7;
    public static final int STYLE_CONTENT = 8;

    public static final String[] STYLE_NAMES = {
            "Tonal spot", "Neutral", "Vibrant", "Expressive", "Rainbow",
            "Fruit salad", "Monochrome", "Fidelity", "Content"
    };

    public static final int[] ACCENT_SWATCHES = {
            0xFF0EA5E9, // Cyan (OpenTeleVIP default)
            0xFF4F46E5, // Indigo
            0xFF8B5CF6, // Violet
            0xFFEC4899, // Pink
            0xFFEF4444, // Red
            0xFFF97316, // Orange
            0xFFF59E0B, // Amber
            0xFFEAB308, // Yellow
            0xFF84CC16, // Lime
            0xFF22C55E, // Green
            0xFF10B981, // Emerald
            0xFF14B8A6, // Teal
            0xFF06B6D4, // Sky
            0xFF3B82F6, // Blue
            0xFF64748B  // Slate
    };

    public static final class Palette {
        public final int background;
        public final int card;
        public final int cardStroke;
        public final int primary;
        public final int onPrimary;
        public final int textPrimary;
        public final int textSecondary;
        public final int divider;
        public final boolean dark;
        public final boolean amoled;

        Palette(int background, int card, int cardStroke, int primary, int onPrimary,
                int textPrimary, int textSecondary, int divider, boolean dark, boolean amoled) {
            this.background = background;
            this.card = card;
            this.cardStroke = cardStroke;
            this.primary = primary;
            this.onPrimary = onPrimary;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.divider = divider;
            this.dark = dark;
            this.amoled = amoled;
        }
    }

    private ThemeEngine() {
    }

    public static Palette build(int themeMode, int seedArgb, int style, boolean systemDark) {
        int safeMode = (themeMode < MODE_TELEGRAM || themeMode > MODE_AMOLED) ? MODE_SYSTEM : themeMode;
        boolean amoled = safeMode == MODE_AMOLED;
        boolean dark = amoled || safeMode == MODE_DARK || (safeMode == MODE_SYSTEM && systemDark)
                || (safeMode == MODE_TELEGRAM && systemDark);

        int seed = (seedArgb == 0 ? ACCENT_SWATCHES[0] : (0xFF000000 | seedArgb));
        int primary = adjustForStyle(seed, style, dark);

        if (amoled) {
            return new Palette(
                    0xFF000000,
                    0xFF0F1117,
                    withAlpha(primary, 0x26),
                    primary,
                    contrastText(primary),
                    0xFFF1F5F9,
                    0xFF94A3B8,
                    0x1FFFFFFF,
                    true,
                    true
            );
        }
        if (dark) {
            int bg = mix(0xFF0A0F1E, primary, style == STYLE_VIBRANT ? 0.10f : 0.04f);
            int card = mix(0xFF141B30, primary, style == STYLE_MONOCHROME ? 0.0f : 0.07f);
            return new Palette(
                    bg,
                    card,
                    0x20FFFFFF,
                    primary,
                    contrastText(primary),
                    0xFFEEF2FB,
                    0xFF97A1B9,
                    0x18FFFFFF,
                    true,
                    false
            );
        }
        int bg = mix(0xFFF3F6FC, primary, style == STYLE_VIBRANT ? 0.08f : 0.03f);
        int card = 0xFFFFFFFF;
        return new Palette(
                bg,
                card,
                withAlpha(primary, 0x22),
                primary,
                contrastText(primary),
                0xFF0F172A,
                0xFF64748B,
                0x140F172A,
                false,
                false
        );
    }

    private static int adjustForStyle(int argb, int style, boolean dark) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        switch (style) {
            case STYLE_MONOCHROME: {
                int lum = Math.round(0.299f * r + 0.587f * g + 0.114f * b);
                return rgb(lum, lum, lum);
            }
            case STYLE_NEUTRAL:
                return mix(argb, dark ? 0xFFCBD5E1 : 0xFF475569, 0.45f);
            case STYLE_VIBRANT:
                return boostSaturation(argb, 1.25f);
            case STYLE_EXPRESSIVE:
                return mix(argb, 0xFF8B5CF6, 0.25f);
            case STYLE_RAINBOW:
                return mix(argb, 0xFF14B8A6, 0.30f);
            case STYLE_FRUIT_SALAD:
                return mix(argb, 0xFFF97316, 0.28f);
            case STYLE_FIDELITY:
                return argb;
            case STYLE_CONTENT:
                return mix(argb, dark ? 0xFFE2E8F0 : 0xFF1E293B, 0.18f);
            case STYLE_TONAL_SPOT:
            default:
                return dark ? mix(argb, 0xFFFFFFFF, 0.12f) : mix(argb, 0xFF000000, 0.08f);
        }
    }

    private static int boostSaturation(int argb, float factor) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        float avg = (r + g + b) / 3f;
        int nr = clamp(Math.round(avg + (r - avg) * factor));
        int ng = clamp(Math.round(avg + (g - avg) * factor));
        int nb = clamp(Math.round(avg + (b - avg) * factor));
        return rgb(nr, ng, nb);
    }

    public static int contrastText(int bgArgb) {
        int r = (bgArgb >> 16) & 0xFF;
        int g = (bgArgb >> 8) & 0xFF;
        int b = bgArgb & 0xFF;
        double lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return lum > 155 ? 0xFF0F172A : 0xFFFFFFFF;
    }

    public static int withAlpha(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int mix(int a, int b, float ratio) {
        float t = Math.max(0f, Math.min(1f, ratio));
        float inv = 1f - t;
        int r = Math.round(((a >> 16) & 0xFF) * inv + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * inv + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * inv + (b & 0xFF) * t);
        return rgb(clamp(r), clamp(g), clamp(bl));
    }

    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
