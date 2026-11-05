package com.codelry.util.database.swingbench.framework;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RollingMinuteTest {
    @Test
    void tpmIsRollingSixtySecondsAndTpsIsLatestSample() {
        RollingMinute rolling = new RollingMinute();
        assertEquals(10, rolling.sample(1_000, 10));
        assertEquals(10, rolling.lastDelta());
        assertEquals(25, rolling.sample(1_001, 25));
        assertEquals(15, rolling.lastDelta());

        // Same slot one minute later replaces the first sample.
        long tpm = rolling.sample(1_060, 40);
        assertEquals(15, rolling.lastDelta());
        assertEquals(30, tpm);
    }
}
