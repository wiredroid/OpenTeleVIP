package com.my.televip.features;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LocalReadPositionsTest {

    @Test
    public void keepsMonotonicMaxPerAccountDialogAndTopic() {
        LocalReadPositions.clearAll();
        LocalReadPositions.record(0, -100L, 5, 50);
        LocalReadPositions.record(0, -100L, 5, 30); // older must not overwrite
        assertEquals(50, LocalReadPositions.get(0, -100L, 5));
        assertEquals(50, LocalReadPositions.mergeWithServer(0, -100L, 5, 10));
        assertEquals(90, LocalReadPositions.mergeWithServer(0, -100L, 5, 90));
        assertEquals(0, LocalReadPositions.get(1, -100L, 5));
        LocalReadPositions.clearAll();
    }
}
