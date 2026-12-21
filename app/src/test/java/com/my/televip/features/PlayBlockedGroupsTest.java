package com.my.televip.features;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlayBlockedGroupsTest {

    @Test
    public void skipsStoreOnlyPlatformsAndPreservesGlobal() {
        assertTrue(PlayBlockedGroups.shouldSkipPlatform("android"));
        assertTrue(PlayBlockedGroups.shouldSkipPlatform("googleplay"));
        assertTrue(PlayBlockedGroups.shouldSkipPlatform("android-ios"));
        assertTrue(PlayBlockedGroups.shouldSkipPlatform("ios-android"));
        assertFalse(PlayBlockedGroups.shouldSkipPlatform("all"));
        assertFalse(PlayBlockedGroups.shouldSkipPlatform("android-all"));
    }
}
