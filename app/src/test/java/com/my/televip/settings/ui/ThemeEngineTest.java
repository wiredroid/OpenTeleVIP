package com.my.televip.settings.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThemeEngineTest {

    @Test
    public void buildsAllNineColorStylesAndAmoledMode() {
        for (int style = 0; style < ThemeEngine.STYLE_NAMES.length; style++) {
            ThemeEngine.Palette light = ThemeEngine.build(ThemeEngine.MODE_LIGHT, ThemeEngine.ACCENT_SWATCHES[0], style, false);
            ThemeEngine.Palette dark = ThemeEngine.build(ThemeEngine.MODE_DARK, ThemeEngine.ACCENT_SWATCHES[0], style, true);
            assertFalse(light.dark);
            assertTrue(dark.dark);
        }
        ThemeEngine.Palette amoled = ThemeEngine.build(ThemeEngine.MODE_AMOLED, ThemeEngine.ACCENT_SWATCHES[1], 0, false);
        assertTrue(amoled.amoled);
        assertEquals(0xFF000000, amoled.background);
    }
}
